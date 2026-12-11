package es.guardianos.senior.data

/** Emisora tal y como se ve en la pantalla RADIO. */
data class RadioStation(
    val id: String,
    val name: String,
    val caption: String,
    val streamUrl: String,
)

/**
 * Emisoras comprobadas una a una: si un enlace deja de responder, la app avisa ("no se puede poner
 * la radio") en vez de quedarse en silencio. Los nombres son marcas de sus duenos; aqui solo se
 * escribe el nombre para que el boton diga algo entendible.
 */
object RadioStations {

    val ALL = listOf(
        RadioStation(
            id = "ser",
            name = "Cadena SER",
            caption = "noticias y deportes",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/CADENASER.mp3",
        ),
        RadioStation(
            id = "los40",
            name = "LOS40",
            caption = "música de ahora",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/LOS40.mp3",
        ),
        RadioStation(
            id = "dial",
            name = "Cadena Dial",
            caption = "música en español",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/CADENADIAL.mp3",
        ),
    )

    fun byId(id: String?): RadioStation? = ALL.firstOrNull { it.id == id }
}
