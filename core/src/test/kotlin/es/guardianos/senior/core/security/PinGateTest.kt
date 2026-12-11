package es.guardianos.senior.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinGateTest {

    private val wall = 1_700_000_000_000L
    private val elapsed = 5_000L
    private val boot = 7

    @Test
    fun `sin fallos no hay bloqueo`() {
        val gate = PinGate()
        assertFalse(gate.isLocked(wall, elapsed, boot))
        assertEquals(0L, gate.remainingMs(wall, elapsed, boot))
    }

    @Test
    fun `el tercer fallo seguido bloquea 5 minutos y reinicia la cuenta`() {
        val first = PinGate().afterWrongPin(wall, elapsed, boot)
        assertEquals(1, first.failures)
        assertFalse(first.isLockedStored)

        val second = first.afterWrongPin(wall, elapsed, boot)
        assertEquals(2, second.failures)
        assertFalse(second.isLockedStored)

        val third = second.afterWrongPin(wall, elapsed, boot)
        assertEquals(0, third.failures)
        assertEquals(1, third.rounds)
        assertTrue(third.isLockedStored)
        assertEquals(PinPolicy.FIRST_LOCKOUT_MS, third.lockDurationMs)
        assertTrue(third.isLocked(wall, elapsed, boot))
        assertEquals(PinPolicy.FIRST_LOCKOUT_MS, third.remainingMs(wall, elapsed, boot))
    }

    @Test
    fun `el bloqueo se agota con el tiempo`() {
        val gate = PinGate().afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)

        val almost = gate.remainingMs(
            wall + PinPolicy.FIRST_LOCKOUT_MS - 1_000L,
            elapsed + PinPolicy.FIRST_LOCKOUT_MS - 1_000L,
            boot,
        )
        assertEquals(1_000L, almost)

        val over = gate.remainingMs(
            wall + PinPolicy.FIRST_LOCKOUT_MS + 1L,
            elapsed + PinPolicy.FIRST_LOCKOUT_MS + 1L,
            boot,
        )
        assertEquals(0L, over)
    }

    @Test
    fun `el segundo bloqueo dura el doble`() {
        var gate = PinGate()
        repeat(3) { gate = gate.afterWrongPin(wall, elapsed, boot) }
        val later = wall + PinPolicy.FIRST_LOCKOUT_MS + 1L
        val laterElapsed = elapsed + PinPolicy.FIRST_LOCKOUT_MS + 1L
        assertFalse(gate.isLocked(later, laterElapsed, boot))
        repeat(3) { gate = gate.afterWrongPin(later, laterElapsed, boot) }
        assertEquals(2, gate.rounds)
        assertEquals(10 * 60_000L, gate.lockDurationMs)
    }

    @Test
    fun `adelantar el reloj de pared no acorta el bloqueo`() {
        val gate = PinGate().afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)

        val remaining = gate.remainingMs(wall + 3_600_000L, elapsed + 60_000L, boot)
        assertEquals(PinPolicy.FIRST_LOCKOUT_MS - 60_000L, remaining)
    }

    @Test
    fun `atrasar el reloj de pared no alarga el bloqueo mas alla de su duracion`() {
        val gate = PinGate().afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)

        val remaining = gate.remainingMs(wall - 10 * PinPolicy.FIRST_LOCKOUT_MS, elapsed + 60_000L, boot)
        assertEquals(PinPolicy.FIRST_LOCKOUT_MS, remaining)
    }

    @Test
    fun `un reinicio no acorta el bloqueo`() {
        val gate = PinGate().afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)

        // Arranque nuevo: elapsedRealtime empieza de cero y el reloj de pared ya no sirve.
        val afterReboot = gate.remainingMs(wall + 7_200_000L, 1_000L, boot + 1)
        assertTrue(afterReboot > 0L)
        assertEquals(PinPolicy.FIRST_LOCKOUT_MS, afterReboot)
    }

    @Test
    fun `reanclar mueve el plazo al arranque actual y conserva lo que queda`() {
        val gate = PinGate().afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)
            .afterWrongPin(wall, elapsed, boot)

        val newElapsed = 1_000L
        val nowWall = wall + 60_000L
        val anchored = gate.reanchored(nowWall, newElapsed, boot + 1)
        assertEquals(boot + 1, anchored.bootCount)
        assertEquals(newElapsed + PinPolicy.FIRST_LOCKOUT_MS, anchored.lockUntilElapsedMs)
        assertEquals(nowWall + PinPolicy.FIRST_LOCKOUT_MS, anchored.lockUntilWallMs)
        assertEquals(PinPolicy.FIRST_LOCKOUT_MS, anchored.leftAtWriteMs)
    }

    @Test
    fun `un PIN correcto deja el estado limpio`() {
        var gate = PinGate()
        repeat(4) { gate = gate.afterWrongPin(wall, elapsed, boot) }
        assertTrue(gate.rounds > 0)
        val right = gate.afterRightPin()
        assertEquals(PinGate(), right)
        assertEquals(0, right.rounds)
        assertFalse(right.isLocked(wall, elapsed, boot))
    }

    @Test
    fun `encode y decode conservan el estado`() {
        val gate = PinGate(
            failures = 2,
            rounds = 3,
            lockDurationMs = 20 * 60_000L,
            lockUntilWallMs = wall + 20 * 60_000L,
            lockUntilElapsedMs = elapsed + 20 * 60_000L,
            bootCount = boot,
            leftAtWriteMs = 20 * 60_000L,
        )
        assertEquals(gate, PinGate.decode(gate.encode()))
    }

    @Test
    fun `decode de un valor danado devuelve el estado inicial`() {
        assertEquals(PinGate(), PinGate.decode(null))
        assertEquals(PinGate(), PinGate.decode(""))
        assertEquals(PinGate(), PinGate.decode("basura"))
        assertEquals(PinGate(), PinGate.decode("g1|1|2"))
        assertEquals(PinGate(), PinGate.decode("g9|1|2|3|4|5|6|7"))
    }

    @Test
    fun `describeWait habla en minutos y horas`() {
        assertEquals("1 minuto", PinGate.describeWait(1_000L))
        assertEquals("5 minutos", PinGate.describeWait(PinPolicy.FIRST_LOCKOUT_MS))
        assertEquals("1 hora", PinGate.describeWait(60 * 60_000L))
        assertEquals("1 hora y 20 minutos", PinGate.describeWait(80 * 60_000L))
        assertEquals("2 horas", PinGate.describeWait(120 * 60_000L))
    }
}
