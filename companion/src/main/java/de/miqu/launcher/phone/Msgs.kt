package de.miqu.launcher.phone

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification
import org.json.JSONObject

/** Erkennt Nachrichten-Meldungen und baut daraus die Daten für den Launcher im Auto. */
object Msgs {
    private val PACKAGES = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms",
        "com.facebook.orca", "threema.app", "ch.threema.app", "com.discord", "com.microsoft.teams",
        "com.Slack", "com.instagram.android", "com.miui.mms"
    )

    fun isMessage(sbn: StatusBarNotification): Boolean {
        // Eigene Meldungen nur, wenn es die Testnachricht ist
        if (sbn.packageName == "de.miqu.launcher.phone") return sbn.notification.extras.getBoolean("miqu_test", false)
        val n = sbn.notification
        if (sbn.isOngoing) return false
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return false
        return sbn.packageName in PACKAGES || n.category == Notification.CATEGORY_MESSAGE
    }

    fun replyAction(n: Notification): Notification.Action? {
        val acts = n.actions ?: return null
        val withInput = acts.filter { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            withInput.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY }?.let { return it }
        }
        return withInput.firstOrNull()
    }

    private fun appLabel(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    /** Name des Gesprächs (Kontakt oder Gruppe), wie er auch im Auto angezeigt wird */
    fun whoOf(sbn: StatusBarNotification): String {
        val ex = sbn.notification.extras
        return (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty().trim()
    }

    fun toJson(ctx: Context, sbn: StatusBarNotification): JSONObject? {
        val ex = sbn.notification.extras
        val who = whoOf(sbn)
        var text = ""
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
        text = text.trim()
        if (who.isEmpty() && text.isEmpty()) return null
        return JSONObject()
            .put("t", "posted")
            .put("id", sbn.key)
            .put("pkg", sbn.packageName)
            .put("app", appLabel(ctx, sbn.packageName))
            .put("who", who)
            .put("text", text)
            .put("time", sbn.postTime)
            .put("reply", replyAction(sbn.notification) != null)
    }

    /** Grund des letzten Fehlschlags, wird dem Auto mitgeteilt */
    @Volatile var lastError = ""

    fun sendReply(ctx: Context, action: Notification.Action, text: String): Boolean {
        lastError = ""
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
            lastError = e.javaClass.simpleName
            false
        }
    }
}
