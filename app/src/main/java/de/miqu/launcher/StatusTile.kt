package de.miqu.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Einfache gezeichnete Symbole für die Status-Kachel. */
class StatusIcon(ctx: Context, var kind: Int) : View(ctx) {
    companion object {
        const val WIFI = 0
        const val SUN_A = 1
        const val SUN = 2
        const val MOON = 3
        const val MOBILE = 4
        const val BT = 5
        const val SAT = 6
        const val ALT = 7
        const val DRIVE = 8
    }

    var tint: Int = Colors.TEXT
        set(v) {
            field = v
            invalidate()
        }
    /** Kleines rotes X: keine Verbindung */
    var crossed: Boolean = false
        set(v) {
            field = v
            invalidate()
        }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Vergrößert das gezeichnete Symbol innerhalb seiner Fläche */
    var zoom: Float = 1f

    private fun star(path: Path, x: Float, y: Float, big: Float) {
        val small = big * 0.28f
        for (i in 0 until 8) {
            val r = if (i % 2 == 0) big else small
            val a = Math.toRadians(i * 45.0 - 90.0)
            val px = x + (cos(a) * r).toFloat()
            val py = y + (sin(a) * r).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
    }

    override fun onDraw(c: Canvas) {
        val m = minOf(width, height) * zoom
        val cx = width / 2f
        val cy = height / 2f
        p.color = tint
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        when (kind) {
            WIFI -> {
                val s = m * 0.20f
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.22f
                val py = cy + s * 0.75f
                for (i in 1..3) {
                    val r = s * 0.62f * i
                    c.drawArc(RectF(cx - r, py - r, cx + r, py + r), 225f, 90f, false, p)
                }
                p.style = Paint.Style.FILL
                c.drawCircle(cx, py, s * 0.16f, p)
            }
            MOBILE -> {
                // Vier ansteigende Balken wie die Mobilfunk-Anzeige
                val s = m * 0.20f
                p.style = Paint.Style.FILL
                val bw = s * 0.5f
                val gap = s * 0.3f
                val total = bw * 4 + gap * 3
                val base = cy + s * 1.3f
                for (i in 0 until 4) {
                    val x = cx - total / 2f + i * (bw + gap)
                    val hgt = s * (0.8f + 0.6f * i)
                    c.drawRoundRect(RectF(x, base - hgt, x + bw, base), bw * 0.3f, bw * 0.3f, p)
                }
            }
            BT -> {
                // Bluetooth-Zeichen als durchgehende Linie
                val s = m * 0.30f
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.17f
                val path = Path().apply {
                    moveTo(cx - s * 0.55f, cy - s * 0.55f)
                    lineTo(cx + s * 0.55f, cy + s * 0.55f)
                    lineTo(cx, cy + s)
                    lineTo(cx, cy - s)
                    lineTo(cx + s * 0.55f, cy - s * 0.55f)
                    lineTo(cx - s * 0.55f, cy + s * 0.55f)
                }
                c.drawPath(path, p)
            }
            SAT -> {
                val s = m * 0.30f
                p.style = Paint.Style.FILL
                c.save()
                c.translate(cx - s * 0.15f, cy - s * 0.15f)
                c.rotate(-45f)
                c.drawRoundRect(RectF(-s * 0.22f, -s * 0.34f, s * 0.22f, s * 0.34f), s * 0.08f, s * 0.08f, p)
                for (side in listOf(-1f, 1f)) {
                    val a = side * s * 0.34f
                    val b = side * s * 0.70f
                    val d = side * s * 0.76f
                    val e = side * s * 1.12f
                    c.drawRect(minOf(a, b), -s * 0.26f, maxOf(a, b), s * 0.26f, p)
                    c.drawRect(minOf(d, e), -s * 0.26f, maxOf(d, e), s * 0.26f, p)
                }
                c.drawArc(RectF(-s * 0.2f, s * 0.30f, s * 0.2f, s * 0.70f), 0f, 180f, true, p)
                c.restore()
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.14f
                for (r in listOf(s * 0.45f, s * 0.80f)) {
                    c.drawArc(RectF(cx + s * 0.25f - r, cy + s * 0.70f - r, cx + s * 0.25f + r, cy + s * 0.70f + r), 5f, 75f, false, p)
                }
            }
            ALT -> {
                val s = m * 0.32f
                p.style = Paint.Style.FILL
                val mountains = Path().apply {
                    moveTo(cx - s * 1.15f, cy + s * 0.75f)
                    lineTo(cx - s * 0.40f, cy - s * 0.75f)
                    lineTo(cx + s * 0.05f, cy + s * 0.10f)
                    lineTo(cx + s * 0.40f, cy - s * 0.30f)
                    lineTo(cx + s * 1.15f, cy + s * 0.75f)
                    close()
                }
                c.drawPath(mountains, p)
            }
            DRIVE -> {
                // Stoppuhr
                val s = m * 0.28f
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.17f
                c.drawCircle(cx, cy + s * 0.15f, s * 0.85f, p)
                c.drawLine(cx, cy - s * 0.95f, cx, cy - s * 0.72f, p)
                c.drawLine(cx - s * 0.25f, cy - s * 0.95f, cx + s * 0.25f, cy - s * 0.95f, p)
                c.drawLine(cx, cy + s * 0.15f, cx, cy - s * 0.38f, p)
                c.drawLine(cx, cy + s * 0.15f, cx + s * 0.32f, cy + s * 0.40f, p)
            }
            SUN_A, SUN -> {
                val s = m * 0.31f
                // Ring
                val core = s * 0.68f
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.11f
                c.drawCircle(cx, cy, core, p)
                // zwölf spitze Strahlen
                p.style = Paint.Style.FILL
                val r1 = core + s * 0.20f
                val r2 = s * 1.22f
                val hw = s * 0.12f
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    val ux = cos(a).toFloat()
                    val uy = sin(a).toFloat()
                    val path = Path().apply {
                        moveTo(cx + ux * r2, cy + uy * r2)
                        lineTo(cx + ux * r1 - uy * hw, cy + uy * r1 + ux * hw)
                        lineTo(cx + ux * r1 + uy * hw, cy + uy * r1 - ux * hw)
                        close()
                    }
                    c.drawPath(path, p)
                }
                if (kind == SUN_A) {
                    p.typeface = Typeface.DEFAULT_BOLD
                    p.textAlign = Paint.Align.CENTER
                    p.textSize = core * 1.15f
                    c.drawText("A", cx, cy - (p.ascent() + p.descent()) / 2f, p)
                }
            }
            MOON -> {
                val s = m * 0.27f
                val mx = cx - s * 0.30f
                val r = s * 1.0f
                val moon = Path().apply { addCircle(mx, cy + s * 0.05f, r, Path.Direction.CW) }
                val cut = Path().apply {
                    addCircle(mx + r * 0.55f, cy + s * 0.05f - r * 0.30f, r * 0.86f, Path.Direction.CW)
                }
                moon.op(cut, Path.Op.DIFFERENCE)
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.11f
                c.drawPath(moon, p)
                p.strokeWidth = s * 0.08f
                val stars = Path()
                star(stars, cx + s * 0.55f, cy - s * 0.62f, s * 0.34f)
                star(stars, cx + s * 1.02f, cy + s * 0.05f, s * 0.30f)
                star(stars, cx + s * 0.50f, cy + s * 0.42f, s * 0.34f)
                c.drawPath(stars, p)
            }
        }
        if (crossed) {
            // Rotes X unten rechts neben dem Symbol
            val r = m * 0.09f
            val x = cx + m * 0.22f
            val y = cy + m * 0.20f
            p.style = Paint.Style.STROKE
            p.strokeWidth = r * 0.45f
            p.color = 0xFFFF6B6B.toInt()
            c.drawLine(x - r, y - r, x + r, y + r, p)
            c.drawLine(x - r, y + r, x + r, y - r, p)
        }
    }
}

