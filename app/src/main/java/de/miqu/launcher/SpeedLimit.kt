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

    /** Ein Gefahrzeichen aus den Kartendaten (Bahnübergang, Wildwechsel, Kinder ...) */
    private class Hazard(val lat: Double, val lon: Double, val label: String)

    /** Gefahrzeichen voraus melden: Text und Entfernung in Metern, null = keines */
    var onHazard: ((String?, Int) -> Unit)? = null
    @Volatile var wantHazards = true
    @Volatile private var hazards: List<Hazard> = emptyList()
    @Volatile private var pendingHazards: List<Hazard> = emptyList()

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
                hazards = pendingHazards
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
        val around = "(around:600,$lat,$lon)"
        val q = "[out:json][timeout:10];(way$around[highway~\"^($roads)$\"];" +
            "node$around[traffic_sign~\"DE:1[0-4][0-9]|DE:151|DE:201\"];" +
            "node$around[railway=level_crossing];node$around[hazard];);out tags geom qt;"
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
                val hz = ArrayList<Hazard>()
                if (els != null) {
                    for (i in 0 until els.length()) {
                        val el = els.getJSONObject(i)
                        if (el.optString("type") == "node") {
                            val label = hazardLabel(el.optJSONObject("tags") ?: JSONObject())
                            if (label != null && el.has("lat") && el.has("lon")) {
                                hz.add(Hazard(el.getDouble("lat"), el.getDouble("lon"), label))
                            }
                            continue
                        }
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
                pendingHazards = hz
                logInfo("Straßendaten geladen: " + out.size + " Straßen (Server " + (idx + 1) + ")")
                return out
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: java.io.IOException("kein Server")
    }

    /** Deutscher Name des Gefahrzeichens, null = nicht anzeigen */
    private fun hazardLabel(tags: JSONObject): String? {
        if (tags.optString("railway") == "level_crossing") return "Bahnübergang"
        val sign = tags.optString("traffic_sign", "")
        for (m in Regex("DE:([0-9]{3})").findAll(sign)) {
            val l = when (m.groupValues[1]) {
                "101" -> "Gefahrstelle"
                "102" -> ""
                "103", "105" -> "Kurve"
                "108" -> "Gefälle"
                "110" -> "Steigung"
                "112" -> "Unebene Fahrbahn"
                "114" -> "Schleudergefahr"
                "115" -> "Steinschlag"
                "120", "121" -> "Engstelle"
                "123" -> "Baustelle"
                "124" -> "Stau"
                "125" -> "Gegenverkehr"
                "131" -> "Ampel"
                "133", "134" -> "Fußgänger"
                "136" -> "Kinder"
                "138" -> "Radfahrer"
                "140" -> "Viehtrieb"
                "142" -> "Wildwechsel"
                "151", "201" -> "Bahnübergang"
                else -> "Gefahrstelle"
            }
            if (l.isEmpty()) return null
            return l
        }
        return when (tags.optString("hazard", "")) {
            "" -> null
            "animal_crossing" -> "Wildwechsel"
            "children" -> "Kinder"
            "cyclists" -> "Radfahrer"
            "pedestrians" -> "Fußgänger"
            "curve" -> "Kurve"
            "damaged_road" -> "Unebene Fahrbahn"
            "slippery" -> "Schleudergefahr"
            "falling_rocks" -> "Steinschlag"
            "bump" -> "Bodenwelle"
            else -> "Gefahrstelle"
        }
    }

    private fun distToWay(w: Way, lat: Double, lon: Double): Double {
        val cosLat = cos(Math.toRadians(lat))
        var best = 1e9
        for (j in 0 until w.lat.size - 1) {
            val ax = (w.lon[j] - lon) * 111320.0 * cosLat
            val ay = (w.lat[j] - lat) * 111320.0
            val bx = (w.lon[j + 1] - lon) * 111320.0 * cosLat
            val by = (w.lat[j + 1] - lat) * 111320.0
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 > 0) ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0) else 0.0
            best = minOf(best, hypot(ax + t * dx, ay + t * dy))
        }
        return best
    }

    /** Nächstes Gefahrzeichen vor dem Auto auf der aktuellen Straße (15 bis 300 m) */
    private fun evalHazards(lat: Double, lon: Double, bearing: Double?, road: Way?) {
        val cb = onHazard ?: return
        if (!wantHazards || bearing == null || road == null) {
            cb(null, 0)
            return
        }
        val cosLat = cos(Math.toRadians(lat))
        var bestLabel: String? = null
        var bestD = 1e9
        for (h in hazards) {
            val dxm = (h.lon - lon) * 111320.0 * cosLat
            val dym = (h.lat - lat) * 111320.0
            val d = hypot(dxm, dym)
            if (d < 15.0 || d > 300.0 || d >= bestD) continue
            val ang = Math.toDegrees(atan2(dxm, dym))
            val diff = abs(((ang - bearing + 540.0) % 360.0) - 180.0)
            // diff ist der Abstand zu "genau hinten"; vorne heißt nahe 180
            if (180.0 - diff > 40.0) continue
            if (distToWay(road, h.lat, h.lon) > 20.0) continue
            bestD = d
            bestLabel = h.label
        }
        if (bestLabel == null) cb(null, 0) else cb(bestLabel, bestD.toInt())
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
            evalHazards(lat, lon, bearing, null)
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
        evalHazards(lat, lon, bearing, w)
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
    /** Zahl in mph zeigen; [limit] selbst bleibt immer in km/h */
    var mph = false
        set(v) {
            if (field == v) return
            field = v
            invalidate()
        }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var blinker: android.animation.ObjectAnimator? = null

    /** Zu schnell: das Schild blinkt */
    var warn = false
        set(v) {
            if (field == v) return
            field = v
            blinker?.cancel()
            blinker = null
            alpha = 1f
            if (v) {
                blinker = android.animation.ObjectAnimator.ofFloat(this, "alpha", 1f, 0.15f).apply {
                    duration = 380
                    repeatCount = android.animation.ValueAnimator.INFINITE
                    repeatMode = android.animation.ValueAnimator.REVERSE
                    start()
                }
            }
        }

    override fun onDetachedFromWindow() {
        blinker?.cancel()
        blinker = null
        alpha = 1f
        super.onDetachedFromWindow()
    }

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
        val t = (if (mph) Math.round(v * 0.621371).toInt() else v).toString()
        p.textSize = r * if (t.length >= 3) 0.78f else 1.0f
        c.drawText(t, cx, cy - (p.ascent() + p.descent()) / 2f, p)
    }
}

