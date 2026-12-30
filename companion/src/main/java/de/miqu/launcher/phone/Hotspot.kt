package de.miqu.launcher.phone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Einstellungen, Zustand und Verlauf der Hotspot-Automatik */
object Hotspot {
    fun prefs(ctx: Context) = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    /** Die letzten Schritte, damit man in der App sieht, woran es hängt */
    fun log(ctx: Context, s: String) {
        val line = SimpleDateFormat("dd.MM. HH:mm:ss", Locale.GERMANY).format(Date()) + "  " + s
        val old = prefs(ctx).getString("hs_log", "").orEmpty().lines().filter { it.isNotEmpty() }
        prefs(ctx).edit().putString("hs_log", (listOf(line) + old).take(12).joinToString("\n")).apply()
    }

    /** null = lässt sich auf diesem Handy nicht abfragen */
    fun isOn(ctx: Context): Boolean? = try {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        WifiManager::class.java.getMethod("isWifiApEnabled").invoke(wm) as Boolean
    } catch (e: Exception) {
        null
    }

    fun serviceEnabled(ctx: Context): Boolean {
        val s = android.provider.Settings.Secure.getString(ctx.contentResolver, "enabled_accessibility_services")
            ?: return false
        return s.split(':').any { it.startsWith(ctx.packageName + "/") }
    }
}

/** Bekommt von Android gemeldet, wenn sich ein Bluetooth-Gerät verbindet oder trennt */
class BtReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val on = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val p = Hotspot.prefs(ctx)
        if (!p.getBoolean("hs_auto", false)) return
        @Suppress("DEPRECATION")
        val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
        if (dev.address != p.getString("hs_dev", "")) return
        Hotspot.log(ctx, if (on) "Auto verbunden" else "Auto getrennt")
        if (!on && !p.getBoolean("hs_off", true)) {
            // Ein noch wartendes Einschalten verwerfen
            HotspotService.cancel()
            return
        }
        if (!Hotspot.serviceEnabled(ctx)) {
            Hotspot.log(ctx, "Bedienungshilfe ist aus, nichts getan")
            return
        }
        HotspotService.request(ctx, on, if (on) 1000L else 30000L)
    }
}

/** Bedienungshilfe: tippt in den Schnelleinstellungen auf die Hotspot-Kachel */
class HotspotService : AccessibilityService() {

