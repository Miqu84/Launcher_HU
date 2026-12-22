package de.miqu.launcher

import android.app.Activity
import android.app.Dialog
import android.app.Notification
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/** Nachrichten-Benachrichtigungen (WhatsApp, SMS, Telegram …) für die Glocke im Dock. */
object NotifCenter {
    private val PACKAGES = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms",
        "com.facebook.orca", "threema.app", "ch.threema.app", "com.discord", "com.microsoft.teams",
        "com.Slack", "com.instagram.android"
    )

    class Msg(
        val key: String, val pkg: String, val who: String, val text: String, val time: Long,
        val reply: Notification.Action?,
        /** Kommt vom Handy (Begleit-App) */
        val remote: Boolean = false,
        val appName: String? = null,
        val canReply: Boolean = reply != null
    )

    /** Antwort-Aktion der Meldung (Texteingabe), falls die App eine anbietet */
    private fun replyAction(n: Notification): Notification.Action? {
        val acts = n.actions ?: return null
        val withInput = acts.filter { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            withInput.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY }?.let { return it }
        }
        return withInput.firstOrNull()
    }

    /** Schickt den Text über die Antwort-Aktion der App ab (wie die Antwortfunktion in der Benachrichtigung). */
    fun sendReply(ctx: android.content.Context, action: Notification.Action, text: String): Boolean {
        return try {
            val inputs = action.remoteInputs ?: return false
            val intent = Intent()
            val b = Bundle()
            for (ri in inputs) b.putCharSequence(ri.resultKey, text)
            android.app.RemoteInput.addResultsToIntent(inputs, intent, b)
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.app.RemoteInput.setResultsSource(intent, android.app.RemoteInput.SOURCE_FREE_FORM_INPUT)
            }
            action.actionIntent.send(ctx, 0, intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    @Volatile var onChange: (() -> Unit)? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun isMessage(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == "de.miqu.launcher") return false
        val n = sbn.notification
        if (sbn.isOngoing) return false
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return false
        return sbn.packageName in PACKAGES || n.category == Notification.CATEGORY_MESSAGE
    }

    private var diagCount = 0

    /** Protokoll: erkennt der Launcher die Meldung als Nachricht? Ohne Text, nur technische Angaben. */
    fun diag(ctx: android.content.Context, sbn: StatusBarNotification) {
        if (sbn.isOngoing || sbn.packageName == "de.miqu.launcher" || diagCount >= 40) return
        diagCount++
        val n = sbn.notification
        Logger.log(
            ctx,
            "Meldung ${sbn.packageName}: kategorie=${n.category} sammel=${(n.flags and Notification.FLAG_GROUP_SUMMARY) != 0}" +
                " erkannt=${isMessage(sbn)} antwort=${n.actions?.any { a -> a.remoteInputs != null } == true}"
        )
    }

    private var mediaDiagCount = 0
    private val mediaDiagLast = HashMap<String, String>()

    /**
     * Protokoll für Radio- und Musik-Apps ohne Medien-Sitzung: laufende Meldungen anderer Apps
     * (Paket, Kategorie, Titel, Text), damit sich ablesen lässt, woher Sender und Titel kommen.
     */
    fun diagMedia(ctx: android.content.Context, sbn: StatusBarNotification) {
        if (!sbn.isOngoing || sbn.packageName == "de.miqu.launcher" || mediaDiagCount >= 60) return
        if (isMessage(sbn) || sbn.packageName == "com.google.android.apps.maps") return
        val n = sbn.notification
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().take(60)
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().take(60)
        val line = "kategorie=${n.category} medien=${ex.containsKey("android.mediaSession")} titel=\"$title\" text=\"$text\""
        if (mediaDiagLast[sbn.packageName] == line) return
        mediaDiagLast[sbn.packageName] = line
        mediaDiagCount++
        Logger.log(ctx, "Dauer-Meldung ${sbn.packageName}: $line")
    }

    fun changed() {
        main.post { onChange?.invoke() }
    }

    private fun toMsg(sbn: StatusBarNotification): Msg {
        val ex = sbn.notification.extras
        val who = (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty().trim()
        var text = ""
        // Neuere Nachrichten-Meldungen enthalten mehrere Einträge: die letzten drei zusammenfassen
        try {
            @Suppress("DEPRECATION")
            val arr = ex.getParcelableArray(Notification.EXTRA_MESSAGES)
            if (arr != null && arr.isNotEmpty()) {
                text = arr.takeLast(3).mapNotNull { (it as? Bundle)?.getCharSequence("text")?.toString() }
                    .joinToString(". ")
            }
        } catch (e: Exception) {
            // Fallback unten
        }
        if (text.isBlank()) {
            text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        }
        return Msg(sbn.key, sbn.packageName, who, text.trim(), sbn.postTime, replyAction(sbn.notification))
    }

    fun list(): List<Msg> {
        val local = try {
            MediaListener.instance?.activeNotifications.orEmpty().filter { isMessage(it) }.map { toMsg(it) }
                .filter { it.who.isNotEmpty() || it.text.isNotEmpty() }
        } catch (e: Exception) {
            emptyList()
        }
        // Nachrichten vom Handy (Begleit-App per Bluetooth)
        val remote = PhoneBridge.list().map {
            Msg("phone:" + it.id, it.pkg, it.who, it.text, it.time, null, true, it.app, it.canReply)
        }
        return (local + remote).sortedByDescending { it.time }
    }

    fun count(): Int = list().size
}

/** Hält die Musik an, solange eine Nachricht vorgelesen wird, damit man sie nicht doppelt hört. */
object SpeechMute {
    private val paused = mutableListOf<MediaController>()
    private var focus: AudioFocusRequest? = null
    private var holding = false
    private var volBefore = -1
    private var volSet = -1

    fun start(ctx: Context) {
        if (holding) return
        holding = true
        // Die Sprachausgabe ist leiser als Musik: Lautstärke für die Dauer der Ansage etwas anheben
        try {
            val boost = Prefs(ctx).speechBoost
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val target = minOf(max, cur + Math.round(max * boost / 100f))
            if (boost > 0 && target > cur) {
                volBefore = cur
                volSet = target
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                Logger.log(ctx, "Vorlesen: Lautstärke $cur -> $target (max $max)")
            } else {
                volBefore = -1
            }
        } catch (e: Exception) {
            volBefore = -1
            Logger.log(ctx, "Vorlesen: Lautstärke nicht änderbar (" + e.javaClass.simpleName + ")")
        }
        try {
            val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            for (c in msm.getActiveSessions(ComponentName(ctx, MediaListener::class.java))) {
                if (c.playbackState?.state == PlaybackState.STATE_PLAYING) {
                    c.transportControls.pause()
                    paused.add(c)
                }
            }
        } catch (e: Exception) {
            Logger.log(ctx, "Vorlesen: Musik nicht anhaltbar (" + e.javaClass.simpleName + ")")
        }
        try {
            // Auch Apps ohne Medien-Sitzung (Radio) bekommen so die Bitte, still zu sein
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                .setOnAudioFocusChangeListener { }.build()
            am.requestAudioFocus(req)
            focus = req
        } catch (e: Exception) {
            // ignorieren
        }
    }

    fun end(ctx: Context) {
        if (!holding) return
        holding = false
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            // Nur zurücksetzen, wenn der Fahrer sie in der Zwischenzeit nicht selbst verstellt hat
            if (volBefore >= 0 && am.getStreamVolume(AudioManager.STREAM_MUSIC) == volSet) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, volBefore, 0)
            }
        } catch (e: Exception) {
            // ignorieren
        }
        volBefore = -1
        try {
            focus?.let { (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).abandonAudioFocusRequest(it) }
        } catch (e: Exception) {
            // ignorieren
        }
        focus = null
        for (c in paused) {
            try { c.transportControls.play() } catch (e: Exception) { /* ignorieren */ }
        }
        paused.clear()
    }
}

