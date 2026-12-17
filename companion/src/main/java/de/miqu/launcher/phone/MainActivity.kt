package de.miqu.launcher.phone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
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

/** Einrichtung: Zugriff erlauben, Bluetooth erlauben, das Auto (die HU) auswählen. */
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
        render()
    }

    private fun text(s: String, sp: Float, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

    private fun button(label: String, onClick: () -> Unit): TextView =
        text(label, 18f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFF1E2C37.toInt())
            }
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun hasBt() =
        android.os.Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun listenerOn(): Boolean {
        val s = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return s.contains(packageName)
    }

    private fun add(v: android.view.View, top: Int = 12) {
        box.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(top) })
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun render() {
        box.removeAllViews()
        add(text("MiQu Nachrichten", 28f, Color.WHITE, true), 0)
        add(text("Gibt Nachrichten (WhatsApp, SMS, Telegram …) per Bluetooth an den MiQu Car Launcher im Auto weiter. " +
            "Antworten per Sprache gehen über dieses Handy zurück. Es läuft alles direkt zwischen Handy und Auto, nichts über das Internet.", 15f, 0xFFB0BEC5.toInt()))

        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val huName = prefs.getString("hu_name", "") ?: ""
        val huAddr = prefs.getString("hu", "") ?: ""

        add(text("1. Benachrichtigungszugriff: " + if (listenerOn()) "aktiv" else "AUS", 17f,
            if (listenerOn()) 0xFF2EE6C5.toInt() else 0xFFFF6B6B.toInt(), true), 24)
        add(button("Benachrichtigungszugriff öffnen") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        add(text("Ist der Schalter grau: App-Info öffnen, oben rechts die drei Punkte, „Eingeschränkte Einstellungen zulassen“.", 13f, 0xFF90A4AE.toInt()), 6)

        add(text("2. Bluetooth-Recht: " + if (hasBt()) "erteilt" else "fehlt", 17f,
            if (hasBt()) 0xFF2EE6C5.toInt() else 0xFFFF6B6B.toInt(), true), 24)
        if (!hasBt()) {
            add(button("Bluetooth erlauben") {
                requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
            })
        }

        add(text("3. Auto (HU): " + if (huAddr.isEmpty()) "nicht gewählt" else huName.ifEmpty { huAddr }, 17f,
            if (huAddr.isEmpty()) 0xFFFF6B6B.toInt() else 0xFF2EE6C5.toInt(), true), 24)
        add(button("Auto auswählen (gekoppeltes Gerät)") { chooseDevice() })
        add(text("Das Auto muss vorher in den Bluetooth-Einstellungen mit dem Handy gekoppelt sein.", 13f, 0xFF90A4AE.toInt()), 6)

        add(text("4. Akku", 17f, Color.WHITE, true), 24)
        add(button("Akku-Einschränkung für diese App aufheben") {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS))
            }
        })
        add(text("Bei Xiaomi zusätzlich in der App-Info „Autostart“ erlauben und den Akku auf „Keine Einschränkungen“ stellen, sonst beendet das Handy den Dienst.", 13f, 0xFF90A4AE.toInt()), 6)

        add(text("Status: " + PhoneListener.status, 16f, Color.WHITE), 28)
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun chooseDevice() {
        if (!hasBt()) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
            return
        }
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val devices = adapter?.bondedDevices?.toList().orEmpty()
        if (devices.isEmpty()) {
            AlertDialog.Builder(this).setMessage("Es sind keine gekoppelten Geräte vorhanden. Bitte das Auto zuerst in den Bluetooth-Einstellungen koppeln.")
                .setPositiveButton("OK", null).show()
            return
        }
        val names = devices.map { (it.name ?: it.address) + "\n" + it.address }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Auto auswählen")
            .setItems(names) { _, i ->
                getSharedPreferences("cfg", MODE_PRIVATE).edit()
                    .putString("hu", devices[i].address).putString("hu_name", devices[i].name ?: "").apply()
                render()
            }.show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }
}
