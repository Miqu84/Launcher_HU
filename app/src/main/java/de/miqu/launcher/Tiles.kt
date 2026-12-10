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

    protected fun radius(): Float = ctx.tileRadius()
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
        val stroke = context.dp(12).toFloat()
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
    private val number = ctx.label("0", 52f, bold = true).apply { gravity = Gravity.CENTER }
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
        background = roundedBg(Colors.TILE, ctx.tileRadius())
        addView(
            gauge,
            FrameLayout.LayoutParams(MATCH, MATCH).apply {
                setMargins(ctx.dp(4), ctx.dp(4), ctx.dp(4), ctx.dp(4))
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
            unit.text = tr("GPS-Recht fehlt")
            return
        }
        unit.text = "km/h"
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        } catch (e: Exception) {
            unit.text = tr("Kein GPS")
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

    private val art = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        alpha = 0.55f
    }
    private val title = ctx.label("Keine Wiedergabe", 20f, Color.WHITE, true).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val artist = ctx.label("", 15f, Colors.ON_TILE_70).apply {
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
        background = roundedBg(0xFF18222B.toInt(), ctx.tileRadius())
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
            title.text = tr("Keine Wiedergabe")
            artist.text = if (accessMissing) tr("Tippen: Benachrichtigungszugriff erlauben") else ""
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
