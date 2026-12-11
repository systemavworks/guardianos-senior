package es.guardianos.senior.ui.screens

import es.guardianos.senior.data.NewsHeadline

/** Titulares para el oído: tres frases y el periódico, sin leer la noticia entera. */
internal fun newsSpeech(headlines: List<NewsHeadline>): String {
    if (headlines.isEmpty()) return "Ahora mismo no tengo noticias."
    return buildString {
        append("Estas son las noticias de hoy. ")
        headlines.take(3).forEach { headline ->
            append(headline.title.trimEnd('.'))
            append(". ")
        }
    }.trim()
}
