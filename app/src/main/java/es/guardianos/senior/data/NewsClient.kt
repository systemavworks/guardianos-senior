package es.guardianos.senior.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset

/** Titular ya limpio, con el nombre del periodico para poder decir "según ABC". */
data class NewsHeadline(val title: String, val source: String)

/**
 * Titulares de los RSS de siempre (El Mundo, ABC y Europa Press), igual que AbueloOS. Solo se leen
 * los titulos: el mayor no necesita abrir la noticia para estar al dia.
 *
 * Si la familia ha fijado una ciudad, se añaden delante los titulares de la zona (Google News por
 * busqueda, que no necesita clave ni registro). Si esa busqueda falla, quedan los nacionales.
 */
object NewsClient {

    private const val USER_AGENT = "GuardianOSSenior/1.0 (app movil para personas mayores)"

    private val FEEDS = listOf(
        "El Mundo" to "https://e00-elmundo.uecdn.es/elmundo/rss/portada.xml",
        "ABC" to "https://www.abc.es/rss/feeds/abcPortada.xml",
        "Europa Press" to "https://www.europapress.es/rss/rss.aspx",
    )

    /** Si un periodico falla, se devuelven los demas: la pantalla nunca se queda en blanco. */
    suspend fun load(perFeed: Int = 3, localPlace: String? = null): List<NewsHeadline> =
        withContext(Dispatchers.IO) {
            val place = localPlace?.trim()?.takeIf { it.isNotEmpty() }
            val local = place?.let { name ->
                runCatching { fetchFeed(localFeedUrl(name), "Cerca de $name", perFeed) }
                    .getOrDefault(emptyList())
            }.orEmpty()

            val perSource = FEEDS.map { (source, url) ->
                runCatching { fetchFeed(url, source, perFeed) }.getOrDefault(emptyList())
            }
            // Se mezclan las fuentes (uno de cada) para que no salgan los tres primeros del mismo
            // periodico: asi el mayor oye cosas distintas.
            val national = (0 until perFeed).flatMap { index ->
                perSource.mapNotNull { headlines -> headlines.getOrNull(index) }
            }
            (local + national).distinctBy { it.title.lowercase() }
        }

    /** Google News por busqueda: sirve para cualquier municipio sin mantener una lista de RSS. */
    private fun localFeedUrl(place: String): String {
        val query = URLEncoder.encode(place, "UTF-8")
        return "https://news.google.com/rss/search?q=$query&hl=es&gl=ES&ceid=ES:es"
    }

    private fun fetchFeed(url: String, source: String, limit: Int): List<NewsHeadline> {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            if (connection.responseCode !in 200..299) return emptyList()
            val charset = connection.contentType
                ?.substringAfter("charset=", "")
                ?.substringBefore(';')
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { runCatching { Charset.forName(it) }.getOrNull() }
                ?: Charsets.UTF_8

            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(InputStreamReader(connection.inputStream, charset))
            }
            return readTitles(parser, source, limit)
        } finally {
            connection.disconnect()
        }
    }

    private fun readTitles(
        parser: XmlPullParser,
        source: String,
        limit: Int,
    ): List<NewsHeadline> {
        val headlines = mutableListOf<NewsHeadline>()
        var event = parser.eventType
        var inItem = false
        var inTitle = false
        val title = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT && headlines.size < limit) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name?.lowercase()) {
                    "item" -> {
                        inItem = true
                        title.setLength(0)
                    }
                    "title" -> inTitle = inItem
                }
                XmlPullParser.TEXT -> if (inItem && inTitle) title.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name?.lowercase()) {
                    "title" -> inTitle = false
                    "item" -> {
                        clean(title.toString())
                            ?.takeIf { it.isNotBlank() }
                            ?.let { headlines += NewsHeadline(it, source) }
                        inItem = false
                    }
                }
            }
            event = parser.next()
        }
        return headlines
    }

    private fun clean(raw: String): String? {
        if (raw.isBlank()) return null
        return raw
            .replace("<[^>]+>".toRegex(), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }
}
