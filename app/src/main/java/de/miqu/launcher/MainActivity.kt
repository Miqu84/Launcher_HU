package de.miqu.launcher

import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.Dialog
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

class MainActivity : Activity() {

    lateinit var prefs: Prefs
    var settings: SettingsPage? = null
    var wizard: SetupWizard? = null
    private val handler = Handler(Looper.getMainLooper())
    private val holders = arrayOfNulls<FrameLayout>(Prefs.SLOT_COUNT)
    private val tiles = arrayOfNulls<Tile>(Prefs.SLOT_COUNT)
    private lateinit var favBox: LinearLayout
    private var started = false
    private var lastAutoLaunch = 0L

    private val navRunnable = Runnable { launchNav() }

    // Offene Fenster (Einstellungen, Menues, Assistent) und ob die Navi gerade in der Kachel laeuft
    private val overlays = ArrayList<android.app.Dialog>()
    private var navShown = false
    private var lastNavRetry = 0L
    private val overlayPoll = object : Runnable {
        override fun run() {
            val before = overlays.size
            overlays.removeAll { !it.isShowing }
            if (overlays.isEmpty()) {
                if (before > 0 && navShown) scheduleNavLaunch(400, force = true)
            } else {
                handler.postDelayed(this, 400)
            }
        }
    }

    fun overlayActive(): Boolean {
        overlays.removeAll { !it.isShowing }
        return overlays.isNotEmpty()
    }

    /**
     * Ein Fenster des Launchers ist offen: das schwebende Navi-Fenster wuerde es verdecken,
     * deshalb kommt der Launcher nach vorn. Beim Schliessen kehrt die Navi in die Kachel zurueck.
     */
    fun trackOverlay(d: android.app.Dialog) {
        overlays.add(d)
        handler.removeCallbacks(navRunnable)
        if (navShown) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        handler.removeCallbacks(overlayPoll)
        handler.postDelayed(overlayPoll, 400)
    }

    private val themeTicker = object : Runnable {
        override fun run() {
            checkTheme()
            handler.postDelayed(this, 60000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        I18n.lang = I18n.resolve(prefs.language)
        UiScale.setUser(prefs.uiSize)
        UiScale.update(this)
        Colors.apply(isLightNow())
        styleSystemBars()
        applyFullscreen()
        setContentView(buildUi())
        for (i in 0 until Prefs.SLOT_COUNT) bindSlot(i)
        refreshFavorites()
        Logger.log(this, "Start: Freeform aktiv=" + Freeform.isActive(this))
        if (prefs.setupDone) requestLocationIfNeeded() else handler.post { showSetup() }
        scheduleNavLaunch(1500)
        // App-Liste im Hintergrund vorbereiten, damit die Übersicht sofort öffnet
        AppCache.warm(this)
        val pkgFilter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        registerReceiver(pkgReceiver, pkgFilter)
    }

    private val pkgReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            AppCache.invalidate(this@MainActivity)
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(pkgReceiver)
        } catch (e: Exception) {
            // war nicht registriert
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // Waehrend Einstellungen oder Assistent offen sind, bleibt die Navi weg
        if (overlayActive() || wizard != null) return
        // Home-Taste gedrueckt: Karte wieder an ihren Platz holen
        scheduleNavLaunch(600)
    }

    override fun onStart() {
        super.onStart()
        started = true
        tiles.forEach { it?.onStart() }
        handler.removeCallbacks(themeTicker)
        handler.postDelayed(themeTicker, 60000L)
    }

    override fun onResume() {
        super.onResume()
        checkTheme()
        applyFullscreen()
        wizard?.refresh()
        settings?.refresh()
    }

    override fun onStop() {
        super.onStop()
        started = false
        tiles.forEach { it?.onStop() }
        handler.removeCallbacks(themeTicker)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Launcher bleibt stehen
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        tiles.forEach {
            it?.onStop()
            it?.onStart()
        }
        wizard?.refresh()
        settings?.refresh()
    }

    // ------------------------------------------------------------ Aufbau

    private fun lp(
        w: Int, h: Int, weight: Float = 0f,
        l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0
    ): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(l, t, r, b) }

