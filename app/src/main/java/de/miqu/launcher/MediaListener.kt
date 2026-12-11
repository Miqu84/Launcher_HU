package de.miqu.launcher

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView

/** Der aktuelle Hinweis aus der Benachrichtigung von Google Maps oder Waze. */
object NavInfo {
    data class Info(val pkg: String, val title: String, val text: String, val sub: String, val icon: Bitmap?)

    val PACKAGES = setOf("com.google.android.apps.maps", "com.waze")

    var current: Info? = null
        private set
    private val listeners = mutableListOf<(Info?) -> Unit>()

    fun add(l: (Info?) -> Unit) {
        listeners.add(l)
    }

    fun remove(l: (Info?) -> Unit) {
        listeners.remove(l)
    }

    fun set(info: Info?) {
        current = info
        for (l in listeners.toList()) l(info)
    }
}

/**
 * Benachrichtigungszugriff. Dient zwei Dingen: Android erlaubt damit den Zugriff auf aktive
 * Medien-Sitzungen (Musik-Kachel), und der aktuelle Navi-Hinweis (Abbiegen, Ziel erreicht)
 * wird aus der Benachrichtigung von Google Maps oder Waze gelesen und unten in der Karte gezeigt.
 */
class MediaListener : NotificationListenerService() {
    private var lastSig = ""
    private var lastLog = 0L

    override fun onListenerConnected() {
        refresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null && sbn.packageName in NavInfo.PACKAGES) refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && sbn.packageName in NavInfo.PACKAGES) refresh()
    }

    private fun refresh() {
        try {
            val all = try {
                activeNotifications?.toList() ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
            val navs = all.filter { it.packageName in NavInfo.PACKAGES && it.isOngoing }
            val wanted = Prefs(this).navPackage
            val pick = navs.firstOrNull { it.packageName == wanted } ?: navs.firstOrNull()
            val info = pick?.let { parse(it) }
            NavInfo.set(info)
        } catch (e: Exception) {
            Logger.log(this, "Navi-Hinweis: Fehler " + e.javaClass.simpleName)
        }
    }

    private fun parse(sbn: StatusBarNotification): NavInfo.Info? {
        val n = sbn.notification
        val ex = n.extras
        var title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        var text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().trim()
        var sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()
        var fromViews = ""
        if (title.isEmpty() && text.isEmpty()) {
            // Manche Versionen zeichnen den Hinweis in einer eigenen Ansicht
            val parts = remoteTexts(n)
            fromViews = parts.joinToString(" | ")
            title = parts.getOrNull(0).orEmpty()
            text = parts.getOrNull(1).orEmpty()
            if (sub.isEmpty()) sub = parts.drop(2).joinToString(" · ")
        }
        // Zur Fehlersuche: Inhalt ins Protokoll, aber nicht jede Sekunde
        val sig = sbn.packageName + title + text + sub
        val now = System.currentTimeMillis()
        if (sig != lastSig && now - lastLog > 3000L) {
            lastSig = sig
            lastLog = now
            Logger.log(
                this,
                "Navi-Hinweis ${sbn.packageName}: titel=\"$title\" text=\"$text\" sub=\"$sub\"" +
                    (if (fromViews.isNotEmpty()) " ansicht=\"$fromViews\"" else "") +
                    " felder=" + ex.keySet().joinToString(",")
            )
        }
        if (title.isEmpty() && text.isEmpty()) return null
        return NavInfo.Info(sbn.packageName, title, text, sub, iconBitmap(n))
    }

    private fun iconBitmap(n: Notification): Bitmap? {
        try {
            val d = n.getLargeIcon()?.loadDrawable(this) ?: return null
            val w = d.intrinsicWidth.coerceIn(1, 256)
            val h = d.intrinsicHeight.coerceIn(1, 256)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, w, h)
            d.draw(Canvas(bmp))
            return bmp
        } catch (e: Exception) {
            return null
        }
    }

    @Suppress("DEPRECATION")
    private fun remoteTexts(n: Notification): List<String> {
        val rv = n.bigContentView ?: n.contentView ?: return emptyList()
        return try {
            val root = rv.apply(applicationContext, FrameLayout(this))
            val out = ArrayList<String>()
            collect(root, out)
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun collect(v: View, out: MutableList<String>) {
        if (v is TextView) {
            val t = v.text?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) out.add(t)
        }
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) collect(v.getChildAt(i), out)
        }
    }
}
