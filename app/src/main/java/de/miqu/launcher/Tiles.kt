package de.miqu.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.app.NotificationManagerCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread
import kotlin.math.roundToInt

enum class TileType(val id: String, val label: String) {
    MAP("map", "Karte (eingebaut)"),
    CLOCK("clock", "Uhr"),
    WEATHER("weather", "Wetter"),
    CLOCKWEATHER("clockweather", "Uhr und Wetter"),
    MEDIA("media", "Media"),
    SPEED("speed", "Geschwindigkeit"),
    STATUS("status", "Status (km/h, WLAN, Helligkeit)"),
    EMPTY("empty", "Leer");

    companion object {
        fun fromId(id: String): TileType =
            // Die frühere Freeform-Kachel ("navi") wird zur eingebauten Karte
            if (id == "navi") MAP else values().firstOrNull { it.id == id } ?: EMPTY
    }
}

abstract class Tile(protected val ctx: Context) {
    abstract val view: View
    open fun onStart() {}
    open fun onStop() {}
    open fun onDestroy() {}
    open fun onTap() {}

    /** Die Kachel hat eine neue Größe in Pixeln (für kompakte Ansichten in niedrigen Kacheln). */
    open fun onResized(w: Int, h: Int) {}

    /** Öffnet die Einstellungsseite mit der passenden Kategorie. */
    protected fun openSettings(page: Int) {
        (ctx as? MainActivity)?.showSettings(page)
    }

    protected fun radius(): Float = ctx.tileRadius()
}

// ---------------------------------------------------------------- Leer

class EmptyTile(ctx: Context) : Tile(ctx) {
    override val view: View = FrameLayout(ctx).apply {
        background = roundedBg(Colors.TILE, ctx.tileRadius()).tileFade(ctx)
        addView(
            ctx.label("Lange drücken zum Belegen", 16f, Colors.WHITE_70).apply {
                gravity = Gravity.CENTER
            },
            FrameLayout.LayoutParams(MATCH, MATCH)
        )
    }
}

// ---------------------------------------------------------------- Navi

object NavApps {
    private val KNOWN = listOf("com.google.android.apps.maps", "com.waze")

    fun default(ctx: Context): String? =
        KNOWN.firstOrNull { ctx.packageManager.getLaunchIntentForPackage(it) != null }
}

// ---------------------------------------------------------------- Geschwindigkeit

class SpeedGauge(ctx: Context) : View(ctx) {
    var value: Float = 0f
        set(v) {
            field = v
            invalidate()
        }
    var maxValue: Float = 240f
    /** Immer die Zahlenanzeige ohne Skala */
    var forceCompact: Boolean = false
    /** "auto" = nach Kachelform, "digital" = immer nur Zahl, "needle" = Rundskala mit Nadel */
    var style: String = "auto"
    var needleColor: Int = 0xFF7BD81F.toInt()
    var numberText: String = "0"
        set(v) {
            field = v
            invalidate()
        }
    /** Steht in der Einheit genau dieser Text, wird sie nicht gezeigt (nur die Zahl) */
    var hideUnitFor: String? = null
    /** Vergrößert die Zahl in der Zahlenanzeige ohne Einheit (wenn die Fläche knapper wird) */
    var numberScale: Float = 1f
    var unitText: String = "km/h"
        set(v) {
            field = v
            invalidate()
        }

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val needle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    /** Abstand der Zahlen auf der Skala: 20, bei sehr hohen Werten 40. */
    private fun step(): Int = if (maxValue / 20f <= 14f) 20 else 40

    private fun pos(cx: Float, cy: Float, r: Float, deg: Float): Pair<Float, Float> {
        val rad = Math.toRadians(deg.toDouble())
        return Pair(cx + (r * Math.cos(rad)).toFloat(), cy + (r * Math.sin(rad)).toFloat())
    }

