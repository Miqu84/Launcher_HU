package de.miqu.launcher.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.widget.Toast

/** Testnachricht, damit die Übertragung ans Auto ohne zweites Handy geprüft werden kann. */
object TestMsg {
    private const val CHANNEL = "test"
    private const val NOTIF_ID = 4711

    fun send(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Testnachricht", NotificationManager.IMPORTANCE_DEFAULT))
        val ri = RemoteInput.Builder("reply").setLabel("Antwort").build()
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, TestReceiver::class.java), flags)
        val action = Notification.Action.Builder(
            Icon.createWithResource(ctx, android.R.drawable.ic_menu_send), "Antworten", pi
        ).addRemoteInput(ri).setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY).build()
        val extras = Bundle()
        extras.putBoolean("miqu_test", true)
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("MiQu Test")
            .setContentText("Das ist eine Testnachricht. Sie sollte im Auto an der Glocke erscheinen.")
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .addExtras(extras)
            .addAction(action)
            .build()
        nm.notify(NOTIF_ID, n)
    }

    fun clear(ctx: Context) {
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF_ID)
    }
}

/** Nimmt die Sprachantwort auf die Testnachricht an und zeigt sie als Hinweis */
class TestReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence("reply")?.toString().orEmpty()
        Toast.makeText(ctx, "Antwort aus dem Auto angekommen: $text", Toast.LENGTH_LONG).show()
        TestMsg.clear(ctx)
    }
}
