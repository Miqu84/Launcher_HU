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
    /** Eine Straße aus den Kartendaten mit ihrem Verlauf */
    private class Way(val id: Long, val tags: JSONObject, val lat: DoubleArray, val lon: DoubleArray)

    private var lastInfo = ""
    @Volatile private var busy = false
    @Volatile private var ways: List<Way> = emptyList()
    @Volatile private var hasCache = false
    @Volatile private var cLat = 0.0
    @Volatile private var cLon = 0.0
    @Volatile private var cAt = 0L
    @Volatile private var failedAt = 0L
    @Volatile private var fails = 0
    private var lastEval = 0L
    private var lastWay = -1L
    private var preferred = 0
    private var posLat = 0.0
    private var posLon = 0.0
    private var posBearing: Double? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Mit jeder Standortmeldung aufrufen. Die Straßen der Umgebung (600 m) werden einmal geladen
     * und lokal ausgewertet, so bleibt die Anzeige auch bei langsamen oder ausgefallenen Servern da.
     */
    fun update(lat: Double, lon: Double, bearing: Double?, speedMs: Float) {
        posLat = lat
        posLon = lon
        posBearing = bearing
        val now = android.os.SystemClock.elapsedRealtime()
        // Daten decken 600 m um einen Punkt etwas vor dem Auto ab; neu laden, wenn weniger als 250 m Rand bleiben
        val stale = !hasCache || dist(lat, lon, cLat, cLon) > 350.0 || now - cAt > 600000L
        val wait = minOf(8000L shl minOf(fails, 2), 30000L)
        if (stale && !busy && (failedAt == 0L || now - failedAt > wait)) fetch(lat, lon, bearing)
        if (hasCache && now - lastEval >= 1000L) {
            lastEval = now
            evaluate(lat, lon, bearing)
        }
    }

    private fun logInfo(info: String) {
        if (info != lastInfo) {
            lastInfo = info
            Logger.log(ctx, "Tempolimit: $info")
        }
    }

    private fun dist(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val dy = (la2 - la1) * 111320.0
        val dx = (lo2 - lo1) * 111320.0 * cos(Math.toRadians(la1))
        return hypot(dx, dy)
    }

    private val SERVERS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.openstreetmap.fr/api/interpreter"
    )

    private fun fetch(lat0: Double, lon0: Double, bearing: Double?) {
        busy = true
        // Mittelpunkt 250 m in Fahrtrichtung voraus, damit nicht ständig nachgeladen werden muss
        var lat = lat0
        var lon = lon0
        if (bearing != null) {
            val b = Math.toRadians(bearing)
            lat += 250.0 * cos(b) / 111320.0
            lon += 250.0 * kotlin.math.sin(b) / (111320.0 * cos(Math.toRadians(lat0)))
        }
        thread(isDaemon = true) {
            try {
                val list = download(lat, lon)
                ways = list
                cLat = lat
                cLon = lon
                fails = 0
                cAt = android.os.SystemClock.elapsedRealtime()
                hasCache = true
                failedAt = 0L
                main.post { evaluate(posLat, posLon, posBearing) }
            } catch (e: Exception) {
                failedAt = android.os.SystemClock.elapsedRealtime()
                fails++
                logInfo("Fehler " + e.javaClass.simpleName + ": " + (e.message ?: "").take(80))
            }
            busy = false
        }
    }

    /** Lädt die Straßen rund um den Standort; probiert nacheinander mehrere Server */
    private fun download(lat: Double, lon: Double): List<Way> {
        val roads = "motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|" +
            "motorway_link|trunk_link|primary_link|secondary_link|tertiary_link"
        val q = "[out:json][timeout:10];way(around:600,$lat,$lon)[highway~\"^($roads)$\"];out tags geom qt;"
        var last: Exception? = null
        for (k in SERVERS.indices) {
            val idx = (preferred + k) % SERVERS.size
            try {
                val url = URL(SERVERS[idx] + "?data=" + java.net.URLEncoder.encode(q, "UTF-8"))
                val c = url.openConnection() as HttpURLConnection
                c.connectTimeout = 4000
                c.readTimeout = 9000
                c.setRequestProperty("User-Agent", "MiQuCarLauncher/1.0 (Tempolimit)")
                val text = try {
                    if (c.responseCode != 200) throw java.io.IOException("HTTP " + c.responseCode)
                    c.inputStream.bufferedReader().readText()
                } finally {
                    c.disconnect()
                }
                if (!text.trimStart().startsWith("{")) {
                    // Overpass meldet Überlastung oder Zeitüberschreitung manchmal als XML-Seite
                    val msg = text.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(90)
                    throw java.io.IOException("Antwort kein JSON: $msg")
                }
                val els = JSONObject(text).optJSONArray("elements")
                val out = ArrayList<Way>()
                if (els != null) {
                    for (i in 0 until els.length()) {
                        val el = els.getJSONObject(i)
                        val g = el.optJSONArray("geometry") ?: continue
                        if (g.length() < 2) continue
                        val la = DoubleArray(g.length())
                        val lo = DoubleArray(g.length())
                        for (j in 0 until g.length()) {
                            val pt = g.getJSONObject(j)
                            la[j] = pt.getDouble("lat")
                            lo[j] = pt.getDouble("lon")
                        }
                        out.add(Way(el.optLong("id"), el.optJSONObject("tags") ?: JSONObject(), la, lo))
                    }
                }
                preferred = idx
                logInfo("Straßendaten geladen: " + out.size + " Straßen (Server " + (idx + 1) + ")")
                return out
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: java.io.IOException("kein Server")
    }

    /** Nächste Straße zum Standort suchen und deren Tempolimit melden */
    private fun evaluate(lat: Double, lon: Double, bearing: Double?) {
        var best: Way? = null
        var bestD = 1e9
        val cosLat = cos(Math.toRadians(lat))
        for (w in ways) {
            for (j in 0 until w.lat.size - 1) {
                val ax = (w.lon[j] - lon) * 111320.0 * cosLat
                val ay = (w.lat[j] - lat) * 111320.0
                val bx = (w.lon[j + 1] - lon) * 111320.0 * cosLat
                val by = (w.lat[j + 1] - lat) * 111320.0
                val dx = bx - ax
                val dy = by - ay
                val len2 = dx * dx + dy * dy
                val t = if (len2 > 0) ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0) else 0.0
                val real = hypot(ax + t * dx, ay + t * dy)
                var d = real
                if (bearing != null) {
                    // Straßen quer zur Fahrtrichtung zählen weniger
                    val seg = Math.toDegrees(atan2(dx, dy))
                    var diff = abs(((seg - bearing) % 180.0 + 180.0) % 180.0)
                    if (diff > 90.0) diff = 180.0 - diff
                    if (diff > 50.0) d += 15.0
                }
                // Die bisherige Straße behalten, damit das Schild nicht hin und her springt
                if (w.id == lastWay) d -= 6.0
                if (d < bestD && real < 35.0) {
                    bestD = d
                    best = w
                }
            }
        }
        val w = best
        if (w == null) {
            lastWay = -1L
            logInfo("keine Straße in der Nähe")
            onResult(null)
            return
        }
        lastWay = w.id
        var key = ""
        var raw = ""
        // Tempo-30-Zonen sind oft nur als zone:maxspeed oder in source:maxspeed eingetragen
        for (k in listOf("maxspeed", "maxspeed:forward", "maxspeed:backward", "zone:maxspeed", "source:maxspeed")) {
            val v = w.tags.optString(k, "")
            if (v.isNotEmpty() && parse(v) != null) {
                key = k
                raw = v
                break
            }
        }
        var value = parse(raw)
        if (value == null && w.tags.optString("traffic_sign", "").contains("274.1")) {
            key = "traffic_sign"
            raw = w.tags.optString("traffic_sign")
            value = 30
        }
        val desc = w.tags.optString("highway") + " " + w.tags.optString("name") +
            ", " + (if (raw.isEmpty()) "kein Limit eingetragen" else "$key=$raw")
        logInfo(desc)
        onResult(value)
    }

    /** 1 bis 200 = km/h, -1 = kein Tempolimit, null = unbekannt */
    private fun parse(v: String): Int? {
        val s = v.trim().lowercase()
        if (s.isEmpty()) return null
        Regex("""^(\d{1,3})\s*(mph)?$""").find(s)?.let {
            val n = it.groupValues[1].toInt()
            return if (it.groupValues[2] == "mph") (n * 1.609).toInt() else n
        }
        // Zonen und Länderkürzel: "DE:30", "DE:zone30", "DE:zone:30"
        Regex("""^[a-z]{2}:(?:zone:?)?(\d{1,3})$""").find(s)?.let { return it.groupValues[1].toInt() }
        Regex("""zone:?(\d{1,3})""").find(s)?.let { return it.groupValues[1].toInt() }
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
