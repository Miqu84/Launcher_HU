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
    open fun onTap() {}

    protected fun radius(): Float = ctx.dp(28).toFloat()
}

object Freeform {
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
        background = roundedBg(Colors.TILE, ctx.dp(28).toFloat())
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
        background = gradientBg(0xFF1B3A4B.toInt(), 0xFF0F1D26.toInt(), ctx.dp(28).toFloat())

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
        addView(ctx.label("Navigation", 22f, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ctx.dp(12), 0, ctx.dp(4))
        })
        val hintText = when {
            pkg == null -> "Lange drücken: Navi-App wählen"
            !Freeform.isActive(ctx) -> "Freeform aus: Tippen öffnet die Navi im Vollbild"
            else -> "Tippen: Karte hier öffnen"
        }
        addView(
            ctx.label(hintText, 14f, Colors.WHITE_70).apply {
                gravity = Gravity.CENTER
                setPadding(ctx.dp(16), 0, ctx.dp(16), 0)
            }
        )
    }
}

// ---------------------------------------------------------------- Uhr

class ClockTile(ctx: Context) : Tile(ctx) {
    override val view: View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = gradientBg(0xFF7B4DFF.toInt(), 0xFF4A2BC2.toInt(), ctx.dp(28).toFloat())
        setPadding(ctx.dp(16), ctx.dp(16), ctx.dp(16), ctx.dp(16))

        addView(android.widget.TextClock(ctx).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            gravity = Gravity.CENTER
            maxLines = 1
            // Schrift passt sich der Kachelbreite an, damit die Uhrzeit nie abgeschnitten wird
            setAutoSizeTextTypeUniformWithConfiguration(24, 56, 2, TypedValue.COMPLEX_UNIT_SP)
        })
        addView(android.widget.TextClock(ctx).apply {
            format24Hour = "EEEE, d. MMMM"
            format12Hour = "EEEE, d. MMMM"
            setTextColor(Colors.WHITE_70)
            gravity = Gravity.CENTER
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(11, 18, 1, TypedValue.COMPLEX_UNIT_SP)
        })
    }
}

// ---------------------------------------------------------------- Geschwindigkeit

class SpeedGauge(ctx: Context) : View(ctx) {
    var value: Float = 0f
        set(v) {
            field = v
            invalidate()
        }
    private val maxValue = 200f

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Colors.WHITE_20
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Colors.TEAL
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val stroke = context.dp(10).toFloat()
        track.strokeWidth = stroke
        arc.strokeWidth = stroke
        val size = minOf(w, h) - stroke
        val rect = RectF((w - size) / 2f, (h - size) / 2f, (w + size) / 2f, (h + size) / 2f)
        canvas.drawArc(rect, 135f, 270f, false, track)
        canvas.drawArc(rect, 135f, 270f * (value / maxValue).coerceIn(0f, 1f), false, arc)
    }
}

