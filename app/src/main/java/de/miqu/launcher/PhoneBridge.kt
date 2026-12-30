package de.miqu.launcher

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import java.net.Inet4Address
import org.json.JSONObject
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/**
 * Verbindung zur Begleit-App "MiQu Nachrichten" auf dem Handy (WLAN, verschlüsselt, ohne Internet).
 * Die HU hängt im Hotspot des Handys und verbindet sich mit dessen Adresse (dem Gateway).
 * Das Handy schickt Nachrichten-Meldungen, der Launcher schickt Antworten und Löschbefehle zurück.
 */
object PhoneBridge {
    const val PORT = 38417
    /** Kennung des Bluetooth-Dienstes der Handy-App, muss dort gleich sein */
    val BT_UUID: UUID = UUID.fromString("5d1a7c3e-9b24-4f68-a0c1-4d6e8f2b7a13")

    /** Eine offene Verbindung zum Handy, über Bluetooth oder WLAN */
    private class Link(val closer: Closeable, val inp: InputStream, val outs: OutputStream, val desc: String)

    class Remote(
        val id: String, val pkg: String, val app: String, val who: String,
        val text: String, val time: Long, val canReply: Boolean
    )

    private val msgs = LinkedHashMap<String, Remote>()
    /** Hier weggewischte Meldungen (Schlüssel -> Zeit der Nachricht): kommen sie vom Handy noch einmal, werden sie ignoriert */
    /** Weggewischte Meldung: Zeit, Text und Zeitpunkt des Wischens, dazu wie oft der Löschbefehl wiederholt wurde */
    private class Gone(val time: Long, val text: String, val at: Long, var tries: Int = 0)
    private val dismissed = HashMap<String, Gone>()
    private val lock = Any()
    @Volatile var connected = false
        private set
    @Volatile private var started = false
    @Volatile private var socket: Closeable? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var key: SecretKeySpec? = null
    @Volatile private var appCtx: Context? = null
    private val waiting = mutableSetOf<String>()
    private var lastError = ""

    fun list(): List<Remote> = synchronized(msgs) { msgs.values.toList() }

    /** Startet die Verbindungsschleife (einmal). Ohne Koppelcode passiert nichts. */
    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        appCtx = app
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
                    setStatus(app, "Fehler " + e.javaClass.simpleName + ": " + (e.message ?: "").take(60))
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

    @Volatile var lastStatus: String = ""
        private set

    private fun setStatus(ctx: Context, text: String) {
        lastStatus = text
        if (text != lastError) {
            lastError = text
            Logger.log(ctx, "Handy: $text")
            NotifCenter.changed()
        }
    }

