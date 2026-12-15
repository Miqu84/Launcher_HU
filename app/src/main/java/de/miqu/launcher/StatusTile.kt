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
import android.widget.Toast
import kotlin.math.cos
import kotlin.math.sin

/** Einfache gezeichnete Symbole für die Status-Kachel. */
class StatusIcon(ctx: Context, var kind: Int) : View(ctx) {
    companion object {
        const val WIFI = 0
        const val SUN_A = 1
        const val SUN = 2
        const val MOON = 3
        const val MOBILE = 4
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
        val m = minOf(width, height)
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
            SUN_A, SUN -> {
                val s = m * 0.22f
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
                val s = m * 0.21f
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

/** Status-Kachel: Geschwindigkeit, WLAN-Knopf und Helligkeit (Auto / Tag / Nacht). */
class StatusTile(ctx: Context, private val onLong: () -> Unit) : Tile(ctx) {
    private val prefs = Prefs(ctx)
    private val speed = SpeedTile(ctx, true)
    private val wifi = StatusIcon(ctx, StatusIcon.WIFI)
    private val bright = StatusIcon(ctx, StatusIcon.SUN_A)
    private val handler = Handler(Looper.getMainLooper())

    private val poll = object : Runnable {
        override fun run() {
            updateWifi()
            handler.postDelayed(this, 3000L)
        }
    }

    private fun divider() = View(ctx).apply { setBackgroundColor(Colors.WHITE_20) }

    private val sep = divider()
    private val iconRow = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(wifi, LinearLayout.LayoutParams(0, MATCH, 1f))
        addView(divider(), LinearLayout.LayoutParams(ctx.dp(1), MATCH).apply {
            topMargin = ctx.dp(14); bottomMargin = ctx.dp(14)
        })
        addView(bright, LinearLayout.LayoutParams(0, MATCH, 1f))
    }
    private val box = LinearLayout(ctx).apply {
        gravity = Gravity.CENTER
        background = roundedBg(Colors.TILE, ctx.tileRadius()).tileFade(ctx)
        speed.view.background = null
        addView(speed.view)
        addView(sep)
        addView(iconRow)
    }
    private var tall: Boolean? = null

    override val view: View = box

    /** Breit und flach: alles nebeneinander. Höher und schmal: km/h oben, WLAN und Helligkeit darunter. */
    override fun onResized(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val t = w < h * 2.0f
        if (t == tall) return
        tall = t
        val m = ctx.dp(14)
        if (t) {
            box.orientation = LinearLayout.VERTICAL
            speed.view.layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1.4f)
            sep.layoutParams = LinearLayout.LayoutParams(MATCH, ctx.dp(1)).apply { leftMargin = m; rightMargin = m }
            iconRow.layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f)
        } else {
            box.orientation = LinearLayout.HORIZONTAL
            speed.view.layoutParams = LinearLayout.LayoutParams(0, MATCH, 2f)
            sep.layoutParams = LinearLayout.LayoutParams(ctx.dp(1), MATCH).apply { topMargin = m; bottomMargin = m }
            iconRow.layoutParams = LinearLayout.LayoutParams(0, MATCH, 2f)
        }
        box.requestLayout()
    }

    init {
        wifi.setOnClickListener { openWifi() }
        wifi.setOnLongClickListener { onLong(); true }
        bright.setOnClickListener { cycle() }
        bright.setOnLongClickListener { onLong(); true }
        updateBright()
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
        openSettings(SettingsPage.PAGE_SPEED)
    }

    override fun onStart() {
        speed.onStart()
        handler.removeCallbacks(poll)
        handler.post(poll)
        Dimmer.apply(ctx)
        updateBright()
    }

    override fun onStop() {
        speed.onStop()
        handler.removeCallbacks(poll)
    }
}
