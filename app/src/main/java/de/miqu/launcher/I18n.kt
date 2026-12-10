package de.miqu.launcher

import java.util.Locale

/** Sprachwahl: Deutsch (Originaltexte im Code), Englisch, Spanisch. */
object I18n {
    @Volatile
    var lang = "de"

    val SUPPORTED = listOf("de", "en", "es")

    /** "auto" folgt der Systemsprache, sonst Deutsch. */
    fun resolve(pref: String): String {
        if (pref == "auto") {
            val l = Locale.getDefault().language
            return if (l in SUPPORTED) l else "de"
        }
        return if (pref in SUPPORTED) pref else "de"
    }

    fun locale(): Locale = Locale(lang)
}

/** Übersetzt einen deutschen Originaltext. Unbekannte Texte bleiben unverändert. */
fun tr(de: String): String {
    val l = I18n.lang
    if (l == "de") return de
    val e = Dict.map[de] ?: return de
    return if (l == "en") e.first else e.second
}
