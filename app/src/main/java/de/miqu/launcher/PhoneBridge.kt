package de.miqu.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import org.json.JSONObject
import java.io.OutputStream
import kotlin.concurrent.thread

/**
 * Verbindung zur Begleit-App "MiQu Nachrichten" auf dem Handy (Bluetooth, ohne Internet).
 * Das Handy schickt Nachrichten-Meldungen, der Launcher schickt Antworten und Löschbefehle zurück.
 */
object PhoneBridge {
    val UUID: java.util.UUID = java.util.UUID.fromString("e7c91e24-c36d-410f-b0ba-6cfcec00f806")

    class Remote(
        val id: String, val pkg: String, val app: String, val who: String,
        val text: String, val time: Long, val canReply: Boolean
    )

    private val msgs = LinkedHashMap<String, Remote>()
    private val lock = Any()
    @Volatile var connected = false
        private set
    @Volatile private var started = false
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var lastResult: Pair<String, Boolean>? = null

    fun list(): List<Remote> = synchronized(msgs) { msgs.values.toList() }

    fun hasPermission(ctx: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 31 ||
            ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Startet die Verbindungsschleife (einmal). Ohne gewähltes Handy passiert nichts. */
    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        thread(isDaemon = true) {
            var fails = 0
            while (true) {
                val prefs = Prefs(app)
                val addr = prefs.phoneAddress
                if (addr.isEmpty() || !hasPermission(app)) {
                    Thread.sleep(5000)
                    continue
                }
                val ok = try {
                    connectOnce(app, addr)
                } catch (e: Exception) {
                    false
                }
                connected = false
                synchronized(msgs) { msgs.clear() }
                NotifCenter.changed()
                // Nach einem Fehlversuch länger warten, damit das Bluetooth der HU nicht dauernd belastet wird
                fails = if (ok) 0 else minOf(fails + 1, 6)
                Thread.sleep(if (ok) 3000L else 8000L * fails)
            }
        }
    }

    /** Neue Geräte-Wahl: laufende Verbindung beenden, die Schleife verbindet neu. */
    fun restart() {
        try { socket?.close() } catch (e: Exception) { }
    }

    @SuppressLint("MissingPermission")
    private fun connectOnce(ctx: Context, addr: String): Boolean {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return false
        if (!adapter.isEnabled) return false
        adapter.cancelDiscovery()
        val device = adapter.getRemoteDevice(addr)
        val s = device.createRfcommSocketToServiceRecord(UUID)
        socket = s
        s.connect()
        out = s.outputStream
        connected = true
        Logger.log(ctx, "Handy verbunden")
        try {
            val reader = s.inputStream.bufferedReader(Charsets.UTF_8)
            while (true) {
                val line = reader.readLine() ?: break
                onLine(line)
            }
        } catch (e: Exception) {
            // Verbindung weg
        } finally {
            try { s.close() } catch (e: Exception) { }
            out = null
            socket = null
        }
        Logger.log(ctx, "Handy getrennt")
        return true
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
                "result" -> lastResult = Pair(o.optString("id"), o.optBoolean("ok"))
            }
        } catch (e: Exception) {
            // ungültige Zeile ignorieren
        }
    }

    private fun send(obj: JSONObject): Boolean {
        val o = out ?: return false
        return synchronized(lock) {
            try {
                o.write((obj.toString() + "\n").toByteArray(Charsets.UTF_8))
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
