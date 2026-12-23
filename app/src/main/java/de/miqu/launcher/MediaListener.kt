package de.miqu.launcher
// Herkunft: MiQu Car Launcher (Miqu84), f9a50d36a9da6754

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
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
        val dur: String = "",
        /** "Navigation beenden" aus der Benachrichtigung (null, wenn die App keine solche Aktion hat) */
        val stop: android.app.PendingIntent? = null,
        /** Benachrichtigungskanal der Navi-Meldung (für die Systemeinstellung "Banner aus") */
        val channelId: String = ""
    )

    /**
     * Navi-Apps, deren laufende Benachrichtigung echte Navi-Daten enthält (getestet: Google Maps, OsmAnd).
     * Zusätzlich zählt jede laufende Benachrichtigung mit der Kategorie "Navigation" (siehe [isNav]).
     */
    val PACKAGES = setOf(
        "com.google.android.apps.maps",
        "net.osmand",
        "net.osmand.plus"
    )

    /** Apps, die nur einen Platzhalter senden ("Läuft", "Sprachnavigation" …) und daher ignoriert werden */
    private val PLACEHOLDER_ONLY = setOf(
        "com.waze",
        "com.sygic.aura",
        "com.here.app.maps",
        "com.generalmagic.magicearth",
        "ru.yandex.yandexmaps",
        "ru.yandex.yandexnavi",
        "com.tomtom.gplay.navapp",
        "com.tomtom.go"
    )

    fun isNav(sbn: android.service.notification.StatusBarNotification): Boolean {
        if (sbn.packageName in PLACEHOLDER_ONLY) return false
        return sbn.packageName in PACKAGES ||
            sbn.notification.category == android.app.Notification.CATEGORY_NAVIGATION
    }

    /** Der Startbildschirm ist gerade vorne */
    @Volatile var homeVisible = false

    /** Einmaliger Hinweis der Navi-App (Baustelle, Stau, Unfall) für das Warnsymbol in der Karte */
    private val alertListeners = mutableListOf<(String, String) -> Unit>()

    fun addAlert(l: (String, String) -> Unit) { alertListeners.add(l) }
    fun removeAlert(l: (String, String) -> Unit) { alertListeners.remove(l) }
    fun alert(title: String, text: String) { for (l in alertListeners.toList()) l(title, text) }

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
 * wird aus der Benachrichtigung von Google Maps, OsmAnd und anderen Navi-Apps gelesen und unten in der Karte gezeigt.
 */
