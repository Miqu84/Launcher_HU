package de.miqu.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Wetterlage, unabhängig vom Anbieter */
enum class Wx { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, SLEET, THUNDER }

/** Kostenlose Wetteranbieter ohne Schlüssel */
object WeatherProviders {
    val IDS = listOf("metno", "openmeteo", "brightsky")

    fun name(id: String): String = when (id) {
        "openmeteo" -> "Open-Meteo"
        "brightsky" -> "Bright Sky (DWD)"
        else -> "MET Norway"
    }
}

/** Gezeichnetes Wettersymbol: Sonne, Mond, Wolken, Regen, Schnee, Gewitter, Nebel. */
class WeatherIcon(ctx: Context) : View(ctx) {
    var wx: Wx = Wx.CLEAR
        set(v) {
            field = v
            invalidate()
        }
    var night: Boolean = false
        set(v) {
            field = v
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun sun(c: Canvas, cx: Float, cy: Float, r: Float) {
        paint.style = Paint.Style.FILL
        paint.color = 0xFFFFC93C.toInt()
        c.drawCircle(cx, cy, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = r * 0.24f
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val x1 = cx + (cos(a) * r * 1.4f).toFloat()
            val y1 = cy + (sin(a) * r * 1.4f).toFloat()
            val x2 = cx + (cos(a) * r * 1.85f).toFloat()
            val y2 = cy + (sin(a) * r * 1.85f).toFloat()
            c.drawLine(x1, y1, x2, y2, paint)
        }
    }

    private fun moon(c: Canvas, cx: Float, cy: Float, r: Float) {
        val outer = Path()
        outer.addCircle(cx, cy, r, Path.Direction.CW)
        val cut = Path()
        cut.addCircle(cx + r * 0.55f, cy - r * 0.3f, r * 0.85f, Path.Direction.CW)
        outer.op(cut, Path.Op.DIFFERENCE)
        paint.style = Paint.Style.FILL
        paint.color = 0xFFF4F1D0.toInt()
        c.drawPath(outer, paint)
    }

    private fun cloud(c: Canvas, cx: Float, cy: Float, w: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        c.drawCircle(cx - 0.18f * w, cy + 0.02f * w, 0.2f * w, paint)
        c.drawCircle(cx + 0.06f * w, cy - 0.08f * w, 0.27f * w, paint)
        c.drawCircle(cx + 0.28f * w, cy + 0.06f * w, 0.17f * w, paint)
        c.drawRoundRect(RectF(cx - 0.5f * w, cy, cx + 0.5f * w, cy + 0.28f * w), 0.14f * w, 0.14f * w, paint)
    }

    private fun drops(c: Canvas, cx: Float, y: Float, w: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = w * 0.055f
        paint.color = 0xFF8EC9FF.toInt()
        for (dx in floatArrayOf(-0.2f, 0f, 0.2f)) {
            val x = cx + dx * w
            c.drawLine(x, y, x - 0.06f * w, y + 0.2f * w, paint)
        }
    }

    private fun flakes(c: Canvas, cx: Float, y: Float, w: Float) {
        paint.style = Paint.Style.FILL
        paint.color = 0xFFFFFFFF.toInt()
        c.drawCircle(cx - 0.2f * w, y + 0.05f * w, 0.04f * w, paint)
        c.drawCircle(cx, y + 0.17f * w, 0.04f * w, paint)
        c.drawCircle(cx + 0.2f * w, y + 0.05f * w, 0.04f * w, paint)
    }

    private fun bolt(c: Canvas, cx: Float, y: Float, w: Float) {
        val p = Path()
        p.moveTo(cx + 0.05f * w, y)
        p.lineTo(cx - 0.07f * w, y + 0.2f * w)
        p.lineTo(cx, y + 0.2f * w)
        p.lineTo(cx - 0.06f * w, y + 0.4f * w)
        p.lineTo(cx + 0.1f * w, y + 0.14f * w)
        p.lineTo(cx + 0.02f * w, y + 0.14f * w)
        p.close()
        paint.style = Paint.Style.FILL
        paint.color = 0xFFFFD54F.toInt()
        c.drawPath(p, paint)
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height).toFloat()
        if (s <= 0f) return
        drawIcon(canvas, width / 2f, height / 2f, s, wx, night)
    }

