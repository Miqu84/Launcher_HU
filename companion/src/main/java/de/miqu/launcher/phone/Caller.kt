package de.miqu.launcher.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telecom.TelecomManager
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * Anrufen auf Wunsch aus dem Auto. Die Telefonnummern bleiben auf dem Handy:
 * Zur Auswahl gehen nur Name und Art der Nummer und ein Schlüssel an den Launcher.
 */
object Caller {
    private class Entry(val key: String, val name: String, val number: String, val type: Int, val main: Boolean)

    fun allowed(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED &&
            ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun handle(ctx: Context, request: JSONObject): JSONObject {
        val answer = JSONObject().put("t", "callres").put("ok", false)
        if (!allowed(ctx)) return answer.put("why", "perm")
        return try {
            val all = entries(ctx)
            val key = request.optString("key")
            val found = if (key.isNotEmpty()) all.filter { it.key == key } else search(all, request.optString("name"))
            when {
                found.isEmpty() -> answer.put("why", "none")
                found.size == 1 -> {
                    val e = found[0]
                    val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                    tm.placeCall(Uri.fromParts("tel", e.number, null), null)
                    answer.put("ok", true).put("who", e.name)
                }
                else -> {
                    val list = JSONArray()
                    for (e in found.take(8)) {
                        list.put(JSONObject().put("key", e.key).put("title", e.name + " (" + label(e.type) + ")"))
                    }
                    answer.put("choices", list)
                }
            }
        } catch (e: Exception) {
            answer.put("why", e.javaClass.simpleName)
        }
    }

    private fun entries(ctx: Context): List<Entry> {
        val out = ArrayList<Entry>()
        val seen = HashSet<String>()
        ctx.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone._ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.IS_SUPER_PRIMARY),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                val number = c.getString(2) ?: continue
                // Dieselbe Nummer steht oft mehrfach da (z. B. durch WhatsApp), mit und ohne Vorwahl
                val digits = number.filter { it.isDigit() }.takeLast(8)
                if (seen.add(norm(name) + digits)) {
                    out.add(Entry(c.getString(0), name, number, c.getInt(3), c.getInt(4) != 0))
                }
            }
        }
        return out
    }

    /** Ein Treffer = sofort anrufen, mehrere = im Auto auswählen */
    private fun search(all: List<Entry>, spoken: String): List<Entry> {
        var query = norm(spoken)
        var wanted: Set<Int> = emptySet()
        // "Anna mobil", "Anna zu Hause", "Anna Arbeit"
        for ((words, types) in TYPE_WORDS) {
            val hit = words.firstOrNull { query.endsWith(" $it") } ?: continue
            query = query.removeSuffix(" $hit").trim()
            wanted = types
            break
        }
        var found = match(all, query)
        if (found.isEmpty()) found = match(all, query.replace(Regex("^(die|den|der|das|meine|meinen|mein) "), ""))
        if (wanted.isNotEmpty()) found.filter { it.type in wanted }.let { if (it.isNotEmpty()) found = it }
        // Ein Kontakt mit mehreren Nummern: Standardnummer, sonst die einzige Mobilnummer
        if (found.size > 1 && found.map { norm(it.name) }.distinct().size == 1) {
            found.filter { it.main }.let { if (it.size == 1) return it }
            found.filter { it.type == Phone.TYPE_MOBILE }.let { if (it.size == 1) return it }
        }
        return found
    }

    private fun match(all: List<Entry>, query: String): List<Entry> {
        if (query.isEmpty()) return emptyList()
        val exact = all.filter { norm(it.name) == query }
        if (exact.isNotEmpty()) return exact
        // Alle gesprochenen Wörter kommen als ganze Wörter im Namen vor
        val words = query.split(" ")
        return all.filter { e -> norm(e.name).split(" ").let { n -> words.all { it in n } } }
    }

    private fun norm(s: String) = Normalizer.normalize(s.lowercase(Locale.GERMANY).replace("ß", "ss"), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private val TYPE_WORDS = listOf(
        listOf("auf dem handy", "handy", "mobil", "mobile", "movil") to setOf(Phone.TYPE_MOBILE),
        listOf("zu hause", "zuhause", "privat", "festnetz", "home", "casa") to setOf(Phone.TYPE_HOME),
        listOf("auf der arbeit", "arbeit", "buro", "geschaftlich", "work", "trabajo") to
            setOf(Phone.TYPE_WORK, Phone.TYPE_WORK_MOBILE)
    )

    private fun label(type: Int) = when (type) {
        Phone.TYPE_MOBILE -> "Mobil"
        Phone.TYPE_HOME -> "privat"
        Phone.TYPE_WORK, Phone.TYPE_WORK_MOBILE -> "Arbeit"
        else -> "weitere"
    }
}
