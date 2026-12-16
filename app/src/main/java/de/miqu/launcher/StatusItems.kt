package de.miqu.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import java.util.Calendar

/** Elemente, die in der Status-Kachel angezeigt werden können (bis zu fünf, frei gewählt). */
object StatusItems {
    const val MAX = 5

    /** Kennung und Beschriftung */
    val all = listOf(
        "speed" to "Geschwindigkeit",
        "wifi" to "WLAN / Internet",
        "bright" to "Helligkeit",
        "bt" to "Bluetooth",
        "sats" to "Satelliten",
        "alt" to "Höhe",
        "drive" to "Fahrzeit (heute)",
        "clock" to "Uhrzeit",
        "weather" to "Wetter",
        "apps" to "Apps",
        "phone" to "Telefon",
        "mic" to "Sprachbefehl",
        "settings" to "Einstellungen"
    )

    fun label(id: String): String = all.firstOrNull { it.first == id }?.second ?: "Leer"
}

/** Höhe und Zahl der Satelliten aus dem GPS, solange die Status-Kachel sie anzeigt. */
class GpsWatcher(private val ctx: Context, private val onChange: () -> Unit) {
    /** Sichtbare Satelliten (-1 = noch keine Angabe) */
    var sats = -1
        private set
    var altitude: Double? = null
        private set

    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private val locListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            altitude = when {
                Build.VERSION.SDK_INT >= 34 && location.hasMslAltitude() -> location.mslAltitudeMeters
                location.hasAltitude() -> location.altitude
                else -> null
            }
            onChange()
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        }
    }

    private val gnss = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            sats = status.satelliteCount
            onChange()
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun start() {
        if (running) return
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, locListener, Looper.getMainLooper())
            lm.registerGnssStatusCallback(gnss, handler)
            running = true
        } catch (e: Exception) {
            Logger.log(ctx, "GPS-Anzeige: " + e.javaClass.simpleName)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        try {
            lm.removeUpdates(locListener)
            lm.unregisterGnssStatusCallback(gnss)
        } catch (e: Exception) {
        }
    }
}

/** Fahrzeit des heutigen Tages. Um Mitternacht beginnt sie wieder bei null. */
object DriveTime {
    private const val FILE = "drive_time"

    private fun today(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    }

    fun ms(ctx: Context): Long {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return if (p.getInt("day", 0) == today()) p.getLong("ms", 0L) else 0L
    }

    fun add(ctx: Context, deltaMs: Long) {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        p.edit().putInt("day", today()).putLong("ms", ms(ctx) + deltaMs).apply()
    }

    /** "45 min" oder "1:23 h" */
    fun format(ms: Long): String {
        val min = ms / 60000
        return if (min < 60) "$min min" else "%d:%02d h".format(min / 60, min % 60)
    }
}

/**
 * Zählt die Fahrzeit auch dann, wenn eine andere App (z. B. Maps) vorne ist.
 * Läuft nur, solange "Fahrzeit" in der Status-Kachel gewählt ist.
 */
class DriveService : Service() {
    companion object {
        private const val CHANNEL = "drive_time"
        private const val ID = 7

        /** Dienst starten oder beenden, je nachdem ob "Fahrzeit" gewählt ist. */
        fun sync(ctx: Context) {
            val want = Prefs(ctx).statusItems().contains("drive") &&
                ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val i = Intent(ctx, DriveService::class.java)
            try {
                if (want) ctx.startForegroundService(i) else ctx.stopService(i)
            } catch (e: Exception) {
                Logger.log(ctx, "Fahrzeit-Dienst: " + e.javaClass.simpleName)
            }
        }
    }

    private var lastFix = 0L
    private var lastSaved = 0L
    private var pending = 0L

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val now = location.elapsedRealtimeNanos / 1_000_000L
            val moving = location.hasSpeed() && location.speed >= 1.4f
            val dt = now - lastFix
            if (lastFix != 0L && moving && dt in 1..10_000) pending += dt
            lastFix = now
            if (pending > 0 && now - lastSaved > 5_000L) {
                DriveTime.add(this@DriveService, pending)
                pending = 0
                lastSaved = now
            }
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Fahrzeit"), NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(tr("MiQu Car Launcher"))
            .setContentText(tr("Fahrzeit wird erfasst"))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(ID, n)
        }
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.removeUpdates(listener)
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        } catch (e: Exception) {
            Logger.log(this, "Fahrzeit-Dienst: " + e.javaClass.simpleName)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (pending > 0) DriveTime.add(this, pending)
        try {
            (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(listener)
        } catch (e: Exception) {
        }
        super.onDestroy()
    }
}
