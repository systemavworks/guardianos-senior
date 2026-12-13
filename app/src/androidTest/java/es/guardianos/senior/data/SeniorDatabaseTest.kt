package es.guardianos.senior.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El test mas tonto que se puede escribir y el que mas falta hacia: si pasa, el runner de
 * instrumentacion arranca, Room genera su codigo y el emulador esta disponible. Es la puerta que
 * tienen que cruzar todos los tests de verdad.
 */
@RunWith(AndroidJUnit4::class)
class SeniorDatabaseTest {

    @Test
    fun guardaYDevuelveUnAviso() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SeniorDatabase::class.java).build()
        try {
            db.reminderDao().insert(
                ReminderEntity(
                    id = "smoke_test",
                    type = ReminderType.MEDICATION,
                    content = "Tomar la pastilla",
                    hour = 9,
                    minute = 0
                )
            )
            assertEquals(1, db.reminderDao().getAllOnce().size)
        } finally {
            db.close()
        }
    }
}