/** Sonnenstand am letzten bekannten Standort (ohne Internet). */
object SunCalc {
    private var lat = 0.0
    private var lon = 0.0
    private var has = false

    @SuppressLint("MissingPermission")
    private fun locate(ctx: Context) {
        try {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            for (name in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
                val l = lm.getLastKnownLocation(name)
                if (l != null) {
                    lat = l.latitude
                    lon = l.longitude
                    has = true
                    return
                }
            }
        } catch (e: Exception) {
            // ohne Standort: feste Zeiten
        }
    }

    fun isNight(ctx: Context): Boolean {
        locate(ctx)
        if (!has) {
            val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            return h < 7 || h >= 19
        }
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        val n = cal.get(java.util.Calendar.DAY_OF_YEAR)
        val utcH = cal.get(java.util.Calendar.HOUR_OF_DAY) + cal.get(java.util.Calendar.MINUTE) / 60.0
        val g = 2 * Math.PI / 365.0 * (n - 1 + (utcH - 12) / 24.0)
        val eqTime = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g) -
            0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g))
        val decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g) -
            0.006758 * Math.cos(2 * g) + 0.000907 * Math.sin(2 * g) -
            0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g)
        val solarMin = utcH * 60.0 + eqTime + 4.0 * lon
        val ha = Math.toRadians(solarMin / 4.0 - 180.0)
        val la = Math.toRadians(lat)
        val sinElev = Math.sin(la) * Math.sin(decl) + Math.cos(la) * Math.cos(decl) * Math.cos(ha)
        val elev = Math.toDegrees(Math.asin(sinElev.coerceIn(-1.0, 1.0)))
        return elev < -1.0
    }
}

