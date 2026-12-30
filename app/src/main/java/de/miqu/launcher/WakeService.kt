package de.miqu.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock

/**
 * Erkennt das Aufwachen der HU aus dem Schlaf und holt dann den Launcher nach vorn, damit der Autostart läuft,
 * auch wenn gerade eine andere App (z. B. die Systemeinstellungen) vorne ist.
 * Läuft nur, solange "Autostart nach dem Schlafmodus" an ist und Apps in der Autostart-Liste stehen.
 */
class WakeService : Service() {
    companion object {
        private const val CHANNEL = "wake_watch"
        private const val ID = 8
        private const val TICK_MS = 3000L
        // So lange muss die HU aus gewesen sein, damit der Autostart läuft
        private const val MIN_SLEEP_MS = 5000L
        private const val MIN_OFF_MS = 5000L
        // Systemwert der HCT/Microntek-Firmware: 0 = per Taste ausgeschaltet, 1 = wieder an
        private const val HU_KEY = "hasStartApp"
        // Beim Einschalten holt die Firmware die zuletzt offene App zurück; erst danach den Launcher holen
        private const val HU_WAKE_DELAY_MS = 2500L

        /** Extra am Start des Launchers: die HU war aus, der Autostart soll laufen */
        const val EXTRA_WAKE = "de.miqu.launcher.WAKE"

        /** Dienst starten oder beenden, je nachdem ob der Autostart nach dem Schlaf gewünscht ist. */
        fun sync(ctx: Context) {
            val p = Prefs(ctx)
            val want = p.autostartWake && p.autostart.isNotEmpty() && p.setupDone
            HuInputMethodService.setEnabled(ctx, want)
            val i = Intent(ctx, WakeService::class.java)
            try {
                if (want) ctx.startForegroundService(i) else ctx.stopService(i)
            } catch (e: Exception) {
                Logger.log(ctx, "Aufwach-Dienst: " + e.javaClass.simpleName)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastSleep = 0L
    private var running = false
    // Seit wann der Bildschirm aus ist, 0 = er ist an. Startet der Dienst bei dunklem Bildschirm, zählt ab dem Start,
    // denn die HU beendet den Launcher beim Ausschalten und der Dienst startet dann neu
    private var offSince = 0L

    private fun sleepMs() = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()

    // Nur fürs Protokoll: Was macht die HU beim Ausschalten, wenn "Bildschirm aus" nicht ankommt?
    private var lastState = ""

    private fun logState(reason: String) {
        val power = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val displays = getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager
        val display = displays.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.state ?: 0
        val audio = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val sound = android.media.AudioManager.STREAM_MUSIC
        val state = "Anzeige=" + display + ", aktiv=" + (if (power.isInteractive) "ja" else "nein") +
            ", Lautstärke=" + audio.getStreamVolume(sound) + (if (audio.isStreamMute(sound)) " (stumm)" else "")
        if (state == lastState) return
        lastState = state
        Logger.log(this, "Aufwach-Dienst: " + reason + " " + state)
    }

    private val displayListener = object : android.hardware.display.DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == android.view.Display.DEFAULT_DISPLAY) logState("Anzeige geändert:")
        }
    }

    // Seit wann die Firmware "aus" meldet, 0 = an. Android selbst merkt bei der Taste der HU nichts davon
    private var huOffSince = 0L

    private fun huState(): String? = try {
        android.provider.Settings.System.getString(contentResolver, HU_KEY)
    } catch (e: Exception) {
        null
    }

    private fun onHuState() {
        val now = SystemClock.elapsedRealtime()
        when (huState()) {
            "0" -> if (huOffSince == 0L) {
                huOffSince = now
                Logger.log(this, "Aufwach-Dienst: HU ausgeschaltet (Firmware)")
            }
            "1" -> if (huOffSince > 0L) {
                val off = now - huOffSince
                huOffSince = 0L
                Logger.log(this, "Aufwach-Dienst: HU eingeschaltet (Firmware) nach " + off / 1000 + " s")
                if (off >= MIN_OFF_MS) handler.postDelayed({ wake() }, HU_WAKE_DELAY_MS)
            }
        }
    }

    // Geänderte Systemwerte: Vielleicht setzt die Firmware beim Ausschalten einen davon
    private val lastChange = HashMap<String, Long>()