    private fun buildUi(): View {
        val m = dp(12)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val content = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        java.util.Arrays.fill(holders, null)
        // Slot 0 ist die große Kachel, Slot 1 bis 4 die kleinen
        when (prefs.layoutMode) {
            3 -> {
                // Große Kachel links, rechts oben zwei niedrige, darunter eine breite
                content.addView(makeHolder(0), lp(0, MATCH, Layouts.BIG, r = m))
                content.addView(topTwoBottomOne(m), lp(0, MATCH, 1f))
            }
            4 -> {
                content.addView(topTwoBottomOne(m), lp(0, MATCH, 1f, r = m))
                content.addView(makeHolder(0), lp(0, MATCH, Layouts.BIG))
            }
            5 -> {
                // Zwei große Kacheln nebeneinander
                content.addView(makeHolder(0), lp(0, MATCH, Layouts.BIG, r = m))
                content.addView(makeHolder(3), lp(0, MATCH, 1f))
            }
            6 -> {
                // Zwei große Kacheln, darunter zwei schmale
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                top.addView(makeHolder(0), lp(0, MATCH, 1f, r = m))
                top.addView(makeHolder(3), lp(0, MATCH, 1f))
                val low = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                low.addView(makeHolder(1), lp(0, MATCH, 1f, r = m))
                low.addView(makeHolder(2), lp(0, MATCH, 1f))
                col.addView(top, lp(MATCH, 0, Layouts.ROW_BIG, b = m))
                col.addView(low, lp(MATCH, 0, Layouts.ROW_NARROW))
                content.addView(col, lp(MATCH, MATCH, 1f))
            }
            1 -> {
                // Große Kachel rechts
                content.addView(smallGrid(m), lp(0, MATCH, 1f, r = m))
                content.addView(makeHolder(0), lp(0, MATCH, 1.3f))
            }
            2 -> {
                // Große Kachel in der Mitte, je zwei kleine links und rechts
                content.addView(smallColumn(1, 2, m), lp(0, MATCH, 0.5f, r = m))
                content.addView(makeHolder(0), lp(0, MATCH, 1.3f, r = m))
                content.addView(smallColumn(3, 4, m), lp(0, MATCH, 0.5f))
            }
            else -> {
                // Große Kachel links
                content.addView(makeHolder(0), lp(0, MATCH, 1.3f, r = m))
                content.addView(smallGrid(m), lp(0, MATCH, 1f))
            }
        }

        root.addView(content, lp(MATCH, 0, 1f, m, m, m, 0))
        root.addView(buildDock(), lp(MATCH, dp(prefs.dockIcon) + dp(20), 0f, m, m, m, m))

        val frame = FrameLayout(this)
        frame.addView(Backgrounds.createView(this, prefs), FrameLayout.LayoutParams(MATCH, MATCH))
        frame.addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        return frame
    }

    /** Vier kleine Kacheln als 2x2-Block (Slot 1 bis 4). */
    private fun smallGrid(m: Int): View {
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(makeHolder(1), lp(0, MATCH, 1f, r = m))
        row1.addView(makeHolder(2), lp(0, MATCH, 1f))
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(makeHolder(3), lp(0, MATCH, 1f, r = m))
        row2.addView(makeHolder(4), lp(0, MATCH, 1f))
        grid.addView(row1, lp(MATCH, 0, 1f, b = m))
        grid.addView(row2, lp(MATCH, 0, 1f))
        return grid
    }

