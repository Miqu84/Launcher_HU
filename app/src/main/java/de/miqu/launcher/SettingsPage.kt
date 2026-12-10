package de.miqu.launcher

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Einstellungen als Vollbildseite: Kategorien links, Optionen rechts. */
class SettingsPage(private val a: MainActivity) {

    private val names = listOf("Einrichtung", "Startbildschirm", "Hintergründe", "Apps", "Navi-Fenster", "Hilfe")
    private val navItems = ArrayList<TextView>()
    private lateinit var dialog: Dialog
    private lateinit var content: LinearLayout
    private var current = 0

    private val red = 0xFFFF6B6B.toInt()

    fun show() {
        val d = Dialog(a, android.R.style.Theme_Material_NoActionBar)
        dialog = d

        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Colors.BG)
        root.setPadding(a.dp(28), a.dp(16), a.dp(28), a.dp(16))

        val header = LinearLayout(a)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val back = a.label("←", 34f)
        back.setPadding(a.dp(12), a.dp(4), a.dp(24), a.dp(4))
        back.isClickable = true
        back.setOnClickListener { d.dismiss() }
        header.addView(back)
        header.addView(a.label("Einstellungen", 30f, Color.WHITE, true))
        val headerLp = LinearLayout.LayoutParams(MATCH, WRAP)
        headerLp.bottomMargin = a.dp(12)
        root.addView(header, headerLp)

        val body = LinearLayout(a)
        body.orientation = LinearLayout.HORIZONTAL

        val navBox = LinearLayout(a)
        navBox.orientation = LinearLayout.VERTICAL
        names.forEachIndexed { i, n ->
            val tv = a.label(n, 20f)
            tv.setPadding(a.dp(24), a.dp(16), a.dp(16), a.dp(16))
            tv.isClickable = true
            tv.setOnClickListener { select(i) }
            navItems.add(tv)
            val lp = LinearLayout.LayoutParams(MATCH, WRAP)
            lp.bottomMargin = a.dp(6)
            navBox.addView(tv, lp)
        }
        val navScroll = ScrollView(a)
        navScroll.addView(navBox)
        val navLp = LinearLayout.LayoutParams(a.dp(260), MATCH)
        navLp.rightMargin = a.dp(20)
        body.addView(navScroll, navLp)

        content = LinearLayout(a)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(0, 0, a.dp(8), a.dp(16))
        val contentScroll = ScrollView(a)
        contentScroll.addView(content)
        body.addView(contentScroll, LinearLayout.LayoutParams(0, MATCH, 1f))