    private val settingsObserver = object : android.database.ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: android.net.Uri?) {
            val key = uri?.lastPathSegment ?: return
            val table = uri.pathSegments.firstOrNull() ?: return
            if (table == "system" && key == HU_KEY) {
                onHuState()
                return
            }
            val now = SystemClock.elapsedRealtime()
            // Werte, die sich ständig ändern, höchstens alle 10 s
            if (now - (lastChange[key] ?: -10000L) < 10000L) return
            lastChange[key] = now
            // Nur kurze Zahlen mitschreiben, keine Texte
            val value = try {
                when (table) {
                    "system" -> android.provider.Settings.System.getString(contentResolver, key)
                    "global" -> android.provider.Settings.Global.getString(contentResolver, key)
                    else -> null
                }
            } catch (e: Exception) {
                null
            }
            val shown = if (value != null && value.length <= 6 && value.toIntOrNull() != null) "=" + value else ""
            Logger.log(this@WakeService, "Aufwach-Dienst: Systemwert " + table + "/" + key + shown)
        }
    }

    private var lastTick = 0L

    private val tick = object : Runnable {
        override fun run() {
            // Lücke im Takt: die HU hat den Dienst angehalten, ohne Tiefschlaf zu melden
            val now = SystemClock.elapsedRealtime()
            if (lastTick > 0L && now - lastTick > TICK_MS + 4000L) {
                Logger.log(this@WakeService, "Aufwach-Dienst: angehalten für " + (now - lastTick) / 1000 + " s")
            }
            lastTick = now
            logState("Zustand")
            check()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) {
                offSince = SystemClock.elapsedRealtime()
                Logger.log(c, "Aufwach-Dienst: Bildschirm aus")
                return
            }
            // Die HU meldet "Bildschirm an" auch mitten in der Fahrt, ohne dass er aus war
            val since = offSince
            offSince = 0L
            val off = if (since > 0L) SystemClock.elapsedRealtime() - since else 0L
            Logger.log(c, "Aufwach-Dienst: Bildschirm an" +
                (if (since > 0L) " nach höchstens " + off / 1000 + " s" else ", war nicht aus"))
            handler.postDelayed({
                // Tiefschlaf wird wie bisher erkannt, sonst zählt die Zeit mit dunklem Bildschirm
                if (!check() && off >= MIN_OFF_MS) wake()
            }, 1500L)
        }
    }

    private fun check(): Boolean {
        val s = sleepMs()
        val slept = s - lastSleep
        lastSleep = s
        if (slept > MIN_SLEEP_MS) {
            Logger.log(this, "Aufwach-Dienst: Schlaf " + slept / 1000 + " s erkannt")
            wake()
            return true
        }
        if (slept > 3000L) Logger.log(this, "Aufwach-Dienst: Schlaf " + slept / 1000 + " s gemessen")
        return false
    }

    private fun wake() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    .putExtra(EXTRA_WAKE, true)
            )
            Logger.log(this, "Aufwach-Dienst: Launcher nach vorn geholt")
        } catch (e: Exception) {
            Logger.log(this, "Aufwach-Dienst: Launcher nicht nach vorn (" + e.javaClass.simpleName + ")")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Autostart nach Schlaf"), NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle(tr("MiQu Car Launcher"))
            .setContentText(tr("Wartet auf das Aufwachen der HU"))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID, n)
        }
        if (!running) {
            running = true
            lastSleep = sleepMs()
            val power = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            offSince = if (power.isInteractive) 0L else SystemClock.elapsedRealtime()
            val f = IntentFilter(Intent.ACTION_SCREEN_ON)
            f.addAction(Intent.ACTION_SCREEN_OFF)
            Logger.log(this, "Aufwach-Dienst: gestartet")
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOn, f, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(screenOn, f)
            lastTick = 0L
            huOffSince = if (huState() == "0") SystemClock.elapsedRealtime() else 0L
            (getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager)
                .registerDisplayListener(displayListener, handler)
            contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, settingsObserver)
            contentResolver.registerContentObserver(android.provider.Settings.Global.CONTENT_URI, true, settingsObserver)
            handler.postDelayed(tick, TICK_MS)
            // Dienst nach einem Abbruch neu gestartet: Launcher holen, damit er den Autostart nachholt
            handler.postDelayed({
                if (AutostartState.interrupted(this) && !NavInfo.homeVisible) {
                    Logger.log(this, "Aufwach-Dienst: Autostart war abgebrochen, hole Launcher nach vorn")
                    try {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) {
                        Logger.log(this, "Aufwach-Dienst: Launcher nicht nach vorn (" + e.javaClass.simpleName + ")")
                    }
                }
            }, 2000L)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        try { unregisterReceiver(screenOn) } catch (e: Exception) { }
        (getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager)
            .unregisterDisplayListener(displayListener)
        contentResolver.unregisterContentObserver(settingsObserver)
        super.onDestroy()
    }
}