    /** Zwei niedrige Kacheln nebeneinander (Slot 1, 2) und darunter eine breite (Slot 3). */
    private fun topTwoBottomOne(m: Int): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(makeHolder(1), lp(0, MATCH, 1f, r = m))
        row.addView(makeHolder(2), lp(0, MATCH, 1f))
        col.addView(row, lp(MATCH, 0, Layouts.TOP_LOW, b = m))
        col.addView(makeHolder(3), lp(MATCH, 0, Layouts.BOTTOM_WIDE))
        return col
    }

    /** Zwei kleine Kacheln untereinander. */
    private fun smallColumn(top: Int, bottom: Int, m: Int): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(makeHolder(top), lp(MATCH, 0, 1f, b = m))
        col.addView(makeHolder(bottom), lp(MATCH, 0, 1f))
        return col
    }

    fun chooseLayout() {
        val names = Layouts.names
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        var dialog: Dialog? = null
        names.forEachIndexed { i, name ->
            val active = prefs.layoutMode == i
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(16), dp(10), dp(16), dp(10))
            row.background = pressableBg(this, Colors.CARD, Colors.CARD_PRESSED)
            row.isClickable = true
            row.addView(LayoutPreview(this, i), LinearLayout.LayoutParams(dp(132), dp(76)))
            val text = tr(name) + if (active) " (" + tr("aktiv") + ")" else ""
            val tv = label(text, 22f, if (active) Colors.TEAL else Colors.TEXT, active)
            tv.setPadding(dp(24), 0, 0, 0)
            row.addView(tv, LinearLayout.LayoutParams(0, WRAP, 1f))
            row.setOnClickListener {
                dialog?.dismiss()
                prefs.layoutMode = i
                applyLayout()
            }
            val lp = LinearLayout.LayoutParams(MATCH, dp(96))
            lp.bottomMargin = dp(10)
            box.addView(row, lp)
        }
        val scroll = ScrollView(this)
        scroll.addView(box)
        dialog = styledDialog(this, "Anordnung ändern", scroll, 640)
    }

    /** Baut die Oberfläche mit der gewählten Anordnung neu auf. */
    private fun applyLayout() {
        setContentView(buildUi())
        for (i in 0 until Prefs.SLOT_COUNT) bindSlot(i)
        refreshFavorites()
        // Ein schwebendes Navi-Fenster muss an die neue Position
        scheduleNavLaunch(800, force = true)
        settings?.refresh()
    }

    private fun makeHolder(i: Int): FrameLayout {
        val h = FrameLayout(this)
        holders[i] = h
        h.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            tiles[i]?.onResized(r - l, b - t)
        }
        h.setOnClickListener {
            if (prefs.slot(i) == TileType.NAVI) launchNav() else tiles[i]?.onTap()
        }
        h.setOnLongClickListener {
            chooseTile(i)
            true
        }
        return h
    }

    private fun buildDock(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(Colors.DOCK_T, dp(32).toFloat())
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        val btn = (dp(prefs.dockIcon) * 0.88f).toInt()
        bar.addView(dockButton(R.drawable.ic_apps, btn) { showAllApps() })
        // Telefon-App (Standard-Telefon des Geräts)
        val phoneBtn = dockButton(R.drawable.ic_phone, btn) { openPhone() }
        phoneBtn.setOnLongClickListener {
            choosePhoneApp()
            true
        }
        bar.addView(phoneBtn, lp(btn, btn, 0f, l = dp(10)))
        // Sprachbefehl (Google Assistent oder Sprachassistent des Geräts)
        val micBtn = dockButton(R.drawable.ic_mic, btn) { openVoice() }
        micBtn.setOnLongClickListener {
            chooseVoice()
            true
        }
        bar.addView(micBtn, lp(btn, btn, 0f, l = dp(10)))

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
        }
        // Favoriten sitzen mittig im Dock und wachsen mit jeder neuen App nach beiden Seiten
        favBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        scroll.addView(favBox, FrameLayout.LayoutParams(MATCH, MATCH))
        // Links sitzt eine Taste, rechts zwei: der linke Rand gleicht das aus,
        // damit die Mitte des Bereichs genau die Dock-Mitte ist.
        bar.addView(scroll, lp(0, MATCH, 1f, l = dp(12), r = btn + dp(22)))

        bar.addView(dockButton(android.R.drawable.ic_input_add, btn) { addFavorite() }.apply { alpha = 0.45f })
        val gear = dockButton(R.drawable.ic_gear, btn) { showSettings() }
        // Langer Tipp öffnet die Android-Systemeinstellungen
        gear.setOnLongClickListener {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                Toast.makeText(this, tr("Systemeinstellungen nicht gefunden"), Toast.LENGTH_LONG).show()
            }
            true
        }
        bar.addView(gear, lp(btn, btn, 0f, l = dp(10)))
        return bar
    }

    /** Mögliche Sprachassistenten: Paare aus Aktion und Paketname. */
    private fun voiceCandidates(): List<Pair<String, String>> {
        val actions = listOf(
            Intent.ACTION_VOICE_COMMAND,
            "android.intent.action.VOICE_ASSIST",
            Intent.ACTION_ASSIST,
            android.speech.RecognizerIntent.ACTION_WEB_SEARCH
        )
        val out = ArrayList<Pair<String, String>>()
        for (act in actions) {
            val list = packageManager.queryIntentActivities(Intent(act), 0)
            Logger.log(this, "Sprachbefehl $act: " + list.joinToString { it.activityInfo.packageName })
            for (ri in list) {
                val pair = Pair(act, ri.activityInfo.packageName)
                if (pair !in out) out.add(pair)
            }
        }
        // Die Google-App zuerst
        return out.sortedBy { if (it.second == "com.google.android.googlequicksearchbox") 0 else 1 }
    }

    private fun startVoice(act: String, pkg: String): Boolean = try {
        startActivity(Intent(act).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Logger.log(this, "Sprachbefehl gestartet: $act / $pkg")
        true
    } catch (e: Exception) {
        Logger.log(this, "Sprachbefehl Fehler: $act / $pkg " + e.javaClass.simpleName)
        false
    }

    /** Startet den Sprachassistenten. Langer Tipp: anderen Assistenten wählen. */
    private fun openVoice() {
        val saved = prefs.voiceChoice?.split("|")
        if (saved != null && saved.size == 2 && startVoice(saved[0], saved[1])) return
        for ((act, pkg) in voiceCandidates()) {
            if (startVoice(act, pkg)) return
        }
        Toast.makeText(this, tr("Kein Sprachassistent gefunden"), Toast.LENGTH_LONG).show()
    }

    private fun chooseVoice() {
        val items = voiceCandidates().map { (act, pkg) ->
            MenuItemDef(appLabel(pkg) + " (" + act.substringAfterLast('.') + ")") {
                prefs.voiceChoice = "$act|$pkg"
                startVoice(act, pkg)
            }
        }
        if (items.isEmpty()) {
            Toast.makeText(this, tr("Kein Sprachassistent gefunden"), Toast.LENGTH_LONG).show()
            return
        }
        showBigMenu(this, "Sprachassistent wählen", items)
    }

    /** Öffnet die Telefon-App: gewählte, sonst Standard-Telefon, sonst Wähl-Bildschirm. */
    private fun openPhone() {
        val launch = { pkg: String ->
            packageManager.getLaunchIntentForPackage(pkg)?.let {
                startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } ?: false
        }
        try {
            val chosen = prefs.phonePackage
            if (chosen != null && launch(chosen)) return
            val tm = getSystemService(Context.TELECOM_SERVICE) as android.telecom.TelecomManager
            val def = tm.defaultDialerPackage
            if (def != null && launch(def)) return
            val dial = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (dial.resolveActivity(packageManager) != null) {
                startActivity(dial)
                return
            }
        } catch (e: Exception) {
            Logger.log(this, "Telefon-App Fehler: " + e.javaClass.simpleName)
        }
        // Nichts gefunden: Telefon-App einmal auswählen
        choosePhoneApp()
    }

    fun choosePhoneApp() {
        showAppPicker(this, "Telefon-App wählen") { app ->
            prefs.phonePackage = app.pkg
            settings?.refresh()
            openPhone()
        }
    }

    private fun dockButton(res: Int, size: Int, onClick: () -> Unit): ImageButton =
        ImageButton(this).apply {
            setImageResource(res)
            setColorFilter(Colors.TEXT)
            background = roundedBg(Colors.WHITE_20, dp(28).toFloat())
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(size, size)
        }

    // ------------------------------------------------------------ Kacheln

    private fun createTile(type: TileType, slot: Int): Tile = when (type) {
        TileType.MAP -> MapTile(this, { openNavFullscreen() }, { chooseTile(slot) })
        TileType.NAVI -> NaviTile(this, prefs)
        TileType.CLOCK -> ClockTile(this)
        TileType.WEATHER -> WeatherTile(this)
        TileType.MEDIA -> MediaTile(this)
        TileType.SPEED -> SpeedTile(this)
        TileType.EMPTY -> EmptyTile(this)
    }

    private fun bindSlot(i: Int) {
        tiles[i]?.onStop()
        tiles[i]?.onDestroy()
        val holder = holders[i]
        if (holder == null) {
            // Dieser Platz kommt in der gewählten Anordnung nicht vor
            tiles[i] = null
            return
        }
        val tile = createTile(prefs.slot(i), i)
        tiles[i] = tile
        holder.removeAllViews()
        holder.addView(tile.view, FrameLayout.LayoutParams(MATCH, MATCH))
        holder.post { tile.onResized(holder.width, holder.height) }
        if (started) tile.onStart()
    }

    fun chooseTile(i: Int) {
        val items = TileType.values().filter { it != TileType.NAVI }.map { type ->
            MenuItemDef(type.label) { applyTile(i, type) }
        }
        showBigMenu(this, "Kachel wählen", items)
    }

    private fun applyTile(i: Int, type: TileType) {
        if (type == TileType.NAVI) {
            // Es kann nur ein Navi-Fenster geben
            for (j in 0 until Prefs.SLOT_COUNT) {
                if (j != i && prefs.slot(j) == TileType.NAVI) {
                    prefs.setSlot(j, TileType.EMPTY)
                    bindSlot(j)
                }
            }
        }
        prefs.setSlot(i, type)
        bindSlot(i)
        if (type == TileType.NAVI) scheduleNavLaunch(800, force = true)
        settings?.refresh()
    }

    // ------------------------------------------------------------ Navi-Fenster

    private fun navHolder(): FrameLayout? {
        for (i in 0 until Prefs.SLOT_COUNT) {
            if (prefs.slot(i) == TileType.NAVI) return holders[i]
        }
        return null
    }

    /**
     * Automatisch nur, wenn Freeform aktiv ist. Sonst wuerde die Karte bei jeder
     * Home-Taste im Vollbild ueber dem Launcher aufgehen.
     */
    private fun scheduleNavLaunch(delayMs: Long, force: Boolean = false) {
        handler.removeCallbacks(navRunnable)
        // Nie ohne aktive Freeform-Einstellung: sonst oeffnet die Karte im Vollbild und
        // verdraengt den Launcher.
        if (!Freeform.isActive(this)) return
        // Erst den Einrichtungs-Assistenten fertig machen lassen
        if (!prefs.setupDone && wizard != null) return
        val now = System.currentTimeMillis()
        if (force || (prefs.autoStartNav && now - lastAutoLaunch > 30000L)) {
            if (!force) lastAutoLaunch = now
            handler.postDelayed(navRunnable, delayMs)
        }
    }

    /**
     * Startet die Navi-App mit den Bildschirmkoordinaten der Navi-Kachel als Fenstergroesse.
     * Das wirkt nur, wenn Freeform-Fenster aktiv sind; sonst oeffnet die App im Vollbild.
     */
    private fun launchNav() {
        val holder = navHolder() ?: return
        if (overlayActive()) return
        val pkg = prefs.navPackage ?: NavApps.default(this)
        if (pkg == null) {
            chooseNavApp()
            return
        }
        var intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            chooseNavApp()
            return
        }
        if (holder.width == 0 || holder.height == 0) return

        val loc = IntArray(2)
        holder.getLocationOnScreen(loc)
        val bounds = Rect(loc[0], loc[1], loc[0] + holder.width, loc[1] + holder.height)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        when (prefs.navLaunch) {
            1 -> {
                // Karten-Link statt Launcher-Symbol: oeffnet die Karte direkt als eigene Aktivitaet
                val view = if (pkg == "com.waze") Intent(Intent.ACTION_VIEW, Uri.parse("waze://"))
                else Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?z=15"))
                view.setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (view.resolveActivity(packageManager) != null) {
                    intent = view
                }
            }
            2 -> intent.addFlags(
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NEW_DOCUMENT
            )
        }
        Logger.log(
            this,
            "Navi-Start (Startart ${prefs.navLaunch}): $pkg, Fenster=${bounds.flattenToString()}, Freeform aktiv=" +
                Freeform.isActive(this)
        )
        try {
            val options = ActivityOptions.makeBasic().setLaunchBounds(bounds)
            // Freeform-Modus anfordern (versteckte API, ohne Root freigeschaltet). Manche ROMs
            // erlauben schwebende Fenster auch ohne das; sonst oeffnet die App im Vollbild.
            Freeform.requestMode(this, options)
            startActivity(intent, options.toBundle())
            navShown = true
            Logger.log(this, "startActivity: ok")
            if (prefs.a11yPlace) {
                val service = WindowPlacerService.instance
                if (service != null) {
                    handler.postDelayed({
                        service.placeWindow(pkg, bounds, 0) {
                            // Kaltstart kam im Vollbild: einmal neu starten
                            val now = System.currentTimeMillis()
                            if (now - lastNavRetry > 20000L) {
                                lastNavRetry = now
                                Logger.log(this, "Navi kam im Vollbild: Neustart des Fensters")
                                scheduleNavLaunch(500, force = true)
                            }
                        }
                    }, 1500)
                } else {
                    Logger.log(this, "Bedienungshilfe nicht aktiv: Fenster wird nicht ausgerichtet")
                }
            }
        } catch (e: Exception) {
            Logger.log(this, "startActivity: Fehler " + e.javaClass.simpleName + " " + e.message)
            Toast.makeText(this, tr("Navi konnte nicht gestartet werden"), Toast.LENGTH_SHORT).show()
        }
    }

    /** Navi-App im Vollbild öffnen (Knopf auf der eingebauten Karte). */
    private fun openNavFullscreen() {
        val pkg = prefs.navPackage ?: NavApps.default(this)
        if (pkg == null) {
            chooseNavApp()
            return
        }
        launchApp(pkg)
    }

    fun chooseNavApp() {
        showAppPicker(this, "Navigations-App wählen") { app ->
            prefs.navPackage = app.pkg
            for (i in 0 until Prefs.SLOT_COUNT) {
                if (prefs.slot(i) == TileType.NAVI) bindSlot(i)
            }
            scheduleNavLaunch(300, force = true)
            settings?.refresh()
            wizard?.refresh()
        }
    }

    fun chooseMediaApp() {
        showAppPicker(this, "Musik-App wählen") { app ->
            prefs.mediaPackage = app.pkg
            settings?.refresh()
        }
    }

    // ------------------------------------------------------------ Dock

    private fun refreshFavorites() {
        favBox.removeAllViews()
        for (pkg in prefs.favorites) {
            val icon = try {
                packageManager.getApplicationIcon(pkg)
            } catch (e: Exception) {
                continue
            }
            val size = dp(prefs.dockIcon)
            val iv: View = if (prefs.dockUniform) uniformIcon(icon, size) else ImageView(this).apply {
                setImageDrawable(icon)
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }
            iv.setOnClickListener { launchApp(pkg) }
            iv.setOnLongClickListener {
                confirmRemove(pkg)
                true
            }
            favBox.addView(iv, lp(dp(prefs.dockIcon), dp(prefs.dockIcon), 0f, dp(6), 0, dp(6), 0))
        }
    }

    /** App-Symbol auf einheitlichem Hintergrund: bei adaptiven Symbolen nur der Vordergrund. */
    private fun uniformIcon(icon: android.graphics.drawable.Drawable, size: Int): View {
        val box = FrameLayout(this)
        box.background = roundedBg(Colors.CARD, size * 0.26f)
        box.clipToOutline = true
        val iv = ImageView(this)
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        val fg = (icon as? android.graphics.drawable.AdaptiveIconDrawable)?.foreground
        if (fg != null) {
            iv.setImageDrawable(fg)
            // Vordergrund-Ebene ist 108 dp breit, sichtbar sind rund 72 dp: leicht vergrößert zeigen
            val big = (size * 1.3f).toInt()
            box.addView(iv, FrameLayout.LayoutParams(big, big, Gravity.CENTER))
        } else {
            iv.setImageDrawable(icon)
            val inner = (size * 0.72f).toInt()
            box.addView(iv, FrameLayout.LayoutParams(inner, inner, Gravity.CENTER))
        }
        return box
    }

    private fun launchApp(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) startActivity(intent)
    }

    private fun addFavorite() {
        showAppPicker(this, "Favorit hinzufügen") { app ->
            val list = prefs.favorites.toMutableList()
            if (!list.contains(app.pkg)) {
                list.add(app.pkg)
                prefs.favorites = list
                refreshFavorites()
            }
        }
    }

    private fun confirmRemove(pkg: String) {
        showBigMenu(
            this, "Aus dem Dock entfernen?",
            listOf(
                MenuItemDef("Entfernen", accent = true) {
                    prefs.favorites = prefs.favorites.filter { it != pkg }
                    refreshFavorites()
                },
                MenuItemDef("Abbrechen") {}
            ),
            showClose = false
        )
    }

    fun showAllApps() {
        showAppPicker(this, "Alle Apps", onLongPress = { app -> showAppMenu(app) }) { app ->
            launchApp(app.pkg)
        }
    }

    /** Langer Tipp auf eine App in der Übersicht: App-Info oder verstecken. */
    private fun showAppMenu(app: AppEntry) {
        showBigMenu(
            this, app.label,
            listOf(
                MenuItemDef("App-Info öffnen", accent = true) { openAppInfo(app.pkg) },
                MenuItemDef("Aus der Übersicht verstecken") {
                    prefs.hidden = prefs.hidden + app.pkg
                    settings?.refresh()
                    Toast.makeText(this, tr("%s versteckt").format(app.label), Toast.LENGTH_SHORT).show()
                    showAllApps()
                },
                MenuItemDef("Zurück zur Übersicht") { showAllApps() }
            ),
            showClose = false
        )
    }

    /** Liste der versteckten Apps: Tippen blendet eine App wieder ein. */
    fun showHiddenApps() {
        val hiddenApps = loadApps(this, true).filter { it.pkg in prefs.hidden }
        if (hiddenApps.isEmpty()) {
            showMessage(
                this, "Versteckte Apps",
                "Es sind keine Apps versteckt. In der App-Übersicht lange auf eine App tippen, " +
                    "um sie zu verstecken."
            )
            return
        }
        showAppPicker(this, "Versteckte Apps: Tippen zum Einblenden", hiddenApps) { app ->
            prefs.hidden = prefs.hidden - app.pkg
            settings?.refresh()
            Toast.makeText(this, tr("%s wird wieder angezeigt").format(app.label), Toast.LENGTH_SHORT).show()
            if (hiddenApps.size > 1) showHiddenApps()
        }
    }

    /** Baut die Oberfläche mit dem neuen Hintergrund neu auf. */
    fun applyBackground() {
        setContentView(buildUi())
        for (i in 0 until Prefs.SLOT_COUNT) bindSlot(i)
        refreshFavorites()
        settings?.refresh()
    }

    /** Eigenes Bild aus Galerie oder Dateien wählen (ohne Berechtigung). */
    fun pickBackgroundImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "image/*"
        try {
            startActivityForResult(intent, 42)
        } catch (e: Exception) {
            Toast.makeText(this, tr("Keine Bilderauswahl gefunden"), Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            if (Backgrounds.importImage(this, uri)) {
                prefs.background = Backgrounds.CUSTOM
                applyBackground()
            } else {
                Toast.makeText(this, tr("Bild konnte nicht geladen werden"), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun isLightNow(): Boolean = when (prefs.themeMode) {
        "light" -> true
        "dark" -> false
        "auto" -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) !=
            Configuration.UI_MODE_NIGHT_YES
        else -> Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in 7..18
    }

    private fun checkTheme() {
        if (isLightNow() != Colors.light) applyTheme()
    }

    /** Stellt das gewählte Design (hell/dunkel) um und baut alles neu auf. */
    fun applyTheme() {
        Colors.apply(isLightNow())
        styleSystemBars()
        rebuildAll()
    }

    /** Wendet die gewählte Sprache an und baut alles neu auf. */
    fun applyLanguage() {
        I18n.lang = I18n.resolve(prefs.language)
        rebuildAll()
    }

    /** Baut Startseite und geöffnete Einstellungen neu auf (nach Design- oder Sprachwechsel). */
    private fun rebuildAll() {
        applyBackground()
        val s = settings
        if (s != null) {
            val p = s.page
            s.close()
            showSettings(p)
        }
    }

    private fun styleSystemBars() {
        window.statusBarColor = Colors.BG
        window.navigationBarColor = Colors.BG
        val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        var f = window.decorView.systemUiVisibility
        f = if (Colors.light) f or mask else f and mask.inv()
        window.decorView.systemUiVisibility = f
    }

    /** Statusleiste ein- oder ausblenden */
    fun applyFullscreen() {
        if (prefs.fullscreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Auflösung, Dichte oder Systemdesign haben sich geändert
        UiScale.update(this)
        Colors.apply(isLightNow())
        styleSystemBars()
        rebuildAll()
    }

    /** Größe von Text und Darstellung (klein, mittel, groß) anwenden. */
    fun applyUiSize() {
        UiScale.setUser(prefs.uiSize)
        UiScale.update(this)
        rebuildAll()
    }

    /** Dock-Symbolgröße wählen, mit Vorschau der echten Größe. */
    fun chooseDockSize() {
        val sizes = listOf(48 to "Klein", 64 to "Mittel", 80 to "Groß", 96 to "Sehr groß")
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        var dialog: Dialog? = null
        for ((size, name) in sizes) {
            val active = prefs.dockIcon == size
            val row = LinearLayout(this)
            row.orientation = LinearLayout.VERTICAL
            row.setPadding(dp(16), dp(12), dp(16), dp(12))
            row.background = pressableBg(this, Colors.CARD, Colors.CARD_PRESSED)
            row.isClickable = true
            val text = tr(name) + if (active) " (" + tr("aktiv") + ")" else ""
            val title = label(text, 20f, if (active) Colors.TEAL else Colors.TEXT, active)
            title.setPadding(dp(4), 0, 0, dp(8))
            row.addView(title)
            val mock = LinearLayout(this)
            mock.orientation = LinearLayout.HORIZONTAL
            mock.gravity = Gravity.CENTER
            mock.background = roundedBg(Colors.DOCK, dp(24).toFloat())
            mock.setPadding(dp(10), dp(10), dp(10), dp(10))
            for (i in 0 until 4) {
                val iv = ImageView(this)
                iv.setImageDrawable(packageManager.getApplicationIcon(packageName))
                mock.addView(iv, lp(dp(size), dp(size), 0f, dp(6), 0, dp(6), 0))
            }
            row.addView(mock, LinearLayout.LayoutParams(MATCH, WRAP))
            row.setOnClickListener {
                dialog?.dismiss()
                prefs.dockIcon = size
                applyBackground()
            }
            val rlp = LinearLayout.LayoutParams(MATCH, WRAP)
            rlp.bottomMargin = dp(10)
            box.addView(row, rlp)
        }
        val scroll = ScrollView(this)
        scroll.addView(box)
        dialog = styledDialog(this, "Dock-Symbolgröße", scroll, 700)
    }

    fun refreshSettings() {
        settings?.refresh()
    }

    fun showSetup() {
        val w = SetupWizard(this)
        wizard = w
        w.show()
    }

    // ------------------------------------------------------------ Einstellungen

    fun showSettings(startPage: Int = 0) {
        val page = SettingsPage(this, startPage)
        settings = page
        page.show()
    }

    fun showA11yHelp() {
        val status = (if (WindowPlacerService.instance != null) tr("Aktiv") else tr("Noch nicht aktiv")) + ". "
        showBigMenu(
            this, "Bedienungshilfe",
            listOf(
                MenuItemDef("Bedienungshilfe-Einstellungen öffnen", accent = true) {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                MenuItemDef("App-Info öffnen (eingeschränkte Einstellungen)") {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            ),
            message = status + tr("Schalte „MiQu Launcher“ in der Liste ein. Ist der Schalter grau, " +
                "wähle in der App-Info über die drei Punkte „Eingeschränkte Einstellungen zulassen“. " +
                "Der Dienst liest nur, welche App in welchem Fenster läuft, und verschiebt das Navi-Fenster.")
        )
    }

    /** Versucht mehrere Wege, die Entwickleroptionen direkt zu oeffnen. */
    fun openDeveloperOptions() {
        val attempts = listOf(
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            Intent().setComponent(
                ComponentName("com.android.settings", "com.android.settings.DevelopmentSettings")
            ),
            Intent().setComponent(
                ComponentName(
                    "com.android.settings",
                    "com.android.settings.Settings\$DevelopmentSettingsDashboardActivity"
                )
            )
        )
        for (intent in attempts) {
            try {
                startActivity(intent)
                return
            } catch (e: Exception) {
                // naechsten Weg probieren
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
            Toast.makeText(
                this,
                tr("Entwickleroptionen nicht direkt erreichbar. Hier mehrmals auf die Build-Nummer tippen."),
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            showMessage(
                this, "Nicht erreichbar",
                "Die Systemeinstellungen dieser Head Unit lassen den direkten Aufruf nicht zu."
            )
        }
    }

    private fun hasSecureSettingsPermission(): Boolean =
        checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun enableFreeform() {
        try {
            Settings.Global.putInt(contentResolver, "enable_freeform_support", 1)
            Settings.Global.putInt(contentResolver, "force_resizable_activities", 1)
            showMessage(this, "Freeform", "Freeform wurde aktiviert. Bitte die Head Unit jetzt neu starten.")
        } catch (e: SecurityException) {
            showMessage(
                this, "Berechtigung fehlt",
                "Einmalig dieses Recht per ADB vom PC vergeben:\n\n" +
                    "adb shell pm grant de.miqu.launcher android.permission.WRITE_SECURE_SETTINGS\n\n" +
                    "Danach diesen Menüpunkt noch einmal wählen."
            )
        }
    }

    fun showFreeformStatus() {
        val feature = packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
        val ff = Settings.Global.getInt(contentResolver, "enable_freeform_support", 0)
        val resizable = Settings.Global.getInt(contentResolver, "force_resizable_activities", 0)
        showMessage(
            this, "Freeform-Status",
            "System-Funktion Freeform: " + (if (feature) "ja" else "nein") + "\n" +
                "enable_freeform_support: " + ff + "\n" +
                "force_resizable_activities: " + resizable + "\n" +
                "Recht WRITE_SECURE_SETTINGS: " + (if (hasSecureSettingsPermission()) "ja" else "nein") +
                (if (ff == 0) {
                    "\n\nHinweis: Schwebende Fenster brauchen enable_freeform_support = 1 " +
                        "(Entwickleroptionen: Freeform-Fenster aktivieren) und danach einen Neustart. " +
                        "Ohne das öffnet die Navi-App im Vollbild."
                } else {
                    ""
                })
        )
    }

    // ------------------------------------------------------------ Protokoll

    private fun yesNo(v: Boolean): String = if (v) "ja" else "nein"

    private fun buildReport(): String {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            "?"
        }
        val feature = packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
        val ff = Settings.Global.getInt(contentResolver, "enable_freeform_support", 0)
        val resizable = Settings.Global.getInt(contentResolver, "force_resizable_activities", 0)
        val dm = resources.displayMetrics
        val navPkg = prefs.navPackage ?: NavApps.default(this)
        val sb = StringBuilder()
        sb.append("MiQu Launcher $version, Protokoll\n")
        sb.append("Gerät: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})\n")
        sb.append("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.DISPLAY}\n")
        sb.append("Anzeige: ${dm.widthPixels}x${dm.heightPixels}, ${dm.densityDpi} dpi\n")
        sb.append("Freeform-Funktion im System: ${yesNo(feature)}\n")
        sb.append("enable_freeform_support: $ff\n")
        sb.append("force_resizable_activities: $resizable\n")
        sb.append("Recht WRITE_SECURE_SETTINGS: ${yesNo(hasSecureSettingsPermission())}\n")
        sb.append("Navi-App: ${navPkg ?: "keine"}\n")
        sb.append("Maps installiert: ${yesNo(packageManager.getLaunchIntentForPackage("com.google.android.apps.maps") != null)}, ")
        sb.append("Waze installiert: ${yesNo(packageManager.getLaunchIntentForPackage("com.waze") != null)}\n")
        sb.append("Musik-App: ${prefs.mediaPackage ?: "keine"}\n")
        sb.append("Kacheln: ")
        for (i in 0 until Prefs.SLOT_COUNT) sb.append(prefs.slot(i).id).append(if (i < Prefs.SLOT_COUNT - 1) ", " else "\n")
        sb.append("Standort-Recht: ${yesNo(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)}\n")
        sb.append("Benachrichtigungszugriff: ${yesNo(NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName))}\n")
        sb.append("Bedienungshilfe aktiv: ${yesNo(WindowPlacerService.instance != null)}, Ausrichten an: ${yesNo(prefs.a11yPlace)}\n")
        sb.append("\n--- Ereignisse ---\n")
        sb.append(Logger.read(this).takeLast(8000))
        return sb.toString()
    }

    fun copyLog() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("MiQu Launcher Protokoll", buildReport()))
        Toast.makeText(this, tr("Protokoll kopiert"), Toast.LENGTH_SHORT).show()
    }

    fun shareLog() {
        val send = Intent(Intent.ACTION_SEND)
        send.type = "text/plain"
        send.putExtra(Intent.EXTRA_SUBJECT, "MiQu Launcher Protokoll")
        send.putExtra(Intent.EXTRA_TEXT, buildReport())
        try {
            startActivity(Intent.createChooser(send, "Protokoll teilen"))
        } catch (e: Exception) {
            copyLog()
            Toast.makeText(this, tr("Kein Teilen-Ziel gefunden, Protokoll wurde kopiert"), Toast.LENGTH_LONG).show()
        }
    }

    fun showLog() {
        showMessage(this, "Protokoll", buildReport().takeLast(3500))
    }

    fun requestLocationIfNeeded() {
        val need = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
    }
}
