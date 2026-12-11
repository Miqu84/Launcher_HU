package de.miqu.launcher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Schiebt das schwebende Fenster der Navi-App per Wischgeste an die Kachel und passt die Größe an.
 * Der Dienst liest nur, welche App in welchem Fenster läuft und wo dieses Fenster liegt.
 * Er braucht kein Root.
 */
class WindowPlacerService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: WindowPlacerService? = null
        private const val TOLERANCE = 24
        private const val MAX_ATTEMPTS = 6
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Logger.log(this, "Bedienungshilfe verbunden")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Keine Ereignisse nötig
    }

    /**
     * Zurück im schwebenden Navi-Fenster abfangen: sonst beendet es die Navi-App,
     * obwohl man im Launcher zurück tippt.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return false
        return try {
            val prefs = Prefs(this)
            if (!prefs.blockBack) return false
            val pkg = prefs.navPackage ?: NavApps.default(this) ?: return false
            if (rootInActiveWindow?.packageName?.toString() != pkg) return false
            val win = findWindow(pkg) ?: return false
            val r = Rect()
            win.getBoundsInScreen(r)
            val dm = resources.displayMetrics
            val fullscreen = r.width() >= dm.widthPixels - 8 && r.height() >= dm.heightPixels - dp(60)
            // Nur im schwebenden Fenster sperren, im Vollbild gilt Zurück normal
            !fullscreen
        } catch (e: Exception) {
            false
        }
    }

    override fun onInterrupt() {
        // Nichts zu unterbrechen
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        Logger.log(this, "Bedienungshilfe getrennt")
        return super.onUnbind(intent)
    }

    private fun near(a: Int, b: Int): Boolean = abs(a - b) < TOLERANCE

    private fun findWindow(pkg: String): AccessibilityWindowInfo? {
        for (w in windows) {
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = w.root ?: continue
            if (root.packageName?.toString() == pkg) return w
        }
        return null
    }

    /** Richtet das Fenster von [pkg] auf [target] aus, in mehreren Schritten mit Kontrolle. */
    fun placeWindow(pkg: String, target: Rect, attempt: Int = 0, onFullscreen: (() -> Unit)? = null) {
        if (attempt >= MAX_ATTEMPTS) {
            Logger.log(this, "Ausrichten aufgegeben nach $MAX_ATTEMPTS Versuchen")
            return
        }
        val win = findWindow(pkg)
        if (win == null) {
            Logger.log(this, "Fenster von $pkg nicht gefunden (Versuch $attempt)")
            handler.postDelayed({ placeWindow(pkg, target, attempt + 1, onFullscreen) }, 1200)
            return
        }

        val r = Rect()
        win.getBoundsInScreen(r)
        val dm = resources.displayMetrics
        val fullscreen = r.width() >= dm.widthPixels - 8 && r.height() >= dm.heightPixels - dp(60)
        Logger.log(
            this,
            "Fenster ${r.flattenToString()}, Ziel ${target.flattenToString()}, Vollbild=$fullscreen"
        )

        if (near(r.left, target.left) && near(r.top, target.top) &&
            near(r.right, target.right) && near(r.bottom, target.bottom)
        ) {
            Logger.log(this, "Fenster sitzt an der Zielposition")
            return
        }
        if (fullscreen) {
            Logger.log(this, "Fenster im Vollbild: kein Freeform, Verschieben nicht möglich")
            onFullscreen?.invoke()
            return
        }

        val next = { handler.postDelayed({ placeWindow(pkg, target, attempt + 1, onFullscreen) }, 600) }
        val sizeOk = near(r.width(), target.width()) && near(r.height(), target.height())
        if (!sizeOk) {
            // Größe: rechte untere Ecke ziehen
            // Die Greifzone zum Vergrößern liegt knapp AUSSERHALB des Fensters
            val x1 = (r.right + dp(3)).toFloat()
            val y1 = (r.bottom + dp(3)).toFloat()
            val x2 = x1 + (target.width() - r.width())
            val y2 = y1 + (target.height() - r.height())
            drag(x1, y1, x2, y2, "Größe") { next() }
        } else {
            // Position: Titelleiste ziehen
            val x1 = r.centerX().toFloat()
            val y1 = (r.top + dp(14)).toFloat()
            val x2 = x1 + (target.left - r.left)
            val y2 = y1 + (target.top - r.top)
            drag(x1, y1, x2, y2, "Position") { next() }
        }
    }

    private fun drag(x1: Float, y1: Float, x2: Float, y2: Float, what: String, done: () -> Unit) {
        val dm = resources.displayMetrics
        val maxX = dm.widthPixels - 1f
        val maxY = dm.heightPixels - 1f
        val path = Path()
        path.moveTo(x1.coerceIn(1f, maxX), y1.coerceIn(1f, maxY))
        path.lineTo(x2.coerceIn(1f, maxX), y2.coerceIn(1f, maxY))
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 600))
            .build()
        val sent = dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Logger.log(this@WindowPlacerService, "Geste $what: fertig")
                    done()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Logger.log(this@WindowPlacerService, "Geste $what: abgebrochen")
                }
            },
            null
        )
        Logger.log(
            this,
            "Geste $what von (${x1.roundToInt()},${y1.roundToInt()}) nach " +
                "(${x2.roundToInt()},${y2.roundToInt()}): " + if (sent) "gesendet" else "abgelehnt"
        )
    }
}