/** Dimmt das Display ohne Root: per Überlagerung oder über die Systemhelligkeit. */
object Dimmer {
    private val handler = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var overlay: View? = null
    private val tick = Runnable { app?.let { apply(it) } }

    fun hasPermission(ctx: Context): Boolean =
        if (Prefs(ctx).dimMethod == "system") Settings.System.canWrite(ctx)
        else Settings.canDrawOverlays(ctx)

    /** Öffnet die passende Freigabe-Seite der Systemeinstellungen. */
    fun requestPermission(ctx: Context) {
        val action = if (Prefs(ctx).dimMethod == "system") Settings.ACTION_MANAGE_WRITE_SETTINGS
        else Settings.ACTION_MANAGE_OVERLAY_PERMISSION
        try {
            ctx.startActivity(
                Intent(action, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Toast.makeText(ctx, tr("Diese Freigabe lässt sich auf dem Gerät nicht öffnen"), Toast.LENGTH_LONG).show()
        }
    }

    fun isNight(ctx: Context): Boolean {
        val p = Prefs(ctx)
        return when (p.dimMode) {
            "night" -> true
            "day" -> false
            else -> SunCalc.isNight(ctx)
        }
    }

    /** Aktuelle Deckkraft der Dimm-Überlagerung (0 = aus oder System-Methode), für die Lautstärkeleiste. */
    fun currentAlpha(ctx: Context): Int {
        val p = Prefs(ctx)
        if (p.dimMethod == "system" || !Settings.canDrawOverlays(ctx)) return 0
        val level = if (isNight(ctx)) p.dimLevel else 100
        if (level >= 100) return 0
        return ((100 - level) * 255 / 100).coerceIn(0, 235)
    }

    /** Dimm-Überlagerung neu anlegen, damit sie über später eingeblendeten Fenstern (Maps-Modus) liegt. */
    fun raise(ctx: Context) {
        val c = ctx.applicationContext
        removeOverlay(c)
        apply(c)
    }

    /** Wendet den gewählten Modus an (beim Start, beim Tippen und im Auto-Modus jede Minute). */
    fun apply(ctx: Context) {
        val c = ctx.applicationContext
        app = c
        val p = Prefs(c)
        handler.removeCallbacks(tick)
        val level = if (isNight(c)) p.dimLevel else 100
        if (p.dimMethod == "system") {
            removeOverlay(c)
            applySystem(c, p, level)
            applyWindow(ctx, level)
        } else {
            restoreSystem(c, p)
            applyOverlay(c, level)
            applyWindow(ctx, 100)
        }
        if (p.dimMode == "auto") handler.postDelayed(tick, 60_000L)
    }

    /** Zusätzlich die Helligkeit des Launcher-Fensters setzen (wirkt, solange der Launcher offen ist). */
    private fun applyWindow(ctx: Context, level: Int) {
        val act = ctx as? android.app.Activity ?: return
        try {
            val lp = act.window.attributes
            lp.screenBrightness = if (level >= 100) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            else (level / 100f).coerceIn(0.01f, 1f)
            act.window.attributes = lp
        } catch (e: Exception) {
            // ignorieren
        }
    }

    private fun applyOverlay(c: Context, level: Int) {
        if (level >= 100 || !Settings.canDrawOverlays(c)) {
            removeOverlay(c)
            return
        }
        val alpha = ((100 - level) * 255 / 100).coerceIn(0, 235)
        val v = overlay ?: View(c).also { overlay = it }
        v.setBackgroundColor((alpha shl 24))
        val wm = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        try {
            if (v.parent == null) wm.addView(v, lp) else wm.updateViewLayout(v, lp)
        } catch (e: Exception) {
            // ohne Freigabe nichts tun
        }
    }

    private fun removeOverlay(c: Context) {
        val v = overlay ?: return
        try {
            if (v.parent != null) (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (e: Exception) {
            // schon entfernt
        }
    }

    private fun applySystem(c: Context, p: Prefs, level: Int) {
        if (!Settings.System.canWrite(c)) {
            Logger.log(c, "Dimmen (System): Freigabe 'Systemeinstellungen ändern' fehlt")
            return
        }
        try {
            val r = c.contentResolver
            if (level >= 100) {
                restoreSystem(c, p)
                return
            }
            if (!p.dimSaved) {
                p.dimOrigMode = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                p.dimOrigValue = Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 128)
                p.dimSaved = true
            }
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, (level * 255 / 100).coerceIn(1, 255))
            Logger.log(c, "Dimmen (System): Stufe $level %, Wert jetzt " +
                Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, -1))
        } catch (e: Exception) {
            // Gerät erlaubt es nicht
        }
    }

    /** Ursprüngliche Systemhelligkeit wiederherstellen, falls sie vorher geändert wurde. */
    private fun restoreSystem(c: Context, p: Prefs) {
        if (!p.dimSaved || !Settings.System.canWrite(c)) return
        try {
            val r = c.contentResolver
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, p.dimOrigValue)
            Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, p.dimOrigMode)
            p.dimSaved = false
        } catch (e: Exception) {
            // ignorieren
        }
    }
}

