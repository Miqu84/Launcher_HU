package de.miqu.launcher.phone

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject
import java.io.OutputStream
import kotlin.concurrent.thread

/**
 * Liest Nachrichten-Meldungen und gibt sie per Bluetooth an den Launcher im Auto weiter.
 * Das Auto verbindet sich mit diesem Handy; nur das in der App gewählte Gerät wird angenommen.
 */
class PhoneListener : NotificationListenerService() {

    companion object {
        @Volatile var status: String = "Dienst nicht aktiv"
    }

    private val lock = Any()
    @Volatile private var running = false
    @Volatile private var server: BluetoothServerSocket? = null
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var out: OutputStream? = null

    override fun onListenerConnected() {
        status = "Wartet auf das Auto"
        startServer()
    }

    override fun onListenerDisconnected() {
        stopServer()
        status = "Benachrichtigungszugriff getrennt"
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    private fun hasBtPermission(): Boolean =
        android.os.Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun stopServer() {
        running = false
        try { server?.close() } catch (e: Exception) { }
        try { socket?.close() } catch (e: Exception) { }
        server = null
        socket = null
        out = null
    }

    @SuppressLint("MissingPermission")
    private fun startServer() {
        if (running) return
        running = true
        thread(isDaemon = true) {
            while (running) {
                try {
                    val adapter = BluetoothAdapter.getDefaultAdapter()
                    if (adapter == null || !adapter.isEnabled || !hasBtPermission()) {
                        status = if (!hasBtPermission()) "Bluetooth-Recht fehlt" else "Bluetooth ist aus"
                        Thread.sleep(8000)
                        continue
                    }
                    val ss = adapter.listenUsingRfcommWithServiceRecord("MiQuNotify", Msgs.UUID)
                    server = ss
                    status = "Wartet auf das Auto"
                    val s = ss.accept()
                    try { ss.close() } catch (e: Exception) { }
                    server = null
                    handle(s)
                } catch (e: Exception) {
                    try { server?.close() } catch (e2: Exception) { }
                    server = null
                    if (running) {
                        try { Thread.sleep(3000) } catch (e3: InterruptedException) { }
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handle(s: BluetoothSocket) {
        val allowed = getSharedPreferences("cfg", MODE_PRIVATE).getString("hu", "") ?: ""
        if (allowed.isEmpty() || !allowed.equals(s.remoteDevice.address, ignoreCase = true)) {
            // Nicht das gewählte Gerät: sofort trennen
            try { s.close() } catch (e: Exception) { }
            return
        }
        socket = s
        out = s.outputStream
        status = "Verbunden mit " + (try { s.remoteDevice.name } catch (e: Exception) { null } ?: allowed)
        try {
            // Beim Verbinden alle aktuellen Nachrichten schicken
            for (sbn in activeNotifications.orEmpty()) {
                if (Msgs.isMessage(sbn)) Msgs.toJson(this, sbn)?.let { send(it) }
            }
            val reader = s.inputStream.bufferedReader(Charsets.UTF_8)
            while (running) {
                val line = reader.readLine() ?: break
                onCommand(line)
            }
        } catch (e: Exception) {
            // Verbindung weg
        } finally {
            try { s.close() } catch (e: Exception) { }
            socket = null
            out = null
            if (running) status = "Wartet auf das Auto"
        }
    }

    private fun send(obj: JSONObject) {
        val o = out ?: return
        synchronized(lock) {
            try {
                o.write((obj.toString() + "\n").toByteArray(Charsets.UTF_8))
                o.flush()
            } catch (e: Exception) {
                try { socket?.close() } catch (e2: Exception) { }
            }
        }
    }

    private fun onCommand(line: String) {
        try {
            val o = JSONObject(line)
            val id = o.optString("id")
            when (o.optString("t")) {
                "reply" -> {
                    val sbn = activeNotifications.orEmpty().firstOrNull { it.key == id }
                    val action = sbn?.let { Msgs.replyAction(it.notification) }
                    val ok = action != null && Msgs.sendReply(this, action, o.optString("text"))
                    send(JSONObject().put("t", "result").put("id", id).put("ok", ok))
                }
                "dismiss" -> cancelNotification(id)
            }
        } catch (e: Exception) {
            // ungültige Zeile ignorieren
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || out == null || !Msgs.isMessage(sbn)) return
        Msgs.toJson(this, sbn)?.let { send(it) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || out == null || !Msgs.isMessage(sbn)) return
        send(JSONObject().put("t", "removed").put("id", sbn.key))
    }
}