    /** Zeichnet das Symbol an beliebiger Stelle, auch für die kleinen Vorschau-Symbole. */
    fun drawIcon(canvas: Canvas, cx: Float, cy: Float, s: Float, wx: Wx, night: Boolean) {
        val light = 0xFFF2F5F8.toInt()
        when (wx) {
            Wx.CLEAR -> if (night) moon(canvas, cx, cy, s * 0.32f) else sun(canvas, cx, cy, s * 0.24f)
            Wx.PARTLY -> {
                if (night) moon(canvas, cx - s * 0.12f, cy - s * 0.12f, s * 0.22f)
                else sun(canvas, cx - s * 0.14f, cy - s * 0.14f, s * 0.17f)
                cloud(canvas, cx + s * 0.05f, cy + s * 0.08f, s * 0.7f, light)
            }
            Wx.CLOUDY -> {
                cloud(canvas, cx - s * 0.12f, cy - s * 0.06f, s * 0.5f, 0xFFB8C4D0.toInt())
                cloud(canvas, cx + s * 0.04f, cy + s * 0.06f, s * 0.72f, light)
            }
            Wx.FOG -> {
                cloud(canvas, cx, cy - s * 0.16f, s * 0.64f, 0xFFD0D8E0.toInt())
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = s * 0.05f
                paint.color = 0xFFE4EAF0.toInt()
                for (i in 0 until 3) {
                    val y = cy + s * (0.14f + i * 0.1f)
                    canvas.drawLine(cx - s * 0.3f, y, cx + s * 0.3f, y, paint)
                }
            }
            Wx.RAIN -> {
                cloud(canvas, cx, cy - s * 0.2f, s * 0.7f, 0xFFDCE3EA.toInt())
                drops(canvas, cx, cy + s * 0.2f, s * 0.7f)
            }
            Wx.SNOW -> {
                cloud(canvas, cx, cy - s * 0.2f, s * 0.7f, 0xFFDCE3EA.toInt())
                flakes(canvas, cx, cy + s * 0.2f, s * 0.7f)
            }
            Wx.SLEET -> {
                cloud(canvas, cx, cy - s * 0.2f, s * 0.7f, 0xFFDCE3EA.toInt())
                drops(canvas, cx - s * 0.1f, cy + s * 0.2f, s * 0.5f)
                flakes(canvas, cx + s * 0.14f, cy + s * 0.2f, s * 0.5f)
            }
            Wx.THUNDER -> {
                cloud(canvas, cx, cy - s * 0.22f, s * 0.7f, 0xFFA9B4C2.toInt())
                bolt(canvas, cx, cy + s * 0.08f, s * 0.7f)
            }
        }
    }
}

private class SideRow(val time: String, val temp: String, val wx: Wx?, val night: Boolean)

/** Kleine Vorschau-Spalte (Uhrzeit links, Symbol, Temperatur rechts), von Hand gezeichnet statt per Layout. */
private class SideForecast(private val ctx: Context) : View(ctx) {
    private var rows: List<SideRow> = emptyList()
    private val icon = WeatherIcon(ctx)
    private var tw = 0f
    private var pw = 0f
    /** Kleine Wettersymbole nur, wenn die Kachel breit genug ist */
    var showIcons = false
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Colors.ON_TILE_70
        textSize = ctx.dp(15).toFloat()
    }
    private val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Colors.ON_TILE
        textSize = ctx.dp(18).toFloat()
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.RIGHT
    }

    fun setRows(r: List<SideRow>) {
        rows = r
        requestLayout()
        invalidate()
    }

    private fun iconSlot(): Float =
        if (showIcons && rows.any { it.wx != null }) ctx.dp(24).toFloat() + ctx.dp(10) else 0f

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        tw = timePaint.measureText("00:00")
        pw = tempPaint.measureText("-00°")
        for (r in rows) {
            tw = maxOf(tw, timePaint.measureText(r.time))
            pw = maxOf(pw, tempPaint.measureText(r.temp))
        }
        val w = (tw + ctx.dp(14) + iconSlot() + pw).toInt() + 1
        setMeasuredDimension(resolveSize(w, widthSpec), resolveSize(ctx.dp(60), heightSpec))
    }

    override fun onDraw(canvas: Canvas) {
        if (rows.isEmpty()) return
        val rowH = minOf(height / rows.size.toFloat(), ctx.dp(30).toFloat())
        val top = (height - rowH * rows.size) / 2f
        val slot = iconSlot()
        val iconS = minOf(rowH * 0.95f, ctx.dp(24).toFloat())
        for ((i, r) in rows.withIndex()) {
            val mid = top + rowH * i + rowH / 2f
            canvas.drawText(r.time, 0f, mid - (timePaint.ascent() + timePaint.descent()) / 2f, timePaint)
            if (slot > 0f && r.wx != null) {
                icon.drawIcon(canvas, tw + ctx.dp(7) + ctx.dp(12), mid, iconS, r.wx, r.night)
            }
            canvas.drawText(r.temp, width.toFloat(), mid - (tempPaint.ascent() + tempPaint.descent()) / 2f, tempPaint)
        }
    }
}