        root.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))

        d.setContentView(root)
        d.setOnDismissListener { if (a.settings === this) a.settings = null }
        d.window?.setBackgroundDrawable(ColorDrawable(Colors.BG))
        d.show()
        d.window?.setLayout(MATCH, MATCH)
        select(0)
    }

    private fun select(i: Int) {
        current = i
        navItems.forEachIndexed { idx, tv ->
            val on = idx == i
            tv.setTextColor(if (on) Colors.TEAL else Color.WHITE)
            tv.background = if (on) roundedBg(0x332EE6C5, a.dp(24).toFloat()) else null
        }
        render()
    }

    /** Baut die rechte Seite neu auf, z. B. nach der Rückkehr aus den Systemeinstellungen. */
    fun refresh() {
        if (::dialog.isInitialized && dialog.isShowing) render()
    }

    private fun render() {
        content.removeAllViews()
        when (current) {
            0 -> pageSetup()
            1 -> pageHome()
            2 -> pageBackgrounds()
            3 -> pageApps()
            4 -> pageNavi()
            else -> pageHelp()
        }
    }

    // ------------------------------------------------------------ Bausteine

    private fun cardBg(): StateListDrawable {
        val r = a.dp(20).toFloat()
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), roundedBg(0xFF2B3B48.toInt(), r))
            addState(intArrayOf(), roundedBg(Colors.CARD, r))
        }
    }

    private fun addCard(box: View) {
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.bottomMargin = a.dp(10)
        content.addView(box, lp)
    }

    private fun section(text: String) {
        val tv = a.label(text, 18f, Colors.TEAL, true)
        tv.setPadding(a.dp(8), a.dp(6), 0, a.dp(12))
        content.addView(tv)
    }

    private fun note(text: String) {
        val tv = a.label(text, 16f, Colors.WHITE_70)
        tv.setPadding(a.dp(8), a.dp(2), a.dp(8), a.dp(14))
        content.addView(tv)
    }

    private fun cardBox(): LinearLayout {
        val box = LinearLayout(a)
        box.orientation = LinearLayout.HORIZONTAL
        box.gravity = Gravity.CENTER_VERTICAL
        box.background = cardBg()
        box.minimumHeight = a.dp(72)
        box.setPadding(a.dp(24), a.dp(14), a.dp(20), a.dp(14))
        box.isClickable = true
        return box
    }

    private fun texts(title: String, sub: String?): LinearLayout {
        val t = LinearLayout(a)
        t.orientation = LinearLayout.VERTICAL
        t.addView(a.label(title, 20f))
        if (sub != null) {
            val s = a.label(sub, 15f, Colors.WHITE_70)
            s.setPadding(0, a.dp(2), 0, 0)
            t.addView(s)
        }
        return t
    }

    /** Zeile zum Antippen. [status] zeigt einen grünen oder roten Punkt davor. */
    private fun row(title: String, sub: String? = null, status: Boolean? = null, onClick: () -> Unit) {
        val box = cardBox()
        box.setOnClickListener { onClick() }
        if (status != null) {
            val dot = a.label("●", 22f, if (status) Colors.TEAL else red)
            dot.setPadding(0, 0, a.dp(16), 0)
            box.addView(dot)
        }
        box.addView(texts(title, sub), LinearLayout.LayoutParams(0, WRAP, 1f))
        box.addView(a.label("›", 30f, Colors.WHITE_70))
        addCard(box)
    }

    private fun switchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        val sw = Switch(a)
        sw.isChecked = checked
        sw.setOnCheckedChangeListener { _, v -> onChange(v) }
        val box = cardBox()
        box.setOnClickListener { sw.toggle() }
        box.addView(texts(title, sub), LinearLayout.LayoutParams(0, WRAP, 1f))
        box.addView(sw)
        addCard(box)
    }

    // ------------------------------------------------------------ Seiten

    private fun pageSetup() {
        section("Einrichtung")
        row("Einrichtungs-Assistent starten", "Führt Schritt für Schritt durch alle Rechte und Hilfen") {
            dialog.dismiss()
            a.showSetup()
        }
        section("Status")
        val home = Status.isDefaultLauncher(a)
        row("Standard-Startbildschirm", if (home) "Aktiv" else "Nicht aktiv, tippen zum Auswählen", home) {
            a.openSafely(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        val loc = Status.hasLocation(a)
        row("Standort", if (loc) "Erlaubt" else "Nicht erlaubt, tippen zum Erlauben", loc) {
            if (loc) a.openAppInfo(a.packageName) else a.requestLocationIfNeeded()
        }
        val notif = Status.hasNotifAccess(a)
        row("Benachrichtigungszugriff (Musik-Kachel)", if (notif) "Aktiv" else "Nicht aktiv, tippen zum Einschalten", notif) {
            a.openSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        val acc = Status.a11yEnabled(a)
        row("Bedienungshilfe (Navi-Fenster ausrichten)", if (acc) "Aktiv" else "Nicht aktiv, tippen zum Einschalten", acc) {
            a.showA11yHelp()
        }
        val ff = Status.freeformOn(a)
        row("Freeform-Fenster (für schwebendes Navi-Fenster)", if (ff) "An" else "Aus, nur für das Navi-Fenster nötig", ff) {
            a.showFreeformStatus()
        }
    }

    private fun pageHome() {
        section("Startbildschirm")
        val layouts = listOf("Große Kachel links", "Große Kachel rechts", "Große Kachel in der Mitte")
        row("Anordnung ändern", layouts[a.prefs.layoutMode.coerceIn(0, 2)]) { a.chooseLayout() }
        note("Tipp: Lange auf eine Kachel tippen, um sie zu tauschen.")
        section("Kacheln")
        for (i in 0 until Prefs.SLOT_COUNT) {
            val name = if (i == 0) "Große Kachel" else "Kachel $i"
            row(name, a.prefs.slot(i).label) { a.chooseTile(i) }
        }
    }

    private fun pageBackgrounds() {
        section("Hintergründe")
        val cur = a.prefs.background
        Backgrounds.presets.forEachIndexed { i, p ->
            val on = cur == i.toString()
            row(p.name, if (on) "Aktiv" else null, on) {
                a.prefs.background = i.toString()
                a.applyBackground()
            }
        }
        val custom = cur == Backgrounds.CUSTOM
        row(
            "Eigenes Bild wählen",
            if (custom) "Aktiv, tippen zum Ändern" else "Aus Galerie oder Dateien",
            custom
        ) { a.pickBackgroundImage() }
        if (!custom && Backgrounds.hasCustom(a)) {
            row("Zuletzt gewähltes Bild wieder nutzen") {
                a.prefs.background = Backgrounds.CUSTOM
                a.applyBackground()
            }
        }
        note("Die mitgelieferten Hintergründe sind selbst erzeugte Farbverläufe und frei von Lizenzen. Eigene Bilder bleiben auf diesem Gerät.")
    }

    private fun pageApps() {
        section("Apps")
        val nav = a.prefs.navPackage ?: NavApps.default(a)
        row("Navigation", a.appLabel(nav)) { a.chooseNavApp() }
        row("Musik", a.appLabel(a.prefs.mediaPackage)) { a.chooseMediaApp() }
        val n = a.prefs.hidden.size
        row("Versteckte Apps", if (n == 0) "Keine" else "$n versteckt, tippen zum Einblenden") {
            a.showHiddenApps()
        }
        note("Tipp: In der App-Übersicht lange auf eine App tippen, um sie zu verstecken oder die App-Info zu öffnen.")
    }

    private fun pageNavi() {
        section("Navi-Fenster")
        switchRow(
            "Fenster ausrichten",
            "Die Bedienungshilfe schiebt das Navi-Fenster auf die Kachel",
            a.prefs.a11yPlace
        ) { a.prefs.a11yPlace = it }
        switchRow(
            "Automatisch starten",
            "Navi-Fenster beim Öffnen des Launchers starten (nur mit Freeform)",
            a.prefs.autoStartNav
        ) { a.prefs.autoStartNav = it }
        val acc = Status.a11yEnabled(a)
        row("Bedienungshilfe", if (acc) "Aktiv" else "Nicht aktiv, tippen zum Einschalten", acc) {
            a.showA11yHelp()
        }
        section("Freeform")
        row("Freeform aktivieren", "Braucht einmalig ein ADB-Recht") { a.enableFreeform() }
        row("Freeform-Status anzeigen") { a.showFreeformStatus() }
        row("Entwickleroptionen öffnen") { a.openDeveloperOptions() }
    }

    private fun pageHelp() {
        section("Hilfe")
        row("Protokoll teilen", "Diagnose an den Entwickler schicken") { a.shareLog() }
        row("Protokoll kopieren") { a.copyLog() }
        row("Protokoll anzeigen") { a.showLog() }
        section("Info")
        val version = try {
            a.packageManager.getPackageInfo(a.packageName, 0).versionName
        } catch (e: Exception) {
            "?"
        }
        note("MiQu Launcher $version")
    }
}