    /** Versucht, das gekoppelte Handy per Bluetooth zu erreichen (ohne Hotspot). Null, wenn das nicht klappt. */
    @android.annotation.SuppressLint("MissingPermission")
    private fun btConnect(ctx: Context): Link? {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 &&
                ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                btNote = "Bluetooth-Recht fehlt"
                return null
            }
            val ad = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)?.adapter
            if (ad == null) { btNote = "kein Bluetooth"; return null }
            if (!ad.isEnabled) { btNote = "Bluetooth aus"; return null }
            val bonded = ad.bondedDevices.orEmpty().toList()
            // Zuerst Geräte der Klasse Handy, gibt es keine, alle gekoppelten
            val phones = bonded.filter {
                it.bluetoothClass?.majorDeviceClass == android.bluetooth.BluetoothClass.Device.Major.PHONE
            }
            val cands = if (phones.isNotEmpty()) phones else bonded
            if (cands.isEmpty()) { btNote = "kein Gerät gekoppelt"; return null }
            try { ad.cancelDiscovery() } catch (e: Exception) { }
            for (d in cands) {
                val sock = try { d.createRfcommSocketToServiceRecord(BT_UUID) } catch (e: Exception) { continue }
                val done = java.util.concurrent.atomic.AtomicBoolean(false)
                // Ein Verbindungsversuch kann lange hängen: nach 8 Sekunden abbrechen, damit der Hotspot-Weg nicht wartet
                thread(isDaemon = true) {
                    try { Thread.sleep(8000) } catch (e: InterruptedException) { }
                    if (!done.get()) try { sock.close() } catch (e: Exception) { }
                }
                try {
                    sock.connect()
                    done.set(true)
                    btNote = ""
                    return Link(sock, sock.inputStream, sock.outputStream, "Bluetooth (" + (d.name ?: "Handy") + ")")
                } catch (e: Exception) {
                    done.set(true)
                    try { sock.close() } catch (e2: Exception) { }
                    btNote = "Handy per Bluetooth nicht erreichbar"
                }
            }
        } catch (e: Exception) {
            btNote = "Bluetooth-Fehler " + e.javaClass.simpleName
        }
        return null
    }

    @Volatile private var btNote = ""

    /** Mögliche Adressen des Handys im WLAN: Gateway (Hotspot), Standardrouten, sonst x.y.z.1 des eigenen Netzes */
    @Suppress("DEPRECATION")
    private fun hosts(ctx: Context): List<String> {
        val out = LinkedHashSet<String>()
        val own = HashSet<String>()
        try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val gw = wm?.dhcpInfo?.gateway ?: 0
            if (gw != 0) out.add("${gw and 255}.${(gw shr 8) and 255}.${(gw shr 16) and 255}.${(gw shr 24) and 255}")
        } catch (e: Exception) { }
        val guesses = LinkedHashSet<String>()
        try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            for (n in cm?.allNetworks.orEmpty()) {
                val lp = cm?.getLinkProperties(n) ?: continue
                for (r in lp.routes) {
                    val g = r.gateway
                    if (r.isDefaultRoute && g is Inet4Address && !g.isAnyLocalAddress) g.hostAddress?.let { out.add(it) }
                }
                for (la in lp.linkAddresses) {
                    val a = la.address
                    if (a is Inet4Address && a.isSiteLocalAddress) {
                        a.hostAddress?.let { own.add(it) }
                        val bt = a.address
                        guesses.add("${bt[0].toInt() and 255}.${bt[1].toInt() and 255}.${bt[2].toInt() and 255}.1")
                    }
                }
            }
        } catch (e: Exception) { }
        out.addAll(guesses)
        out.removeAll(own)
        return out.toList()
    }

    private fun connectOnce(ctx: Context, code: String): Boolean {
        val k = Crypt.key(code)
        var link: Link? = btConnect(ctx)
        if (link == null) {
            val list = hosts(ctx)
            val bt = if (btNote.isEmpty()) "" else " ($btNote)"
            if (list.isEmpty()) {
                setStatus(ctx, "Kein WLAN gefunden, ist die HU im Hotspot des Handys?$bt")
                return false
            }
            for (h in list) {
                val t = Socket()
                try {
                    t.connect(InetSocketAddress(h, PORT), 2500)
                    t.soTimeout = 45000
                    t.tcpNoDelay = true
                    link = Link(t, t.getInputStream(), t.getOutputStream(), h)
                    break
                } catch (e: Exception) {
                    try { t.close() } catch (e2: Exception) { }
                }
            }
            if (link == null) {
                setStatus(ctx, "Handy nicht erreichbar (versucht: " + list.joinToString(", ") + ")$bt")
                return false
            }
        }
        val s: Closeable = link.closer
        val usedHost = link.desc
        val lastRx = AtomicLong(System.currentTimeMillis())
        socket = s
        out = link.outs
        key = k
        var gotAny = false
        var reason = "Handy hat die Verbindung beendet"
        val since = System.currentTimeMillis()
        try {
            send(JSONObject().put("t", "hello"))
            // Alle 15 Sekunden ein Lebenszeichen, damit beide Seiten eine tote Verbindung merken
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
            val reader = link.inp.bufferedReader(Charsets.UTF_8)
            while (true) {
                val line = reader.readLine() ?: break
                lastRx.set(System.currentTimeMillis())
                val plain = Crypt.dec(k, line)
                if (plain == null) {
                    reason = "Zeile nicht entschlüsselbar"
                    break
                }
                if (!gotAny) {
                    gotAny = true
                    connected = true
                    setStatus(ctx, "Verbunden mit $usedHost")
                    NotifCenter.changed()
                    thread(isDaemon = true) {
                        try { Thread.sleep(1500) } catch (e: InterruptedException) { }
                        flushQueue()
                    }
                }
                onLine(plain)
            }
        } catch (e: java.net.SocketTimeoutException) {
            reason = "keine Daten vom Handy (Zeitüberschreitung)"
        } catch (e: Exception) {
            reason = "Netzwerkfehler " + e.javaClass.simpleName
        } finally {
            try { s.close() } catch (e: Exception) { }
            out = null
            socket = null
            key = null
        }
        if (gotAny) {
            val secs = (System.currentTimeMillis() - since) / 1000
            // Der Zeitstempel im Text sorgt dafür, dass jede Trennung ins Protokoll kommt
            setStatus(ctx, "Getrennt nach $secs s: $reason, neuer Versuch")
        } else {
            setStatus(ctx, "Handy erreicht ($usedHost), aber vom Handy abgewiesen: Koppelcode prüfen")
        }
        return gotAny
    }

    private fun onLine(line: String) {
        try {
            val o = JSONObject(line)
            when (o.optString("t")) {
                "posted" -> {
                    val id = o.optString("id")
                    val now = System.currentTimeMillis()
                    val done = synchronized(msgs) {
                        dismissed.values.removeAll { now - it.at > 10 * 60 * 1000 }
                        dismissed[id]
                    }
                    // Dieselbe Meldung (gleiche Zeit) oder nach dem Wischen sofort wieder eingestellt (gleicher Text,
                    // z. B. Telegram): nicht erneut anzeigen und den Löschbefehl wiederholen, höchstens dreimal
                    if (done != null && (done.time == o.optLong("time") ||
                            (done.text == o.optString("text") && now - done.at < 2 * 60 * 1000))
                    ) {
                        if (done.tries < 3) {
                            done.tries++
                            send(JSONObject().put("t", "dismiss").put("id", id))
                        }
                        return
                    }
                    val r = Remote(
                        id, o.optString("pkg"), o.optString("app"), o.optString("who"),
                        o.optString("text"), o.optLong("time"), o.optBoolean("reply")
                    )
                    synchronized(msgs) { msgs[id] = r }
                    NotifCenter.changed()
                }
                "result" -> {
                    val ok = o.optBoolean("ok")
                    val who = o.optString("who")
                    val why = o.optString("why")
                    synchronized(waiting) { waiting.remove(o.optString("id")) }
                    Logger.log(
                        appCtx ?: return,
                        "Handy: Antwort " + (if (ok) "an \"$who\" an WhatsApp & Co. übergeben" else "nicht gesendet: $why")
                    )
                    toast(
                        if (ok) (if (who.isEmpty()) tr("Antwort gesendet") else tr("Antwort gesendet an") + " " + who)
                        else tr("Senden nicht möglich, bitte in der App antworten") + (if (why.isEmpty()) "" else " ($why)")
                    )
                }
                "callres" -> {
                    val a = o.optJSONArray("choices")
                    val choices = (0 until (a?.length() ?: 0)).map {
                        val x = a!!.getJSONObject(it)
                        x.optString("key") to x.optString("title")
                    }
                    val res = CallResult(o.optBoolean("ok"), o.optString("who"), o.optString("why"), choices)
                    // Keine Namen ins Protokoll
                    appCtx?.let { Logger.log(it, "Handy: Anruf " + if (res.ok) "gestartet" else if (choices.isNotEmpty()) "braucht Auswahl (${choices.size})" else "nicht möglich (${res.why})") }
                    finishCall(res)
                }
                "addr" -> {
                    val a = o.optJSONArray("list")
                    val list = (0 until (a?.length() ?: 0)).map {
                        val x = a!!.getJSONObject(it)
                        x.optString("n") to x.optString("a")
                    }.filter { it.second.isNotBlank() }
                    val ok = o.optBoolean("ok")
                    appCtx?.let { Logger.log(it, "Handy: " + if (ok) "${list.size} Adressen empfangen" else "Adressen nicht gelesen (${o.optString("why")})") }
                    finishAddresses(
                        if (ok) list else null,
                        if (ok) "" else tr("Bitte in MiQu Nachrichten am Handy den Zugriff auf die Kontakte erlauben.")
                    )
                }
                "removed" -> {
                    // Der Eintrag in "dismissed" bleibt bewusst stehen: manche Apps stellen die Meldung gleich neu ein
                    synchronized(msgs) { msgs.remove(o.optString("id")) }
                    NotifCenter.changed()
                }
            }
        } catch (e: Exception) {
            // ungültige Zeile ignorieren
        }
    }

    private fun toast(text: String) {
        val c = appCtx ?: return
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(c, text, android.widget.Toast.LENGTH_LONG).show()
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
    /** Antwort, die wegen fehlender Verbindung wartet, bis das Handy wieder erreichbar ist */
    private class Queued(val id: String, val text: String, val time: Long)
    private val queue = mutableListOf<Queued>()

    private fun flushQueue() {
        val due = synchronized(queue) {
            val l = queue.filter { System.currentTimeMillis() - it.time < 10 * 60 * 1000 }
            queue.clear(); l
        }
        for (q in due) {
            appCtx?.let { Logger.log(it, "Handy: vorgemerkte Antwort wird jetzt gesendet") }
            sendReply(q.id, q.text)
        }
    }

    private var addressDone: ((List<Pair<String, String>>?, String) -> Unit)? = null

    private fun finishAddresses(list: List<Pair<String, String>>?, error: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val done = addressDone
            addressDone = null
            done?.invoke(list, error)
        }
    }

    /** Alle Kontakte mit Adresse vom Handy holen (Name und Anschrift). Antwort kommt auf dem Haupt-Thread */
    fun requestAddresses(done: (List<Pair<String, String>>?, String) -> Unit) {
        if (!connected || out == null) {
            done(null, tr("Handy nicht verbunden."))
            return
        }
        addressDone = done
        appCtx?.let { Logger.log(it, "Handy: Adressen angefordert") }
        // Senden nicht auf dem Haupt-Thread
        kotlin.concurrent.thread { send(JSONObject().put("t", "getaddr")) }
        // Eine ältere Nachrichten-App kennt die Anfrage nicht und antwortet nie
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (addressDone === done) {
                appCtx?.let { Logger.log(it, "Handy: keine Antwort auf die Adress-Anfrage") }
                finishAddresses(null, tr("Keine Antwort vom Handy. Bitte MiQu Nachrichten am Handy aktualisieren."))
            }
        }, 15_000L)
    }

    /** Antwort des Handys auf einen Anrufwunsch. choices: Schlüssel und Beschriftung, Nummern bleiben auf dem Handy */
    class CallResult(val ok: Boolean, val who: String, val why: String, val choices: List<Pair<String, String>>)

    private var callDone: ((CallResult) -> Unit)? = null

    private fun finishCall(res: CallResult) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val done = callDone
            callDone = null
            done?.invoke(res)
        }
    }

    /** Das Handy soll anrufen: nach gesprochenem Namen oder mit dem Schlüssel aus der Auswahl */
    fun requestCall(name: String?, key: String?, done: (CallResult) -> Unit) {
        // Ein Anruf wird nie vorgemerkt: er käme sonst irgendwann später
        if (!connected || out == null) {
            done(CallResult(false, "", "offline", emptyList()))
            return
        }
        callDone = done
        appCtx?.let { Logger.log(it, "Handy: Anruf angefordert") }
        val msg = JSONObject().put("t", "call")
        if (name != null) msg.put("name", name)
        if (key != null) msg.put("key", key)
        kotlin.concurrent.thread { send(msg) }
        // Eine ältere Nachrichten-App kennt die Anfrage nicht und antwortet nie
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (callDone === done) {
                appCtx?.let { Logger.log(it, "Handy: keine Antwort auf den Anrufwunsch") }
                finishCall(CallResult(false, "", "old", emptyList()))
            }
        }, 10_000L)
    }

    private val noticeDue = mutableSetOf<String>()

    /** Hinweis erst, wenn die Antwort nach 10 s noch wartet. Kurze Aussetzer bleiben so unsichtbar */
    private fun noteIfStillQueued(id: String) {
        if (!synchronized(noticeDue) { noticeDue.add(id) }) return
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            synchronized(noticeDue) { noticeDue.remove(id) }
            if (synchronized(queue) { queue.any { it.id == id } }) {
                appCtx?.let { Logger.log(it, "Handy: Antwort wartet seit 10 s, Hinweis angezeigt") }
                toast(tr("Handy nicht verbunden. Die Antwort wird gesendet, sobald die Verbindung steht."))
            }
        }, 10_000L)
    }

    fun sendReply(id: String, text: String): Boolean {
        if (!connected || out == null) {
            // Keine Verbindung: nicht verwerfen, sondern senden, sobald das Handy wieder da ist
            synchronized(queue) { queue.add(Queued(id, text, System.currentTimeMillis())) }
            appCtx?.let { Logger.log(it, "Handy: Antwort vorgemerkt, keine Verbindung") }
            noteIfStillQueued(id)
            return true
        }
        val r = synchronized(msgs) { msgs[id] }
        val sent = send(
            JSONObject().put("t", "reply").put("id", id).put("text", text)
                .put("who", r?.who.orEmpty()).put("pkg", r?.pkg.orEmpty())
        )
        if (!sent) {
            // Die Verbindung war schon tot, ohne dass es aufgefallen ist: vormerken und neu verbinden
            synchronized(queue) { queue.add(Queued(id, text, System.currentTimeMillis())) }
            appCtx?.let { Logger.log(it, "Handy: Senden fehlgeschlagen, Antwort vorgemerkt, Verbindung wird erneuert") }
            try { socket?.close() } catch (e: Exception) { }
            noteIfStillQueued(id)
            return true
        }
        if (sent) {
            // Kommt keine Rückmeldung, ist die Verbindung vermutlich unbemerkt abgerissen
            synchronized(waiting) { waiting.add(id) }
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                val still = synchronized(waiting) { waiting.remove(id) }
                if (still) {
                    appCtx?.let { Logger.log(it, "Handy: Antwort ohne Rückmeldung nach 8 s, Verbindung vermutlich unterbrochen") }
                    toast(tr("Keine Rückmeldung vom Handy. Die Antwort kam vermutlich nicht an, bitte erneut senden."))
                }
            }, 8000)
        }
        return sent
    }

    /** Meldung auf dem Handy und hier entfernen */
    fun dismiss(id: String) {
        synchronized(msgs) {
            msgs[id]?.let { dismissed[id] = Gone(it.time, it.text, System.currentTimeMillis()) }
            msgs.remove(id)
        }
        send(JSONObject().put("t", "dismiss").put("id", id))
        NotifCenter.changed()
    }
}
