package de.miqu.launcher.phone

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.io.OutputStream
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/**
 * Liest Nachrichten-Meldungen und gibt sie über das WLAN (Hotspot dieses Handys) verschlüsselt
 * an den Launcher im Auto weiter. Ohne den richtigen Koppelcode wird jede Verbindung abgewiesen.
 */
class PhoneListener : NotificationListenerService() {

    companion object {
        const val PORT = 38417
        @Volatile var status: String = "Dienst nicht aktiv"
    }

    private val lock = Any()
    @Volatile private var running = false
    @Volatile private var server: ServerSocket? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var key: SecretKeySpec? = null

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

    private fun stopServer() {
        running = false
        try { server?.close() } catch (e: Exception) { }
        try { socket?.close() } catch (e: Exception) { }
        server = null
        socket = null
        out = null
    }

    private fun startServer() {
        if (running) return
        running = true
        thread(isDaemon = true) {
            while (running) {
                try {
                    val ss = ServerSocket()
                    ss.reuseAddress = true
                    ss.bind(InetSocketAddress(PORT))
                    server = ss
                    status = "Wartet auf das Auto"
                    while (running) {
                        val s = ss.accept()
                        handle(s)
                    }
                } catch (e: Exception) {
                    try { server?.close() } catch (e2: Exception) { }
                    server = null
                    if (running) {
                        status = "Netzwerkfehler, neuer Versuch"
                        try { Thread.sleep(3000) } catch (e3: InterruptedException) { }
                    }
                }
            }
        }
    }

    private fun handle(s: Socket) {
        try {
            s.soTimeout = 45000
            s.tcpNoDelay = true
            val code = Code.get(this)
            val k = Crypt.key(code)
            val reader = s.getInputStream().bufferedReader(Charsets.UTF_8)
            // Die erste Zeile muss mit dem richtigen Koppelcode verschlüsselt sein
            val first = reader.readLine()?.let { Crypt.dec(k, it) }
            if (first == null || JSONObject(first).optString("t") != "hello") {
                s.close()
                return
            }
            key = k
            socket = s
            out = s.getOutputStream()
            status = "Verbunden mit dem Auto"
            send(JSONObject().put("t", "hello"))
            // Beim Verbinden alle aktuellen Nachrichten schicken
            for (sbn in activeNotifications.orEmpty()) {
                if (Msgs.isMessage(sbn)) Msgs.toJson(this, sbn)?.let { send(it) }
            }
            thread(isDaemon = true) {
                while (socket === s && !s.isClosed) {
                    try { Thread.sleep(15000) } catch (e: InterruptedException) { }
                    send(JSONObject().put("t", "ping"))
                }
            }
            while (running) {
                val line = reader.readLine() ?: break
                val plain = Crypt.dec(k, line) ?: break
                onCommand(plain)
            }
        } catch (e: Exception) {
            // Verbindung weg oder Zeitüberschreitung
        } finally {
            try { s.close() } catch (e: Exception) { }
            if (socket === s) {
                socket = null
                out = null
                key = null
                if (running) status = "Wartet auf das Auto"
            }
        }
    }

    private fun send(obj: JSONObject) {
        val o = out ?: return
        val k = key ?: return
        synchronized(lock) {
            try {
                o.write((Crypt.enc(k, obj.toString()) + "\n").toByteArray(Charsets.UTF_8))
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
                    val want = o.optString("who")
                    val pkg = o.optString("pkg")
                    val all = activeNotifications.orEmpty()
                    var sbn = all.firstOrNull { it.key == id }
                    // Zeigt der Schlüssel inzwischen auf ein anderes Gespräch, nie dorthin antworten
                    if (sbn != null && want.isNotEmpty() && Msgs.whoOf(sbn) != want) sbn = null
                    if (sbn == null && want.isNotEmpty()) {
                        sbn = all.filter {
                            (pkg.isEmpty() || it.packageName == pkg) && Msgs.whoOf(it) == want &&
                                Msgs.replyAction(it.notification) != null
                        }.maxByOrNull { it.postTime }
                    }
                    val action = sbn?.let { Msgs.replyAction(it.notification) }
                    val ok = action != null && Msgs.sendReply(this, action, o.optString("text"))
                    val why = when {
                        ok -> ""
                        sbn == null -> "Meldung nicht mehr auf dem Handy"
                        action == null -> "Meldung hat keine Antwortfunktion"
                        else -> Msgs.lastError
                    }
                    send(
                        JSONObject().put("t", "result").put("id", id).put("ok", ok)
                            .put("who", sbn?.let { Msgs.whoOf(it) }.orEmpty()).put("why", why)
                    )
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

/** Koppelcode: acht Ziffern, wird einmal erzeugt und in der Handy-App angezeigt. */
object Code {
    private const val ALPHABET = "0123456789"

    fun get(ctx: android.content.Context): String {
        val p = ctx.getSharedPreferences("cfg", android.content.Context.MODE_PRIVATE)
        var c = p.getString("code", "") ?: ""
        if (c.length != 8 || !c.all { it in ALPHABET }) c = renew(ctx)
        return c
    }

    fun renew(ctx: android.content.Context): String {
        val r = java.security.SecureRandom()
        val c = (1..8).map { ALPHABET[r.nextInt(ALPHABET.length)] }.joinToString("")
        ctx.getSharedPreferences("cfg", android.content.Context.MODE_PRIVATE).edit().putString("code", c).apply()
        return c
    }

    fun pretty(c: String) = c.substring(0, 4) + "-" + c.substring(4)
}