class MediaListener : NotificationListenerService() {
    companion object {
        @Volatile var instance: MediaListener? = null

        /** Restliche Strecke: nur km oder mi (kurze Meterangaben sind meist der nächste Abbiegepunkt) */
        private val DIST_KM = Regex("""\d+(?:[.,]\d+)?\s?(?:km|mi)\b""")

        /** Titel der Aktion zum Beenden der Navigation ("Navigation beenden", "Exit navigation" …) */
        private val STOP = Regex(
            """beend|stopp|stop\b|exit|end\s+nav|finaliz|termin|salir|detener|quit""",
            RegexOption.IGNORE_CASE
        )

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

    private var lastPickKey: String? = null
    private var lastPostTime = 0L
    private var lastSig = ""
    private var lastLog = 0L

    // ------------------------------------------------------------ Ausblenden auf dem Startbildschirm
    // Löschen (cancel) ist für Navi-Meldungen verboten (Vordergrunddienst). Zurückstellen (snooze) ist erlaubt:
    // Die Meldung verschwindet, Updates der App landen ebenfalls im Zurückgestellten. Die Daten für die Karte
    // werden dann aus den zurückgestellten Meldungen gelesen. Beim Verlassen des Startbildschirms kommt sie zurück.

    private val snoozedKeys = HashSet<String>()
    private val poll = Handler(Looper.getMainLooper())
    private var polling = false
    private var lastCancelLog = 0L

    private val pollTask = object : Runnable {
        override fun run() {
            refresh()
            // Solange die Karte etwas zeigt oder etwas zurückgestellt ist, weiter nachsehen
            // (fängt verpasste Meldungen ab, z. B. wenn die Route in Maps beendet wurde)
            if (hideActive()) {
                poll.postDelayed(this, 1500L)
            } else if (NavInfo.current != null || snoozedKeys.isNotEmpty()) {
                poll.postDelayed(this, 3000L)
            } else {
                polling = false
            }
        }
    }

    private fun hideActive() = NavInfo.homeVisible && Prefs(this).hideNavNotif

    private fun startPolling() {
        if (polling) return
        polling = true
        poll.postDelayed(pollTask, 1500L)
    }

    private fun snooze(sbn: StatusBarNotification) {
        try {
            snoozeNotification(sbn.key, 60L * 60L * 1000L)
            snoozedKeys.add(sbn.key)
            logCancel("Navi-Meldung ausgeblendet (zurückgestellt)")
            startPolling()
        } catch (e: Exception) {
            logCancel("Ausblenden fehlgeschlagen: " + e.javaClass.simpleName)
        }
    }

    /** Alle laufenden Navi-Meldungen jetzt ausblenden (Startbildschirm kam nach vorn). */
    fun hideNow() {
        if (!hideActive()) return
        try {
            for (s in activeNotifications ?: return) if (NavInfo.isNav(s) && s.isOngoing) snooze(s)
        } catch (e: Exception) {
        }
    }

    /** Zurückgestellte Navi-Meldungen wieder einblenden (Startbildschirm verlassen oder Schalter aus). */
    fun restoreNow() {
        poll.removeCallbacks(pollTask)
        polling = false
        for (k in snoozedKeys.toList()) {
            try {
                snoozeNotification(k, 300L)
            } catch (e: Exception) {
            }
        }
        snoozedKeys.clear()
        // Weiter nachsehen, damit die Karte nicht stehen bleibt, falls die Route inzwischen endet
        if (NavInfo.current != null) startPolling()
    }

    // ------------------------------------------------------------ Zuletzt gespielte App merken (für den Autostart)
    private val watched = HashMap<android.media.session.MediaController, android.media.session.MediaController.Callback>()
    private val sessionsListener = android.media.session.MediaSessionManager.OnActiveSessionsChangedListener { watch(it) }

    private fun remember(pkg: String) {
        if (pkg == packageName) return
        val p = Prefs(this)
        if (p.lastPlayed != pkg) p.lastPlayed = pkg
    }

    private fun watch(list: List<android.media.session.MediaController>?) {
        for ((c, cb) in watched) { try { c.unregisterCallback(cb) } catch (e: Exception) { } }
        watched.clear()
        for (c in list.orEmpty()) {
            if (c.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING) remember(c.packageName)
            val cb = object : android.media.session.MediaController.Callback() {
                override fun onPlaybackStateChanged(state: android.media.session.PlaybackState?) {
                    if (state?.state == android.media.session.PlaybackState.STATE_PLAYING) remember(c.packageName)
                }
            }
            try { c.registerCallback(cb); watched[c] = cb } catch (e: Exception) { }
        }
    }

    private fun startWatching() {
        try {
            val msm = getSystemService(MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager
            val cn = android.content.ComponentName(this, MediaListener::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn)
            watch(msm.getActiveSessions(cn))
        } catch (e: Exception) {
            Logger.log(this, "Zuletzt gespielte App: nicht lesbar (" + e.javaClass.simpleName + ")")
        }
    }

    private fun stopWatching() {
        try {
            (getSystemService(MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager)
                .removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (e: Exception) { }
        for ((c, cb) in watched) { try { c.unregisterCallback(cb) } catch (e: Exception) { } }
        watched.clear()
    }

    override fun onListenerConnected() {
        instance = this
        startWatching()
        NotifCenter.changed()
        refresh()
        hideNow()
    }

    override fun onListenerDisconnected() {
        stopWatching()
        restoreNow()
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        stopWatching()
        restoreNow()
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) NotifCenter.diag(this, sbn)
        if (sbn != null) NotifCenter.diagMedia(this, sbn)
        if (sbn != null && NotifCenter.isMessage(sbn)) NotifCenter.changed()
        // Einmalige Hinweise der Navi-App (Baustelle, Stau, Unfall) sind keine Dauer-Meldung und wurden bisher
        // nicht ausgeblendet: Auf dem Startbildschirm als Banner unterdrücken (Löschen ist hier erlaubt)
        if (sbn != null && hideActive() && !sbn.isOngoing && sbn.packageName in NavInfo.PACKAGES &&
            !NotifCenter.isMessage(sbn)
        ) {
            try {
                val ex = sbn.notification.extras
                val at = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
                val ax = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))
                    ?.toString().orEmpty().trim()
                if (at.isNotEmpty() || ax.isNotEmpty()) NavInfo.alert(at, ax)
                cancelNotification(sbn.key)
                val n = sbn.notification
                Logger.log(this, "Navi-Einzelhinweis ausgeblendet ${sbn.packageName}: kategorie=${n.category} kanal=${n.channelId} titel=\"$at\" text=\"$ax\"")
            } catch (e: Exception) {
                Logger.log(this, "Navi-Einzelhinweis ausblenden fehlgeschlagen: " + e.javaClass.simpleName)
            }
            return
        }
        if (sbn == null || !NavInfo.isNav(sbn)) return
        refresh()
        if (hideActive() && sbn.isOngoing) snooze(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && NotifCenter.isMessage(sbn)) NotifCenter.changed()
        if (sbn == null || !NavInfo.isNav(sbn)) return
        // Selbst zurückgestellt: Hinweis in der Karte nicht löschen, die Abfrage übernimmt
        if (sbn.key in snoozedKeys && hideActive()) return
        snoozedKeys.remove(sbn.key)
        refresh()
    }

    private var lastUnsnooze = 0L
    private var dismissedKey: String? = null
    private var dismissedAt = 0L

    /** Rotes X in der Navi-Kachel: Leiste sofort ausblenden, die Aktion zum Beenden schickt die Kachel. */
    fun dismissCurrent() {
        val key = lastPickKey ?: return
        dismissedKey = key
        dismissedAt = System.currentTimeMillis()
        lastPickKey = null
        NavInfo.set(null)
        startPolling()
    }

    /** Von außen anstoßen, z. B. wenn der Startbildschirm nach vorn kommt. */
    fun refreshNow() {
        refresh()
    }

    private fun logCancel(msg: String) {
        val now = System.currentTimeMillis()
        if (now - lastCancelLog > 30000L) {
            lastCancelLog = now
            Logger.log(this, msg)
        }
    }

    private fun refresh() {
        try {
            val all = try {
                activeNotifications?.toList() ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
            // Zurückgestellte immer mitlesen: Hat das Wiedereinblenden nicht geklappt, laufen die Daten dort weiter
            val hidden = try {
                snoozedNotifications?.toList() ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
            if (!hideActive()) {
                val now = System.currentTimeMillis()
                if (now - lastUnsnooze > 5000L) {
                    for (s in hidden) {
                        if (NavInfo.isNav(s) && s.isOngoing) {
                            try {
                                snoozeNotification(s.key, 300L)
                                lastUnsnooze = now
                            } catch (e: Exception) {
                            }
                        }
                    }
                }
            }
            // Zurückgestellte, die es nicht mehr gibt (Navigation beendet), vergessen
            val hiddenKeys = hidden.map { it.key }.toSet()
            snoozedKeys.retainAll(hiddenKeys + all.map { it.key }.toSet())
            val navs = (all + hidden).filter { NavInfo.isNav(it) && it.isOngoing }
            val wanted = Prefs(this).navPackage
            var pick = navs.firstOrNull { it.packageName == wanted } ?: navs.firstOrNull()
            // Mit dem roten X beendet: Leiste bleibt weg, bis die Meldung verschwindet oder neu gesendet wird
            val dk = dismissedKey
            if (dk != null) {
                if (navs.none { it.key == dk }) {
                    dismissedKey = null
                } else if (pick != null && pick.key == dk) {
                    val age = System.currentTimeMillis() - dismissedAt
                    // Nach dem Beenden kann eine alte (zurückgestellte) Meldung liegen bleiben. Nur wenn die
                    // Navi-App deutlich nach dem Tippen neu sendet, läuft die Navigation wirklich weiter.
                    if (pick.postTime < dismissedAt + 4000L || age < 6000L) {
                        pick = null
                    } else {
                        // Die Meldung läuft nach dem Beenden weiter: Maps hat die Navigation nicht beendet
                        dismissedKey = null
                        val old = hidden.any { it.key == dk }
                        Logger.log(this, "Navigation beenden: Maps sendet weiter, Leiste wieder sichtbar (neu gesendet " +
                            (pick.postTime - dismissedAt) / 1000 + " s nach dem Tippen, zurückgestellt: " +
                            (if (old) "ja" else "nein") + ")")
                        android.widget.Toast.makeText(
                            this, tr("Maps hat die Navigation nicht beendet. Bitte in Maps beenden."),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            // Unverändert seit dem letzten Lesen (gleiche Meldung, gleicher Zeitstempel): nichts neu auslesen
            if (pick != null && NavInfo.current != null && pick.key == lastPickKey && pick.postTime == lastPostTime) return
            lastPickKey = pick?.key
            lastPostTime = pick?.postTime ?: 0L
            val info = pick?.let { parse(it) }
            NavInfo.set(info)
            if (info != null) startPolling()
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

        // Manche Apps (z. B. OsmAnd) hängen eine Zeile "17 km • 15 min • 21:02 • 0 km/h" an den Text an:
        // Sie bleibt für Strecke und Zeit erhalten, im Text steht danach nur der Hinweis, die Ankunft kommt in den Untertext
        val lines = text.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size >= 2 && lines.last().contains("•")) {
            val arr = lines.last().split("•").map { it.trim() }.firstOrNull { Regex("""\d{1,2}:\d{2}""").matches(it) }
            if (arr != null) {
                if (sub.isEmpty()) sub = "Ankunft um $arr"
                text = lines.dropLast(1).joinToString(" ")
            }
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

        // Kurzes Protokoll, nicht öfter als alle 3 Sekunden
        val sig = sbn.packageName + title + text + sub + dist + dur
        val now = System.currentTimeMillis()
        if (sig != lastSig && now - lastLog > 3000L) {
            lastSig = sig
            lastLog = now
            Logger.log(
                this,
                "Navi-Hinweis ${sbn.packageName}: titel=\"$title\" text=\"$text\" sub=\"$sub\"" +
                    " strecke=\"$dist\" zeit=\"$dur\""
            )
        }
        if (title.isEmpty() && text.isEmpty()) return null
        return NavInfo.Info(sbn.packageName, title, text, sub, iconBitmap(n), dist, dur, stopAction(n), n.channelId.orEmpty())
    }

    /** Aktion "Navigation beenden" der Benachrichtigung finden */
    private fun stopAction(n: Notification): android.app.PendingIntent? {
        val acts = n.actions ?: return null
        for (a in acts) {
            val t = a.title?.toString().orEmpty()
            if (STOP.containsMatchIn(t) && a.actionIntent != null) return a.actionIntent
        }
        return null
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
