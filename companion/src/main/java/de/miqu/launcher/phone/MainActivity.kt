package de.miqu.launcher.phone

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Einrichtung: Zugriff erlauben, Koppelcode im Auto eingeben, Akku-Einschränkung aufheben. */
class MainActivity : Activity() {

    private lateinit var box: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(28), dp(20), dp(28))
        scroll.addView(box)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        // Läuft der Dienst trotz erlaubtem Zugriff nicht (z. B. nach einem Update), neu anmelden lassen
        if (listenerOn() && PhoneListener.status == "Dienst nicht aktiv") {
            try {
                android.service.notification.NotificationListenerService.requestRebind(
                    android.content.ComponentName(this, PhoneListener::class.java)
                )
            } catch (e: Exception) { }
        }
        render()
    }

    private fun label(s: String, sp: Float, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

    private fun button(s: String, onClick: () -> Unit): TextView =
        label(s, 18f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFF1E2C37.toInt())
            }
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun listenerOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return s.contains(packageName)
    }

    private fun add(v: android.view.View, top: Int = 12) {
        box.addView(
            v,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(top) }
        )
    }

    private fun openAppInfo() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS))
        }
    }

    /** Akku-Seite dieser App: bei Xiaomi/HyperOS die Seite „Energiesparmodus pro App", sonst der Android-Dialog */
    private fun openBattery() {
        try {
            val i = Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
            i.setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
            i.putExtra("package_name", packageName)
            i.putExtra("package_label", getString(applicationInfo.labelRes))
            startActivity(i)
            return
        } catch (e: Exception) {
            // keine Xiaomi-Seite: weiter mit Android
        }
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            openAppInfo()
        }
    }

    /** Autostart-Seite von Xiaomi/HyperOS, sonst die App-Info */
    private fun openAutostart() {
        try {
            val i = Intent()
            i.setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
            startActivity(i)
        } catch (e: Exception) {
            openAppInfo()
        }
    }

    private fun sendTest() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
            return
        }
        TestMsg.send(this)
        android.widget.Toast.makeText(this, "Testnachricht gesendet", android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 8) render()
        if (requestCode == 10) render()
        if (requestCode == 9) {
            // Fragt Android nicht mehr nach, hilft nur noch die App-Info
            if (grantResults.firstOrNull() != android.content.pm.PackageManager.PERMISSION_GRANTED &&
                !shouldShowRequestPermissionRationale(android.Manifest.permission.READ_CONTACTS)
            ) openAppInfo()
            render()
        }
        if (requestCode == 7 && grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) sendTest()
    }

    /** Gekoppelte Geräte zur Auswahl anbieten */
    private fun chooseDevice() {
        val list = try {
            (getSystemService(BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter?.bondedDevices
                ?.map { (it.name ?: it.address) to it.address }.orEmpty().sortedBy { it.first.lowercase() }
        } catch (e: SecurityException) {
            emptyList()
        }
        if (list.isEmpty()) {
            android.widget.Toast.makeText(this, "Keine Geräte: Bluetooth einschalten und Recht erlauben (Punkt 3)",
                android.widget.Toast.LENGTH_LONG).show()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Bluetooth-Gerät im Auto")
            .setItems(list.map { it.first }.toTypedArray()) { _, i ->
                Hotspot.prefs(this).edit().putString("hs_dev", list[i].second).putString("hs_name", list[i].first).apply()
                render()
            }
            .show()
    }

    /** Test mit Wartezeit, damit man das Handy vorher sperren kann */
    private fun testHotspot(on: Boolean) {
        if (!Hotspot.serviceEnabled(this)) {
            android.widget.Toast.makeText(this, "Erst die Bedienungshilfe einschalten",
                android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        Hotspot.log(this, "Test: " + if (on) "einschalten" else "ausschalten")
        HotspotService.request(this, on, 10000L)
        android.widget.Toast.makeText(this, "Startet in 10 Sekunden, du kannst das Handy jetzt sperren",
            android.widget.Toast.LENGTH_LONG).show()
    }

    private fun renderHotspot(good: Int, bad: Int, dim: Int) {
        val p = Hotspot.prefs(this)
        val auto = p.getBoolean("hs_auto", false)
        val off = p.getBoolean("hs_off", true)
        val service = Hotspot.serviceEnabled(this)
        add(label("8. Hotspot automatisch (Test)", 17f, Color.WHITE, true), 24)
        add(label("Schaltet den Hotspot ein, sobald sich das gewählte Bluetooth-Gerät verbindet. Die Hotspot-Kachel muss in den Schnelleinstellungen liegen, am besten auf der ersten Seite.", 13f, dim), 6)
        add(button("Automatik: " + if (auto) "AN" else "AUS") {
            p.edit().putBoolean("hs_auto", !auto).apply()
            render()
        })
        add(button("Beim Trennen ausschalten (nach 30 s): " + if (off) "AN" else "AUS") {
            p.edit().putBoolean("hs_off", !off).apply()
            render()
        })
        add(button("Gerät: " + p.getString("hs_name", "noch keins gewählt")) { chooseDevice() })
        add(label("Bedienungshilfe: " + if (service) "aktiv" else "AUS", 16f, if (service) good else bad, true), 12)
        add(button("Bedienungshilfen öffnen") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        add(label("Dort „MiQu Hotspot automatisch“ einschalten. Ist der Schalter grau: App-Info, drei Punkte, „Eingeschränkte Einstellungen zulassen“.", 13f, dim), 6)
        add(button("Test: Hotspot einschalten") { testHotspot(true) })
        add(button("Test: Hotspot ausschalten") { testHotspot(false) })
        add(label("Verlauf (zum Aktualisieren antippen):\n" + p.getString("hs_log", "noch leer"), 13f, dim).apply {
            setOnClickListener { render() }
        }, 12)
    }

    private fun render() {
        box.removeAllViews()
        val good = 0xFF2EE6C5.toInt()
        val bad = 0xFFFF6B6B.toInt()
        val dim = 0xFF90A4AE.toInt()
        add(label("MiQu Nachrichten", 28f, Color.WHITE, true), 0)
        add(label("Gibt Nachrichten (WhatsApp, SMS, Telegram …) verschlüsselt per Bluetooth oder WLAN an den MiQu Car Launcher im Auto weiter. " +
            "Antworten per Sprache gehen über dieses Handy zurück. Es läuft alles direkt zwischen Handy und Auto, nichts über das Internet.", 15f, 0xFFB0BEC5.toInt()))

        add(label("1. Benachrichtigungszugriff: " + if (listenerOn()) "aktiv" else "AUS", 17f,
            if (listenerOn()) good else bad, true), 24)
        add(button("Benachrichtigungszugriff öffnen") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        add(label("Ist der Schalter grau: App-Info öffnen, oben rechts die drei Punkte, „Eingeschränkte Einstellungen zulassen“.", 13f, dim), 6)
        add(label("Nach jedem Update dieser App: den Zugriff einmal aus- und wieder einschalten, sonst läuft der Dienst nicht.", 13f, 0xFFFFC857.toInt()), 6)

        add(label("2. Koppelcode", 17f, Color.WHITE, true), 24)
        add(label(Code.pretty(Code.get(this)), 34f, good, true), 8)
        add(label("Diesen Code im Auto eingeben: Launcher, Einstellungen, Apps, „Handy für Nachrichten“. Ohne den Code nimmt das Handy keine Verbindung an.", 13f, dim), 6)
        add(button("Neuen Code erzeugen") {
            Code.renew(this)
            render()
        })

        add(label("3. Verbindung zum Auto", 17f, Color.WHITE, true), 24)
        val btOk = android.os.Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
        add(label("Bluetooth: " + if (btOk) "erlaubt" else "Recht fehlt", 16f, if (btOk) good else bad, true), 8)
        if (!btOk) add(button("Bluetooth-Recht erlauben") {
            requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), 8)
        })
        add(label("Ist die HU mit diesem Handy per Bluetooth gekoppelt, verbindet sich der Launcher darüber, auch ohne Hotspot. " +
            "Sonst nimmt er den WLAN-Hotspot dieses Handys. Karte und Verkehr brauchen weiterhin den Hotspot.", 13f, dim), 6)

        add(label("4. Akku und Autostart", 17f, Color.WHITE, true), 24)
        add(label("Damit das Handy den Dienst im Hintergrund nicht beendet: Akku auf „Keine Einschränkungen“ stellen und Autostart erlauben.", 13f, dim), 6)
        add(button("Akku: Keine Einschränkungen") { openBattery() })
        add(button("Autostart erlauben (Xiaomi)") { openAutostart() })
        add(button("App-Info öffnen") { openAppInfo() })
        add(label("Bei HyperOS: App-Info > Autostart einschalten und unter Akku „Keine Einschränkungen“ wählen. Die Seiten heißen je nach Version etwas anders.", 13f, dim), 6)

        add(label("5. Testen", 17f, Color.WHITE, true), 24)
        add(button("Testnachricht ans Auto schicken") { sendTest() })
        add(label("Schickt eine Meldung an dieses Handy. Im Auto sollte die Glocke einen roten Punkt zeigen, und du kannst per Sprache darauf antworten.", 13f, dim), 6)

        val contactsOk = checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        add(label("6. Adressen für die Navigation (freiwillig)", 17f, Color.WHITE, true), 24)
        add(label("Kontakte: " + if (contactsOk) "erlaubt" else "nicht erlaubt", 16f, if (contactsOk) good else dim, true), 8)
        if (!contactsOk) add(button("Zugriff auf Kontakte erlauben") {
            requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS), 9)
        })
        add(label("Nur dann kann der Launcher im Auto Namen und Anschriften aus dem Telefonbuch laden. Telefonnummern werden nicht übertragen.", 13f, dim), 6)

        val callOk = Caller.allowed(this)
        add(label("7. Anrufen aus dem Auto (freiwillig)", 17f, Color.WHITE, true), 24)
        add(label("Anrufen: " + if (callOk) "erlaubt" else "nicht erlaubt", 16f, if (callOk) good else dim, true), 8)
        if (!callOk) add(button("Anrufen erlauben") {
            requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.CALL_PHONE), 10)
        })
        add(label("Im Launcher auf das Mikrofon tippen und „Ruf … an“ sagen. Dieses Handy sucht den Kontakt und wählt. Telefonnummern werden nicht ins Auto übertragen.", 13f, dim), 6)

        renderHotspot(good, bad, dim)

        add(label("Status: " + PhoneListener.status, 16f, Color.WHITE), 28)
        if (PhoneListener.btStatus.isNotEmpty()) add(label(PhoneListener.btStatus, 13f, dim), 4)
    }
}
