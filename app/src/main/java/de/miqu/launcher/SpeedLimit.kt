package de.miqu.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Erlaubte Höchstgeschwindigkeit der Straße am aktuellen Standort aus den OpenStreetMap-Daten
 * (Overpass-Abfrage, braucht Internet). Nicht überall ist ein Tempolimit eingetragen,
 * dann bleibt die Anzeige weg.
 */
class SpeedLimitFinder(private val ctx: Context, private val onResult: (Int?) -> Unit) {
    private var lastInfo = ""
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var busy = false
    private var lastLat = 0.0
    private var lastLon = 0.0
    private var lastAt = 0L
    private var failedAt = 0L
    private var hasQuery = false

    /** Mit jeder Standortmeldung aufrufen; fragt nur nach rund 60 m Fahrt oder alle 20 s neu ab. */
    fun update(lat: Double, lon: Double, bearing: Double?, speedMs: Float) {
        if (busy) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - failedAt < 30000L && failedAt != 0L) return
        val moved = if (hasQuery) dist(lat, lon, lastLat, lastLon) else 1e9
        val due = moved >= 60.0 || (speedMs > 1f && now - lastAt > 20000L)
        if (!due) return
        busy = true
        hasQuery = true
        lastLat = lat
        lastLon = lon
        lastAt = now
        thread(isDaemon = true) {
            var result: Int? = null
            var ok = false
            var info = ""
            try {
                val r = query(lat, lon, bearing)
                result = r.first
                info = r.second
                ok = true
            } catch (e: Exception) {
                info = "Fehler " + e.javaClass.simpleName + ": " + (e.message ?: "").take(80)
            }
            // Nur Änderungen ins Protokoll, damit es klein bleibt
            if (info != lastInfo) {
                lastInfo = info
                Logger.log(ctx, "Tempolimit: $info")
            }
            failedAt = if (ok) 0L else android.os.SystemClock.elapsedRealtime()
            busy = false
            if (ok) main.post { onResult(result) }
        }
    }

    private fun dist(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val dy = (la2 - la1) * 111320.0
        val dx = (lo2 - lo1) * 111320.0 * cos(Math.toRadians(la1))
        return hypot(dx, dy)
    }

    private val SERVERS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter"
    )

    /** Abfrage mit Ausweichserver; Ergebnis: Limit und eine kurze Beschreibung für das Protokoll */
    private fun query(lat: Double, lon: Double, bearing: Double?): Pair<Int?, String> {
        var last: Exception? = null
        for (server in SERVERS) {
            try {
                return queryOne(server, lat, lon, bearing)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: java.io.IOException("kein Server")
    }

    private fun queryOne(server: String, lat: Double, lon: Double, bearing: Double?): Pair<Int?, String> {
        val roads = "motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|" +
            "motorway_link|trunk_link|primary_link|secondary_link|tertiary_link"
        val q = "[out:json][timeout:8];way(around:30,$lat,$lon)[highway~\"^($roads)$\"];out tags geom;"
        val url = URL(server + "?data=" + java.net.URLEncoder.encode(q, "UTF-8"))
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 6000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "MiQuCarLauncher/1.0 (Tempolimit)")
        val text = try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP " + c.responseCode)
            c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
        val els = JSONObject(text).optJSONArray("elements") ?: return Pair(null, "keine Straße in der Nähe")
        var best: JSONObject? = null
        var bestD = 1e9
        val cosLat = cos(Math.toRadians(lat))
        for (i in 0 until els.length()) {
            val el = els.getJSONObject(i)
            val geom = el.optJSONArray("geometry") ?: continue
            for (j in 0 until geom.length() - 1) {
                val a = geom.getJSONObject(j)
                val b = geom.getJSONObject(j + 1)
                val ax = (a.getDouble("lon") - lon) * 111320.0 * cosLat
                val ay = (a.getDouble("lat") - lat) * 111320.0
                val bx = (b.getDouble("lon") - lon) * 111320.0 * cosLat
                val by = (b.getDouble("lat") - lat) * 111320.0
                val dx = bx - ax
                val dy = by - ay
                val len2 = dx * dx + dy * dy
                val t = if (len2 > 0) ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0) else 0.0
                var d = hypot(ax + t * dx, ay + t * dy)
                if (bearing != null) {
                    // Straßen quer zur Fahrtrichtung zählen weniger
                    val seg = Math.toDegrees(atan2(dx, dy))
                    var diff = abs(((seg - bearing) % 180.0 + 180.0) % 180.0)
                    if (diff > 90.0) diff = 180.0 - diff
                    if (diff > 50.0) d += 15.0
                }
                if (d < bestD) {
                    bestD = d
                    best = el
                }
            }
        }
        val tags = best?.optJSONObject("tags") ?: return Pair(null, "keine Straße in der Nähe")
        val raw = tags.optString("maxspeed", "")
        val value = parse(raw)
        val desc = tags.optString("highway") + " " + tags.optString("name") +
            ", maxspeed=" + (if (raw.isEmpty()) "nicht eingetragen" else raw) + ", Abstand " + bestD.toInt() + " m"
        return Pair(value, desc)
    }

    /** 1 bis 200 = km/h, -1 = kein Tempolimit, null = unbekannt */
    private fun parse(v: String): Int? {
        val s = v.trim().lowercase()
        if (s.isEmpty()) return null
        Regex("""^(\d{1,3})\s*(mph)?$""").find(s)?.let {
            val n = it.groupValues[1].toInt()
            return if (it.groupValues[2] == "mph") (n * 1.609).toInt() else n
        }
        return when {
            s == "none" || s.endsWith(":motorway") -> -1
            s.endsWith(":urban") -> 50
            s.endsWith(":rural") -> 100
            s.endsWith(":living_street") || s == "walk" -> 7
            else -> null
        }
    }
}

/** Rundes Verkehrszeichen mit rotem Ring und der Zahl; durchgestrichen bei aufgehobenem Limit. */
class SpeedSign(ctx: Context) : View(ctx) {
    var limit: Int? = null
        set(v) {
            field = v
            visibility = if (v == null) GONE else VISIBLE
            invalidate()
        }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        visibility = GONE
    }

    override fun onDraw(c: Canvas) {
        val v = limit ?: return
        val r = minOf(width, height) / 2f
        val cx = width / 2f
        val cy = height / 2f
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        c.drawCircle(cx, cy, r, p)
        if (v < 0) {
            p.color = 0xFF333333.toInt()
            p.style = Paint.Style.STROKE
            p.strokeWidth = r * 0.07f
            p.strokeCap = Paint.Cap.ROUND
            c.drawCircle(cx, cy, r * 0.93f, p)
            p.strokeWidth = r * 0.12f
            c.drawLine(cx - r * 0.6f, cy + r * 0.6f, cx + r * 0.6f, cy - r * 0.6f, p)
            return
        }
        p.style = Paint.Style.STROKE
        p.color = 0xFFD80000.toInt()
        p.strokeWidth = r * 0.17f
        c.drawCircle(cx, cy, r * 0.88f, p)
        p.style = Paint.Style.FILL
        p.color = Color.BLACK
        p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        p.textAlign = Paint.Align.CENTER
        val t = v.toString()
        p.textSize = r * if (t.length >= 3) 0.78f else 1.0f
        c.drawText(t, cx, cy - (p.ascent() + p.descent()) / 2f, p)
    }
}