/**
 * Status-Kachel: Geschwindigkeit und bis zu fünf frei gewählte Elemente (WLAN, Helligkeit, Bluetooth,
 * Satelliten, Höhe, Fahrzeit, Uhrzeit, Wetter, Apps, Telefon, Sprachbefehl, Einstellungen).
 * Breit: alles nebeneinander. Höher: Geschwindigkeit oben, Elemente darunter.
 * Schmale Spalte: nur die Elemente untereinander.
 */
class StatusTile(ctx: Context, private val onLong: () -> Unit) : Tile(ctx) {
    private val prefs = Prefs(ctx)
    private val items = prefs.statusItems()
    private val speed = SpeedTile(ctx, true, hideUnit = true)
    private val handler = Handler(Looper.getMainLooper())

    private val wifi = StatusIcon(ctx, StatusIcon.WIFI)
    private val bright = StatusIcon(ctx, StatusIcon.SUN_A)
    private val bt = StatusIcon(ctx, StatusIcon.BT)
    private val sat = StatusIcon(ctx, StatusIcon.SAT)
    private val alt = StatusIcon(ctx, StatusIcon.ALT)
    private val drive = StatusIcon(ctx, StatusIcon.DRIVE)
    private val wxIcon = WeatherIcon(ctx)

    init {
        // Diese Symbole stehen ohne Zahl und werden deutlich größer gezeichnet
        wifi.zoom = 1.25f
        bt.zoom = 1.0f
        bright.zoom = 1.1f
        sat.zoom = 1.25f
        alt.zoom = 1.25f
        drive.zoom = 1.25f
    }

