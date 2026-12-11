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
    NAVI("navi", "Navi-Fenster (Freeform)"),
    CLOCK("clock", "Uhr"),
    WEATHER("weather", "Wetter"),
    MEDIA("media", "Musik"),
    SPEED("speed", "Geschwindigkeit"),
    EMPTY("empty", "Leer");

    companion object {
        fun fromId(id: String): TileType = values().firstOrNull { it.id == id } ?: EMPTY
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

object Freeform {
    private var bypassDone = false

    /** Hebt die Sperre für versteckte Android-Funktionen auf, ohne Root (einmalig). */
    private fun bypass(ctx: Context) {
        if (bypassDone) return
        bypassDone = true
        if (android.os.Build.VERSION.SDK_INT < 28) return
        try {
            org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("L")
            Logger.log(ctx, "Versteckte Funktionen freigegeben: ok")
        } catch (e: Throwable) {
            Logger.log(ctx, "Versteckte Funktionen freigegeben: Fehler " + e.javaClass.simpleName)
        }
    }

    /** Fordert für den Start den Freeform-Modus (5) an; gibt zurück, ob es geklappt hat. */
    fun requestMode(ctx: Context, options: android.app.ActivityOptions): Boolean {
        bypass(ctx)
        try {
            android.app.ActivityOptions::class.java
                .getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                .invoke(options, 5)
            Logger.log(ctx, "Freeform-Modus angefordert: ok")
            return true
        } catch (e: Throwable) {
            Logger.log(ctx, "Freeform-Modus angefordert: Fehler " + e.javaClass.simpleName)
        }
        if (android.os.Build.VERSION.SDK_INT < 28) return false
        try {
            org.lsposed.hiddenapibypass.HiddenApiBypass.invoke(
                android.app.ActivityOptions::class.java, options, "setLaunchWindowingMode", 5
            )
            Logger.log(ctx, "Freeform-Modus angefordert (Umweg): ok")
            return true
        } catch (e: Throwable) {
            Logger.log(ctx, "Freeform-Modus angefordert (Umweg): Fehler " + e.javaClass.simpleName)
        }
        return false
    }

    /**
     * Zaehlt nur die Systemeinstellung. Das System-Feature allein sagt nichts darueber, ob
     * Fenster mit Koordinaten wirklich schweben (viele Handys melden es, nutzen es aber nicht).
     */
    fun isActive(ctx: Context): Boolean =
        Settings.Global.getInt(ctx.contentResolver, "enable_freeform_support", 0) == 1
}

// ---------------------------------------------------------------- Leer

class EmptyTile(ctx: Context) : Tile(ctx) {
    override val view: View = FrameLayout(ctx).apply {
        background = roundedBg(Colors.TILE, ctx.tileRadius())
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

class NaviTile(ctx: Context, prefs: Prefs) : Tile(ctx) {
    override val view: View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = gradientBg(0xFF1B3A4B.toInt(), 0xFF0F1D26.toInt(), ctx.tileRadius())

        val pkg = prefs.navPackage ?: NavApps.default(ctx)
        val icon = ImageView(ctx)
        if (pkg != null) {
            try {
                icon.setImageDrawable(ctx.packageManager.getApplicationIcon(pkg))
            } catch (e: Exception) {
                // Icon nicht verfuegbar
            }
        }
        addView(icon, LinearLayout.LayoutParams(ctx.dp(72), ctx.dp(72)))
        addView(ctx.label("Navigation", 22f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ctx.dp(12), 0, ctx.dp(4))
        })
        val hintText = when {
            pkg == null -> "Lange drücken: Navi-App wählen"
            !Freeform.isActive(ctx) -> "Freeform aus: Tippen öffnet die Navi im Vollbild"
            else -> "Tippen: Karte hier öffnen"
        }
        addView(
            ctx.label(hintText, 14f, Colors.ON_TILE_70).apply {
                gravity = Gravity.CENTER
                setPadding(ctx.dp(16), 0, ctx.dp(16), 0)
            }
        )
    }
}

// ---------------------------------------------------------------- Geschwindigkeit

class SpeedGauge(ctx: Context) : View(ctx) {
    var value: Float = 0f
        set(v) {
            field = v
            invalidate()
        }
    var maxValue: Float = 240f
    var needleColor: Int = 0xFF7BD81F.toInt()
    var numberText: String = "0"
        set(v) {
            field = v
            invalidate()
        }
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

    /** Niedrige Kachel: nur Zahl, Einheit und ein Balken statt der runden Skala. */
    private fun drawCompact(canvas: Canvas, w: Float, h: Float) {
        val pad = context.dp(12).toFloat()
        val barY = h - context.dp(10).toFloat()
        val barW = context.dp(5).toFloat()
        track.strokeWidth = barW
        track.color = Colors.WHITE_20
        arc.strokeWidth = barW
        arc.color = needleColor
        canvas.drawLine(pad, barY, w - pad, barY, track)
        val frac = (value / maxValue).coerceIn(0f, 1f)
        if (frac > 0.005f) canvas.drawLine(pad, barY, pad + (w - 2 * pad) * frac, barY, arc)

        numberPaint.color = Colors.TEXT
        numberPaint.textSize = h * 0.5f
        unitPaint.color = needleColor
        unitPaint.textSize = h * 0.2f
        val unit = unitText.uppercase()
        val nw = numberPaint.measureText(numberText)
        val uw = unitPaint.measureText(unit)
        val gap = context.dp(8).toFloat()
        val startX = (w - (nw + gap + uw)) / 2f
        numberPaint.textAlign = Paint.Align.LEFT
        unitPaint.textAlign = Paint.Align.LEFT
        val base = (barY - context.dp(10)).coerceAtLeast(h * 0.5f)
        canvas.drawText(numberText, startX, base, numberPaint)
        canvas.drawText(unit, startX + nw + gap, base, unitPaint)
        numberPaint.textAlign = Paint.Align.CENTER
        unitPaint.textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (h < context.dp(110)) {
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
        unitPaint.textSize = big * 0.115f
        canvas.drawText(unitText.uppercase(), cx, cy + big * 0.40f, unitPaint)
    }
}

class SpeedTile(ctx: Context) : Tile(ctx) {
    private val prefs = Prefs(ctx)
    private val mph = prefs.speedUnit == "mph"
    private val unitName = if (mph) "mph" else "km/h"
    private val gauge = SpeedGauge(ctx).apply {
        maxValue = prefs.speedMax.toFloat().coerceAtLeast(40f)
        needleColor = prefs.speedColor
        unitText = unitName
    }
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val ms = if (location.hasSpeed()) location.speed else 0f
            val v = ms * (if (mph) 2.23694f else 3.6f)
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
        background = roundedBg(Colors.TILE, ctx.tileRadius())
        addView(
            gauge,
            FrameLayout.LayoutParams(MATCH, MATCH).apply {
                setMargins(ctx.dp(4), ctx.dp(4), ctx.dp(4), ctx.dp(4))
            }
        )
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

// ---------------------------------------------------------------- Musik

class MediaTile(ctx: Context) : Tile(ctx) {
    private val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val listenerName = ComponentName(ctx, MediaListener::class.java)
    private var controller: MediaController? = null
    private val prefs = Prefs(ctx)

    // Das Bild wird immer ganz gezeigt; dahinter ein unscharfes, füllendes Abbild
    private val art = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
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
    // Lange Titel und Interpreten laufen als Lauftext durch
    private val title = ctx.label("Keine Wiedergabe", 20f, Color.WHITE, true).apply {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        isHorizontalFadingEdgeEnabled = true
        isSelected = true
    }
    private val artist = ctx.label("", 15f, Colors.ON_TILE_70).apply {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        isHorizontalFadingEdgeEnabled = true
        isSelected = true
    }
    private lateinit var imageBox: FrameLayout
    private lateinit var barBox: LinearLayout
    private var compact = false
    private var accessMissing = false
    private val prev = controlButton(android.R.drawable.ic_media_previous) {
        controller?.transportControls?.skipToPrevious()
    }
    private val play = controlButton(android.R.drawable.ic_media_play) { togglePlay() }
    private val next = controlButton(android.R.drawable.ic_media_next) {
        controller?.transportControls?.skipToNext()
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            render()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            render()
        }
    }

    private val sessionsChanged =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    private val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBg(0xFF18222B.toInt(), ctx.tileRadius())
        clipToOutline = true

        // Oben: Bild mit Titel; unten: eigene Leiste für die Tasten
        val image = FrameLayout(ctx).apply {
            addView(artBack, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(art, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(
                View(ctx).apply {
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                        intArrayOf(0xCC000000.toInt(), 0x00000000)
                    )
                },
                FrameLayout.LayoutParams(MATCH, MATCH)
            )
            val texts = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM
                setPadding(ctx.dp(20), ctx.dp(12), ctx.dp(20), ctx.dp(10))
                addView(title)
                addView(artist)
            }
            addView(texts, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        imageBox = image
        addView(image, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // Leiste und Tasten fast durchsichtig, damit sie zum Kachelhintergrund passen
            setBackgroundColor(0x33000000)
            setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(8), ctx.dp(8))
            addView(play)
            addView(prev)
            addView(next)
        }
        barBox = bar
        addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    override val view: View = root

    /** In niedrigen Kacheln stehen Text und Tasten nebeneinander. */
    override fun onResized(w: Int, h: Int) {
        val c = h < ctx.dp(110)
        if (c == compact) return
        compact = c
        root.orientation = if (c) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        imageBox.layoutParams =
            if (c) LinearLayout.LayoutParams(0, MATCH, 1f) else LinearLayout.LayoutParams(MATCH, 0, 1f)
        barBox.layoutParams =
            if (c) LinearLayout.LayoutParams(WRAP, MATCH) else LinearLayout.LayoutParams(MATCH, WRAP)
        barBox.setPadding(
            if (c) ctx.dp(4) else ctx.dp(14), if (c) ctx.dp(4) else ctx.dp(8),
            if (c) ctx.dp(4) else ctx.dp(8), if (c) ctx.dp(4) else ctx.dp(8)
        )
        for (b in listOf(play, prev, next)) {
            b.layoutParams = if (c) {
                LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)).apply { marginEnd = ctx.dp(4) }
            } else {
                LinearLayout.LayoutParams(0, ctx.dp(48), 1f).apply { marginEnd = ctx.dp(6) }
            }
        }
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, (if (c) 16f else 20f) * UiScale.f)
        artist.setTextSize(TypedValue.COMPLEX_UNIT_SP, (if (c) 12f else 15f) * UiScale.f)
    }

    private fun controlButton(res: Int, onClick: () -> Unit): ImageButton =
        ImageButton(ctx).apply {
            setImageResource(res)
            setColorFilter(Color.WHITE)
            background = roundedBg(0x14FFFFFF, ctx.dp(28).toFloat())
            setOnClickListener { onClick() }
            // Gleich breite Tasten, damit sie auch in schmalen Kacheln nicht abgeschnitten werden
            layoutParams = LinearLayout.LayoutParams(0, ctx.dp(48), 1f).apply {
                marginEnd = ctx.dp(6)
            }
        }

    private fun togglePlay() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) {
            c.transportControls.pause()
        } else {
            c.transportControls.play()
        }
    }

    private fun pick(list: List<MediaController>?) {
        controller?.unregisterCallback(callback)
        controller = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list?.firstOrNull()
        controller?.registerCallback(callback)
        controller?.packageName?.let { prefs.mediaPackage = it }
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
        val pkg = controller?.packageName ?: prefs.mediaPackage ?: return
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    private fun render() {
        val c = controller
        val md = c?.metadata
        if (c == null || md == null) {
            title.text = tr("Keine Wiedergabe")
            artist.text = if (accessMissing) tr("Tippen: Benachrichtigungszugriff erlauben") else ""
            art.setImageDrawable(null)
            artBack.setImageDrawable(null)
            play.setImageResource(android.R.drawable.ic_media_play)
            return
        }
        title.text = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "–"
        artist.text = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        val bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        art.setImageBitmap(bmp)
        artBack.setImageBitmap(bmp)
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        play.setImageResource(
            if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
    }

    override fun onStart() {
        val allowed = NotificationManagerCompat.getEnabledListenerPackages(ctx)
            .contains(ctx.packageName)
        accessMissing = !allowed
        if (!allowed) {
            render()
            return
        }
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
        controller?.unregisterCallback(callback)
        controller = null
    }
}