/** Überblendung mit den neuen Nachrichten; jede lässt sich vorlesen, öffnen oder entfernen. */
object NotifOverlay {
    private fun tv(a: Activity, text: String, sp: Float, color: Int, bold: Boolean = false) =
        TextView(a).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * UiScale.f)
            setTextColor(color)
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

    private fun roundBtn(a: Activity, symbol: String, onClick: () -> Unit): TextView =
        tv(a, symbol, 22f, Colors.TEXT, true).apply {
            gravity = Gravity.CENTER
            background = roundedBg(Colors.WHITE_20, a.dp(28).toFloat())
            isClickable = true
            setOnClickListener { onClick() }
        }

    /** Antwort per Sprache: sprechen, kontrollieren, senden. */
    private fun reply(a: MainActivity, m: NotifCenter.Msg) {
        if (m.reply == null && !(m.remote && m.canReply)) return
        a.dictate(tr("Antwort an") + " " + m.who) { text ->
            if (text == null) {
                android.widget.Toast.makeText(a, tr("Nichts verstanden"), android.widget.Toast.LENGTH_SHORT).show()
                return@dictate
            }
            val box = LinearLayout(a)
            box.orientation = LinearLayout.VERTICAL
            box.addView(tv(a, tr("An") + " " + m.who, 16f, Colors.WHITE_70))
            box.addView(tv(a, text, 24f, Colors.TEXT, true).apply { setPadding(0, a.dp(8), 0, a.dp(16)) })
            var d: Dialog? = null
            fun btn(label: String, accent: Boolean, onClick: () -> Unit) {
                box.addView(bigButton(a, label, accent) { d?.dismiss(); onClick() },
                    LinearLayout.LayoutParams(MATCH, a.dp(64)).apply { topMargin = a.dp(10) })
            }
            btn(tr("Senden"), true) {
                Logger.log(a, "Antwort: Senden gedrückt (" + (if (m.remote) "über Handy" else "direkt") + ", " + text.length + " Zeichen)")
                val ok = if (m.remote) PhoneBridge.sendReply(m.key.removePrefix("phone:"), text)
                else m.reply?.let { NotifCenter.sendReply(a, it, text) } ?: false
                Logger.log(a, "Antwort: Senden " + (if (ok) "ausgelöst" else "fehlgeschlagen"))
                // Bei Nachrichten vom Handy meldet das Handy selbst, an wen die Antwort ging
                if (!(m.remote && ok)) {
                    android.widget.Toast.makeText(
                        a, tr(if (ok) "Antwort gesendet" else "Senden nicht möglich, bitte in der App antworten"),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
            btn(tr("Nochmal sprechen"), false) { reply(a, m) }
            btn(tr("Abbrechen"), false) { }
            d = styledDialog(a, tr("Antwort senden?"), box, 640, false)
        }
    }

    fun show(a: MainActivity) {
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        var dlg: Dialog? = null

        // Sprachausgabe erst beim ersten Vorlesen starten
        var tts: TextToSpeech? = null
        var ready = false
        var pending: String? = null
        var utt = 0
        val appCtx = a.applicationContext
        fun attachListener() {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                // Nur das Ende der letzten Ansage gibt die Musik wieder frei (ein neues Vorlesen unterbricht das alte)
                override fun onDone(id: String?) {
                    if (id == "n$utt") a.runOnUiThread { SpeechMute.end(appCtx) }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == "n$utt") a.runOnUiThread { SpeechMute.end(appCtx) }
                }
            })
        }
        fun speak(text: String) {
            SpeechMute.start(appCtx)
            utt++
            val myId = "n$utt"
            if (tts == null) {
                tts = TextToSpeech(appCtx) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val r = tts?.setLanguage(Locale.getDefault())
                        ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                        if (!ready) {
                            android.widget.Toast.makeText(a, tr("Sprachausgabe für diese Sprache fehlt"), android.widget.Toast.LENGTH_LONG).show()
                            a.runOnUiThread { SpeechMute.end(appCtx) }
                        }
                        // Wie Musik über den Medienkanal ausgeben, damit die Lautstärke dort greift
                        tts?.setAudioAttributes(
                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                        )
                        attachListener()
                        pending?.let { if (ready) tts?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "n$utt") }
                        pending = null
                    } else {
                        a.runOnUiThread { SpeechMute.end(appCtx) }
                    }
                }
                pending = text
            } else if (ready) {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, myId)
            } else {
                SpeechMute.end(appCtx)
            }
        }

        if (!Status.hasNotifAccess(a)) {
            box.addView(tv(a, tr("Der Benachrichtigungszugriff fehlt. Ohne ihn kann der Launcher keine Nachrichten anzeigen."), 18f, Colors.TEXT))
            box.addView(bigButton(a, tr("Zugriff erlauben"), true) {
                dlg?.dismiss()
                a.openSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }, LinearLayout.LayoutParams(MATCH, a.dp(64)).apply { topMargin = a.dp(16) })
        } else {
            val msgs = NotifCenter.list()
            val list = LinearLayout(a)
            list.orientation = LinearLayout.VERTICAL
            val empty = tv(a, tr("Keine neuen Nachrichten"), 20f, Colors.WHITE_70).apply {
                setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8))
                visibility = if (msgs.isEmpty()) View.VISIBLE else View.GONE
            }
            box.addView(empty)
            if (msgs.isNotEmpty()) {
                val all = bigButton(a, tr("Alle vorlesen"), true) {
                    val textAll = msgs.joinToString(" ") { m ->
                        tr("Nachricht von") + " " + m.who + ": " + m.text + "."
                    }
                    speak(textAll)
                }
                box.addView(all, LinearLayout.LayoutParams(MATCH, a.dp(64)).apply { bottomMargin = a.dp(12) })
            }
            for (m in msgs) {
                val card = LinearLayout(a)
                card.orientation = LinearLayout.HORIZONTAL
                card.gravity = Gravity.CENTER_VERTICAL
                card.background = pressableBg(a, Colors.CARD, Colors.CARD_PRESSED)
                card.setPadding(a.dp(18), a.dp(12), a.dp(12), a.dp(12))
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                col.addView(tv(a, m.appName ?: a.appLabel(m.pkg), 13f, Colors.WHITE_70))
                col.addView(tv(a, m.who, 20f, Colors.TEXT, true))
                if (m.text.isNotEmpty()) col.addView(tv(a, m.text, 17f, Colors.TEXT).apply { maxLines = 4; ellipsize = android.text.TextUtils.TruncateAt.END })
                card.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
                val sz = a.dp(56)
                card.addView(roundBtn(a, "▶") {
                    speak(tr("Nachricht von") + " " + m.who + ": " + m.text)
                }, LinearLayout.LayoutParams(sz, sz).apply { leftMargin = a.dp(10) })
                if (m.canReply) {
                    card.addView(roundBtn(a, "↩") {
                        dlg?.dismiss()
                        reply(a, m)
                    }, LinearLayout.LayoutParams(sz, sz).apply { leftMargin = a.dp(10) })
                }
                card.addView(roundBtn(a, "✕") {
                    if (m.remote) {
                        PhoneBridge.dismiss(m.key.removePrefix("phone:"))
                    } else try {
                        MediaListener.instance?.cancelNotification(m.key)
                    } catch (e: Exception) {
                        // ignorieren
                    }
                    list.removeView(card)
                    if (list.childCount == 0) empty.visibility = View.VISIBLE
                }, LinearLayout.LayoutParams(sz, sz).apply { leftMargin = a.dp(10) })
                // Tippen auf die Karte öffnet die App
                col.isClickable = false
                card.isClickable = true
                card.setOnClickListener {
                    // Nachrichten vom Handy lassen sich hier nicht öffnen
                    if (m.remote) return@setOnClickListener
                    dlg?.dismiss()
                    val i = a.packageManager.getLaunchIntentForPackage(m.pkg)
                    if (i != null) a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                list.addView(card, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = a.dp(10) })
            }
            box.addView(list)
        }
        val scroll = ScrollView(a)
        scroll.addView(box)
        val created = styledDialog(a, tr("Benachrichtigungen"), scroll, 760)
        dlg = created
        created.setOnDismissListener {
            try {
                tts?.stop()
                tts?.shutdown()
                SpeechMute.end(appCtx)
            } catch (e: Exception) {
                // ignorieren
            }
            NotifCenter.changed()
        }
    }
}