/** Wetterkachel mit Symbol, Temperatur, Vorschau und wählbarem Anbieter. */
class WeatherTile(ctx: Context, private val embedded: Boolean = false) : Tile(ctx) {
    /** In der kombinierten Kachel eckig, die äußere Kachel rundet ab */
    private val radius = if (embedded) 0f else ctx.tileRadius()
    private class Result(
        val temp: Double,
        val wx: Wx,
        val night: Boolean,
        val rows: List<Pair<String, Double>>,
        /** Wetter und Nacht je Vorschau-Zeile (kann fehlen) */
        val rowWx: List<Pair<Wx, Boolean>> = emptyList()
    )

    private val prefs = Prefs(ctx)
    private val temp = ctx.label("–", 40f, Colors.ON_TILE, true)
    private val desc = ctx.label("Lade…", 18f, Colors.ON_TILE)
    private val icon = WeatherIcon(ctx)
    private val hours = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    /** Breite, niedrige Kachel: Vorhersage rechts untereinander */
    private val side = SideForecast(ctx).apply { visibility = View.GONE }
    private var lastRows: List<Pair<String, Double>> = emptyList()
    private var lastWx: List<Pair<Wx, Boolean>> = emptyList()
    private val hourIcons = ArrayList<WeatherIcon>()

    /** Meldet Temperatur, Wetter und Nacht (z. B. für das Wetter-Element der Status-Kachel) */
    var onData: ((Int, Wx, Boolean) -> Unit)? = null
    private var sideRows = 3
    private val credit = ctx.label(WeatherProviders.name(prefs.weatherProvider), 11f, Colors.ON_TILE_70)
        .apply { gravity = Gravity.END }
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val handler = Handler(Looper.getMainLooper())

    private val task = object : Runnable {
        override fun run() {
            load()
            handler.postDelayed(this, 30 * 60 * 1000L)
        }
    }

    private val topRow = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val textBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    private val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = if (embedded) null else fixedOr(0xFF3B8BEB.toInt(), 0xFF1E4FB5.toInt()).tileFade(ctx)
        setPadding(ctx.dp(18), ctx.dp(14), ctx.dp(18), ctx.dp(10))

