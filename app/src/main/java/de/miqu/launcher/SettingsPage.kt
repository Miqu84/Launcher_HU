package de.miqu.launcher

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Einstellungen als Vollbildseite: Kategorien links, Optionen rechts. */
class SettingsPage(private val a: MainActivity, startPage: Int = -1, private val startScroll: Int = 0) {

    private val names = listOf(
        "Einrichtung", "Startbildschirm und Darstellung", "Darstellung", "Hintergründe und Display",
        "Uhr & Wetter", "Geschwindigkeit", "Status-Kachel", "Apps", "Karte", "Info und Hilfe", "Autostart"
    )
    private val navItems = ArrayList<TextView>()
    private val navPages = ArrayList<Int>()
    private lateinit var dialog: Dialog
    private lateinit var content: LinearLayout
    private var current = startPage

    /** Aktuell gezeigte Kategorie */
    val page: Int get() = current

    /** Aktuelle Scrollposition der rechten Seite */
    val scroll: Int get() = if (::contentScroll.isInitialized) contentScroll.scrollY else 0

    fun close() {
        if (::dialog.isInitialized) dialog.dismiss()
    }

    companion object {
        const val PAGE_CLOCK = 4
        const val PAGE_SPEED = 5
        const val PAGE_STATUS = 6
        const val PAGE_AUTOSTART = 10
        const val AUTOSTART_LAST = "@last"
    }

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
        header.addView(a.label("Einstellungen", 30f, Colors.TEXT, true))
        val headerLp = LinearLayout.LayoutParams(MATCH, WRAP)
        headerLp.bottomMargin = a.dp(12)
        root.addView(header, headerLp)

        val body = LinearLayout(a)
        body.orientation = LinearLayout.HORIZONTAL