/** Warndreieck mit Namen und Entfernung für ein Gefahrzeichen voraus. */
class HazardSign(private val ctx: Context) : android.widget.LinearLayout(ctx) {
    private val tri = object : View(ctx) {
        private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = android.graphics.Path()
        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val m = h * 0.08f
            path.reset()
            path.moveTo(w / 2f, m)
            path.lineTo(w - m, h - m)
            path.lineTo(m, h - m)
            path.close()
            tp.style = Paint.Style.FILL
            tp.color = Color.WHITE
            c.drawPath(path, tp)
            tp.style = Paint.Style.STROKE
            tp.color = 0xFFD80000.toInt()
            tp.strokeWidth = h * 0.12f
            tp.strokeJoin = Paint.Join.ROUND
            c.drawPath(path, tp)
            tp.style = Paint.Style.FILL
            tp.color = Color.BLACK
            tp.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            tp.textAlign = Paint.Align.CENTER
            tp.textSize = h * 0.55f
            c.drawText("!", w / 2f, h * 0.84f - (tp.ascent() + tp.descent()) / 2f - h * 0.17f, tp)
        }
    }
    private val text = android.widget.TextView(ctx)

    init {
        orientation = VERTICAL
        gravity = android.view.Gravity.CENTER_HORIZONTAL
        visibility = GONE
        addView(tri, android.widget.LinearLayout.LayoutParams(ctx.dp(56), ctx.dp(50)))
        text.setTextColor(Color.WHITE)
        text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f * UiScale.f)
        text.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        text.gravity = android.view.Gravity.CENTER
        text.maxLines = 1
        text.setPadding(ctx.dp(8), ctx.dp(2), ctx.dp(8), ctx.dp(2))
        text.background = roundedBg(0xCC000000.toInt(), ctx.dp(10).toFloat())
        addView(text, android.widget.LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ctx.dp(3) })
    }

    fun show(label: String?, meters: Int) {
        if (label == null) {
            if (visibility != GONE) visibility = GONE
            return
        }
        text.text = tr(label) + " · " + (meters / 10 * 10) + " m"
        if (visibility != VISIBLE) visibility = VISIBLE
    }
}