    private fun value(size: Float = 14f) = ctx.label("", size, Colors.TEXT, true).apply {
        gravity = Gravity.CENTER
        includeFontPadding = false
        setPadding(0, 0, 0, 0)
    }
    // Einzeilig und mit der Breite der Zelle: wird es eng, schrumpft die Schrift, statt "m" in die nächste Zeile zu schieben
    private fun fitted(size: Float) = value(size).apply {
        maxLines = 1
        setAutoSizeTextTypeUniformWithConfiguration(
            (10 * UiScale.f).toInt().coerceAtLeast(6), (size * UiScale.f).toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_SP
        )
    }
    private val satText = fitted(17f)
    private val altText = fitted(17f)
    private val driveText = value()
    private val tempText = value()
    private val clockText = value(22f)

    private val gps = GpsWatcher(ctx) { refreshValues() }
    private var mini: WeatherTile? = null

    private val poll = object : Runnable {
        override fun run() {
            updateWifi()
            updateBt()
            refreshValues()
            handler.postDelayed(this, 3000L)
        }
    }

    private fun divider() = View(ctx).apply { setBackgroundColor(Colors.WHITE_20) }

    private val sep = divider()
    private val iconRow = LinearLayout(ctx).apply { gravity = Gravity.CENTER }
    private val box = LinearLayout(ctx).apply {
        gravity = Gravity.CENTER
        background = roundedBg(Colors.TILE, ctx.tileRadius()).tileFade(ctx)
        speed.view.background = null
        addView(speed.view)
        addView(sep)
        addView(iconRow)
    }
    private var mode = -1

    override val view: View = box

    init {
        if ("weather" in items) {
            mini = WeatherTile(ctx, true).also { w ->
                w.onData = { temp, wx, night ->
                    tempText.text = "$temp°"
                    wxIcon.wx = wx
                    wxIcon.night = night
                    wxIcon.invalidate()
                }
            }
        }
        updateBright()
    }

    private fun action(id: String) {
        val a = ctx as? MainActivity
        when (id) {
            "wifi" -> openWifi()
            "bright" -> cycle()
            "bt" -> openBluetooth()
            "apps" -> a?.showAllApps()
            "phone" -> a?.openPhone()
            "mic" -> a?.openVoice()
            "settings" -> a?.showSettings()
        }
    }

    private fun drawableIcon(res: Int) = android.widget.ImageView(ctx).apply {
        setImageResource(res)
        setColorFilter(Colors.TEXT)
        setPadding(ctx.dp(10), ctx.dp(10), ctx.dp(10), ctx.dp(10))
    }

    /** Ein Element als Zelle: Symbol, direkt darunter ein Wert; beides mittig in der Zelle. */
    private fun makeCell(id: String, iconSize: Int): LinearLayout {
        val cell = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        fun icon(v: View) = cell.addView(v, LinearLayout.LayoutParams(iconSize, iconSize))
        fun text(v: TextView) = cell.addView(v, LinearLayout.LayoutParams(MATCH, WRAP))
        when (id) {
            "wifi" -> icon(wifi)
            "bright" -> icon(bright)
            "bt" -> icon(bt)
            "sats" -> { icon(sat); text(satText) }
            "alt" -> { icon(alt); text(altText) }
            "drive" -> { icon(drive); text(driveText) }
            "clock" -> cell.addView(clockText, LinearLayout.LayoutParams(WRAP, WRAP))
            "weather" -> { icon(wxIcon); text(tempText) }
            "apps" -> icon(drawableIcon(R.drawable.ic_apps))
            "phone" -> icon(drawableIcon(R.drawable.ic_phone))
            "mic" -> icon(drawableIcon(R.drawable.ic_mic))
            "settings" -> icon(drawableIcon(R.drawable.ic_gear))
        }
        if (id in setOf("wifi", "bright", "bt", "apps", "phone", "mic", "settings")) {
            cell.setOnClickListener { action(id) }
        }
        cell.setOnLongClickListener { onLong(); true }
        return cell
    }

    /** Höhe einer Wertzeile samt kleiner Reserve, damit Zahlen nie unten abgeschnitten werden */
    private fun textHeight(): Int {
        val fm = satText.paint.fontMetrics
        return (fm.descent - fm.ascent).toInt() + ctx.dp(6)
    }

    private fun hasText(id: String) = id in setOf("sats", "alt", "drive", "weather")

