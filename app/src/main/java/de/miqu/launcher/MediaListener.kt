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
    data class Info(
        val pkg: String,
        val title: String,
        val text: String,
        val sub: String,
        val icon: Bitmap?,
        /** Restliche Strecke zum Ziel, z. B. "5,2 km" (leer, wenn nicht erkannt) */
        val dist: String = "",
        /** Restliche Fahrzeit, z. B. "12 min" (leer, wenn nicht erkannt) */
        val dur: String = ""
    )

    /**
     * Navi-Apps, deren laufende Benachrichtigung gelesen wird. Waze fehlt absichtlich: Es schickt nur
     * den Dauerhinweis "Läuft", ohne Navi-Daten. Zusätzlich zählt jede laufende Benachrichtigung
     * mit der Kategorie "Navigation" (siehe [isNav]).
     */
    val PACKAGES = setOf(
        "com.google.android.apps.maps",
        "com.here.app.maps",
        "com.generalmagic.magicearth",
        "ru.yandex.yandexmaps",
        "ru.yandex.yandexnavi",
        "com.tomtom.gplay.navapp",
        "com.tomtom.go",
        "net.osmand",
        "net.osmand.plus",
        "com.sygic.aura"
    )

    fun isNav(sbn: android.service.notification.StatusBarNotification): Boolean {
        if (sbn.packageName == "com.waze") return false
        return sbn.packageName in PACKAGES ||
            sbn.notification.category == android.app.Notification.CATEGORY_NAVIGATION
    }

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
    companion object {
        /** Restliche Strecke: nur km oder mi (kurze Meterangaben sind meist der nächste Abbiegepunkt) */
        private val DIST_KM = Regex("""\d+(?:[.,]\d+)?\s?(?:km|mi)\b""")

        /** Ankunftszeit, z. B. "Ankunft um 02:04" */
        private val ARRIVAL = Regex(
            """(?:ankunft|arrival|arrive|eta|llegada)\D{0,12}(\d{1,2})[:.](\d{2})""",
            RegexOption.IGNORE_CASE
        )

        /** Restliche Zeit, z. B. "12 min", "1 Std. 5 Min." */
        private val DUR = Regex(
            """(?:\d+\s?(?:h|Std\.?|Stunden?)\s*)?\d+\s?(?:min|Min\.?)""",
            RegexOption.IGNORE_CASE
        )
    }

    private var lastSig = ""
    private var lastLog = 0L

    override fun onListenerConnected() {
        try {
            val n = activeNotifications?.size ?: -1
            Logger.log(this, "Benachrichtigungsdienst verbunden, aktive Hinweise: $n")
            activeNotifications?.forEach { diag(it) }
        } catch (e: Exception) {
            Logger.log(this, "Benachrichtigungsdienst verbunden (Lesen fehlgeschlagen)")
        }
        refresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        diag(sbn)
        if (NavInfo.isNav(sbn)) {
            refresh()
        } else if (sbn.packageName == "com.waze") {
            // Waze zeigt nichts in der Leiste, wird aber zur Fehlersuche protokolliert
            // (z. B. Sperrbildschirm-Navigation)
            try {
                parse(sbn)
            } catch (e: Exception) {
                // ignorieren
            }
        }
    }

    private val diagSeen = HashMap<String, Long>()

    /**
     * Fehlersuche für weitere Navi-Apps: Jede Benachrichtigung einer anderen App (laufend oder nicht) wird mit
     * Paketname, Kategorie und Flags protokolliert (höchstens alle 30 s je App). Texte nur bei Navi-Apps.
     */
    private fun diag(sbn: StatusBarNotification) {
        try {
            val pkg = sbn.packageName
            if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return
            val n = sbn.notification
            val now = System.currentTimeMillis()
            if (now - (diagSeen[pkg] ?: 0L) < 30000L) return
            diagSeen[pkg] = now
            val navLike = NavInfo.isNav(sbn)
            val t = if (navLike) {
                val ex = n.extras
                " titel=\"" + ex.getCharSequence(Notification.EXTRA_TITLE) + "\" text=\"" +
                    ex.getCharSequence(Notification.EXTRA_TEXT) + "\" sub=\"" +
                    ex.getCharSequence(Notification.EXTRA_SUB_TEXT) + "\""
            } else ""
            Logger.log(
                this,
                "Dauerhinweis $pkg: kategorie=${n.category} laufend=${sbn.isOngoing}$t"
            )
        } catch (e: Exception) {
            // ignorieren
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && NavInfo.isNav(sbn)) refresh()
    }

    private fun refresh() {
        try {
            val all = try {
                activeNotifications?.toList() ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
            val navs = all.filter { NavInfo.isNav(it) && it.isOngoing }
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

        // Alle Texte der Benachrichtigung einsammeln (Felder und eigene Ansichten), um Strecke und Zeit zu finden
        val all = LinkedHashSet<String>()
        for (k in ex.keySet()) {
            when (val v = ex.get(k)) {
                is CharSequence -> v.toString().trim().let { if (it.isNotEmpty()) all.add(it) }
                is Array<*> -> for (e in v) if (e is CharSequence) e.toString().trim().let { if (it.isNotEmpty()) all.add(it) }
            }
        }
        val views = remoteTexts(n)
        all.addAll(views)

        if (title.isEmpty() && text.isEmpty()) {
            // Manche Versionen zeichnen den Hinweis nur in einer eigenen Ansicht
            title = views.getOrNull(0).orEmpty()
            text = views.getOrNull(1).orEmpty()
            if (sub.isEmpty()) sub = views.drop(2).joinToString(" · ")
        }

        // Restliche Strecke und Zeit: nur aus Texten, die nicht der Abbiege-Hinweis selbst sind
        var dist = ""
        var dur = ""
        for (t in all) {
            if (t == title) continue
            val dm = DUR.find(t)
            val km = DIST_KM.find(t)
            if (dm != null && dur.isEmpty()) dur = dm.value.trim()
            if (km != null && dist.isEmpty()) dist = km.value.trim()
        }

        // Stehen Zeit und Strecke schon im Untertext ("10 min · 7,7 km · Ankunft ca. 11:02"),
        // bleibt dort nur die Ankunft stehen, damit nichts doppelt angezeigt wird
        if (dist.isNotEmpty() || dur.isNotEmpty()) {
            val rest = sub.split("·").map { it.trim() }
                .filter { it.isNotEmpty() && !DUR.matches(it) && !DIST_KM.matches(it) }
            if (rest.isNotEmpty() && rest.size < sub.split("·").size) sub = rest.joinToString(" · ")
        }

        // Maps nennt nur die Ankunftszeit. Restzeit = Ankunft minus jetzt.
        if (dur.isEmpty()) {
            for (t in all) {
                val am = ARRIVAL.find(t) ?: continue
                val hh = am.groupValues[1].toInt()
                val mm = am.groupValues[2].toInt()
                if (hh in 0..23 && mm in 0..59) {
                    val cal = java.util.Calendar.getInstance()
                    val nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
                    var left = hh * 60 + mm - nowMin
                    if (left < 0) left += 24 * 60
                    dur = if (left >= 60) "${left / 60} Std. ${left % 60} min" else "$left min"
                    break
                }
            }
        }
        val progress = ex.getInt(Notification.EXTRA_PROGRESS, -1)
        val progressMax = ex.getInt(Notification.EXTRA_PROGRESS_MAX, -1)
        val crit = ex.getCharSequence("android.shortCriticalText")?.toString().orEmpty()

        // Zur Fehlersuche: Inhalt ins Protokoll, aber nicht jede Sekunde
        val sig = sbn.packageName + title + text + sub + dist + dur
        val now = System.currentTimeMillis()
        if (sig != lastSig && now - lastLog > 3000L) {
            lastSig = sig
            lastLog = now
            Logger.log(
                this,
                "Navi-Hinweis ${sbn.packageName}: titel=\"$title\" text=\"$text\" sub=\"$sub\"" +
                    " strecke=\"$dist\" zeit=\"$dur\" fortschritt=$progress/$progressMax kurztext=\"$crit\" alle=[" + all.joinToString(" | ") + "]" +
                    " felder=" + ex.keySet().joinToString(",")
            )
        }
        if (title.isEmpty() && text.isEmpty()) return null
        return NavInfo.Info(sbn.packageName, title, text, sub, iconBitmap(n), dist, dur)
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
        val out = ArrayList<String>()
        for (rv in listOf(n.bigContentView, n.contentView)) {
            if (rv == null) continue
            try {
                val root = rv.apply(applicationContext, FrameLayout(this))
                collect(root, out)
            } catch (e: Exception) {
                // diese Ansicht lässt sich nicht lesen
            }
        }
        return out.distinct()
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