    /** Niedrige Kachel: nur Zahl, rechts daneben die Einheit, beides vertikal mittig. */
    private fun drawCompact(canvas: Canvas, w: Float, h: Float) {
        val pad = context.dp(10).toFloat()
        val gap = context.dp(8).toFloat()
        var ns = h * 0.62f
        var us = h * 0.62f * 0.26f
        val unit = unitText.lowercase()
        if (hideUnitFor != null && unitText == hideUnitFor) {
            // Nur die Zahl, so groß wie es die Kachel zulässt
            numberPaint.textAlign = Paint.Align.CENTER
            var size = h * 0.62f * numberScale
            numberPaint.textSize = size
            val avail = w - 2 * pad
            val tw = numberPaint.measureText(numberText)
            if (tw > avail) {
                size *= avail / tw
                numberPaint.textSize = size
            }
            numberPaint.color = Colors.TEXT
            val bounds = android.graphics.Rect()
            numberPaint.getTextBounds(numberText, 0, numberText.length, bounds)
            canvas.drawText(numberText, w / 2f, h / 2f - (bounds.top + bounds.bottom) / 2f, numberPaint)
            return
        }
        numberPaint.textAlign = Paint.Align.LEFT
        unitPaint.textAlign = Paint.Align.LEFT
        numberPaint.textSize = ns
        unitPaint.textSize = us
        var nw = numberPaint.measureText(numberText)
        var uw = unitPaint.measureText(unit)
        // Passt die Anzeige nicht in die Breite, alles gleichmäßig verkleinern
        val avail = w - 2 * pad
        if (nw + gap + uw > avail) {
            val f = avail / (nw + gap + uw)
            ns *= f
            us *= f
            numberPaint.textSize = ns
            unitPaint.textSize = us
            nw = numberPaint.measureText(numberText)
            uw = unitPaint.measureText(unit)
        }
        numberPaint.color = Colors.TEXT
        unitPaint.color = needleColor
        val startX = (w - (nw + gap + uw)) / 2f
        val cy = h / 2f
        val nb = android.graphics.Rect()
        numberPaint.getTextBounds(numberText, 0, numberText.length, nb)
        // Zahl senkrecht mittig, die Einheit sitzt auf derselben Grundlinie (unten bündig)
        val baseline = cy - (nb.top + nb.bottom) / 2f
        canvas.drawText(numberText, startX, baseline, numberPaint)
        canvas.drawText(unit, startX + nw + gap, baseline, unitPaint)
        numberPaint.textAlign = Paint.Align.CENTER
        unitPaint.textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        // Flache oder sehr breite Kachel: große Zahl mit Einheit statt der kleinen runden Skala
        val compact = forceCompact || when (style) {
            "digital" -> true
            "needle" -> h < context.dp(70)
            else -> h < context.dp(110) || w >= h * 1.7f
        }
        if (compact) {
            drawCompact(canvas, w, h)
            return
        }
        val cx = w / 2f
        val cy = h / 2f
        val big = minOf(w, h) / 2f          // Halbmesser des Tachos
        val ringR = big * 0.90f
        val ringW = big * 0.07f

        track.strokeWidth = ringW
        track.color = Colors.WHITE_20
        arc.strokeWidth = ringW
        arc.color = (needleColor and 0x00FFFFFF) or 0x66000000
        val rect = RectF(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
        canvas.drawArc(rect, 135f, 270f, false, track)
        val frac = (value / maxValue).coerceIn(0f, 1f)
        if (frac > 0.005f) canvas.drawArc(rect, 135f, 270f * frac, false, arc)

        // Striche und Zahlen
        val st = step()
        val max = maxValue.toInt()
        // Große Striche in einem etwas dunkleren Ton der Zeigerfarbe, kleine neutral
        val majorColor = Color.rgb(
            (Color.red(needleColor) * 0.72f).toInt(),
            (Color.green(needleColor) * 0.72f).toInt(),
            (Color.blue(needleColor) * 0.72f).toInt()
        )
        labelPaint.color = Colors.WHITE_70
        labelPaint.textSize = big * 0.115f
        var v = 0
        while (v <= max) {
            val deg = 135f + 270f * (v / maxValue)
            val a = pos(cx, cy, big * 0.80f, deg)
            val b = pos(cx, cy, big * 0.74f, deg)
            tick.color = majorColor
            tick.strokeWidth = big * 0.03f
            canvas.drawLine(a.first, a.second, b.first, b.second, tick)
            val t = pos(cx, cy, big * 0.62f, deg)
            canvas.drawText(
                v.toString(), t.first,
                t.second - (labelPaint.ascent() + labelPaint.descent()) / 2f, labelPaint
            )
            // kleiner Strich zwischen zwei Zahlen
            val half = v + st / 2
            if (half < max) {
                val dm = 135f + 270f * (half / maxValue)
                val c = pos(cx, cy, big * 0.80f, dm)
                val d = pos(cx, cy, big * 0.77f, dm)
                tick.color = Colors.WHITE_70
                tick.strokeWidth = big * 0.015f
                canvas.drawLine(c.first, c.second, d.first, d.second, tick)
            }
            v += st
        }

        // Zeiger auf dem Ring
        val nd = 135f + 270f * frac
        val n1 = pos(cx, cy, big * 0.72f, nd)
        val n2 = pos(cx, cy, big * 0.97f, nd)
        needle.color = needleColor
        needle.strokeWidth = big * 0.055f
        canvas.drawLine(n1.first, n1.second, n2.first, n2.second, needle)

        // Zahl und Einheit in der Mitte
        numberPaint.color = Colors.TEXT
        numberPaint.textSize = big * 0.50f
        canvas.drawText(numberText, cx, cy + big * 0.18f, numberPaint)
        unitPaint.color = needleColor
        unitPaint.textSize = big * 0.09f
        canvas.drawText(unitText.lowercase(), cx, cy + big * 0.40f, unitPaint)
    }
}

class SpeedTile(ctx: Context, compactOnly: Boolean = false, hideUnit: Boolean = false) : Tile(ctx) {
    private val prefs = Prefs(ctx)
    private val mph = prefs.speedUnit == "mph"
    private val unitName = if (mph) "mph" else "km/h"
    private val gauge = SpeedGauge(ctx).apply {
        maxValue = prefs.speedMax.toFloat().coerceAtLeast(40f)
        needleColor = prefs.speedColor
        unitText = unitName
        if (hideUnit) hideUnitFor = unitName
        forceCompact = compactOnly
        style = prefs.speedStyle
    }
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val ms = if (location.hasSpeed()) location.speed else 0f
            val v = prefs.shownSpeed(ms)
            gauge.value = v
            gauge.numberText = v.roundToInt().toString()
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        }
    }

    override val view: View = FrameLayout(ctx).apply {
        background = mapTileBackground(ctx, ctx.tileRadius(), Colors.TILE).tileFade(ctx)
        addView(
            gauge,
            FrameLayout.LayoutParams(MATCH, MATCH).apply {
                setMargins(ctx.dp(4), ctx.dp(4), ctx.dp(4), ctx.dp(4))
            }
        )
    }

    fun setNumberScale(f: Float) {
        gauge.numberScale = f
        gauge.invalidate()
    }

    /** Tippen öffnet die Geschwindigkeits-Einstellungen. */
    override fun onTap() {
        openSettings(SettingsPage.PAGE_SPEED)
    }

    @SuppressLint("MissingPermission")
    override fun onStart() {
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            gauge.unitText = tr("GPS-Recht fehlt")
            return
        }
        gauge.unitText = unitName
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        } catch (e: Exception) {
            gauge.unitText = tr("Kein GPS")
        }
    }

    override fun onStop() {
        try {
            lm.removeUpdates(listener)
        } catch (e: Exception) {
            // ignorieren
        }
    }
}