        val navBox = LinearLayout(a)
        navBox.orientation = LinearLayout.VERTICAL
        // Nach der ersten Einrichtung rutscht "Einrichtung" nach unten, direkt über "Info und Hilfe"
        // "Darstellung" (2) steckt jetzt in "Startbildschirm und Darstellung" (1)
        val order = if (a.prefs.setupDone) listOf(1, 3, 10, 4, 5, 6, 7, 8, 0, 9) else listOf(0, 1, 3, 10, 4, 5, 6, 7, 8, 9)
        // Ohne Vorgabe beginnt die Liste immer ganz oben
        if (current < 0) current = order.first()
        order.forEach { i ->
            val n = names[i]
            navPages.add(i)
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
        val navLp = LinearLayout.LayoutParams(minOf(a.dp(260), (a.resources.displayMetrics.widthPixels * 0.3f).toInt()), MATCH)
        navLp.rightMargin = a.dp(20)
        body.addView(navScroll, navLp)

        content = LinearLayout(a)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(0, 0, a.dp(8), a.dp(16))
        contentScroll = ScrollView(a)
        contentScroll.addView(content)
        body.addView(contentScroll, LinearLayout.LayoutParams(0, MATCH, 1f))

        root.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))

        d.setContentView(root)
        d.setOnDismissListener { if (a.settings === this) a.settings = null }
        d.window?.setBackgroundDrawable(ColorDrawable(Colors.BG))
        d.show()
        d.window?.setLayout(MATCH, MATCH)
        select(if (current == 2) 1 else current)
        if (startScroll > 0) contentScroll.post { contentScroll.scrollTo(0, startScroll) }
    }

    private lateinit var contentScroll: ScrollView

    private fun select(i: Int) {
        current = i
        navItems.forEachIndexed { idx, tv ->
            val on = navPages.getOrNull(idx) == i
            tv.setTextColor(if (on) Colors.TEAL else Colors.TEXT)
            tv.background = if (on) roundedBg(0x332EE6C5, a.dp(24).toFloat()) else null
        }
        render()
        // Bei jedem Wechsel der Seite oben anfangen
        if (::contentScroll.isInitialized) {
            contentScroll.scrollTo(0, 0)
            contentScroll.post { contentScroll.scrollTo(0, 0) }
        }
    }

    /** Baut die rechte Seite neu auf, z. B. nach der Rückkehr aus den Systemeinstellungen. */
    fun refresh() {
        if (::dialog.isInitialized && dialog.isShowing) {
            // Nach einer Änderung an der gleichen Stelle bleiben
            val y = scroll
            render()
            if (::contentScroll.isInitialized) contentScroll.post { contentScroll.scrollTo(0, y) }
        }
    }

    private fun render() {
        content.removeAllViews()
        when (current) {
            0 -> pageSetup()
            1 -> pageHome()
            2 -> pageLook()
            3 -> pageBackgrounds()
            4 -> pageClockWeather()
            5 -> pageSpeed()
            6 -> pageStatus()
            7 -> pageApps()
            8 -> pageNavi()
            10 -> pageAutostart()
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

    private fun texts(title: String, sub: String?, boldWords: List<String> = emptyList()): LinearLayout {
        val t = LinearLayout(a)
        t.orientation = LinearLayout.VERTICAL
        t.addView(a.label(title, 20f))
        if (sub != null) {
            val s = a.label(sub, 15f, Colors.WHITE_70)
            s.setPadding(0, a.dp(2), 0, 0)
            if (boldWords.isNotEmpty()) {
                // Schlagworte wie "Ein:" und "Aus:" fett hervorheben (im bereits übersetzten Text)
                val shown = s.text.toString()
                val sp = android.text.SpannableString(shown)
                for (w in boldWords) {
                    var i = shown.indexOf(w)
                    while (i >= 0) {
                        sp.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), i, i + w.length, 0)
                        i = shown.indexOf(w, i + w.length)
                    }
                }
                s.text = sp
            }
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

    private fun switchRow(title: String, sub: String, checked: Boolean, boldWords: List<String> = emptyList(), onChange: (Boolean) -> Unit) {
        val sw = Switch(a)
        sw.isChecked = checked
        sw.setOnCheckedChangeListener { _, v -> onChange(v) }
        val box = cardBox()
        box.setOnClickListener { sw.toggle() }
        box.addView(texts(title, sub, boldWords), LinearLayout.LayoutParams(0, WRAP, 1f))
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
        row("Benachrichtigungszugriff (Musik und Navigation)", if (notif) "Aktiv" else "Nicht aktiv, tippen zum Einschalten", notif) {
            a.openSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun pageHome() {
        val mode = a.prefs.layoutMode.coerceIn(0, Layouts.COUNT - 1)
        section("Anzeige-Modus")
        val homeModes = listOf("1" to "Kacheln frei wählbar", "2" to "Google Maps Modus", "3" to "Maps geteilter Bildschirm (Test)")
        row("Modus", homeModes.first { it.first == a.prefs.homeMode.toString() }.second) {
            choose("Modus", homeModes, a.prefs.homeMode.toString()) {
                a.prefs.homeMode = it.toInt()
                a.onHomeModeChanged()
                refresh()
            }
        }
        if (a.prefs.homeMode == 3) {
            note("Maps läuft links, der Launcher mit Dock und Kacheln rechts daneben, nichts liegt mehr über der Karte. Dafür muss die Bedienungshilfe „MiQu Car Launcher“ eingeschaltet sein. Sie schaltet nur den Split-Modus des Systems ein und liest nichts mit. Die Trennlinie kannst du mit dem Finger verschieben.")
            row("Bedienungshilfe", if (SplitService.instance != null) "Eingeschaltet" else "Bitte einschalten") {
                try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (e: Exception) { }
            }
            row("Split jetzt starten", "Zum Testen, ohne die HU neu zu starten") { a.startSplit() }
        }
        if (a.prefs.homeMode == 2) {
            note("Google Maps läuft im Hintergrund, Dock und Kacheln liegen darüber. Dafür braucht der Launcher die Freigaben „Über anderen Apps einblenden“ und „Nutzungszugriff“.")
            val overlayOk = android.provider.Settings.canDrawOverlays(a)
            row("Über anderen Apps einblenden", if (overlayOk) "Erlaubt" else "Bitte erlauben") {
                try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + a.packageName))) } catch (e: Exception) { }
            }
            row("Nutzungszugriff", if (a.hasUsageAccess()) "Erlaubt" else "Bitte erlauben") {
                try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (e: Exception) { }
            }
            val mapSides = listOf("left" to "Links", "right" to "Rechts")
            row("Dock-Seite im Maps-Modus", mapSides.first { it.first == a.prefs.mapDockSide }.second) {
                choose("Dock-Seite im Maps-Modus", mapSides, a.prefs.mapDockSide) {
                    a.prefs.mapDockSide = it
                    a.mapMode?.refresh()
                    refresh()
                }
            }
            val widths = listOf(30, 36, 40, 44, 50).map { it.toString() to "$it %" }
            row("Breite der Kachel-Spalte", "${a.prefs.mapColWidth} %") {
                choose("Breite der Kachel-Spalte", widths, a.prefs.mapColWidth.toString()) {
                    a.prefs.mapColWidth = it.toInt()
                    a.mapMode?.refresh()
                    refresh()
                }
            }
            val gaps = listOf(0, 8, 12, 16, 20, 25).map { it.toString() to "$it %" }
            row("Freier Streifen oben", "${a.prefs.mapTopGap} %") {
                choose("Freier Streifen oben", gaps, a.prefs.mapTopGap.toString()) {
                    a.prefs.mapTopGap = it.toInt()
                    a.mapMode?.refresh()
                    refresh()
                }
            }
        }
        // Hinweis ganz oben: kleine Vorschau der Anordnung mit Finger auf einer Kachel
        val hint = cardBox()
        hint.isClickable = false
        val slots = Layouts.slots(mode)
        val demo = FrameLayout(a)
        demo.addView(LayoutPreview(a, mode, slots.getOrElse(1) { slots.first() }), FrameLayout.LayoutParams(a.dp(120), a.dp(70)))
        demo.addView(
            a.label("\uD83D\uDC46", 30f),
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.BOTTOM).apply {
                rightMargin = a.dp(6); bottomMargin = a.dp(-10)
            }
        )
        hint.addView(demo, LinearLayout.LayoutParams(a.dp(120), a.dp(70)).apply { rightMargin = a.dp(20) })
        hint.addView(
            texts(tr("Kachel tauschen"), tr("Lange auf eine Kachel tippen, um sie zu tauschen oder neu zu belegen.")),
            LinearLayout.LayoutParams(0, WRAP, 1f)
        )
        addCard(hint)
        section("Startbildschirm")
        row("Anordnung ändern", Layouts.names[mode]) { a.chooseLayout() }
        val dockNames = mapOf(48 to "Klein", 64 to "Mittel", 72 to "Mittel-groß", 80 to "Groß", 96 to "Sehr groß")
        row("Dock-Symbolgröße", dockNames[a.prefs.dockIcon] ?: "Mittel") { a.chooseDockSize() }
        val sides = listOf("bottom" to "Unten", "left" to "Links, hochkant", "right" to "Rechts, hochkant")
        row("Dock-Position", sides.first { it.first == a.prefs.dockSide }.second) {
            choose("Dock-Position", sides, a.prefs.dockSide) {
                a.prefs.dockSide = it
                a.applyBackground()
                refresh()
            }
        }
        if (a.prefs.dockVertical) note("Beim senkrechten Dock liegen die Favoriten hinter dem Herz-Symbol, dort kannst du sie auch hinzufügen. Das Navi-Symbol öffnet die Navi-App, langer Tipp wählt eine andere.")
        row("Kachel-Transparenz", "${a.prefs.tileTransp} %") { a.chooseTileTransp() }
        row("Dock-Transparenz", "${a.prefs.dockOpacity} %") { a.chooseDockOpacity() }
        val styles = listOf("color" to "Bunt", "gray" to "Graustufen")
        row("Dock-Symbolstil", styles.first { it.first == a.prefs.dockStyle }.second) {
            choose("Dock-Symbolstil", styles, a.prefs.dockStyle) {
                a.prefs.dockStyle = it
                a.applyBackground()
                refresh()
            }
        }
        pageLook()
    }

    private fun backgroundName(): String {
        val cur = a.prefs.background
        return if (cur == Backgrounds.CUSTOM) tr("Eigenes Bild")
        else tr(Backgrounds.presets.getOrNull(cur.toIntOrNull() ?: 0)?.name ?: "Standard")
    }

    private fun pageBackgrounds() {
        section("Hintergründe")
        // Ein Feld mit Vorschau, ein Tipp öffnet die Auswahl
        val box = cardBox()
        box.setOnClickListener { chooseBackground() }
        box.addView(Backgrounds.thumb(a, a.prefs.background, a.dp(96), a.dp(56)),
            LinearLayout.LayoutParams(a.dp(96), a.dp(56)).apply { rightMargin = a.dp(16) })
        box.addView(texts(tr("Hintergrund"), backgroundName()), LinearLayout.LayoutParams(0, WRAP, 1f))
        box.addView(a.label("›", 30f, Colors.WHITE_70))
        addCard(box)
        note("Eigene Bilder bleiben auf diesem Gerät.")

        section("Display dimmen (Status-Kachel)")
        dimOptions()
    }

    /** Auswahl der Hintergründe mit kleinen Vorschaubildern. */
    private fun chooseBackground() {
        var dlg: android.app.Dialog? = null
        val list = LinearLayout(a)
        list.orientation = LinearLayout.VERTICAL
        fun item(key: String, name: String, sub: String?, on: Boolean, action: () -> Unit) {
            val box = LinearLayout(a)
            box.orientation = LinearLayout.HORIZONTAL
            box.gravity = Gravity.CENTER_VERTICAL
            box.background = pressableBg(a, if (on) 0xFF18403F.toInt() else Colors.CARD, Colors.CARD_PRESSED)
            box.setPadding(a.dp(16), a.dp(10), a.dp(20), a.dp(10))
            box.isClickable = true
            box.setOnClickListener {
                dlg?.dismiss()
                action()
            }
            box.addView(Backgrounds.thumb(a, key, a.dp(112), a.dp(64)),
                LinearLayout.LayoutParams(a.dp(112), a.dp(64)).apply { rightMargin = a.dp(18) })
            val t = a.label(name, 21f, if (on) Colors.TEAL else Colors.TEXT, on)
            box.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (sub != null) box.addView(a.label(sub, 15f, Colors.WHITE_70))
            list.addView(box, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = a.dp(10) })
        }
        val cur = a.prefs.background
        Backgrounds.presets.forEachIndexed { i, p ->
            val on = cur == i.toString()
            item(i.toString(), tr(p.name), if (on) tr("Aktiv") else null, on) {
                a.prefs.background = i.toString()
                a.applyBackground()
            }
        }
        val custom = cur == Backgrounds.CUSTOM
        item(Backgrounds.CUSTOM, tr("Eigenes Bild wählen"),
            if (custom) tr("Aktiv") else null, custom) { a.pickBackgroundImage() }
        if (!custom && Backgrounds.hasCustom(a)) {
            item(Backgrounds.CUSTOM, tr("Zuletzt gewähltes Bild wieder nutzen"), null, false) {
                a.prefs.background = Backgrounds.CUSTOM
                a.applyBackground()
            }
        }
        val scroll = android.widget.ScrollView(a)
        scroll.addView(list)
        dlg = styledDialog(a, tr("Hintergrund wählen"), scroll, 720)
    }

    private fun dimOptions() {
        val methods = listOf("overlay" to "Überlagerung (empfohlen)", "system" to "Systemhelligkeit")
        row("Dimm-Methode", methods.first { it.first == a.prefs.dimMethod }.second) {
            choose("Dimm-Methode", methods, a.prefs.dimMethod) {
                a.prefs.dimMethod = it
                Dimmer.apply(a)
                refresh()
            }
        }
        val levels = (10..80 step 10).map { it.toString() to "$it %" }
        row("Helligkeit bei Nacht", "${a.prefs.dimLevel} %") {
            choose("Helligkeit bei Nacht", levels, a.prefs.dimLevel.toString()) {
                a.prefs.dimLevel = it.toInt()
                Dimmer.apply(a)
                refresh()
            }
        }
        val ok = Dimmer.hasPermission(a)
        row("Freigabe zum Dimmen", if (ok) "Erteilt" else "Fehlt, tippen zum Erteilen", status = ok) {
            Dimmer.requestPermission(a)
        }
        note("Sonne mit A schaltet automatisch nach Sonnenstand, der Mond dimmt immer, die Sonne nie. Die Überlagerung braucht „Über anderen Apps einblenden“, die Systemhelligkeit „Systemeinstellungen ändern“. Beides geht ohne Root.")
    }

    private fun choose(title: String, options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
        val items = options.map { (id, name) ->
            val on = id == current
            MenuItemDef(if (on) tr(name) + " (" + tr("aktiv") + ")" else tr(name), accent = on) { onPick(id) }
        }
        showBigMenu(a, title, items)
    }

    private fun pageLook() {
        section("Darstellung")
        val themes = listOf(
            "dark" to "Dunkel",
            "light" to "Hell",
            "auto" to "Automatisch (System)",
            "time" to "Nach Uhrzeit (Tag/Nacht)"
        )
        val themeName = themes.firstOrNull { it.first == a.prefs.themeMode }?.second ?: "Dunkel"
        row("Design", themeName) {
            choose("Design", themes, a.prefs.themeMode) {
                a.prefs.themeMode = it
                a.applyTheme()
            }
        }
        note("Nach Uhrzeit: hell von 7 bis 19 Uhr, sonst dunkel. Automatisch folgt dem Design des Systems.")
        val langs = listOf(
            "auto" to "Automatisch (System)",
            "de" to "Deutsch",
            "en" to "English",
            "es" to "Español"
        )
        val langName = langs.firstOrNull { it.first == a.prefs.language }?.second ?: "Automatisch (System)"
        row("Sprache", langName) {
            choose("Sprache", langs, a.prefs.language) {
                a.prefs.language = it
                a.applyLanguage()
            }
        }
        val sizes = listOf("small" to "Klein", "medium" to "Mittel", "medlarge" to "Mittel-groß", "large" to "Groß")
        val sizeName = sizes.firstOrNull { it.first == a.prefs.uiSize }?.second ?: "Mittel"
        row("Größe von Text und Darstellung", sizeName) {
            choose("Größe von Text und Darstellung", sizes, a.prefs.uiSize) {
                a.prefs.uiSize = it
                a.applyUiSize()
            }
        }
        switchRow("Vollbildmodus", "Statusleiste ausblenden", a.prefs.fullscreen) {
            a.prefs.fullscreen = it
            a.applyFullscreen()
        }
    }

    private fun pageClockWeather() {
        section("Uhr")
        val modes = listOf("digital" to "Digital", "analog" to "Analog")
        row("Anzeige", if (a.prefs.clockAnalog) "Analog" else "Digital") {
            choose("Anzeige", modes, if (a.prefs.clockAnalog) "analog" else "digital") {
                a.prefs.clockAnalog = it == "analog"
                a.applyBackground()
            }
        }
        if (a.prefs.clockAnalog) {
            val faces = ClockFaces.names.mapIndexed { i, n -> i.toString() to n }
            val faceName = ClockFaces.names.getOrElse(a.prefs.clockFace) { ClockFaces.names[0] }
            row("Zifferblatt", faceName) {
                choose("Zifferblatt", faces, a.prefs.clockFace.toString()) {
                    a.prefs.clockFace = it.toInt()
                    a.applyBackground()
                }
            }
        }
        val locale = I18n.locale()
        val dates = DateFormats.SKELETONS.map { sk ->
            sk to (if (sk == "off") "Kein Datum" else DateFormats.example(sk, locale))
        }
        val curDate = dates.firstOrNull { it.first == a.prefs.dateFormat }?.second ?: dates[0].second
        row("Datumsformat", curDate) {
            choose("Datumsformat", dates, a.prefs.dateFormat) {
                a.prefs.dateFormat = it
                a.applyBackground()
            }
        }
        val clockColors = listOf(
            "0" to "Standard (Violett)",
            0xFF2E7BFF.toInt().toString() to "Blau",
            0xFF00917B.toInt().toString() to "Türkis",
            0xFF3E9B2F.toInt().toString() to "Grün",
            0xFFE07B00.toInt().toString() to "Orange",
            0xFFD23C3C.toInt().toString() to "Rot",
            0xFF4A5560.toInt().toString() to "Grau",
            0xFF15191D.toInt().toString() to "Schwarz"
        )
        val clockColorName = clockColors.firstOrNull { it.first == a.prefs.clockBg.toString() }?.second
            ?: "Standard (Violett)"
        row("Hintergrundfarbe der Uhr", clockColorName) {
            choose("Hintergrundfarbe der Uhr", clockColors, a.prefs.clockBg.toString()) {
                a.prefs.clockBg = it.toInt()
                a.applyBackground()
            }
        }
        switchRow("24-Stunden-Anzeige", "Gilt für die digitale Uhr", a.prefs.clock24) {
            a.prefs.clock24 = it
            a.applyBackground()
        }
        section("Wetter")
        val providers = WeatherProviders.IDS.map { it to WeatherProviders.name(it) }
        row("Wetteranbieter", WeatherProviders.name(a.prefs.weatherProvider)) {
            choose("Wetteranbieter", providers, a.prefs.weatherProvider) {
                a.prefs.weatherProvider = it
                a.applyBackground()
            }
        }
        val wxColors = listOf(
            "0" to "Automatisch (nach Wetter)",
            0xFF2E7BFF.toInt().toString() to "Blau",
            0xFF00917B.toInt().toString() to "Türkis",
            0xFF3E9B2F.toInt().toString() to "Grün",
            0xFFE07B00.toInt().toString() to "Orange",
            0xFFD23C3C.toInt().toString() to "Rot",
            0xFF7B3FE4.toInt().toString() to "Violett",
            0xFF4A5560.toInt().toString() to "Grau",
            0xFF15191D.toInt().toString() to "Schwarz"
        )
        val wxColorName = wxColors.firstOrNull { it.first == a.prefs.weatherBg.toString() }?.second
            ?: "Automatisch (nach Wetter)"
        row("Hintergrundfarbe des Wetters", wxColorName) {
            choose("Hintergrundfarbe des Wetters", wxColors, a.prefs.weatherBg.toString()) {
                a.prefs.weatherBg = it.toInt()
                a.applyBackground()
            }
        }
        note("Alle Anbieter sind kostenlos und brauchen keinen Schlüssel. Bright Sky nutzt Daten des Deutschen Wetterdienstes.")
    }

    private val speedColors = listOf(
        0xFF7BD81F.toInt() to "Grün",
        0xFF2EE6C5.toInt() to "Türkis",
        0xFF2E7BFF.toInt() to "Blau",
        0xFFFF9F1C.toInt() to "Orange",
        0xFFFF4D4D.toInt() to "Rot",
        0xFFFFD93D.toInt() to "Gelb",
        0xFFFFFFFF.toInt() to "Weiß",
        0xFFB06CFF.toInt() to "Violett"
    )

    private fun pageSpeed() {
        section("Geschwindigkeit")
        val styles = listOf(
            "auto" to "Automatisch (nach Kachelform)",
            "digital" to "Digital (nur Zahl)",
            "needle" to "Mit Nadel (Rundskala)"
        )
        row("Anzeige", styles.first { it.first == a.prefs.speedStyle }.second) {
            choose("Anzeige", styles, a.prefs.speedStyle) {
                a.prefs.speedStyle = it
                a.applyBackground()
            }
        }
        val units = listOf("kmh" to "km/h", "mph" to "mph")
        val unitName = units.firstOrNull { it.first == a.prefs.speedUnit }?.second ?: "km/h"
        row("Einheit", unitName) {
            choose("Einheit", units, a.prefs.speedUnit) {
                a.prefs.speedUnit = it
                a.applyBackground()
            }
        }
        val maxes = (100..320 step 20).map { it.toString() to "$it $unitName" }
        row("Höchstgeschwindigkeit", "${a.prefs.speedMax} $unitName") {
            choose("Höchstgeschwindigkeit", maxes, a.prefs.speedMax.toString()) {
                a.prefs.speedMax = it.toInt()
                a.applyBackground()
            }
        }
        val offs = (-5..5).map { it.toString() to (if (it == 0) tr("Keine") else (if (it > 0) "+$it" else "$it") + " $unitName") }
        row("Anzeige angleichen", offs.first { it.first == a.prefs.speedOffset.toString() }.second) {
            choose("Anzeige angleichen (Differenz zum Tacho im Auto)", offs, a.prefs.speedOffset.toString()) {
                a.prefs.speedOffset = it.toInt()
                a.applyBackground()
                refresh()
            }
        }
        val colorName = speedColors.firstOrNull { it.first == a.prefs.speedColor }?.second ?: "Grün"
        row("Farbe des Zeigers", colorName) {
            choose(
                "Farbe des Zeigers",
                speedColors.map { it.first.toString() to it.second },
                a.prefs.speedColor.toString()
            ) {
                a.prefs.speedColor = it.toInt()
                a.applyBackground()
            }
        }
        note("Die Skala passt sich der Höchstgeschwindigkeit an. Tippen auf die Geschwindigkeits-Kachel öffnet diese Seite. Automatisch zeigt in breiten oder flachen Kacheln nur die Zahl.")

    }

    private fun pageStatus() {
        section("Status-Kachel")
        note("Bis zu fünf Elemente, frei wählbar. Sie erscheinen in der gewählten Reihenfolge. Die Kachel wählst du per langem Druck auf eine Kachel. In flachen Kacheln erscheinen neben der Geschwindigkeit nur die ersten drei.")
        for (i in 0 until StatusItems.MAX) {
            val cur = a.prefs.statusItem(i)
            val options = listOf("" to "Leer") + StatusItems.all
            row(tr("Element") + " " + (i + 1), StatusItems.label(cur)) {
                choose(tr("Element") + " " + (i + 1), options, cur) { id ->
                    // Jedes Element nur einmal: steht es schon woanders, tauschen die beiden Plätze
                    if (id.isNotEmpty()) {
                        for (j in 0 until StatusItems.MAX) {
                            if (j != i && a.prefs.statusItem(j) == id) a.prefs.setStatusItem(j, cur)
                        }
                    }
                    a.prefs.setStatusItem(i, id)
                    DriveService.sync(a)
                    a.applyBackground()
                }
            }
        }
        note("Fahrzeit zählt im Hintergrund, solange sich das Fahrzeug bewegt, und beginnt jeden Tag bei null. Dafür läuft ein kleiner Dienst mit einer Benachrichtigung.")
    }

    /** Autostart: Apps mit Startzeit, Optionen und manueller Start auf einer Seite */
    private fun pageAutostart() {
        section("Autostart")
        note("Diese Apps öffnen sich nach jedem Einschalten der HU nacheinander. Die nächste App startet erst, wenn die vorige vollständig vorn ist, frühestens zu ihrer eingestellten Zeit. Läuft eine App mit Wiedergabe schon, wird sie übersprungen.")
        if (a.hasUsageAccess()) {
            note("Genaues Warten ist aktiv.")
        } else {
            row("Genaues Warten erlauben", "Ohne Erlaubnis wartet der Launcher pro App feste 6 Sekunden. Mit „Nutzungszugriff“ erkennt er, wann die App wirklich vorn ist") {
                try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (e: Exception) { }
            }
        }
        val last = SettingsPage.AUTOSTART_LAST
        val list = a.prefs.autostart.sortedBy { a.prefs.autostartDelay(it) }
        val pm = a.packageManager
        fun appName(pkg: String): String = try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { pkg }
        for (entry in list) {
            val isLast = entry == last
            val pkg = if (isLast) a.prefs.lastPlayed else entry
            val name = if (isLast) {
                tr("Zuletzt gespielte App") + (if (pkg.isNotEmpty()) " (" + appName(pkg) + ")" else "")
            } else appName(pkg)
            val box = cardBox()
            box.orientation = LinearLayout.VERTICAL
            box.isClickable = false
            box.minimumHeight = 0
            box.setPadding(a.dp(24), a.dp(8), a.dp(20), a.dp(6))
            val top = LinearLayout(a)
            top.orientation = LinearLayout.HORIZONTAL
            top.gravity = Gravity.CENTER_VERTICAL
            val icon = android.widget.ImageView(a)
            try {
                if (pkg.isNotEmpty()) icon.setImageDrawable(pm.getApplicationIcon(pkg))
            } catch (e: Exception) { }
            top.addView(icon, LinearLayout.LayoutParams(a.dp(40), a.dp(40)).apply { rightMargin = a.dp(16) })
            top.addView(
                texts(name, if (isLast) tr("Die App, die zuletzt Wiedergabe geliefert hat") else null),
                LinearLayout.LayoutParams(0, WRAP, 1f)
            )
            val x = a.label("✕", 26f, Colors.WHITE_70)
            x.setPadding(a.dp(16), a.dp(2), a.dp(8), a.dp(2))
            x.setOnClickListener {
                a.prefs.autostart = a.prefs.autostart - entry
                refresh()
            }
            top.addView(x)
            box.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))
            val bottom = LinearLayout(a)
            bottom.orientation = LinearLayout.HORIZONTAL
            bottom.gravity = Gravity.CENTER_VERTICAL
            val bar = android.widget.SeekBar(a)
            bar.max = 30
            bar.progress = a.prefs.autostartDelay(entry).coerceIn(0, 30)
            val value = a.label("", 18f, Colors.TEAL, true)
            value.minWidth = a.dp(90)
            value.gravity = Gravity.END
            fun show(p: Int) { value.text = "$p " + tr("sek") }
            show(bar.progress)
            bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                    show(p)
                    if (fromUser) a.prefs.setAutostartDelay(entry, p)
                }
                override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(s: android.widget.SeekBar?) { refresh() }
            })
            // Dicker Balken und großer Griff, damit der Regler im Fahrzeug gut zu treffen ist
            fun bar(color: Int): android.graphics.drawable.GradientDrawable {
                val g = android.graphics.drawable.GradientDrawable()
                g.setColor(color)
                g.cornerRadius = a.dp(10).toFloat()
                g.setSize(a.dp(40), a.dp(20))
                return g
            }
            val clip = android.graphics.drawable.ClipDrawable(bar((Colors.TEAL and 0x00FFFFFF) or 0x99000000.toInt()), Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL)
            val track = android.graphics.drawable.LayerDrawable(arrayOf<android.graphics.drawable.Drawable>(bar((Colors.TEAL and 0x00FFFFFF) or 0x55000000), clip))
            track.setId(0, android.R.id.background)
            track.setId(1, android.R.id.progress)
            bar.progressDrawable = track
            val knob = android.graphics.drawable.GradientDrawable()
            knob.shape = android.graphics.drawable.GradientDrawable.OVAL
            knob.setColor(Colors.TEAL)
            knob.setSize(a.dp(32), a.dp(32))
            bar.thumb = knob
            bar.splitTrack = false
            bar.setPadding(a.dp(18), a.dp(2), a.dp(18), a.dp(2))
            bottom.addView(bar, LinearLayout.LayoutParams(0, a.dp(40), 1f))
            bottom.addView(value)
            box.addView(bottom, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(2) })
            addCard(box)
        }
        if (list.isEmpty()) note("Noch keine App eingetragen.")
        fun nextDelay(): Int {
            val m = a.prefs.autostart.maxOfOrNull { a.prefs.autostartDelay(it) }
            return if (m == null) 0 else minOf(30, m + 3)
        }
        row("App hinzufügen", "Aus allen installierten Apps wählen") {
            showAppPicker(a, "Autostart: App wählen") { app ->
                if (app.pkg !in a.prefs.autostart) {
                    a.prefs.setAutostartDelay(app.pkg, nextDelay())
                    a.prefs.autostart = a.prefs.autostart + app.pkg
                }
                refresh()
            }
        }
        if (last !in a.prefs.autostart) {
            row("Zuletzt gespielte App hinzufügen", "Startet die App, die zuletzt Musik oder Radio abgespielt hat") {
                a.prefs.setAutostartDelay(last, nextDelay())
                a.prefs.autostart = a.prefs.autostart + last
                refresh()
            }
        }
        section("Optionen")
        switchRow("Auch nach dem Schlafmodus starten", "Wenn die HU mindestens 30 Sekunden im Standby war", a.prefs.autostartWake) {
            a.prefs.autostartWake = it
        }
        switchRow(
            "Danach zurück zum Launcher",
            "Ein: Die Apps laufen im Hintergrund weiter. Aus: Die zuletzt gestartete App bleibt vorn",
            a.prefs.autostartReturn, listOf("Ein:", "Aus:", "On:", "Off:", "Activado:", "Desactivado:")
        ) {
            a.prefs.autostartReturn = it
        }
        if (last in a.prefs.autostart) {
            switchRow("Wiedergabe fortsetzen", "Schickt der zuletzt gespielten App nach dem Start „Play“", a.prefs.autostartResume) {
                a.prefs.autostartResume = it
            }
        }
        if (list.isNotEmpty()) row("Autostart jetzt ausführen", "Zum Testen, ohne die HU neu zu starten") {
            a.runAutostart(list, true)
        }
    }

    private fun pageApps() {
        section("Apps")
        val nav = a.prefs.navPackage ?: NavApps.default(a)
        row("Navigation", a.appLabel(nav)) { a.chooseNavApp() }
        row("Musik", a.appLabel(a.prefs.mediaPackage)) { a.chooseMediaApp() }
        row("Telefon", a.prefs.phonePackage?.let { a.appLabel(it) } ?: tr("Automatisch")) { a.choosePhoneApp() }
        row("Sprachsuche", a.voiceLabel()) { a.chooseVoice() }
        row("Handy für Nachrichten", if (a.prefs.phoneCode.isEmpty()) tr("Aus") else if (PhoneBridge.connected) tr("Verbunden") else PhoneBridge.lastStatus.ifEmpty { tr("Nicht verbunden") }) { a.choosePhone() }
        val boosts = listOf(0, 15, 30, 45, 60).map { it.toString() to (if (it == 0) tr("Aus") else "+$it %") }
        row("Lautstärke beim Vorlesen anheben", boosts.firstOrNull { it.first == a.prefs.speechBoost.toString() }?.second ?: "+${a.prefs.speechBoost} %") {
            choose("Lautstärke beim Vorlesen anheben", boosts, a.prefs.speechBoost.toString()) {
                a.prefs.speechBoost = it.toInt()
                refresh()
            }
        }
        row("Sprachassistent in Android einstellen") {
            a.openSafely(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
        }
        row("App-Raster", tr("%d pro Reihe").format(a.prefs.appColumns)) {
            val cols = listOf(5, 6, 7).map { it.toString() to tr("%d pro Reihe").format(it) }
            choose("App-Raster", cols, a.prefs.appColumns.toString()) {
                a.prefs.appColumns = it.toInt()
                refresh()
            }
        }
        val n = a.prefs.hidden.size
        row("Versteckte Apps", if (n == 0) "Keine" else tr("%d versteckt, tippen zum Einblenden").format(n)) {
            a.showHiddenApps()
        }
        note("Tipp: In der App-Übersicht lange auf eine App tippen, um sie zu verstecken oder die App-Info zu öffnen.")
    }

    private fun pageNavi() {
        section("Karte")
        val views = listOf(
            "60" to "Gekippt 3D (60°)",
            "35" to "Leicht gekippt (35°)",
            "0" to "Flach von oben"
        )
        val viewName = views.firstOrNull { it.first == a.prefs.mapTilt.toString() }?.second ?: views[0].second
        row("Kartenansicht", viewName) {
            choose("Kartenansicht", views, a.prefs.mapTilt.toString()) {
                a.prefs.mapTilt = it.toInt()
                refresh()
            }
        }
        val leads = listOf(0, 500, 1000, 1500, 2000, 2500, 3000).map {
            it.toString() to (if (it == 0) tr("Aus") else "${it / 1000.0} s".replace('.', ','))
        }
        val leadName = leads.firstOrNull { it.first == a.prefs.mapLead.toString() }?.second ?: "${a.prefs.mapLead / 1000.0} s".replace('.', ',')
        row("Karten-Vorlauf (Position voraus)", leadName) {
            choose("Karten-Vorlauf (Position voraus)", leads, a.prefs.mapLead.toString()) {
                a.prefs.mapLead = it.toInt()
                refresh()
            }
        }
        val zooms = listOf(
            "strong" to "Stark (Stadt nah, Autobahn weit)",
            "light" to "Leicht",
            "off" to "Aus (fester Zoom)"
        )
        val zoomName = zooms.firstOrNull { it.first == a.prefs.mapZoomMode }?.second ?: zooms[0].second
        row("Zoom nach Geschwindigkeit", zoomName) {
            choose("Zoom nach Geschwindigkeit", zooms, a.prefs.mapZoomMode) {
                a.prefs.mapZoomMode = it
                a.applyBackground()
                refresh()
            }
        }
        switchRow("Tempolimit anzeigen", "Zeigt oben rechts die erlaubte Höchstgeschwindigkeit der Straße (OpenStreetMap, braucht Internet, nicht überall eingetragen)", a.prefs.showSpeedLimit) {
            a.prefs.showSpeedLimit = it
            a.applyBackground()
            refresh()
        }
        row("Standort-Symbol", tr(PuckArt.STYLES.firstOrNull { it.first == a.prefs.puckStyle }?.second ?: "Punkt")) { a.choosePuck() }
        switchRow("Blinken bei zu hoher Geschwindigkeit", "Das Tempolimit-Schild blinkt, wenn du mehr als 3 km/h zu schnell bist", a.prefs.speedWarn) {
            a.prefs.speedWarn = it
            refresh()
        }
        switchRow("Gefahrzeichen anzeigen", "Zeigt Bahnübergänge, Wildwechsel, Kinder und ähnliche Gefahrzeichen voraus (OpenStreetMap, braucht Internet, nicht überall eingetragen)", a.prefs.showHazards) {
            a.prefs.showHazards = it
            a.applyBackground()
            refresh()
        }
        val themes = listOf(
            "sun" to "Automatisch nach Tageszeit",
            "auto" to "Automatisch (wie der Launcher)",
            "day" to "Tag (hell)",
            "night" to "Nacht (dunkel)"
        )
        val themeName = themes.firstOrNull { it.first == a.prefs.mapTheme }?.second ?: themes[1].second
        row("Kartenfarbe", themeName) {
            choose("Kartenfarbe", themes, a.prefs.mapTheme) {
                a.prefs.mapTheme = it
                refresh()
            }
        }
        note("Nach Tageszeit: Die Karte ist tagsüber hell und nachts dunkel (nach Sonnenstand am Standort), unabhängig vom Design des Launchers.")
        note("Die Karte funktioniert nur online korrekt (OpenFreeMap, © OpenStreetMap). Kacheln werden nur teilweise zwischengespeichert, eine Offline-Karte gibt es nicht.")
        section("Navigation")
        val nav = a.prefs.navPackage ?: NavApps.default(a)
        row("Navigations-App", a.appLabel(nav)) { a.chooseNavApp() }
        val notif = Status.hasNotifAccess(a)
        row("Benachrichtigungszugriff", if (notif) "Aktiv" else "Nicht aktiv, tippen zum Einschalten", notif) {
            a.openSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        switchRow("Maps-Hinweis auf dem Startbildschirm ausblenden (Test)", "Versucht, die grüne Navi-Meldung zu verbergen, solange der Launcher vorne ist", a.prefs.hideNavNotif) {
            a.prefs.hideNavNotif = it
            if (it) MediaListener.instance?.hideNow() else MediaListener.instance?.restoreNow()
            refresh()
        }
        note("Die Meldung wird zurückgestellt, solange der Launcher vorne ist, und kommt wieder, sobald du eine andere App öffnest. Die Karte zeigt weiter alles an.")
        row("Banner der Navi-Meldung (Systemeinstellung)", "Öffnet die Android-Einstellung der Maps-Meldung, dort Banner/Einblenden ausschalten") {
            val cur = NavInfo.current
            val pkg = cur?.pkg ?: a.prefs.navPackage ?: "com.google.android.apps.maps"
            val intent = if (cur != null && cur.channelId.isNotEmpty()) {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, cur.channelId)
            } else {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
            }
            a.openSafely(intent)
        }
        note("Das ist der sichere Weg, falls das Ausblenden auf deinem Gerät nicht klappt. Der Kanal der Meldung ist erst bekannt, während navigiert wird.")
        note("Unten in der Karte erscheint der nächste Hinweis aus Google Maps und anderen Navi-Apps (Waze liefert keine). Dafür muss der Benachrichtigungszugriff aktiv sein. Tippen auf die Karte öffnet die Navi-App.")
    }

    private fun pageHelp() {
        section("Sicherheitshinweis")
        note(SAFETY_HINT)
        section("Hilfe")
        note("Fehler oder Wünsche bitte mit dem Protokoll an miqudev84@gmail.com schicken.")
        row("Protokoll teilen", "Diagnose an den Entwickler schicken") { a.shareLog() }
        row("Protokoll kopieren") { a.copyLog() }
        row("Protokoll anzeigen") { a.showLog() }
        section("Info")
        val version = try {
            a.packageManager.getPackageInfo(a.packageName, 0).versionName
        } catch (e: Exception) {
            "?"
        }
        note("MiQu Car Launcher $version")
        section("Rechtliches")
        row("Impressum", "Angaben zum Anbieter") { showMessage(a, tr("Impressum"), Legal.IMPRESSUM) }
        row("Datenschutz", "Welche Daten die App verarbeitet") { showMessage(a, tr("Datenschutz"), Legal.DATENSCHUTZ) }
        section("Unterstützen")
        val box = cardBox()
        box.setOnClickListener { Donate.show(a) }
        val icon = android.widget.ImageView(a)
        icon.setImageResource(R.drawable.ic_donate)
        box.addView(icon, LinearLayout.LayoutParams(a.dp(52), a.dp(52)).apply { rightMargin = a.dp(16) })
        box.addView(texts("Freiwillig spenden", "Über Ko-fi. Danke für die Unterstützung!"), LinearLayout.LayoutParams(0, WRAP, 1f))
        box.addView(a.label("›", 30f, Colors.WHITE_70))
        addCard(box)
    }
}
