package de.miqu.launcher

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/**
 * Verbindung zur Begleit-App "MiQu Nachrichten" auf dem Handy (WLAN, verschlüsselt, ohne Internet).
 * Die HU hängt im Hotspot des Handys und verbindet sich mit dessen Adresse (dem Gateway).
 * Das Handy schickt Nachrichten-Meldungen, der Launcher schickt Antworten und Löschbefehle zurück.
 */
object PhoneBridge {
    const val PORT = 38417

    class Remote(
        val id: String, val pkg: String, val app: String, val who: String,
        val text: String, val time: Long, val canReply: Boolean
    )

    private val msgs = LinkedHashMap<String, Remote>()
    private val lock = Any()
    @Volatile var connected = false
        private set
    @Volatile private var started = false
    @Volatile private var socket: Socket? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var key: SecretKeySpec? = null
    private var lastError = ""

    fun list(): List<Remote> = synchronized(msgs) { msgs.values.toList() }

    /** Startet die Verbindungsschleife (einmal). Ohne Koppelcode passiert nichts. */
    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        thread(isDaemon = true) {
            var fails = 0
            while (true) {
                val code = Prefs(app).phoneCode
                if (code.isEmpty()) {
                    try { Thread.sleep(5000) } catch (e: InterruptedException) { }
                    continue
                }
                val ok = try {
                    connectOnce(app, code)
                } catch (e: Exception) {
                    val m = e.javaClass.simpleName + ": " + (e.message ?: "").take(60)
                    if (m != lastError) {
                        lastError = m
                        Logger.log(app, "Handy: Verbindung fehlgeschlagen ($m)")
                    }
                    false
                }
                connected = false
                synchronized(msgs) { msgs.clear() }
                NotifCenter.changed()
                // Nach Fehlversuchen länger warten
                fails = if (ok) 0 else minOf(fails + 1, 5)
                try {
                    Thread.sleep(if (ok) 3000L else 4000L * (fails + 1))
                } catch (e: InterruptedException) { }
            }
        }
    }

    /** Neuer Code oder aus: laufende Verbindung beenden, die Schleife verbindet neu. */
    fun restart() {
        try { socket?.close() } catch (e: Exception) { }
    }

    /** Adresse des Handys = Gateway des WLANs, in dem die HU hängt (Hotspot des Handys) */
    @Suppress("DEPRECATION")
    private fun phoneHost(ctx: Context): String? {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        val gw = wm.dhcpInfo?.gateway ?: 0
        if (gw == 0) return null
        return "${gw and 255}.${(gw shr 8) and 255}.${(gw shr 16) and 255}.${(gw shr 24) and 255}"
    }

    private fun connectOnce(ctx: Context, code: String): Boolean {
        val host = phoneHost(ctx) ?: return false
        val k = Crypt.key(code)
        val s = Socket()
        s.connect(InetSocketAddress(host, PORT), 4000)
        s.soTimeout = 45000
        s.tcpNoDelay = true
        socket = s
        out = s.getOutputStream()
        key = k
        var gotAny = false
        try {
            send(JSONObject().put("t", "hello"))
            // Alle 15 Sekunden ein Lebenszeichen, damit beide Seiten eine tote Verbindung merken
            thread(isDaemon = true) {
                while (socket === s && !s.isClosed) {
                    try { Thread.sleep(15000) } catch (e: InterruptedException) { }
                    send(JSONObject().put("t", "ping"))
                }
            }
            val reader = s.getInputStream().bufferedReader(Charsets.UTF_8)
            while (true) {
                val line = reader.readLine() ?: break
                val plain = Crypt.dec(k, line) ?: break
                if (!gotAny) {
                    gotAny = true
                    connected = true
                    lastError = ""
                    Logger.log(ctx, "Handy verbunden")
                    NotifCenter.changed()
                }
                onLine(plain)
            }
        } catch (e: Exception) {
            // Verbindung weg oder Zeitüberschreitung
        } finally {
            try { s.close() } catch (e: Exception) { }
            out = null
            socket = null
            key = null
        }
        if (gotAny) {
            Logger.log(ctx, "Handy getrennt")
        } else if (lastError != "Code falsch") {
            lastError = "Code falsch"
            Logger.log(ctx, "Handy: Verbindung abgewiesen, Koppelcode prüfen")
        }
        return gotAny
    }

    private fun onLine(line: String) {
        try {
            val o = JSONObject(line)
            when (o.optString("t")) {
                "posted" -> {
                    val id = o.optString("id")
                    val r = Remote(
                        id, o.optString("pkg"), o.optString("app"), o.optString("who"),
                        o.optString("text"), o.optLong("time"), o.optBoolean("reply")
                    )
                    synchronized(msgs) { msgs[id] = r }
                    NotifCenter.changed()
                }
                "removed" -> {
                    synchronized(msgs) { msgs.remove(o.optString("id")) }
                    NotifCenter.changed()
                }
            }
        } catch (e: Exception) {
            // ungültige Zeile ignorieren
        }
    }

    private fun send(obj: JSONObject): Boolean {
        val o = out ?: return false
        val k = key ?: return false
        return synchronized(lock) {
            try {
                o.write((Crypt.enc(k, obj.toString()) + "\n").toByteArray(Charsets.UTF_8))
                o.flush()
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    /** Antwort an das Handy geben; es schickt sie über die Antwortfunktion der Nachrichten-App ab. */
    fun sendReply(id: String, text: String): Boolean =
        send(JSONObject().put("t", "reply").put("id", id).put("text", text))

    /** Meldung auf dem Handy und hier entfernen */
    fun dismiss(id: String) {
        synchronized(msgs) { msgs.remove(id) }
        send(JSONObject().put("t", "dismiss").put("id", id))
        NotifCenter.changed()
    }
}
