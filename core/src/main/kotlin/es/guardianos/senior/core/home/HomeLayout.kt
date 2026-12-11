/*
 * Portado de AbueloOS (MIT) — https://github.com/htsecurity/movil-abuelos
 * Origen: backend/supabase/migrations/012_home_v2_family.sql (tile_order_ok) y
 * android/src/org/abueloos/os/FamilyRules.java (formato de las claves).
 *
 * Reglas del orden de los botones de la pantalla de inicio que decide la familia: como maximo 24
 * claves cortas, sin repetir, cada una una palabra en minusculas o "custom:<id>". El movil ignora
 * las claves que no conoce y anade al final los botones que la lista no menciona.
 */
package es.guardianos.senior.core.home

object HomeLayout {
    const val MAX_TILE_KEYS = 24

    private val TILE_KEY = Regex("^([a-z][a-z0-9_]{0,23}|custom:[A-Za-z0-9._:-]{1,160})$")

    /** True si la clave tiene la forma que admite el backend. */
    fun isValidKey(key: String?): Boolean = key != null && TILE_KEY.matches(key)

    /** Limpia una lista guardada: fuera nulos, claves invalidas y repetidas; como maximo 24. */
    fun sanitize(requested: List<String?>?): List<String> {
        if (requested.isNullOrEmpty()) return emptyList()
        val result = LinkedHashSet<String>()
        for (key in requested) {
            if (result.size >= MAX_TILE_KEYS) break
            if (isValidKey(key)) result.add(key!!)
        }
        return result.toList()
    }

    /**
     * Orden final: primero las claves pedidas que existen en este movil y, detras, los botones
     * disponibles que la lista no menciona (ninguno se pierde y ninguno se repite).
     */
    fun arrange(available: List<String>, requested: List<String?>?): List<String> {
        val wanted = sanitize(requested)
        val known = available.toSet()
        val result = ArrayList<String>(available.size)
        for (key in wanted) {
            if (key in known && key !in result) result.add(key)
        }
        for (key in available) {
            if (key !in result) result.add(key)
        }
        return result
    }
}