        val top = topRow
        val texts = textBox
        texts.addView(temp)
        texts.addView(desc)
        top.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
        top.addView(icon, LinearLayout.LayoutParams(ctx.dp(84), ctx.dp(84)))
        top.addView(side, LinearLayout.LayoutParams(WRAP, MATCH).apply { leftMargin = ctx.dp(18) })
        addView(top, LinearLayout.LayoutParams(MATCH, 0, 1f))
        addView(hours, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ctx.dp(6) })
        addView(credit, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ctx.dp(4) })
    }

    override val view: View = root

    /** In niedrigen Kacheln nur Temperatur und Symbol, ohne Vorhersage. */
    override fun onResized(w: Int, h: Int) {
        curW = w
        curH = h
        applyLayout()
    }

    private var curW = 0
    private var curH = 0

    private fun applyLayout() {
        val w = curW
        val h = curH
        if (w <= 0 || h <= 0) return
        val compact = h < ctx.dp(150)
        // Vorschau rechts nur, wenn Daten da sind; sonst Temperatur und Symbol mittig
        val wide = compact && w >= ctx.dp(220) && lastRows.isNotEmpty()
        sideRows = ((h - ctx.dp(12)) / ctx.dp(26)).coerceIn(1, 4)
        side.visibility = if (wide) View.VISIBLE else View.GONE
        fillSide()
        val vis = if (compact) View.GONE else View.VISIBLE
        // Mittlere Höhe: Vorhersage ja, Beschreibung ("Regen") nein, sonst wird Text abgeschnitten
        desc.visibility = if (h < ctx.dp(215)) View.GONE else vis
        hours.visibility = vis
        for (hi in hourIcons) hi.visibility = if (h >= ctx.dp(200)) View.VISIBLE else View.GONE
        credit.visibility = vis
        // In der kombinierten Kachel ist jede Hälfte schmal: Symbol nach Breite begrenzen, damit die Temperatur Platz hat
        val narrow = embedded && compact
        var size = if (compact) minOf(ctx.dp(84), (h - ctx.dp(16)).coerceAtLeast(ctx.dp(36))) else ctx.dp(84)
        if (narrow) size = minOf(size, (w * 0.42f).toInt()).coerceAtLeast(ctx.dp(28))
        val lp = icon.layoutParams
        if (lp != null && (lp.width != size || lp.height != size)) {
            lp.width = size
            lp.height = size
            icon.layoutParams = lp
        }
        // Kompakt: Temperatur und Symbol als Gruppe in der Mitte
        topRow.gravity = if (compact) Gravity.CENTER else Gravity.CENTER_VERTICAL
        textBox.layoutParams = if (wide) {
            LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = ctx.dp(6) }
        } else if (compact) {
            LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = ctx.dp(if (narrow) 4 else 14) }
        } else {
            LinearLayout.LayoutParams(0, WRAP, 1f)
        }
        temp.setTextSize(TypedValue.COMPLEX_UNIT_SP, (if (compact) 36f else 40f) * UiScale.f)
        if (narrow) root.setPadding(ctx.dp(4), ctx.dp(6), ctx.dp(4), ctx.dp(6))
        else if (compact) root.setPadding(ctx.dp(14), ctx.dp(6), ctx.dp(14), ctx.dp(6))
        else root.setPadding(ctx.dp(18), ctx.dp(14), ctx.dp(18), ctx.dp(10))
    }

    /** Tippen öffnet die Einstellungen für Uhr und Wetter. */
    override fun onTap() {
        openSettings(SettingsPage.PAGE_CLOCK)
    }

    override fun onStart() {
        handler.removeCallbacks(task)
        // Zuletzt geladene Werte sofort zeigen, damit die Kachel nicht erst auf das Netz wartet
        if (!hasData) cached()?.let { (r, used) ->
            credit.text = WeatherProviders.name(used)
            show(r)
        }
        handler.post(task)
    }

    private var hasData = false

    private fun saveCache(r: Result, used: String) {
        try {
            val o = JSONObject()
            o.put("t", r.temp)
            o.put("wx", r.wx.name)
            o.put("night", r.night)
            o.put("used", used)
            o.put("at", System.currentTimeMillis())
            val arr = org.json.JSONArray()
            for ((idx, row) in r.rows.withIndex()) {
                val item = JSONObject().put("k", row.first).put("v", row.second)
                r.rowWx.getOrNull(idx)?.let { item.put("w", it.first.name).put("n", it.second) }
                arr.put(item)
            }
            o.put("rows", arr)
            ctx.getSharedPreferences("weather_cache", Context.MODE_PRIVATE).edit().putString("last", o.toString()).apply()
        } catch (e: Exception) {
        }
    }

    private fun cached(): Pair<Result, String>? {
        return try {
            val s = ctx.getSharedPreferences("weather_cache", Context.MODE_PRIVATE).getString("last", null) ?: return null
            val o = JSONObject(s)
            if (System.currentTimeMillis() - o.getLong("at") > 3 * 60 * 60 * 1000L) return null
            val arr = o.getJSONArray("rows")
            val rows = ArrayList<Pair<String, Double>>()
            val rowWx = ArrayList<Pair<Wx, Boolean>>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                rows.add(Pair(item.getString("k"), item.getDouble("v")))
                if (item.has("w")) rowWx.add(Pair(Wx.valueOf(item.getString("w")), item.optBoolean("n", false)))
            }
            Pair(Result(o.getDouble("t"), Wx.valueOf(o.getString("wx")), o.getBoolean("night"), rows, rowWx), o.getString("used"))
        } catch (e: Exception) {
            null
        }
    }

    override fun onStop() {
        handler.removeCallbacks(task)
    }

    @SuppressLint("MissingPermission")
    private fun lastLocation(): Location? {
        val fine = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        return lm.getProviders(true)
            .mapNotNull {
                try {
                    lm.getLastKnownLocation(it)
                } catch (e: Exception) {
                    null
                }
            }
            .maxByOrNull { it.time }
    }

    private fun load() {
        val loc = lastLocation()
        if (loc == null) {
            desc.text = tr("Kein Standort")
            return
        }
        val lat = loc.latitude
        val lon = loc.longitude
        val provider = prefs.weatherProvider
        thread {
            try {
                var used = provider
                val result = try {
                    when (provider) {
                        "openmeteo" -> fetchOpenMeteo(lat, lon)
                        "brightsky" -> fetchBrightSky(lat, lon)
                        else -> fetchMetNo(lat, lon)
                    }
                } catch (e: Exception) {
                    // Anbieter liefert nichts (z. B. Bright Sky ohne Messwerte): MET Norway als Ersatz
                    if (provider == "metno") throw e
                    used = "metno"
                    fetchMetNo(lat, lon)
                }
                // Fehlt die Vorschau (manche Anbieter liefern keine), kommt sie von MET Norway
                var shown = result
                if (result.rows.isEmpty() && used != "metno") {
                    try {
                        val m = fetchMetNo(lat, lon)
                        shown = Result(result.temp, result.wx, result.night, m.rows, m.rowWx)
                    } catch (e: Exception) {
                    }
                }
                Logger.log(ctx, "Wetter $used: Vorschau ${shown.rows.size} Einträge")
                saveCache(shown, used)
                handler.post {
                    credit.text = WeatherProviders.name(used)
                    show(shown)
                }
            } catch (e: Exception) {
                handler.post { desc.text = tr("Wetter offline") }
            }
        }
    }

    private fun httpGet(url: String): String {
        val con = URL(url).openConnection() as HttpURLConnection
        con.setRequestProperty("User-Agent", "MiQuLauncher/0.1 github.com/Miqu84/Launcher_Hu")
        con.connectTimeout = 6000
        con.readTimeout = 6000
        try {
            return con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
    }

    // ------------------------------------------------------------ Anbieter

    private fun fetchMetNo(lat: Double, lon: Double): Result {
        val body = httpGet(
            String.format(
                Locale.US,
                "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
                lat, lon
            )
        )
        val series = JSONObject(body).getJSONObject("properties").getJSONArray("timeseries")
        val first = series.getJSONObject(0).getJSONObject("data")
        val now = first.getJSONObject("instant").getJSONObject("details").getDouble("air_temperature")
        val symbol = first.optJSONObject("next_1_hours")?.optJSONObject("summary")
            ?.optString("symbol_code") ?: ""
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        parser.timeZone = TimeZone.getTimeZone("UTC")
        val out = SimpleDateFormat("HH:mm", I18n.locale())
        val rows = ArrayList<Pair<String, Double>>()
        val rowWx = ArrayList<Pair<Wx, Boolean>>()
        for (i in 1..3) {
            if (i >= series.length()) break
            val e = series.getJSONObject(i)
            val sym = e.getJSONObject("data").optJSONObject("next_1_hours")
                ?.optJSONObject("summary")?.optString("symbol_code") ?: ""
            rowWx.add(
                if (sym.isNotEmpty()) Pair(metWx(sym), sym.endsWith("_night"))
                else rowWx.lastOrNull() ?: Pair(metWx(symbol), symbol.endsWith("_night"))
            )
            val t = e.getJSONObject("data").getJSONObject("instant")
                .getJSONObject("details").getDouble("air_temperature")
            val time = e.getString("time")
            val label = try {
                out.format(parser.parse(time)!!)
            } catch (x: Exception) {
                time
            }
            rows.add(Pair(label, t))
        }
        val wx = metWx(symbol)
        return Result(now, wx, symbol.endsWith("_night"), rows, rowWx)
    }

    private fun metWx(symbol: String): Wx = when {
            symbol.contains("thunder") -> Wx.THUNDER
            symbol.contains("sleet") -> Wx.SLEET
            symbol.contains("snow") -> Wx.SNOW
            symbol.contains("rain") || symbol.contains("drizzle") || symbol.contains("shower") -> Wx.RAIN
            symbol.startsWith("fog") -> Wx.FOG
            symbol.startsWith("partlycloudy") -> Wx.PARTLY
            symbol.startsWith("cloudy") -> Wx.CLOUDY
            else -> Wx.CLEAR
        }

    private fun fetchOpenMeteo(lat: Double, lon: Double): Result {
        val body = httpGet(
            String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,weather_code,is_day&hourly=temperature_2m,weather_code,is_day" +
                    "&forecast_days=2&timezone=auto",
                lat, lon
            )
        )
        val json = JSONObject(body)
        val cur = json.getJSONObject("current")
        val code = cur.getInt("weather_code")
        val curTime = cur.getString("time")
        val times = json.getJSONObject("hourly").getJSONArray("time")
        val temps = json.getJSONObject("hourly").getJSONArray("temperature_2m")
        val codes = json.getJSONObject("hourly").optJSONArray("weather_code")
        val days = json.getJSONObject("hourly").optJSONArray("is_day")
        val rows = ArrayList<Pair<String, Double>>()
        val rowWx = ArrayList<Pair<Wx, Boolean>>()
        for (i in 0 until times.length()) {
            val t = times.getString(i)
            if (t > curTime && rows.size < 3) {
                rows.add(Pair(t.substring(11, 16), temps.getDouble(i)))
                if (codes != null) rowWx.add(Pair(omWx(codes.optInt(i, code)), (days?.optInt(i, 1) ?: 1) == 0))
            }
        }
        val wx = omWx(code)
        return Result(cur.getDouble("temperature_2m"), wx, cur.optInt("is_day", 1) == 0, rows, rowWx)
    }

    private fun omWx(code: Int): Wx = when (code) {
            0, 1 -> Wx.CLEAR
            2 -> Wx.PARTLY
            3 -> Wx.CLOUDY
            45, 48 -> Wx.FOG
            66, 67 -> Wx.SLEET
            in 51..65, in 80..82 -> Wx.RAIN
            in 71..77, 85, 86 -> Wx.SNOW
            in 95..99 -> Wx.THUNDER
            else -> Wx.CLOUDY
        }

    private fun fetchBrightSky(lat: Double, lon: Double): Result {
        val curBody = httpGet(
            String.format(Locale.US, "https://api.brightsky.dev/current_weather?lat=%.4f&lon=%.4f", lat, lon)
        )
        val w = JSONObject(curBody).getJSONObject("weather")
        // Ohne Temperatur (Station liefert nichts) gilt der Anbieter als ausgefallen
        if (w.isNull("temperature")) throw java.io.IOException("keine Temperatur")
        val icon = w.optString("icon", "")
        val cond = w.optString("condition", "")

        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        dayFmt.timeZone = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val today = dayFmt.format(cal.time)
        cal.add(Calendar.DAY_OF_MONTH, 1)
        val tomorrow = dayFmt.format(cal.time)
        val rows = ArrayList<Pair<String, Double>>()
        val rowWx = ArrayList<Pair<Wx, Boolean>>()
        try {
            val fBody = httpGet(
                String.format(
                    Locale.US,
                    "https://api.brightsky.dev/weather?lat=%.4f&lon=%.4f&date=%s&last_date=%s",
                    lat, lon, today, tomorrow
                )
            )
            val list = JSONObject(fBody).getJSONArray("weather")
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
            val out = SimpleDateFormat("HH:mm", I18n.locale())
            val nowMs = System.currentTimeMillis()
            for (i in 0 until list.length()) {
                if (rows.size >= 3) break
                val e = list.getJSONObject(i)
                val d = parser.parse(e.getString("timestamp")) ?: continue
                if (d.time > nowMs && !e.isNull("temperature")) {
                    rows.add(Pair(out.format(d), e.getDouble("temperature")))
                    val k = e.optString("icon", "").ifEmpty { e.optString("condition", "") }
                    rowWx.add(Pair(bsWx(k), k.endsWith("night")))
                }
            }
        } catch (e: Exception) {
            // Vorschau ist optional
        }
        val key = if (icon.isNotEmpty()) icon else cond
        val wx = bsWx(key)
        return Result(w.getDouble("temperature"), wx, icon.endsWith("night"), rows, rowWx)
    }

    private fun bsWx(key: String): Wx = when {
            key.contains("thunder") -> Wx.THUNDER
            key.contains("sleet") || key.contains("hail") -> Wx.SLEET
            key.contains("snow") -> Wx.SNOW
            key.contains("rain") -> Wx.RAIN
            key.contains("fog") -> Wx.FOG
            key.contains("partly") -> Wx.PARTLY
            key.contains("cloud") || key.contains("wind") -> Wx.CLOUDY
            else -> Wx.CLEAR
        }

    // ------------------------------------------------------------ Anzeige

    private fun fillSide() {
        side.showIcons = curW >= ctx.dp(300)
        side.setRows(lastRows.take(sideRows).mapIndexed { i, r ->
            val w = lastWx.getOrNull(i)
            SideRow(r.first, "${r.second.roundToInt()}°", w?.first, w?.second ?: false)
        })
    }

    private fun show(r: Result) {
        hasData = true
        lastRows = r.rows
        lastWx = r.rowWx
        onData?.invoke(r.temp.roundToInt(), r.wx, r.night)
        applyLayout()
        temp.text = "${r.temp.roundToInt()}°"
        desc.text = tr(describe(r.wx))
        icon.night = r.night
        icon.wx = r.wx
        val c = colors(r.wx, r.night)
        if (!embedded) root.background = fixedOr(c.first, c.second).tileFade(ctx)
        hours.removeAllViews()
        hourIcons.clear()
        for ((idx, row) in r.rows.withIndex()) {
            val (time, t) = row
            val w = r.rowWx.getOrNull(idx)
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(ctx.label(time, 13f, Colors.ON_TILE_70))
                if (w != null) {
                    // Kleines Wettersymbol zwischen Uhrzeit und Temperatur, nur in hohen Kacheln
                    val hi = WeatherIcon(ctx)
                    hi.wx = w.first
                    hi.night = w.second
                    hi.visibility = if (curH >= ctx.dp(200)) View.VISIBLE else View.GONE
                    hourIcons.add(hi)
                    addView(hi, LinearLayout.LayoutParams(ctx.dp(24), ctx.dp(24)))
                }
                addView(ctx.label("${t.roundToInt()}°", 16f, Colors.ON_TILE, true))
            }
            hours.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
    }

    /** Eigene Hintergrundfarbe aus den Einstellungen, sonst die Wetterfarben. */
    private fun fixedOr(c1: Int, c2: Int): android.graphics.drawable.GradientDrawable {
        val own = prefs.weatherBg
        if (own == 0) return gradientBg(c1, c2, radius)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(own, hsv)
        hsv[2] = (hsv[2] * 0.62f).coerceIn(0f, 1f)
        return gradientBg(own, android.graphics.Color.HSVToColor(hsv), radius)
    }

    private fun describe(wx: Wx): String = when (wx) {
        Wx.CLEAR -> "Klar"
        Wx.PARTLY -> "Teils bewölkt"
        Wx.CLOUDY -> "Bewölkt"
        Wx.FOG -> "Nebel"
        Wx.RAIN -> "Regen"
        Wx.SNOW -> "Schnee"
        Wx.SLEET -> "Schneeregen"
        Wx.THUNDER -> "Gewitter"
    }

    private fun colors(wx: Wx, night: Boolean): Pair<Int, Int> {
        if (night && (wx == Wx.CLEAR || wx == Wx.PARTLY)) {
            return Pair(0xFF1A2447.toInt(), 0xFF0B1230.toInt())
        }
        return when (wx) {
            Wx.CLEAR -> Pair(0xFF3B8BEB.toInt(), 0xFF1E4FB5.toInt())
            Wx.PARTLY -> Pair(0xFF4A86C8.toInt(), 0xFF2C5A94.toInt())
            Wx.CLOUDY -> Pair(0xFF6B7C8F.toInt(), 0xFF46566A.toInt())
            Wx.FOG -> Pair(0xFF7A8794.toInt(), 0xFF55616E.toInt())
            Wx.RAIN -> Pair(0xFF3E5C7A.toInt(), 0xFF1F3347.toInt())
            Wx.SNOW -> Pair(0xFF8FA6BF.toInt(), 0xFF5C7390.toInt())
            Wx.SLEET -> Pair(0xFF71879F.toInt(), 0xFF445A73.toInt())
            Wx.THUNDER -> Pair(0xFF3A3A5C.toInt(), 0xFF1A1A33.toInt())
        }
    }
}