    companion object {
        @Volatile private var instance: HotspotService? = null
        /** Auftrag, der wartet, bis Android den Dienst gestartet hat */
        @Volatile private var pending: Pair<Boolean, Long>? = null

        fun request(ctx: Context, on: Boolean, delay: Long) {
            val s = instance
            if (s != null) s.schedule(on, delay) else {
                pending = on to delay
                Hotspot.log(ctx, "Warte auf die Bedienungshilfe")
            }
        }

        fun cancel() {
            pending = null
            instance?.stop()
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null
    private var screen: PowerManager.WakeLock? = null

    override fun onServiceConnected() {
        instance = this
        pending?.let { schedule(it.first, it.second) }
        pending = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stop()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    private fun stop() {
        handler.removeCallbacksAndMessages(null)
        release()
    }

    private fun release() {
        try { wake?.takeIf { it.isHeld }?.release() } catch (e: Exception) { }
        try { screen?.takeIf { it.isHeld }?.release() } catch (e: Exception) { }
        wake = null
        screen = null
    }

    /** Ein neuer Auftrag ersetzt den alten, ein kurzer Abbruch der Verbindung schaltet so nichts ab */
    private fun schedule(on: Boolean, delay: Long) {
        stop()
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        // Damit die Wartezeit auch bei ausgeschaltetem Bildschirm eingehalten wird
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "miqu:hotspot").apply { acquire(delay + 20000) }
        handler.postDelayed({ start(on) }, delay)
    }

    private fun start(on: Boolean) {
        if (Hotspot.isOn(this) == on) {
            Hotspot.log(this, "Hotspot ist schon " + if (on) "an" else "aus")
            release()
            return
        }
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val locked = (getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked
        Hotspot.log(this, "Schalte " + (if (on) "ein" else "aus") + ", Bildschirm " +
            (if (pm.isInteractive) "an" else "aus") + if (locked) ", gesperrt" else ", entsperrt")
        if (!pm.isInteractive) {
            @Suppress("DEPRECATION")
            screen = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "miqu:hotspotscreen"
            ).apply { acquire(12000) }
        }
        handler.postDelayed({
            performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            handler.postDelayed({ search(on, 0) }, 1200)
        }, 600)
    }

    private fun search(on: Boolean, tries: Int) {
        val word = Hotspot.prefs(this).getString("hs_word", "Hotspot").orEmpty().ifBlank { "Hotspot" }
        val roots = windows.mapNotNull { it.root }.filter { it.packageName?.contains("systemui") == true }
        val tile = roots.firstNotNullOfOrNull { find(it, word) }
        if (tile != null) {
            val state = Hotspot.isOn(this)
            // Ist der Zustand nicht abfragbar, den der Kachel nehmen
            if (state == null && tile.isCheckable && tile.isChecked == on) {
                Hotspot.log(this, "Kachel ist schon richtig")
                close()
                return
            }
            tap(tile)
            handler.postDelayed({
                val now = Hotspot.isOn(this)
                Hotspot.log(this, when (now) {
                    on -> "Erfolg: Hotspot ist " + if (on) "an" else "aus"
                    null -> "Kachel angetippt (Zustand nicht abfragbar)"
                    else -> "Kachel angetippt, Hotspot hat sich nicht geändert"
                })
                close()
            }, 3000)
            return
        }
        if (tries < 3) {
            // Kachel liegt vielleicht auf der nächsten Seite
            roots.firstNotNullOfOrNull { scrollable(it) }
                ?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            handler.postDelayed({ search(on, tries + 1) }, 800)
            return
        }
        Hotspot.log(this, "Keine Kachel mit „$word“ gefunden")
        close()
    }

    private fun find(n: AccessibilityNodeInfo, word: String): AccessibilityNodeInfo? {
        val hit = n.isVisibleToUser && (n.text?.contains(word, true) == true ||
            n.contentDescription?.contains(word, true) == true)
        if (hit) return n
        for (i in 0 until n.childCount) {
            val r = n.getChild(i)?.let { find(it, word) }
            if (r != null) return r
        }
        return null
    }

    private fun scrollable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isScrollable) return n
        for (i in 0 until n.childCount) {
            val r = n.getChild(i)?.let { scrollable(it) }
            if (r != null) return r
        }
        return null
    }

    private fun tap(n: AccessibilityNodeInfo) {
        var c: AccessibilityNodeInfo? = n
        var up = 0
        while (c != null && up < 4) {
            if (c.isClickable && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            c = c.parent
            up++
        }
        val r = Rect()
        n.getBoundsInScreen(r)
        val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        dispatchGesture(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build(),
            null, null
        )
    }

    /** Schnelleinstellungen schließen und nachsehen, ob es geklappt hat: Manche Handys ignorieren einzelne Befehle */
    private fun close() {
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        else performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({ checkClosed(0) }, 800)
    }

    private fun checkClosed(step: Int) {
        // Der Sperrbildschirm ist selbst ein Fenster der Systemoberfläche: nur einmal "Zurück", nicht prüfen
        if ((getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            release()
            return
        }
        if (!shadeOpen()) {
            release()
            return
        }
        if (step >= 3) {
            Hotspot.log(this, "Schnelleinstellungen ließen sich nicht schließen")
            release()
            return
        }
        // Erst zweimal "Zurück" (Schnelleinstellungen haben oft zwei Stufen), zuletzt "Home"
        performGlobalAction(if (step < 2) GLOBAL_ACTION_BACK else GLOBAL_ACTION_HOME)
        handler.postDelayed({ checkClosed(step + 1) }, 800)
    }

    /** Offen, solange ein Fenster der Systemoberfläche mehr als den halben Bildschirm bedeckt */
    private fun shadeOpen(): Boolean {
        val half = resources.displayMetrics.heightPixels / 2
        val r = Rect()
        return windows.any { w ->
            w.getBoundsInScreen(r)
            r.height() > half && w.root?.packageName?.contains("systemui") == true
        }
    }
}