class SpeedTile(ctx: Context) : Tile(ctx) {
    private val gauge = SpeedGauge(ctx)
    private val number = ctx.label("0", 44f, bold = true).apply { gravity = Gravity.CENTER }
    private val unit = ctx.label("km/h", 16f, Colors.WHITE_70).apply { gravity = Gravity.CENTER }
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val kmh = if (location.hasSpeed()) location.speed * 3.6f else 0f
            gauge.value = kmh
            number.text = kmh.roundToInt().toString()
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        }
    }

    override val view: View = FrameLayout(ctx).apply {
        background = roundedBg(Colors.TILE, ctx.dp(28).toFloat())
        addView(
            gauge,
            FrameLayout.LayoutParams(MATCH, MATCH).apply {
                setMargins(ctx.dp(16), ctx.dp(16), ctx.dp(16), ctx.dp(16))
            }
        )
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(number)
            addView(unit)
        }
        addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    @SuppressLint("MissingPermission")
    override fun onStart() {
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            unit.text = "GPS-Recht fehlt"
            return
        }
        unit.text = "km/h"
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        } catch (e: Exception) {
            unit.text = "Kein GPS"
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

// ---------------------------------------------------------------- Wetter

class WeatherTile(ctx: Context) : Tile(ctx) {
    private val temp = ctx.label("–", 40f, bold = true)
    private val desc = ctx.label("Lade…", 18f)
    private val hours = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val handler = Handler(Looper.getMainLooper())

    private val task = object : Runnable {
        override fun run() {
            load()
            handler.postDelayed(this, 30 * 60 * 1000L)
        }
    }

    override val view: View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = gradientBg(0xFF3B8BEB.toInt(), 0xFF1E4FB5.toInt(), ctx.dp(28).toFloat())
        setPadding(ctx.dp(20), ctx.dp(16), ctx.dp(20), ctx.dp(16))
        addView(temp)
        addView(desc)
        addView(hours, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ctx.dp(14) })
    }

    override fun onStart() {
        handler.removeCallbacks(task)
        handler.post(task)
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
            desc.text = "Kein Standort"
            return
        }
        val lat = loc.latitude
        val lon = loc.longitude
        thread {
            try {
                val url = URL(
                    String.format(
                        Locale.US,
                        "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
                        lat, lon
                    )
                )
                val con = url.openConnection() as HttpURLConnection
                con.setRequestProperty("User-Agent", "MiQuLauncher/0.1 github.com/Miqu84/Launcher_Hu")
                con.connectTimeout = 10000
                con.readTimeout = 10000
                val body = con.inputStream.bufferedReader().use { it.readText() }
                con.disconnect()

                val series = JSONObject(body).getJSONObject("properties").getJSONArray("timeseries")
                val first = series.getJSONObject(0).getJSONObject("data")
                val now = first.getJSONObject("instant").getJSONObject("details")
                    .getDouble("air_temperature")
                val symbol = first.optJSONObject("next_1_hours")
                    ?.optJSONObject("summary")
                    ?.optString("symbol_code") ?: ""

                val rows = ArrayList<Pair<String, Double>>()
                for (i in 1..3) {
                    if (i >= series.length()) break
                    val e = series.getJSONObject(i)
                    val t = e.getJSONObject("data").getJSONObject("instant")
                        .getJSONObject("details").getDouble("air_temperature")
                    rows.add(Pair(e.getString("time"), t))
                }
                handler.post { show(now, symbol, rows) }
            } catch (e: Exception) {
                handler.post { desc.text = "Wetter offline" }
            }
        }
    }

    private fun show(now: Double, symbol: String, rows: List<Pair<String, Double>>) {
        temp.text = "${now.roundToInt()}°"
        desc.text = describe(symbol)
        hours.removeAllViews()
        for ((time, t) in rows) {
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(ctx.label(formatHour(time), 13f, Colors.WHITE_70))
                addView(ctx.label("${t.roundToInt()}°", 16f, bold = true))
            }
            hours.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
    }

    private fun formatHour(iso: String): String {
        try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            parser.timeZone = TimeZone.getTimeZone("UTC")
            val date = parser.parse(iso) ?: return iso
            return SimpleDateFormat("HH:mm", Locale.GERMANY).format(date)
        } catch (e: Exception) {
            return iso
        }
    }

    private fun describe(symbol: String): String = when {
        symbol.isEmpty() -> ""
        symbol.startsWith("clearsky") -> "Klar"
        symbol.startsWith("fair") -> "Heiter"
        symbol.startsWith("partlycloudy") -> "Teils bewölkt"
        symbol.startsWith("cloudy") -> "Bewölkt"
        symbol.contains("thunder") -> "Gewitter"
        symbol.contains("sleet") -> "Schneeregen"
        symbol.contains("snow") -> "Schnee"
        symbol.contains("rain") -> "Regen"
        symbol.startsWith("fog") -> "Nebel"
        else -> symbol
    }
}

// ---------------------------------------------------------------- Musik

class MediaTile(ctx: Context) : Tile(ctx) {
    private val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val listenerName = ComponentName(ctx, MediaListener::class.java)
    private var controller: MediaController? = null
    private val prefs = Prefs(ctx)

    private val art = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        alpha = 0.55f
    }
    private val title = ctx.label("Keine Wiedergabe", 20f, bold = true).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val artist = ctx.label("", 15f, Colors.WHITE_70).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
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

    override val view: View = FrameLayout(ctx).apply {
        background = roundedBg(Colors.TILE, ctx.dp(28).toFloat())
        clipToOutline = true
        addView(art, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(View(ctx).apply { setBackgroundColor(0x99000000.toInt()) },
            FrameLayout.LayoutParams(MATCH, MATCH))

        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(ctx.dp(20), ctx.dp(16), ctx.dp(20), ctx.dp(16))
            addView(title)
            addView(artist)
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, ctx.dp(12), 0, 0)
                addView(play)
                addView(prev)
                addView(next)
            })
        }
        addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun controlButton(res: Int, onClick: () -> Unit): ImageButton =
        ImageButton(ctx).apply {
            setImageResource(res)
            setColorFilter(Color.WHITE)
            background = roundedBg(Colors.WHITE_20, ctx.dp(28).toFloat())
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
            title.text = "Keine Wiedergabe"
            artist.text = if (accessMissing) "Tippen: Benachrichtigungszugriff erlauben" else ""
            art.setImageDrawable(null)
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