    /**
     * Symbole als Raster: zwei nebeneinander, bei 3 oder 4 Symbolen in zwei Reihen,
     * bei fünf drei oben und zwei unten. Unvollständige Reihen stehen mittig.
     */
    private fun rebuild(cols: Int, aw: Int, ah: Int, grid: List<String>, sameSize: Boolean) {
        iconRow.removeAllViews()
        iconRow.orientation = LinearLayout.VERTICAL
        val rows = (grid.size + cols - 1) / cols
        val cw = aw / cols
        val ch = ah / maxOf(1, rows)
        var k = 0
        for (r in 0 until rows) {
            val row = LinearLayout(ctx).apply { gravity = Gravity.CENTER }
            val count = minOf(cols, grid.size - k)
            val pad = (cols - count) / 2f
            if (pad > 0f) row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, pad))
            for (i in 0 until count) {
                val id = grid[k++]
                // In der flachen Reihe sind alle Symbole gleich groß
                // Symbole ohne Zahl darunter (WLAN, Bluetooth, Helligkeit) nutzen die ganze Zelle
                val size = if (hasText(id)) {
                    // Höhe und Satelliten: Symbol kleiner, dafür die Zahl darunter größer
                    val k = if (id == "alt" || id == "sats") 0.72f else 0.9f
                    (minOf(cw, ch - textHeight()) * k).toInt().coerceIn(ctx.dp(18), ctx.dp(90))
                } else {
                    (minOf(cw, ch) * 0.85f).toInt().coerceIn(ctx.dp(24), ctx.dp(110))
                }
                row.addView(makeCell(id, size), LinearLayout.LayoutParams(0, MATCH, 1f))
            }
            if (pad > 0f) row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, pad))
            iconRow.addView(row, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }
    }

    private var lastW = -1
    private var lastH = -1

    override fun onResized(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        if (w == lastW && h == lastH) return
        lastW = w
        lastH = h
        val m = if (w < h * 0.7f) 2 else if (w < h * 2.0f) 1 else 0
        mode = m
        val gap = ctx.dp(14)
        val hasSpeed = "speed" in items
        // Schmalere Zahlenfläche über den Symbolen: die Zahl behält ihre Größe und rückt nach oben
        speed.setNumberScale(if (m == 1 && items.size > 1) 1.19f else 1f)
        // Flache Kachel mit Geschwindigkeit: höchstens vier Symbole, alle in einer Reihe
        val flat = m == 0 && hasSpeed
        val others = items.filter { it != "speed" }
        val grid = if (flat) others.take(4) else others
        val n = grid.size
        val hasGrid = n > 0
        val cols = when {
            m == 2 -> 1
            m == 0 -> maxOf(1, n)
            n >= 5 -> 3
            n >= 2 -> 2
            else -> 1
        }
        val rows = (maxOf(1, n) + cols - 1) / cols
        speed.view.visibility = if (hasSpeed) View.VISIBLE else View.GONE
        sep.visibility = if (hasSpeed && hasGrid) View.VISIBLE else View.GONE
        iconRow.visibility = if (hasGrid) View.VISIBLE else View.GONE
        var aw = w
        var ah = h
        when (m) {
            2 -> {
                box.orientation = LinearLayout.VERTICAL
                sep.layoutParams = LinearLayout.LayoutParams(MATCH, ctx.dp(1)).apply { leftMargin = gap; rightMargin = gap }
                speed.view.layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f)
                val wgt = if (hasSpeed) n.toFloat() else 1f
                iconRow.layoutParams = LinearLayout.LayoutParams(MATCH, 0, maxOf(1f, wgt))
                if (hasSpeed) ah = h * n / (n + 1)
            }
            1 -> {
                box.orientation = LinearLayout.VERTICAL
                sep.layoutParams = LinearLayout.LayoutParams(MATCH, ctx.dp(1)).apply { leftMargin = gap; rightMargin = gap }
                speed.view.layoutParams = LinearLayout.LayoutParams(MATCH, 0, if (hasGrid) 0.85f else 1f)
                iconRow.layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f)
                if (hasSpeed && hasGrid) ah = (h / 1.85f).toInt()
            }
            else -> {
                box.orientation = LinearLayout.HORIZONTAL
                sep.layoutParams = LinearLayout.LayoutParams(ctx.dp(1), MATCH).apply { topMargin = gap; bottomMargin = gap }
                // Bei vier Symbolen rückt die Geschwindigkeit nach links und gibt ihnen mehr Platz
                val iw = if (hasSpeed && n >= 4) 1.5f else 1f
                speed.view.layoutParams = LinearLayout.LayoutParams(0, MATCH, 1f)
                iconRow.layoutParams = LinearLayout.LayoutParams(0, MATCH, iw)
                if (hasSpeed) aw = (w * iw / (1f + iw)).toInt()
            }
        }
        if (hasGrid) rebuild(cols, aw, ah, grid, flat)
        updateWifi()
        updateBt()
        refreshValues()
        box.requestLayout()
    }

    private fun openWifi() {
        try {
            ctx.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            try {
                ctx.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e2: Exception) {
                Toast.makeText(ctx, tr("Einstellungen lassen sich nicht öffnen"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openBluetooth() {
        try {
            ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(ctx, tr("Einstellungen lassen sich nicht öffnen"), Toast.LENGTH_SHORT).show()
        }
    }

    /** Auto (Sonne mit A) → Nacht (Mond) → Tag (Sonne) → Auto. */
    private fun cycle() {
        prefs.dimMode = when (prefs.dimMode) {
            "auto" -> "night"
            "night" -> "day"
            else -> "auto"
        }
        if (!Dimmer.hasPermission(ctx)) {
            Toast.makeText(ctx, tr("Bitte die Freigabe zum Dimmen erteilen"), Toast.LENGTH_LONG).show()
            Dimmer.requestPermission(ctx)
        }
        Dimmer.apply(ctx)
        updateBright()
    }

    private fun updateBright() {
        bright.kind = when (prefs.dimMode) {
            "night" -> StatusIcon.MOON
            "day" -> StatusIcon.SUN
            else -> StatusIcon.SUN_A
        }
        bright.invalidate()
    }

    private fun updateBt() {
        val on = try {
            android.bluetooth.BluetoothAdapter.getDefaultAdapter()?.isEnabled == true
        } catch (e: Exception) {
            false
        }
        bt.crossed = !on
        bt.tint = if (on) Colors.TEXT else Colors.WHITE_70
    }

    /** Zahlen, Uhrzeit und Fahrzeit auffrischen. */
    private fun refreshValues() {
        if ("sats" in items) {
            satText.text = if (gps.sats >= 0) gps.sats.toString() else "–"
            sat.tint = if (gps.sats > 0) Colors.TEXT else Colors.WHITE_70
        }
        if ("alt" in items) {
            altText.text = gps.altitude?.let { "${it.roundToInt()}\u00A0m" } ?: "–"
            alt.tint = if (gps.altitude != null) Colors.TEXT else Colors.WHITE_70
        }
        if ("drive" in items) driveText.text = DriveTime.format(DriveTime.ms(ctx))
        if ("clock" in items) clockText.text = android.text.format.DateFormat.getTimeFormat(ctx).format(java.util.Date())
    }

    private fun updateWifi() {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        // Symbol nach der Art der Verbindung (WLAN oder Mobilfunk), rotes X ohne Internet
        var kind = StatusIcon.WIFI
        var online = false
        var validated = false
        try {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                ) kind = StatusIcon.MOBILE
                online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
        } catch (e: Exception) {
            // ohne Angabe gilt: keine Verbindung
        }
        wifi.kind = kind
        wifi.crossed = !online
        // Verbunden, aber vom System noch nicht als funktionierendes Internet bestätigt: gedimmt
        wifi.tint = if (online && validated) Colors.TEXT else Colors.WHITE_70
        wifi.invalidate()
    }

    /** Tippen auf die Geschwindigkeit öffnet deren Einstellungen. */
    override fun onTap() {
        openSettings(SettingsPage.PAGE_STATUS)
    }

    override fun onStart() {
        speed.onStart()
        handler.removeCallbacks(poll)
        handler.post(poll)
        Dimmer.apply(ctx)
        updateBright()
        if ("alt" in items || "sats" in items) gps.start()
        mini?.onStart()
    }

    override fun onStop() {
        speed.onStop()
        handler.removeCallbacks(poll)
        gps.stop()
        mini?.onStop()
    }
}
