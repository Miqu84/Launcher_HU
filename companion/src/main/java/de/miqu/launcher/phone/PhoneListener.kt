package de.miqu.launcher.phone

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/**
 * Liest Nachrichten-Meldungen und gibt sie über das WLAN (Hotspot dieses Handys) verschlüsselt
 * an den Launcher im Auto weiter. Ohne den richtigen Koppelcode wird jede Verbindung abgewiesen.
 */
class PhoneListener : NotificationListenerService() {

    companion object {
        const val PORT = 38417
        /** Kennung des Bluetooth-Dienstes, muss in Launcher und Handy-App gleich sein */
        val BT_UUID: UUID = UUID.fromString("5d1a7c3e-9b24-4f68-a0c1-4d6e8f2b7a13")
        @Volatile var status: String = "Dienst nicht aktiv"
        @Volatile var btStatus: String = ""
    }

    private val lock = Any()
    @Volatile private var running = false
    @Volatile private var server: ServerSocket? = null
    @Volatile private var socket: Closeable? = null
    @Volatile private var btRunning = false
    @Volatile private var btServer: android.bluetooth.BluetoothServerSocket? = null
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
        btRunning = false
        try { btServer?.close() } catch (e: Exception) { }
        btServer = null
        try { server?.close() } catch (e: Exception) { }
        try { socket?.close() } catch (e: Exception) { }
        server = null
        socket = null
        out = null
    }

    /** Bluetooth-Weg: der Launcher kann sich ohne Hotspot direkt per Bluetooth verbinden (Geräte müssen gekoppelt sein) */
    private fun startBt() {
        if (btRunning) return
        btRunning = true
        thread(isDaemon = true) {
            while (running && btRunning) {
                try {
                    if (android.os.Build.VERSION.SDK_INT >= 31 &&
                        checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        btStatus = "Bluetooth-Recht fehlt"
                        Thread.sleep(5000)
                        continue
                    }
                    val ad = (getSystemService(BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
                    if (ad == null || !ad.isEnabled) {
                        btStatus = "Bluetooth ist aus"
                        Thread.sleep(5000)
                        continue
                    }
                    val ss = ad.listenUsingRfcommWithServiceRecord("MiQu Nachrichten", BT_UUID)
                    btServer = ss
                    btStatus = "Bluetooth bereit"
                    while (running && btRunning) {
                        val bs = ss.accept()
                        thread(isDaemon = true) {
                            try {
                                handle(bs, bs.inputStream, bs.outputStream, "Bluetooth")
                            } catch (e: Exception) {
                                try { bs.close() } catch (e2: Exception) { }
                            }
                        }
                    }
                } catch (e: Exception) {
                    try { btServer?.close() } catch (e2: Exception) { }
                    btServer = null
                    if (running && btRunning) {
                        btStatus = "Bluetooth-Fehler, neuer Versuch"
                        try { Thread.sleep(3000) } catch (e3: InterruptedException) { }
                    }
                }
            }
        }
    }

    private fun startServer() {
        if (running) return
        running = true
        startBt()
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
                        s.soTimeout = 45000
                        s.tcpNoDelay = true
                        handle(s, s.getInputStream(), s.getOutputStream(), "WLAN")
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

    private fun handle(s: Closeable, inp: InputStream, outs: OutputStream, via: String) {
        val lastRx = AtomicLong(System.currentTimeMillis())
        try {
            val code = Code.get(this)
            val k = Crypt.key(code)
            val reader = inp.bufferedReader(Charsets.UTF_8)
            // Die erste Zeile muss mit dem richtigen Koppelcode verschlüsselt sein
            val first = reader.readLine()?.let { Crypt.dec(k, it) }
            if (first == null || JSONObject(first).optString("t") != "hello") {
                s.close()
                return
            }
            // Eine ältere Verbindung (z. B. WLAN, wenn jetzt Bluetooth kommt) wird beendet
            val old = socket
            if (old != null && old !== s) try { old.close() } catch (e: Exception) { }
            key = k
            socket = s
            out = outs
            status = "Verbunden mit dem Auto ($via)"
            send(JSONObject().put("t", "hello"))
            // Beim Verbinden alle aktuellen Nachrichten schicken
            for (sbn in activeNotifications.orEmpty()) {
                if (Msgs.isMessage(sbn)) Msgs.toJson(this, sbn)?.let { send(it) }
            }
            thread(isDaemon = true) {
                while (socket === s) {
                    try { Thread.sleep(15000) } catch (e: InterruptedException) { }
                    // Bluetooth kennt keine Zeitüberschreitung: kommt lange nichts mehr, Verbindung beenden
                    if (System.currentTimeMillis() - lastRx.get() > 50000) {
                        try { s.close() } catch (e: Exception) { }
                        break
                    }
                    send(JSONObject().put("t", "ping"))
                }
            }
            while (running) {
                val line = reader.readLine() ?: break
                lastRx.set(System.currentTimeMillis())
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
                "getaddr" -> send(addresses())
                "call" -> send(Caller.handle(this, o))
            }
        } catch (e: Exception) {
            // ungültige Zeile ignorieren
        }
    }

    /** Kontakte mit Anschrift für die Navigation im Auto. Nur auf Anfrage und nur mit Kontakt-Recht */
    private fun addresses(): JSONObject {
        val answer = JSONObject().put("t", "addr")
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return answer.put("ok", false).put("why", "perm")
        }
        return try {
            val found = LinkedHashSet<Pair<String, String>>()
            contentResolver.query(
                StructuredPostal.CONTENT_URI,
                arrayOf(StructuredPostal.DISPLAY_NAME, StructuredPostal.FORMATTED_ADDRESS, StructuredPostal.TYPE),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0).orEmpty()
                    val address = c.getString(1).orEmpty().lines().map { it.trim() }
                        .filter { it.isNotEmpty() }.joinToString(", ")
                    if (address.isEmpty()) continue
                    val kind = when (c.getInt(2)) {
                        StructuredPostal.TYPE_HOME -> "privat"
                        StructuredPostal.TYPE_WORK -> "Arbeit"
                        else -> ""
                    }
                    found.add((if (kind.isEmpty() || name.isEmpty()) name else "$name ($kind)") to address)
                }
            }
            val list = org.json.JSONArray()
            for ((n, a) in found) list.put(JSONObject().put("n", n).put("a", a))
            answer.put("ok", true).put("list", list)
        } catch (e: Exception) {
            answer.put("ok", false).put("why", e.javaClass.simpleName)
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