// ---------------------------------------------------------------- Media

class MediaTile(ctx: Context) : Tile(ctx) {
    companion object {
        /** FM-Radio der HU: meldet weder Wiedergabe noch Meldung, daher nur ein festes Logo */
        const val RADIO_PKG = "com.microntek.radio"
        private const val RADIO_MAX_AGE = 12L * 60 * 60 * 1000
    }

    private val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val listenerName = ComponentName(ctx, MediaListener::class.java)
    private var controller: MediaController? = null
    private val prefs = Prefs(ctx)

    // Das Bild wird immer ganz gezeigt; dahinter ein unscharfes, füllendes Abbild
    private val art = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        // Etwas Rand, damit das Bild nie an die Kachelkante stößt oder darüber hinausragt
        setPadding(ctx.dp(10), ctx.dp(10), ctx.dp(10), ctx.dp(10))
        adjustViewBounds = false
    }
    private val artBack = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        alpha = 0.55f
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            setRenderEffect(
                android.graphics.RenderEffect.createBlurEffect(
                    40f, 40f, android.graphics.Shader.TileMode.CLAMP
                )
            )
        }
    }
    init {
        // Karte als Hintergrund: auch das unscharfe Bild hinter dem Cover wird durchsichtig
        if (TileFade.fixed >= 0) artBack.alpha = 0.55f * (100 - TileFade.fixed) / 100f
    }

    // Lange Titel und Interpreten laufen als Lauftext durch
    private val title = ctx.label("Keine Wiedergabe", 20f, Color.WHITE, true).apply {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        isHorizontalFadingEdgeEnabled = true
        isSelected = true
    }
    private val artist = ctx.label("", 15f, 0xF2FFFFFF.toInt()).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        isHorizontalFadingEdgeEnabled = true
        isSelected = true
    }
    /** Dezenter Fortschrittsbalken mit Restzeit unter dem Interpreten */
    private val progress = ProgressLine(ctx)
    private val remain = ctx.label("", 12f, 0xB3FFFFFF.toInt())
    private val progressRow = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
        addView(progress, LinearLayout.LayoutParams(0, ctx.dp(14), 1f))
        addView(remain, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = ctx.dp(10) })
    }
    private lateinit var textsBox: LinearLayout
    private var showProgress = true
    /** Leistenfarbe: helle Tönung der Hauptfarbe des Covers, ohne Cover neutral hell */
    private var barTint = 0x40000000
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateProgress()
            if (controller?.playbackState?.state == PlaybackState.STATE_PLAYING) {
                handler.postDelayed(this, 1000)
            }
        }
    }
    private var curBarW = 0
    private var panelH = 0
    private var smallTile = false
    private var hideArtist = false

    /** In schmalen Kacheln steht nur die obere Zeile; der Hinweis auf fehlenden Zugriff bleibt sichtbar. */
    private fun updateArtistVisibility() {
        artist.visibility = if (accessMissing || !hideArtist) View.VISIBLE else View.GONE
    }

    /** Das Cover endet über dem Textfeld und links der Tasten; der Farbverlauf dahinter läuft durch. */
    private fun applyArtPadding() {
        val below = if (smallTile) 0 else panelH + ctx.dp(6)
        art.setPadding(ctx.dp(10), ctx.dp(10), ctx.dp(10) + curBarW, maxOf(ctx.dp(10), below))
    }

    private lateinit var imageBox: FrameLayout
    private lateinit var barBox: LinearLayout
    private var compact = false
    private var mode = -1
    private var sideSize = -1
    private var accessMissing = false
    private val prev = controlButton(R.drawable.ic_prev) {
        controller?.transportControls?.skipToPrevious()
    }
    private val play = controlButton(R.drawable.ic_play) { togglePlay() }
    private val next = controlButton(R.drawable.ic_next) {
        controller?.transportControls?.skipToNext()
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            render()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            controller?.let { notePlayback(it.packageName, state) }
            render()
        }
    }

    // Welche Apps gerade spielen: nur ein neuer Start der Wiedergabe beendet den Radio-Modus.
    // Manche Apps melden weiter "spielt", während längst das FM-Radio läuft
    private val playingNow = HashMap<String, Boolean>()
    private var sessionsSeen = false

    private fun notePlayback(pkg: String, state: PlaybackState?) {
        val playing = state?.state == PlaybackState.STATE_PLAYING
        val before = playingNow.put(pkg, playing)
        if (playing && (before == false || (before == null && sessionsSeen))) endRadio("Wiedergabe von $pkg")
    }

    private fun endRadio(why: String) {
        if (prefs.radioOpenedAt == 0L) return
        prefs.radioOpenedAt = 0L
        Logger.log(ctx, "Media-Kachel: Radio-Symbol aus ($why)")
    }

    /**
     * Mit Nutzungszugriff: War das FM-Radio oder zuletzt eine Musik-App vorn? So zählt auch das Radio,
     * das über die Radio-Taste oder aus einer anderen App heraus geöffnet wurde.
     */
    private fun checkRadioInFront() {
        try {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(maxOf(radioChecked, now - RADIO_MAX_AGE), now)
            val e = android.app.usage.UsageEvents.Event()
            val music = playingNow.keys + setOfNotNull(prefs.mediaPackage) - RADIO_PKG
            var radioAt = 0L
            var musicAt = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                @Suppress("DEPRECATION")
                if (e.eventType != android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) continue
                if (e.packageName == RADIO_PKG) radioAt = e.timeStamp
                else if (e.packageName in music) musicAt = e.timeStamp
            }
            radioChecked = now
            if (radioAt > musicAt) {
                if (prefs.radioOpenedAt == 0L) Logger.log(ctx, "Media-Kachel: FM-Radio war vorn, Radio-Symbol an")
                prefs.radioOpenedAt = radioAt
            } else if (musicAt > 0L && musicAt > prefs.radioOpenedAt) {
                endRadio("Musik-App war vorn")
            }
        } catch (e: Exception) {
            // ohne Nutzungszugriff bleibt es beim Öffnen über den Launcher
        }
    }
    private var radioChecked = 0L

    private val sessionsChanged =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    private val root = FrameLayout(ctx).apply {
        background = mapTileBackground(ctx, ctx.tileRadius(), 0xFF18222B.toInt()).tileFade(ctx)
        clipToOutline = true

        // Bild mit Titel füllt die Kachel; die Tastenleiste liegt halbtransparent davor
        val image = FrameLayout(ctx).apply {
            addView(artBack, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(art, FrameLayout.LayoutParams(MATCH, MATCH))
            val texts = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                clipChildren = false
                clipToPadding = false
                setPadding(ctx.dp(20), 0, ctx.dp(20), 0)
                // Das Textfeld hebt sich mit einem halbtransparenten dunklen Grund vom Bild ab
                setBackgroundColor(0x40000000)
                addView(title)
                addView(artist)
                addView(progressRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ctx.dp(4) })
            }
            textsBox = texts
            texts.addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob ->
                val h = b - t
                if (h != panelH) {
                    panelH = h
                    applyArtPadding()
                }
            }
            addView(texts, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
        }
        imageBox = image
        addView(image, FrameLayout.LayoutParams(MATCH, MATCH))

        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(play)
            addView(prev)
            addView(next)
        }
        barBox = bar
        addView(bar, FrameLayout.LayoutParams(MATCH, ctx.dp(56), Gravity.BOTTOM))
    }

    override val view: View = root

    /**
     * Drei Anordnungen: unten (hohe, schmale Kachel), rechts als runde Tasten untereinander
     * (breite Kachel) und kompakt (sehr niedrige Kachel, Tasten nebeneinander rechts).
     */
    override fun onResized(w: Int, h: Int) {
        // In kleinen Kacheln nur Titel und Interpret, ohne Fortschrittszeile, damit das Cover sichtbar bleibt.
        // Klein = sehr niedrig, oder schmal und zugleich nicht besonders hoch.
        // Kleine Kachel: keine abgesetzte Textleiste, der Text liegt über einem leichten Verlauf auf dem Bild
        val narrow = w < ctx.dp(260)
        if (narrow != hideArtist) {
            hideArtist = narrow
            updateArtistVisibility()
        }
        val small = h < ctx.dp(150)
        if (small != smallTile) {
            smallTile = small
            textsBox.background = if (small) {
                android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                    intArrayOf(0xB3000000.toInt(), 0x00000000)
                )
            } else {
                android.graphics.drawable.ColorDrawable(0x40000000)
            }
            applyArtPadding()
        }
        val wantProgress = h >= ctx.dp(150) && (w >= ctx.dp(300) || h >= ctx.dp(300))
        if (wantProgress != showProgress) {
            showProgress = wantProgress
            updateProgress()
        }
        // Runde Tasten rechts nur in mittelgroßen, breiten Kacheln, in kleinen Feldern bleiben sie unten
        val btn = minOf(ctx.dp(56), ((h - ctx.dp(16)) / 3f).toInt() - ctx.dp(6))
        val m = when {
            h < ctx.dp(110) -> 2
            w >= h * 1.4f && btn >= ctx.dp(34) -> 1
            else -> 0
        }
        val btnSize = if (m == 1) btn else 0
        if (m == mode && btnSize == sideSize) return
        sideSize = btnSize
        mode = m
        compact = m == 2
        val barH = ctx.dp(56)
        // Unten: Leiste unter dem Bild; seitlich: Leiste rechts vor dem Bild
        imageBox.layoutParams = FrameLayout.LayoutParams(MATCH, MATCH).apply {
            if (m == 0) bottomMargin = barH
        }
        barBox.setBackgroundColor(barTint)
        barBox.orientation = if (m == 1) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        barBox.gravity = Gravity.CENTER
        barBox.layoutParams =
            if (m == 0) FrameLayout.LayoutParams(MATCH, barH, Gravity.BOTTOM)
            else FrameLayout.LayoutParams(WRAP, MATCH, Gravity.END)
        when (m) {
            0 -> barBox.setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(8), ctx.dp(8))
            1 -> barBox.setPadding(ctx.dp(12), ctx.dp(8), ctx.dp(12), ctx.dp(8))
            else -> barBox.setPadding(ctx.dp(4), ctx.dp(4), ctx.dp(4), ctx.dp(4))
        }
        // Texte nicht unter die seitliche Leiste laufen lassen
        val endPad = when (m) {
            0 -> ctx.dp(20)
            1 -> btnSize + ctx.dp(24) + ctx.dp(16)
            else -> ctx.dp(3 * 42 + 8) + ctx.dp(12)
        }
        textsBox.setPadding(ctx.dp(20), if (smallTile) ctx.dp(12) else ctx.dp(4), if (m == 0) ctx.dp(20) else ctx.dp(16), if (smallTile) ctx.dp(10) else ctx.dp(4))
        // Das Cover bleibt links der seitlichen Leiste und ragt nicht in den Tastenbereich
        val barW = when (m) {
            1 -> btnSize + ctx.dp(24)
            2 -> ctx.dp(3 * 42 + 8)
            else -> 0
        }
        curBarW = barW
        applyArtPadding()
        // Das Textfeld und der Lauftext enden links der Tastenleiste
        // Mindesthöhe wie bei der Navi-Leiste; mit Fortschrittsbalken und Restzeit wächst das Feld, statt sie abzuschneiden
        textsBox.minimumHeight = if (smallTile) 0 else ctx.dp(INFO_BAR_DP)
        textsBox.layoutParams = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { rightMargin = barW }
        for (b in listOf(play, prev, next)) {
            b.layoutParams = when (m) {
                0 -> LinearLayout.LayoutParams(0, ctx.dp(40), 1f).apply { marginEnd = ctx.dp(6) }
                1 -> LinearLayout.LayoutParams(btnSize, btnSize).apply {
                    topMargin = ctx.dp(3); bottomMargin = ctx.dp(3)
                }
                else -> LinearLayout.LayoutParams(ctx.dp(38), ctx.dp(38)).apply { marginEnd = ctx.dp(4) }
            }
            // Runde Tasten rechts, breite Pillen unten
            b.background = roundedBg(0x26FFFFFF, ctx.dp(if (m == 0) 20 else 30).toFloat())
            if (m == 1) b.background = roundedBg(0x2EFFFFFF, btnSize / 2f)
        }
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, (if (m == 2) 16f else 20f) * UiScale.f)
        artist.setTextSize(TypedValue.COMPLEX_UNIT_SP, (if (m == 2) 12f else 15f) * UiScale.f)
    }

    private fun controlButton(res: Int, onClick: () -> Unit): ImageButton =
        ImageButton(ctx).apply {
            setImageResource(res)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(ctx.dp(8), ctx.dp(8), ctx.dp(8), ctx.dp(8))
            background = roundedBg(0x26FFFFFF, ctx.dp(20).toFloat())
            setOnClickListener { onClick() }
            // Gleich breite Tasten, damit sie auch in schmalen Kacheln nicht abgeschnitten werden
            layoutParams = LinearLayout.LayoutParams(0, ctx.dp(40), 1f).apply {
                marginEnd = ctx.dp(6)
            }
        }

    private fun togglePlay() {
        val c = controller ?: return
        if (radioMode()) {
            // Taste in der Radio-Ansicht: zurück zur Musik-App
            endRadio("Wiedergabe-Taste")
            c.transportControls.play()
            render()
            return
        }
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) {
            c.transportControls.pause()
        } else {
            c.transportControls.play()
        }
    }

    private var lastSessionLog = ""

    // Die übrigen Sitzungen: startet dort die Wiedergabe, wechselt die Kachel dorthin
    private val others = mutableListOf<Pair<MediaController, MediaController.Callback>>()

    private fun unwatchOthers() {
        for ((c, cb) in others) c.unregisterCallback(cb)
        others.clear()
    }

    private fun watchOthers(list: List<MediaController>?) {
        unwatchOthers()
        for (c in list.orEmpty()) {
            if (c.sessionToken == controller?.sessionToken) continue
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    notePlayback(c.packageName, state)
                    if (state?.state == PlaybackState.STATE_PLAYING &&
                        controller?.playbackState?.state != PlaybackState.STATE_PLAYING
                    ) pick(list)
                }
            }
            c.registerCallback(cb)
            others.add(c to cb)
        }
    }

    private fun pick(list: List<MediaController>?) {
        // Protokoll: welche Medien-Sitzungen sind aktiv? (leer = die App meldet sich nicht beim System)
        val summary = if (list.isNullOrEmpty()) "keine" else list.joinToString("; ") {
            it.packageName + " (status=" + it.playbackState?.state + ", titel=" +
                (if (it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrEmpty()) "leer" else "ja") + ")"
        }
        if (summary != lastSessionLog) {
            lastSessionLog = summary
            Logger.log(ctx, "Medien-Sitzungen: $summary")
        }
        for (c in list.orEmpty()) notePlayback(c.packageName, c.playbackState)
        sessionsSeen = true
        controller?.unregisterCallback(callback)
        // Nur eine spielende App darf die gewählte Musik-App ablösen. Ruhende Sitzungen
        // (z. B. Android Auto, das auf eine Verbindung wartet) zählen nicht
        val playing = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        val saved = prefs.mediaPackage
        controller = playing
            ?: list?.firstOrNull { it.packageName == saved }
            ?: if (saved == null) list?.firstOrNull() else null
        controller?.registerCallback(callback)
        playing?.packageName?.let { prefs.mediaPackage = it }
        watchOthers(list)
        render()
    }

    /** Tippen auf die Kachel öffnet die aktuelle (oder zuletzt genutzte) Musik-App. */
    override fun onTap() {
        if (accessMissing) {
            ctx.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val pkg = (if (radioMode()) RADIO_PKG else null) ?: controller?.packageName ?: prefs.mediaPackage ?: return
        if (pkg == RADIO_PKG) prefs.radioOpenedAt = System.currentTimeMillis()
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    /**
     * Radio-Modus: zuletzt wurde das FM-Radio geöffnet.
     * Startet eine Musik-App neu die Wiedergabe oder kommt sie nach vorn, endet der Modus.
     */
    private fun radioMode(): Boolean {
        val t = prefs.radioOpenedAt
        if (t == 0L) return false
        if (System.currentTimeMillis() - t > RADIO_MAX_AGE) {
            prefs.radioOpenedAt = 0L
            return false
        }
        return true
    }

    private fun render() {
        if (!accessMissing && radioMode()) {
            title.text = "FM Radio"
            artist.text = ""
            updateArtistVisibility()
            art.setImageResource(R.drawable.ic_radio_fm)
            artBack.setImageDrawable(null)
            play.setImageResource(R.drawable.ic_play)
            setBarTint(null)
            progressRow.visibility = View.GONE
            handler.removeCallbacks(ticker)
            return
        }
        val c = controller
        val md = c?.metadata
        if (c == null || md == null) {
            title.text = tr("Keine Wiedergabe")
            artist.text = if (accessMissing) tr("Tippen: Benachrichtigungszugriff erlauben") else ""
            updateArtistVisibility()
            art.setImageDrawable(null)
            artBack.setImageDrawable(null)
            play.setImageResource(R.drawable.ic_play)
            setBarTint(null)
            progressRow.visibility = View.GONE
            return
        }
        title.text = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "–"
        artist.text = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        updateArtistVisibility()
        val bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        art.setImageBitmap(bmp)
        artBack.setImageBitmap(bmp)
        setBarTint(bmp)
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        play.setImageResource(
            if (playing) R.drawable.ic_pause else R.drawable.ic_play
        )
        updateProgress()
        handler.removeCallbacks(ticker)
        if (playing) handler.postDelayed(ticker, 1000)
    }

    /** Text und Tasten haben denselben dunklen Grund (40 % durchsichtig); die Farben des Bildes scheinen dahinter durch */
    private fun setBarTint(bmp: android.graphics.Bitmap?) {
        barTint = 0x40000000
        barBox.setBackgroundColor(barTint)
    }

    /** Fortschritt und Restzeit; ohne bekannte Länge (Livestream) bleibt die Zeile weg */
    private fun updateProgress() {
        val c = controller
        val dur = c?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val st = c?.playbackState
        // DAB-Radio hat keine echte Titellänge (die Apps melden eine, die sofort bei -0:00 steht)
        val radio = c?.packageName?.contains("dab", ignoreCase = true) == true
        if (!showProgress || radio || c == null || st == null || dur <= 0L || st.position < 0L) {
            progressRow.visibility = View.GONE
            return
        }
        var pos = st.position
        if (st.state == PlaybackState.STATE_PLAYING) {
            val dt = android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime
            pos += (dt * st.playbackSpeed).toLong()
        }
        pos = pos.coerceIn(0L, dur)
        // Restzeit null (Livestream oder unbrauchbare Angabe): Zeile weglassen
        if (dur - pos < 1000L) {
            progressRow.visibility = View.GONE
            return
        }
        progress.frac = pos.toFloat() / dur
        val left = (dur - pos) / 1000
        remain.text = if (left >= 3600) {
            "-%d:%02d:%02d".format(left / 3600, left / 60 % 60, left % 60)
        } else {
            "-%d:%02d".format(left / 60, left % 60)
        }
        progressRow.visibility = View.VISIBLE
    }

    override fun onStart() {
        val allowed = NotificationManagerCompat.getEnabledListenerPackages(ctx)
            .contains(ctx.packageName)
        accessMissing = !allowed
        if (!allowed) {
            render()
            return
        }
        checkRadioInFront()
        try {
            msm.addOnActiveSessionsChangedListener(sessionsChanged, listenerName)
            pick(msm.getActiveSessions(listenerName))
        } catch (e: SecurityException) {
            accessMissing = true
            render()
        }
    }

    override fun onStop() {
        try {
            msm.removeOnActiveSessionsChangedListener(sessionsChanged)
        } catch (e: Exception) {
            // ignorieren
        }
        handler.removeCallbacks(ticker)
        unwatchOthers()
        controller?.unregisterCallback(callback)
        controller = null
    }
}

/** Dünner Fortschrittsstrich mit abgerundeten Enden */
private class ProgressLine(ctx: Context) : View(ctx) {
    var frac = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val rect = android.graphics.RectF()

    override fun onDraw(canvas: android.graphics.Canvas) {
        val h = 3f * resources.displayMetrics.density
        val top = (height - h) / 2f
        paint.color = 0x40FFFFFF
        rect.set(0f, top, width.toFloat(), top + h)
        canvas.drawRoundRect(rect, h / 2, h / 2, paint)
        paint.color = 0xD9FFFFFF.toInt()
        rect.set(0f, top, width * frac, top + h)
        canvas.drawRoundRect(rect, h / 2, h / 2, paint)
    }
}
