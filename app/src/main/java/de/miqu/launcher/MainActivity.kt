package de.miqu.launcher

import android.Manifest
import android.annotation.SuppressLint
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
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import kotlin.math.roundToInt
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

class MainActivity : Activity() {
    companion object {
        private const val REQ_SPEECH = 4711
        private const val REQ_REPLY = 4712

        // Für den ganzen Prozess: es kann zwei Launcher-Fenster geben (Home und normal geöffnet),
        // sonst starten beide den Autostart gleichzeitig
        private var lastAutostart = 0L
        private var autostartRun = 0
    }

    lateinit var prefs: Prefs
    var settings: SettingsPage? = null
    var wizard: SetupWizard? = null
    private val handler = Handler(Looper.getMainLooper())
    private val holders = arrayOfNulls<FrameLayout>(Prefs.SLOT_COUNT)
    private val tiles = arrayOfNulls<Tile>(Prefs.SLOT_COUNT)
    private lateinit var favBox: LinearLayout
    private var started = false
    private var lastAutoLaunch = 0L

    private val themeTicker = object : Runnable {
        override fun run() {
            checkTheme()
            handler.postDelayed(this, 60000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        prefs.migrateStatusSpeed()
        I18n.lang = I18n.resolve(prefs.language)
        UiScale.setUser(prefs.uiSize)
        UiScale.update(this)
        Colors.apply(isLightNow())
        styleSystemBars()
        applyFullscreen()
        setContentView(buildUi())
        for (i in 0 until Prefs.SLOT_COUNT) bindSlot(i)
        refreshFavorites()
        if (prefs.setupDone) {
            requestLocationIfNeeded()
            runAutostartIfNeeded()
            resumeAutostartIfKilled()
            handleWakeIntent(intent)
            handler.post { showCompanionNote() }
        }
        else if (!prefs.safetyHintShown) handler.post { showSafetyHint { showSetup() } }
        else handler.post { showSetup() }
        // App-Liste im Hintergrund vorbereiten, damit die Übersicht sofort öffnet
        AppCache.warm(this)
        PhoneBridge.start(this)
        // Nach einem App-Update hängt der Benachrichtigungsdienst manchmal nicht mehr am System: neu anmelden lassen
        if (Status.hasNotifAccess(this)) {
            try {
                android.service.notification.NotificationListenerService.requestRebind(
                    android.content.ComponentName(this, MediaListener::class.java)
                )
            } catch (e: Exception) { }
        }
        val pkgFilter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(pkgReceiver, pkgFilter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(pkgReceiver, pkgFilter)
        }
        val wakeFilter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(wakeReceiver, wakeFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(wakeReceiver, wakeFilter)
        }
        // Wurde der Launcher im Schlaf beendet, gilt der gemerkte Stand von vor dem Schlaf (nur innerhalb desselben Starts)
        val bootNow = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
        lastSleepMs = if (prefs.sleepMark >= 0 && bootNow == prefs.sleepMarkBoot) prefs.sleepMark else sleepMs()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // Home-Taste: offene Launcher-Einstellungen samt Auswahlfenstern schließen
        if (intent?.hasCategory(Intent.CATEGORY_HOME) == true && settings != null) {
            OpenDialogs.closeAll()
            settings?.close()
        }
        handleWakeIntent(intent)
    }

    /** Der Aufwach-Dienst meldet, dass die HU aus war (auch nach kurzer Pause ohne Tiefschlaf) */
    private fun handleWakeIntent(i: Intent?) {
        if (i?.getBooleanExtra(WakeService.EXTRA_WAKE, false) != true) return
        i.removeExtra(WakeService.EXTRA_WAKE)
        onWake("Aufwach-Dienst")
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
        try {
            unregisterReceiver(wakeReceiver)
        } catch (e: Exception) {
            // war nicht registriert
        }
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        started = true
        MapNight.listener = { tintMapTiles() }
        tintMapTiles()
        tiles.forEach { it?.onStart() }
        handler.removeCallbacks(themeTicker)
        handler.postDelayed(themeTicker, 60000L)
    }

    /** Schlaf-Stand merken, falls die App im Schlaf beendet wird */
    private fun saveSleepMark() {
        prefs.sleepMarkBoot = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
        prefs.sleepMark = sleepMs()
    }

    override fun onPause() {
        saveSleepMark()
        NavInfo.homeVisible = false
        MediaListener.instance?.restoreNow()
        super.onPause()
    }

    private var edgeSwipe = false

    /** Im Vollbild gehört ein Wisch vom oberen Rand dem System (Statusleiste), nicht den Kacheln. */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (prefs.fullscreen) {
            if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) edgeSwipe = ev.rawY < dp(48)
            if (edgeSwipe) {
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP ||
                    ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL
                ) edgeSwipe = false
                return true
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        NavInfo.homeVisible = true
        Logger.log(this, "Launcher vorn, Schlaf seit letzter Prüfung " +
            (if (lastSleepMs >= 0) "" + (sleepMs() - lastSleepMs) / 1000 + " s" else "unbekannt"))
        // Falls die Meldung "Bildschirm an" nicht ankam: Tiefschlaf an der Uhr erkennen
        if (lastSleepMs >= 0) {
            val slept = sleepMs() - lastSleepMs
            if (slept > WAKE_MIN_MS) onWake("Tiefschlaf, " + slept / 1000 + " s")
            else if (slept > 3000L) Logger.log(this, "Schlaf " + slept / 1000 + " s gemessen, zu kurz für den Autostart (ab " + WAKE_MIN_MS / 1000 + " s)")
        } else Logger.log(this, "Schlaf-Stand unbekannt (erster Start nach dem Update oder Neustart)")
        NotifCenter.onChange = {
            refreshBell()
            // Die Zeile "Handy für Nachrichten" in den Einstellungen zeigt den Verbindungsstand live
            settings?.refresh()
        }
        refreshBell()
        DriveService.sync(this)
        WakeService.sync(this)
        MediaListener.instance?.refreshNow()
        MediaListener.instance?.hideNow()
        checkTheme()
        Dimmer.apply(this)
        applyFullscreen()
        // Assistent war offen, die App wurde aber neu gestartet (z. B. nach der Wahl des Standard-Launchers)
        if (wizard == null && prefs.wizardStep >= 0) handler.post { if (wizard == null) showSetup() }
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
                content.addView(makeHolder(0), lp(0, MATCH, 1f, r = m))
                content.addView(topTwoBottomOne(m), lp(0, MATCH, 1f))
            }
            4 -> {
                content.addView(topTwoBottomOne(m), lp(0, MATCH, 1f, r = m))
                content.addView(makeHolder(0), lp(0, MATCH, 1f))
            }
            7 -> {
                // Große Kachel rechts, links zwei kleine, eine breite und eine flache
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(makeHolder(1), lp(0, MATCH, 1f, r = m))
                row.addView(makeHolder(2), lp(0, MATCH, 1f))
                col.addView(row, lp(MATCH, 0, Layouts.L7_TOP, b = m))
                col.addView(makeHolder(3), lp(MATCH, 0, Layouts.L7_MID, b = m))
                col.addView(makeHolder(4), lp(MATCH, 0, Layouts.L7_LOW))
                content.addView(col, lp(0, MATCH, 1f, r = m))
                content.addView(makeHolder(0), lp(0, MATCH, Layouts.BIG7))
            }
            8 -> {
                // Große Kachel links, rechts zwei kleine, eine breite und eine flache
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(makeHolder(1), lp(0, MATCH, 1f, r = m))
                row.addView(makeHolder(2), lp(0, MATCH, 1f))
                col.addView(row, lp(MATCH, 0, Layouts.L7_TOP, b = m))
                col.addView(makeHolder(3), lp(MATCH, 0, Layouts.L7_MID, b = m))
                col.addView(makeHolder(4), lp(MATCH, 0, Layouts.L7_LOW))
                content.addView(makeHolder(0), lp(0, MATCH, Layouts.BIG7, r = m))
                content.addView(col, lp(0, MATCH, 1f))
            }
            9 -> {
                // Karte als Hintergrund, rechts darüber drei feste Kacheln: oben Status und Uhr/Wetter, darunter Media
                val stack = FrameLayout(this)
                stack.addView(makeHolder(0), FrameLayout.LayoutParams(MATCH, MATCH))
                val over = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                over.addView(View(this), lp(0, MATCH, Layouts.MAP_FREE9))
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                top.addView(makeHolder(1), lp(0, MATCH, 1f, r = m / 2))
                top.addView(makeHolder(2), lp(0, MATCH, 1f, l = m / 2))
                col.addView(top, lp(MATCH, 0, Layouts.COL9_TOP, t = m, b = m))
                col.addView(makeHolder(3), lp(MATCH, 0, Layouts.COL9_LOW, b = m))
                over.addView(col, lp(0, MATCH, Layouts.COL9_W, r = m))
                stack.addView(over, FrameLayout.LayoutParams(MATCH, MATCH))
                content.addView(stack, lp(0, MATCH, 1f))
            }
            5 -> {
                // Zwei große Kacheln nebeneinander
                content.addView(makeHolder(0), lp(0, MATCH, Layouts.BIG, r = m))
                content.addView(makeHolder(3), lp(0, MATCH, 1f))
            }
            6 -> {
                // Zwei große Kacheln, darunter drei gleich große
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                top.addView(makeHolder(0), lp(0, MATCH, 1f, r = m))
                top.addView(makeHolder(3), lp(0, MATCH, 1f))
                val low = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                low.addView(makeHolder(1), lp(0, MATCH, 1f, r = m))
                low.addView(makeHolder(2), lp(0, MATCH, 1f, r = m))
                low.addView(makeHolder(4), lp(0, MATCH, 1f))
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

        if (prefs.dockVertical) {
            // Dock senkrecht am linken oder rechten Rand
            val outer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            if (prefs.dockSide == "right") {
                outer.addView(content, lp(0, MATCH, 1f, m, m, m, m))
                outer.addView(buildDock(), lp(dp(prefs.dockIcon) + dp(20), MATCH, 0f, 0, m, m, m))
            } else {
                outer.addView(buildDock(), lp(dp(prefs.dockIcon) + dp(20), MATCH, 0f, m, m, 0, m))
                outer.addView(content, lp(0, MATCH, 1f, m, m, m, m))
            }
            root.addView(outer, lp(MATCH, 0, 1f))
        } else {
            root.addView(content, lp(MATCH, 0, 1f, m, m, m, 0))
            root.addView(buildDock(), lp(MATCH, dp(prefs.dockIcon) + dp(20), 0f, m, m, m, m))
        }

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
                if (i == 9) {
                    // Feste Belegung wie im Entwurf: Karte, oben Status und Uhr/Wetter, unten Media; Dock links
                    prefs.setSlot(0, TileType.MAP)
                    prefs.setSlot(1, TileType.STATUS)
                    prefs.setSlot(2, TileType.CLOCKWEATHER)
                    prefs.setSlot(3, TileType.MEDIA)
                    prefs.dockSide = "left"
                }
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
        settings?.refresh()
    }

    private fun makeHolder(i: Int): FrameLayout {
        val h = FrameLayout(this)
        holders[i] = h
        h.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            tiles[i]?.onResized(r - l, b - t)
        }
        h.setOnClickListener {
            tiles[i]?.onTap()
        }
        h.setOnLongClickListener {
            longPressTile(i)
            true
        }
        return h
    }

    /** Langer Tipp auf eine Kachel. Die Kacheln auf der Karte (Anordnung "Karte als Hintergrund") haben ein eigenes Menü. */
    fun longPressTile(i: Int) {
        if (prefs.layoutMode == 9 && i in 1..3) topTileMenu(i) else chooseTile(i)
    }

    private fun topTileMenu(i: Int) {
        val page = when (prefs.slot(i)) {
            TileType.STATUS -> SettingsPage.PAGE_STATUS
            TileType.SPEED -> SettingsPage.PAGE_SPEED
            TileType.CLOCK, TileType.WEATHER, TileType.CLOCKWEATHER -> SettingsPage.PAGE_CLOCK
            else -> -1
        }
        val items = ArrayList<MenuItemDef>()
        if (page >= 0) items.add(MenuItemDef("Symbole bearbeiten") { showSettings(page) })
        items.add(MenuItemDef("Transparenz der Kacheln auf der Karte") { chooseTopTransp() })
        items.add(MenuItemDef("Kachel wählen") { chooseTile(i) })
        showBigMenu(this, "Kachel", items)
    }

    /** Durchsichtigkeit der Kacheln auf der Karte in der Anordnung "Karte als Hintergrund" */
    fun chooseTopTransp() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(8), dp(16), dp(8))
        val value = label("", 20f, Colors.TEAL, true)
        value.gravity = Gravity.CENTER
        box.addView(value, LinearLayout.LayoutParams(MATCH, WRAP))
        val bar = android.widget.SeekBar(this)
        bar.max = 18
        bar.progress = prefs.topTransp / 5
        fun show(p: Int) { value.text = tr("Transparenz") + ": " + p + " %" }
        show(prefs.topTransp)
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                show(p * 5)
                if (fromUser) prefs.topTransp = p * 5
            }
            override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(s: android.widget.SeekBar?) {
                if (prefs.layoutMode == 9) { bindSlot(1); bindSlot(2); bindSlot(3) }
                settings?.refresh()
            }
        })
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(16)
        lp.bottomMargin = dp(8)
        box.addView(bar, lp)
        styledDialog(this, "Transparenz der Kacheln auf der Karte", box, 560)
    }

    /** Transparenz der Kacheln (ohne Karte) per Schieberegler, 5-%-Schritte bis 50 %. */
    fun chooseTileTransp() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(8), dp(16), dp(8))
        val value = label("", 20f, Colors.TEAL, true)
        value.gravity = Gravity.CENTER
        box.addView(value, LinearLayout.LayoutParams(MATCH, WRAP))
        val bar = android.widget.SeekBar(this)
        bar.max = 20
        bar.progress = prefs.tileTransp / 5
        fun show(p: Int) { value.text = tr("Transparenz") + ": " + p + " %" }
        show(prefs.tileTransp)
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                show(p * 5)
                if (fromUser) prefs.tileTransp = p * 5
            }
            override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(s: android.widget.SeekBar?) { applyBackground() }
        })
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(16)
        lp.bottomMargin = dp(8)
        box.addView(bar, lp)
        box.addView(label(tr("Gilt für alle Kacheln außer der Karte (0 bis 100 %)"), 14f, Colors.WHITE_70))
        styledDialog(this, "Kachel-Transparenz", box, 560)
    }

    private var dockBar: View? = null
    private var bellBadge: android.widget.TextView? = null
    private var bellView: View? = null

    /** Zähler an der Glocke im Dock */
    private fun refreshBell() {
        // Die Glocke gibt es nur, wenn die Handy-Verbindung genutzt wird (Code gesetzt)
        bellView?.visibility = if (prefs.phoneCode.isNotEmpty()) View.VISIBLE else View.GONE
        val b = bellBadge ?: return
        val n = NotifCenter.count()
        b.text = if (n > 99) "99+" else n.toString()
        b.visibility = if (n > 0) View.VISIBLE else View.GONE
    }

    private fun dockBg(percent: Int) =
        roundedBg((Colors.DOCK_T and 0x00FFFFFF) or ((percent * 255 / 100) shl 24), dp(32).toFloat())

    /** Dock-Transparenz per Schieberegler (5-%-Schritte), wirkt sofort. */
    fun chooseDockOpacity() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(8), dp(16), dp(8))
        val value = label("", 20f, Colors.TEAL, true)
        value.gravity = Gravity.CENTER
        box.addView(value, LinearLayout.LayoutParams(MATCH, WRAP))
        val bar = android.widget.SeekBar(this)
        bar.max = 20
        bar.progress = prefs.dockOpacity / 5
        fun show(p: Int) { value.text = tr("Deckkraft") + ": " + p + " %" }
        show(prefs.dockOpacity)
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                val pct = p * 5
                show(pct)
                if (fromUser) {
                    prefs.dockOpacity = pct
                    dockBar?.background = dockBg(pct)
                }
            }
            override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(s: android.widget.SeekBar?) { settings?.refresh() }
        })
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(16)
        lp.bottomMargin = dp(8)
        box.addView(bar, lp)
        box.addView(label(tr("0 % = ganz durchsichtig, 100 % = deckend"), 14f, Colors.WHITE_70))
        styledDialog(this, "Dock-Transparenz", box, 560)
    }

        private fun statusProvides(id: String): Boolean = false

    private fun buildDock(): View {
        if (prefs.dockVertical) return buildVerticalDock()
        val vert = false
        val bar = LinearLayout(this).apply {
            orientation = if (vert) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (vert) Gravity.CENTER_HORIZONTAL else Gravity.CENTER_VERTICAL
            background = dockBg(prefs.dockOpacity)
            if (vert) setPadding(dp(6), dp(16), dp(6), dp(16)) else setPadding(dp(16), dp(6), dp(16), dp(6))
        }
        dockBar = bar
        val btn = (dp(prefs.dockIcon) * 0.88f).toInt()
        val gap = dp(10)
        // Abstand zur vorigen Taste: links bei waagrechtem, oben bei senkrechtem Dock
        fun g(n: Int) = if (vert) lp(btn, btn, 0f, t = n) else lp(btn, btn, 0f, l = n)
        var leftN = 0
        // Waagrecht: "+" und Glocke sitzen immer rechts. Senkrecht: Navi, Glocke (nur mit Handy) und Zahnrad unten.
        var rightN = if (vert) 1 + (if (prefs.phoneCode.isNotEmpty()) 1 else 0) else 2
        if (!statusProvides("apps")) {
            bar.addView(dockButton(R.drawable.ic_apps, btn) { showAllApps() })
            leftN++
        }
        // Telefon-App (Standard-Telefon des Geräts)
        if (!statusProvides("phone")) {
            val phoneBtn = dockButton(R.drawable.ic_phone, btn) { openPhone() }
            phoneBtn.setOnLongClickListener {
                choosePhoneApp()
                true
            }
            bar.addView(phoneBtn, g(if (leftN > 0) gap else 0))
            leftN++
        }
        // Sprachbefehl (Google Assistent oder Sprachassistent des Geräts)
        if (!statusProvides("mic")) {
            val micBtn = dockButton(R.drawable.ic_mic, btn) { openVoice() }
            micBtn.setOnLongClickListener {
                chooseVoice()
                true
            }
            bar.addView(micBtn, g(if (leftN > 0) gap else 0))
            leftN++
        }
        // Navigation: Tipp öffnet die Navi-App, langer Tipp die gespeicherten Ziele
        val navBtnH = dockButton(R.drawable.ic_navigate, btn) { openNavFullscreen() }
        navBtnH.setOnLongClickListener {
            showDestinations()
            true
        }
        bar.addView(navBtnH, g(if (leftN > 0) gap else 0))
        leftN++
        if (!statusProvides("settings")) rightN++

        val scroll: android.view.ViewGroup = if (vert) {
            ScrollView(this).apply {
                isVerticalScrollBarEnabled = false
                isFillViewport = true
            }
        } else {
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                isFillViewport = true
            }
        }
        // Favoriten sitzen mittig im Dock und wachsen mit jeder neuen App nach beiden Seiten
        favBox = LinearLayout(this).apply {
            orientation = if (vert) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        scroll.addView(favBox, FrameLayout.LayoutParams(MATCH, MATCH))
        // Links und rechts sitzen unterschiedlich viele Tasten: der Rand gleicht das aus,
        // damit die Mitte des Bereichs genau die Dock-Mitte ist.
        val leftW = leftN * btn + maxOf(0, leftN - 1) * gap
        val rightW = rightN * btn + (rightN - 1) * gap
        if (vert) {
            bar.addView(
                scroll,
                lp(MATCH, 0, 1f, t = dp(12) + maxOf(0, rightW - leftW), b = dp(12) + maxOf(0, leftW - rightW))
            )
        } else {
            bar.addView(
                scroll,
                lp(0, MATCH, 1f, l = dp(12) + maxOf(0, rightW - leftW), r = dp(12) + maxOf(0, leftW - rightW))
            )
        }

        bar.addView(dockButton(android.R.drawable.ic_input_add, btn) { addFavorite() }.apply { alpha = 0.45f })
        // Glocke mit Zähler: neue Nachrichten anzeigen und vorlesen lassen
        val bellBox = FrameLayout(this)
        bellBox.addView(dockButton(R.drawable.ic_bell, btn) { NotifOverlay.show(this) }, FrameLayout.LayoutParams(btn, btn))
        val badge = android.widget.TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f * UiScale.f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = roundedBg(0xFFE53935.toInt(), dp(10).toFloat())
            setPadding(dp(6), 0, dp(6), 0)
            minWidth = dp(20)
            visibility = View.GONE
        }
        bellBox.addView(badge, FrameLayout.LayoutParams(WRAP, dp(20), Gravity.TOP or Gravity.END))
        bellBadge = badge
        bellView = bellBox
        bellBox.visibility = if (prefs.phoneCode.isNotEmpty()) View.VISIBLE else View.GONE
        bar.addView(bellBox, g(gap))
        if (!statusProvides("settings")) {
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
            bar.addView(gear, g(gap))
        }
        return bar
    }

    /**
     * Senkrechtes Dock am Rand, von oben nach unten: Apps, Telefon, Mikro, Navi, Favoriten (Herz),
     * Glocke (nur mit Handy-Kopplung), Zahnrad, gleichmäßig verteilt. Die Tasten schrumpfen bei Platzmangel.
     */
    private fun buildVerticalDock(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = dockBg(prefs.dockOpacity)
            setPadding(dp(6), dp(10), dp(6), dp(10))
        }
        dockBar = bar
        // Die Favoriten liegen im Fenster hinter dem Herz, nicht im Dock; die Liste hier bleibt leer
        favBox = LinearLayout(this)
        val btn = (dp(prefs.dockIcon) * 0.88f).toInt()
        val gap = dp(8)
        val items = ArrayList<View>()
        // Gleichmäßig von oben nach unten verteilt: zwischen den Tasten dehnbarer Abstand
        fun add(v: View, first: Boolean = false) {
            if (items.isNotEmpty()) bar.addView(View(this), LinearLayout.LayoutParams(1, gap, 1f))
            items.add(v)
            bar.addView(v, lp(btn, btn, 0f))
        }
        if (!statusProvides("apps")) add(dockButton(R.drawable.ic_apps, btn) { showAllApps() }, items.isEmpty())
        if (!statusProvides("phone")) {
            val phoneBtn = dockButton(R.drawable.ic_phone, btn) { openPhone() }
            phoneBtn.setOnLongClickListener {
                choosePhoneApp()
                true
            }
            add(phoneBtn, items.isEmpty())
        }
        if (!statusProvides("mic")) {
            val micBtn = dockButton(R.drawable.ic_mic, btn) { openVoice() }
            micBtn.setOnLongClickListener {
                chooseVoice()
                true
            }
            add(micBtn, items.isEmpty())
        }
        val navBtn = dockButton(R.drawable.ic_navigate, btn) { openNavFullscreen() }
        navBtn.setOnLongClickListener {
            showDestinations()
            true
        }
        add(navBtn)
        add(dockButton(R.drawable.ic_favorite, btn) { showFavorites() })
        val bellBox = FrameLayout(this)
        bellBox.addView(dockButton(R.drawable.ic_bell, btn) { NotifOverlay.show(this) }, FrameLayout.LayoutParams(MATCH, MATCH))
        val badge = android.widget.TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f * UiScale.f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = roundedBg(0xFFE53935.toInt(), dp(10).toFloat())
            setPadding(dp(6), 0, dp(6), 0)
            minWidth = dp(20)
            visibility = View.GONE
        }
        bellBox.addView(badge, FrameLayout.LayoutParams(WRAP, dp(20), Gravity.TOP or Gravity.END))
        bellBadge = badge
        bellView = bellBox
        bellBox.visibility = if (prefs.phoneCode.isNotEmpty()) View.VISIBLE else View.GONE
        add(bellBox)
        if (!statusProvides("settings")) {
            val gear = dockButton(R.drawable.ic_gear, btn) { showSettings() }
            gear.setOnLongClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    Toast.makeText(this, tr("Systemeinstellungen nicht gefunden"), Toast.LENGTH_LONG).show()
                }
                true
            }
            add(gear)
        }
        // Zu wenig Höhe für alle Tasten: gleichmäßig verkleinern
        var cur = btn
        bar.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val avail = (bottom - top) - bar.paddingTop - bar.paddingBottom
            val shown = items.filter { it.visibility != View.GONE }
            if (avail <= 0 || shown.isEmpty()) return@addOnLayoutChangeListener
            val want = ((avail - (shown.size - 1) * gap) / shown.size).coerceIn(dp(32), btn)
            if (want != cur) {
                cur = want
                for (v in items) {
                    val l = v.layoutParams as LinearLayout.LayoutParams
                    l.width = want
                    l.height = want
                    v.layoutParams = l
                }
            }
        }
        return bar
    }

    /** Fenster mit den Favoriten: Tippen startet die App, langer Tipp entfernt sie, "Hinzufügen" ergänzt. */
    fun showFavorites() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        var dialog: Dialog? = null
        val apps = ArrayList<Pair<String, android.graphics.drawable.Drawable>>()
        for (pkg in prefs.favorites) {
            try {
                apps.add(pkg to packageManager.getApplicationIcon(pkg))
            } catch (e: Exception) {
                continue
            }
        }
        val gray = prefs.dockStyle == "gray"
        val tiles = ArrayList<View>()
        for ((pkg, icon) in apps) {
            val t = LinearLayout(this)
            t.orientation = LinearLayout.VERTICAL
            t.gravity = Gravity.CENTER_HORIZONTAL
            t.setPadding(dp(6), dp(10), dp(6), dp(8))
            t.background = pressableBg(this, Color.TRANSPARENT, Colors.CARD_PRESSED)
            t.isClickable = true
            val iv = ImageView(this)
            iv.setImageDrawable(icon)
            if (gray) iv.colorFilter = grayFilter()
            t.addView(iv, LinearLayout.LayoutParams(dp(56), dp(56)))
            val name = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
            val tv = label(name, 13f, Colors.TEXT)
            tv.gravity = Gravity.CENTER
            tv.maxLines = 1
            tv.ellipsize = android.text.TextUtils.TruncateAt.END
            t.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
            t.setOnClickListener {
                dialog?.dismiss()
                launchApp(pkg)
            }
            t.setOnLongClickListener {
                dialog?.dismiss()
                confirmRemove(pkg) { showFavorites() }
                true
            }
            tiles.add(t)
        }
        // Letzte Kachel: Favorit hinzufügen
        val addTile = LinearLayout(this)
        addTile.orientation = LinearLayout.VERTICAL
        addTile.gravity = Gravity.CENTER_HORIZONTAL
        addTile.setPadding(dp(6), dp(10), dp(6), dp(8))
        addTile.background = pressableBg(this, Color.TRANSPARENT, Colors.CARD_PRESSED)
        addTile.isClickable = true
        val plus = ImageView(this)
        plus.setImageResource(android.R.drawable.ic_input_add)
        plus.setColorFilter(Colors.TEXT)
        plus.setPadding(dp(12), dp(12), dp(12), dp(12))
        plus.background = roundedBg(Colors.WHITE_20, dp(16).toFloat())
        addTile.addView(plus, LinearLayout.LayoutParams(dp(56), dp(56)))
        val addLabel = label(tr("Hinzufügen"), 13f, Colors.TEXT)
        addLabel.gravity = Gravity.CENTER
        addTile.addView(addLabel, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        addTile.setOnClickListener {
            dialog?.dismiss()
            addFavorite { showFavorites() }
        }
        tiles.add(addTile)
        val perRow = 5
        var row: LinearLayout? = null
        for ((i, t) in tiles.withIndex()) {
            if (i % perRow == 0) {
                row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                box.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
            }
            row!!.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        // Leere Plätze in der letzten Reihe, damit die Kacheln gleich breit bleiben
        val rest = (perRow - tiles.size % perRow) % perRow
        for (k in 0 until rest) row!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        if (apps.isEmpty()) {
            box.addView(
                label(tr("Noch keine Favoriten. Tippe auf „Hinzufügen“."), 15f, Colors.WHITE_70).apply {
                    setPadding(dp(8), dp(12), dp(8), dp(4))
                },
                0
            )
        }
        val scroll = ScrollView(this)
        scroll.addView(box)
        dialog = styledDialog(this, "Favoriten", scroll, 640)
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

    /**
     * Spracheingabe: Das Fenster der Spracherkennung (Google) kommt als normale App-Seite nach
     * vorn. Der gesprochene Text wird als Ziel an die Navi-App übergeben.
     */
    private fun startSpeechSearch(): Boolean {
        val i = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, tr("Ziel oder Anruf sprechen"))
        return try {
            startActivityForResult(i, REQ_SPEECH)
            Logger.log(this, "Spracheingabe gestartet")
            true
        } catch (e: Exception) {
            Logger.log(this, "Spracheingabe Fehler: " + e.javaClass.simpleName)
            false
        }
    }

    private fun onSpeechResult(resultCode: Int, data: Intent?) {
        val text = if (resultCode == RESULT_OK) {
            data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        } else {
            null
        }
        val name = text?.let { callName(it) }
        // Kontaktnamen kommen nicht ins Protokoll
        Logger.log(this, "Spracheingabe Ergebnis: " + (if (name != null) "Anruf" else text ?: "nichts"))
        if (name != null) callContact(name, null)
        else if (!text.isNullOrBlank()) handleSpokenText(text.trim())
    }

    /** "Ruf Anna an", "Anna anrufen" und Ähnliches: der gesprochene Name, sonst null (dann ist es ein Ziel) */
    private fun callName(spoken: String): String? {
        val text = spoken.trim().trimEnd('.', '!', '?').trim()
        val patterns = listOf(
            "(?:bitte )?rufe? (?:bitte |mal )*an bei (.+)",
            "(?:bitte )?rufe? (?:bitte |mal |doch )*(.+?) an(?: bitte)?",
            "(?:bitte )?(.+?) anrufen(?: bitte)?",
            "(?:bitte )?(?:anrufen|anruf bei|anruf an|telefoniere mit|telefonieren mit) (.+)",
            "(?:please )?(?:call|phone|dial) (.+?)(?: please)?",
            "(?:por favor )?(?:llama|llamar|llame) (?:a|al) (.+?)(?: por favor)?"
        )
        for (p in patterns) {
            val m = Regex(p, RegexOption.IGNORE_CASE).matchEntire(text) ?: continue
            return m.groupValues[1].trim().ifEmpty { null }
        }
        return null
    }

    /** Anruf über die Nachrichten-App auf dem Handy; bei mehreren Treffern erst auswählen */
    private fun callContact(name: String?, key: String?) {
        PhoneBridge.requestCall(name, key) { res ->
            if (res.ok) {
                Toast.makeText(this, tr("Anruf an") + " " + res.who, Toast.LENGTH_LONG).show()
            } else if (res.choices.isNotEmpty() && !isFinishing) {
                showBigMenu(this, tr("Wen anrufen?"), res.choices.map { (k, title) ->
                    MenuItemDef(title) { callContact(null, k) }
                })
            } else {
                val msg = when (res.why) {
                    "offline" -> tr("Handy nicht verbunden.")
                    "perm" -> tr("Bitte in MiQu Nachrichten am Handy das Anrufen aus dem Auto erlauben.")
                    "none" -> tr("Kontakt nicht gefunden") + (name?.let { ": $it" } ?: "")
                    "old" -> tr("Keine Antwort vom Handy. Bitte MiQu Nachrichten am Handy aktualisieren.")
                    else -> tr("Anruf nicht möglich") + " (${res.why})"
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    private var replyCallback: ((String?) -> Unit)? = null

    /** Spracheingabe für eine Antwort auf eine Nachricht; das Ergebnis geht an [cb] (null = nichts erkannt). */
    fun dictate(prompt: String, cb: (String?) -> Unit): Boolean {
        val i = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, prompt)
        return try {
            replyCallback = cb
            startActivityForResult(i, REQ_REPLY)
            Logger.log(this, "Antwort: Spracheingabe gestartet")
            true
        } catch (e: Exception) {
            Logger.log(this, "Antwort: Spracheingabe nicht verfügbar (" + e.javaClass.simpleName + ")")
            replyCallback = null
            Toast.makeText(this, tr("Spracheingabe nicht verfügbar"), Toast.LENGTH_LONG).show()
            false
        }
    }

    /** Gesprochenes Ziel an die gewählte Navi-App geben und die Navigation starten. */
    private fun handleSpokenText(text: String) {
        val nav = prefs.navPackage ?: NavApps.default(this)
        val uri = if (nav == "com.waze") {
            Uri.parse("waze://?q=" + Uri.encode(text) + "&navigate=yes")
        } else {
            Uri.parse("google.navigation:q=" + Uri.encode(text))
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (nav != null) intent.setPackage(nav)
        try {
            Toast.makeText(this, tr("Ziel") + ": " + text, Toast.LENGTH_SHORT).show()
            startActivity(intent)
        } catch (e: Exception) {
            Logger.log(this, "Ziel starten Fehler: " + e.javaClass.simpleName)
            Toast.makeText(this, tr("Navi konnte nicht gestartet werden"), Toast.LENGTH_SHORT).show()
        }
    }

    /** Beschriftung der gewählten Sprachsuche für die Einstellungen. */
    fun voiceLabel(): String {
        val saved = prefs.voiceChoice?.split("|") ?: return tr("Automatisch")
        if (saved.size == 2 && saved[0] == "speech") return tr("Spracheingabe: Ziel oder Anruf")
        if (saved.size == 2) return appLabel(saved[1]) + " (" + saved[0].substringAfterLast('.') + ")"
        return tr("Automatisch")
    }

    /** Startet die Sprachsuche. Langer Tipp auf das Mikrofon: Dienst wählen. */
    fun openVoice() {
        val saved = prefs.voiceChoice?.split("|")
        if (saved != null && saved.size == 2) {
            if (saved[0] == "speech") {
                if (startSpeechSearch()) return
            } else if (startVoice(saved[0], saved[1])) return
        }
        // Automatisch: zuerst die Spracheingabe, dann die Assistenten
        if (startSpeechSearch()) return
        for ((act, pkg) in voiceCandidates()) {
            if (startVoice(act, pkg)) return
        }
        Toast.makeText(this, tr("Kein Sprachassistent gefunden"), Toast.LENGTH_LONG).show()
    }

    /** Dienst für die Sprachsuche wählen (Dock-Mikrofon lange tippen oder Einstellungen > Apps). */
    fun chooseVoice() {
        val items = ArrayList<MenuItemDef>()
        items.add(MenuItemDef(tr("Spracheingabe: Ziel oder Anruf"), accent = true) {
            prefs.voiceChoice = "speech|"
            settings?.refresh()
            startSpeechSearch()
        })
        for ((act, pkg) in voiceCandidates()) {
            items.add(MenuItemDef(appLabel(pkg) + " (" + act.substringAfterLast('.') + ")") {
                prefs.voiceChoice = "$act|$pkg"
                settings?.refresh()
                startVoice(act, pkg)
            })
        }
        items.add(MenuItemDef("Automatisch") {
            prefs.voiceChoice = null
            settings?.refresh()
        })
        showBigMenu(this, "Sprachassistent wählen", items)
    }

    /** Öffnet die Telefon-App: gewählte, sonst Standard-Telefon, sonst Wähl-Bildschirm. */
    fun openPhone() {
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
            // Symbol füllt die Taste (vorher fest 24 dp in der Mitte)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            val pad = (size * 0.2f).toInt()
            setPadding(pad, pad, pad, pad)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(size, size)
        }

    // ------------------------------------------------------------ Kacheln

    private fun createTile(type: TileType, slot: Int): Tile = when (type) {
        TileType.MAP -> MapTile(this, { openNavFullscreen() }, { chooseTile(slot) })
        TileType.CLOCK -> ClockTile(this)
        TileType.WEATHER -> WeatherTile(this)
        TileType.CLOCKWEATHER -> ClockWeatherTile(this)
        TileType.MEDIA -> MediaTile(this)
        TileType.SPEED -> SpeedTile(this)
        TileType.STATUS -> StatusTile(this) { longPressTile(slot) }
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
        // Anordnung 9: die Kacheln auf der Karte haben ihre eigene Transparenz
        TileFade.fixed = if (prefs.layoutMode == 9 && i in 1..3) prefs.topTransp else -1
        val tile = createTile(prefs.slot(i), i)
        TileFade.fixed = -1
        // Anordnung 9: die Karte liegt hinten, der Pfeil sitzt links von der Kachel-Spalte
        if (prefs.layoutMode == 9 && i == 0) (tile as? MapTile)?.setBackdrop(Layouts.COL9_W + 0.02f)
        tiles[i] = tile
        holder.removeAllViews()
        holder.addView(tile.view, FrameLayout.LayoutParams(MATCH, MATCH))
        holder.post { tile.onResized(holder.width, holder.height) }
        if (started) tile.onStart()
        tintMapTiles()
    }

    /** Anordnung 9: Über der dunklen Karte werden die Kachel-Hintergründe etwas heller, damit sie sich abheben. */
    private fun tintMapTiles() {
        val lighten = prefs.layoutMode == 9 && prefs.slot(0) == TileType.MAP && MapNight.on
        // Jede Farbe um denselben Betrag anheben, die Durchsichtigkeit bleibt
        val add = 38f
        val filter = if (lighten) android.graphics.ColorMatrixColorFilter(
            floatArrayOf(
                1f, 0f, 0f, 0f, add,
                0f, 1f, 0f, 0f, add,
                0f, 0f, 1f, 0f, add,
                0f, 0f, 0f, 1f, 0f
            )
        ) else null
        for (i in 1..3) tiles[i]?.view?.background?.mutate()?.colorFilter = filter
    }

    fun chooseTile(i: Int) {
        val items = TileType.values().map { type ->
            MenuItemDef(type.label) { applyTile(i, type) }
        }
        showBigMenu(this, "Kachel wählen", items)
    }

    private fun applyTile(i: Int, type: TileType) {
        prefs.setSlot(i, type)
        bindSlot(i)
        settings?.refresh()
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

    /** Langer Tipp auf den Pfeil im Dock: gespeicherte Ziele, ein Tipp startet die Navigation sofort */
    fun showDestinations() {
        val list = prefs.destinations()
        val items = ArrayList<MenuItemDef>()
        for (x in list) items.add(MenuItemDef(if (x.name.isBlank()) x.address else x.name) { startNavigationTo(x) })
        items.add(MenuItemDef("Ziel hinzufügen", true) { addDestination() })
        items.add(MenuItemDef("Adressen aus Telefonbuch laden") { loadContactAddresses() })
        if (list.isNotEmpty()) items.add(MenuItemDef("Ziel löschen") { deleteDestination() })
        items.add(MenuItemDef("Navigations-App wählen") { chooseNavApp() })
        showBigMenu(this, "Ziele", items)
    }

    /** Einmal nach dem Update, nur wenn ein Handy gekoppelt ist. Neu eingerichtete bekommen gleich die neue App */
    private fun showCompanionNote() {
        if (prefs.companionNoteSeen || isFinishing) return
        if (prefs.phoneCode.isEmpty()) {
            prefs.companionNoteSeen = true
            return
        }
        showBigMenu(
            this, "Nachrichten-App aktualisieren",
            listOf(MenuItemDef("OK", accent = true) { prefs.companionNoteSeen = true }),
            message = tr("Bitte MiQu Nachrichten auf dem Handy aktualisieren. Nur mit der neuen Version lassen sich Adressen aus dem Telefonbuch laden. Danach am Handy den Benachrichtigungszugriff einmal aus- und wieder einschalten."),
            showClose = false
        )
    }

    /** Holt die Adressen vom Handy und speichert sie bei den Zielen. Eigene Ziele bleiben unverändert */
    private fun loadContactAddresses() {
        Toast.makeText(this, tr("Adressen werden geladen …"), Toast.LENGTH_SHORT).show()
        PhoneBridge.requestAddresses { list, error ->
            if (list == null) {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            } else if (list.isEmpty()) {
                Toast.makeText(this, tr("Keine Kontakte mit Adresse gefunden"), Toast.LENGTH_LONG).show()
            } else {
                val own = prefs.destinations().filterNot { it.contact }
                val loaded = list.map { Prefs.Destination(it.first, it.second, true) }
                    .sortedBy { it.name.lowercase() }
                prefs.setDestinations(own + loaded)
                if (!isFinishing) showDestinations()
            }
        }
    }

    private fun startNavigationTo(x: Prefs.Destination) {
        val pkg = prefs.navPackage ?: NavApps.default(this)
        val q = android.net.Uri.encode(x.address)
        val uri = if (pkg == "com.waze") "waze://?q=$q&navigate=yes" else "google.navigation:q=$q&mode=d"
        try {
            val i = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (pkg != null) i.setPackage(pkg)
            startActivity(i)
            // Kontaktnamen gehören nicht ins Protokoll
            Logger.log(this, "Ziel gestartet: " + if (x.contact) "(aus Telefonbuch)" else x.name)
        } catch (e: Exception) {
            Logger.log(this, "Ziel nicht gestartet (" + e.javaClass.simpleName + ")")
            Toast.makeText(this, tr("Navigation konnte nicht gestartet werden"), Toast.LENGTH_LONG).show()
        }
    }

    private fun addDestination() {
        val name = android.widget.EditText(this).apply {
            hint = tr("Name (z. B. Zuhause)")
            setSingleLine()
        }
        val addr = android.widget.EditText(this).apply {
            hint = tr("Adresse (z. B. Hauptstraße 1, Berlin)")
            setSingleLine()
        }
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        box.addView(name)
        box.addView(addr)
        android.app.AlertDialog.Builder(this)
            .setTitle(tr("Ziel hinzufügen"))
            .setView(box)
            .setPositiveButton(tr("Speichern")) { _, _ ->
                val a = addr.text.toString().trim()
                if (a.isNotEmpty()) {
                    val n = name.text.toString().trim().ifEmpty { a }
                    prefs.setDestinations(prefs.destinations() + Prefs.Destination(n, a))
                }
            }
            .setNegativeButton(tr("Abbrechen"), null)
            .show()
    }

    private fun deleteDestination() {
        val list = prefs.destinations()
        val items = list.map { x ->
            MenuItemDef(if (x.name.isBlank()) x.address else x.name) {
                prefs.setDestinations(prefs.destinations().filterNot { it.name == x.name && it.address == x.address })
            }
        }
        showBigMenu(this, "Ziel löschen", items)
    }

    fun chooseNavApp() {
        showAppPicker(this, "Navigations-App wählen") { app ->
            prefs.navPackage = app.pkg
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
        val shown = ArrayList<String>()
        for (pkg in prefs.favorites) {
            val icon = try {
                packageManager.getApplicationIcon(pkg)
            } catch (e: Exception) {
                continue
            }
            val size = dp(prefs.dockIcon)
            val gray = prefs.dockStyle == "gray"
            val iv: View = ImageView(this).apply {
                setImageDrawable(icon)
                setPadding(dp(6), dp(6), dp(6), dp(6))
                if (gray) colorFilter = grayFilter()
            }
            iv.setOnClickListener { launchApp(pkg) }
            val idx = shown.size
            shown.add(pkg)
            makeDraggable(iv, pkg, idx, shown)
            if (prefs.dockVertical) favBox.addView(iv, lp(dp(prefs.dockIcon), dp(prefs.dockIcon), 0f, 0, dp(6), 0, dp(6)))
            else favBox.addView(iv, lp(dp(prefs.dockIcon), dp(prefs.dockIcon), 0f, dp(6), 0, dp(6), 0))
        }
    }

    /**
     * Langer Tipp auf ein Dock-Symbol und dann ziehen verschiebt es, die anderen rücken zur Seite.
     * Langer Tipp ohne Ziehen fragt wie bisher, ob die App entfernt werden soll.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun makeDraggable(iv: View, pkg: String, idx: Int, shown: List<String>) {
        var dragging = false
        var downX = 0f
        val vert = prefs.dockVertical
        val slotW = (dp(prefs.dockIcon) + dp(12)).toFloat()
        fun targetFor(dx: Float): Int =
            (idx + (dx / slotW).roundToInt()).coerceIn(0, (favBox.childCount - 1).coerceAtLeast(0))
        iv.setOnLongClickListener {
            dragging = true
            iv.parent?.requestDisallowInterceptTouchEvent(true)
            iv.elevation = dp(8).toFloat()
            iv.animate().scaleX(1.15f).scaleY(1.15f).setDuration(120).start()
            true
        }
        iv.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = if (vert) ev.rawY else ev.rawX
                    false
                }
                MotionEvent.ACTION_MOVE -> if (dragging) {
                    val dx = (if (vert) ev.rawY else ev.rawX) - downX
                    if (vert) v.translationY = dx else v.translationX = dx
                    val target = targetFor(dx)
                    for (j in 0 until favBox.childCount) {
                        if (j == idx) continue
                        val t = when {
                            j in (idx + 1)..target -> -slotW
                            j in target until idx -> slotW
                            else -> 0f
                        }
                        val an = favBox.getChildAt(j).animate()
                        val moved = if (vert) an.translationY(t) else an.translationX(t)
                        moved.setDuration(120).start()
                    }
                    true
                } else false
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    dragging = false
                    val dx = (if (vert) ev.rawY else ev.rawX) - downX
                    val target = targetFor(dx)
                    if (ev.actionMasked == MotionEvent.ACTION_UP && target != idx) {
                        val order = shown.toMutableList()
                        order.removeAt(idx)
                        order.add(target, pkg)
                        prefs.favorites = order + (prefs.favorites - shown.toSet())
                        refreshFavorites()
                    } else {
                        for (j in 0 until favBox.childCount) {
                            val an = favBox.getChildAt(j).animate()
                            val moved = if (vert) an.translationY(0f) else an.translationX(0f)
                            moved.scaleX(1f).scaleY(1f).setDuration(120).start()
                        }
                        v.elevation = 0f
                        if (ev.actionMasked == MotionEvent.ACTION_UP && kotlin.math.abs(dx) < dp(10)) confirmRemove(pkg)
                    }
                    true
                } else false
                else -> false
            }
        }
    }

    /** Farbfilter, der ein Symbol in Graustufen darstellt. */
    private fun grayFilter() = android.graphics.ColorMatrixColorFilter(
        android.graphics.ColorMatrix().apply { setSaturation(0f) }
    )

    /** Apps aus der Autostart-Liste öffnen, einmal je Neustart des Geräts (ohne Root) */
    private fun runAutostartIfNeeded() {
        val list = prefs.autostart
        if (list.isEmpty()) return
        val boot = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
        // Ohne Startzähler: nur kurz nach dem Hochfahren (erste 3 Minuten) starten
        val fresh = if (boot >= 0) boot != prefs.autostartBoot else android.os.SystemClock.elapsedRealtime() < 3 * 60 * 1000
        if (!fresh) return
        if (boot >= 0) prefs.autostartBoot = boot
        prefs.pendingTries = 0
        runAutostart(list, false)
    }

    /** Wurde die App mitten im Autostart beendet, wird er nach dem Neustart nachgeholt */
    private fun resumeAutostartIfKilled() {
        if (prefs.autostart.isEmpty() || !AutostartState.interrupted(this)) return
        prefs.pendingTries = prefs.pendingTries + 1
        Logger.log(this, "Autostart: nach Neustart der App fortgesetzt (Versuch " + prefs.pendingTries + ")")
        runAutostart(prefs.autostart, false)
    }

    /** Nutzungszugriff erlaubt? Dann erkennt der Launcher genau, wann eine App vorn ist */
    fun hasUsageAccess(): Boolean = try {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        ops.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) == android.app.AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) { false }

    @Suppress("DEPRECATION")
    private fun isInFront(pkg: String, since: Long): Boolean {
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val ev = usm.queryEvents(since, System.currentTimeMillis())
            val e = android.app.usage.UsageEvents.Event()
            var front = false
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.packageName == pkg) {
                    if (e.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) front = true
                    else if (e.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_BACKGROUND) front = false
                }
            }
            front
        } catch (e: Exception) { false }
    }

    /** Wartet, bis die App vorn ist (mit Nutzungszugriff genau, sonst feste Zeit), dann weiter */
    private fun waitUntilFront(pkg: String, since: Long, done: () -> Unit) {
        val exact = hasUsageAccess()
        val limit = since + (if (exact) 15000L else 6000L)
        fun poll() {
            val now = System.currentTimeMillis()
            if (exact && isInFront(pkg, since - 1000L)) {
                Logger.log(this, "Autostart: $pkg ist vorn")
                handler.postDelayed({ done() }, 1500L)
            } else if (now >= limit) {
                Logger.log(this, "Autostart: $pkg weiter nach " + (if (exact) "Zeitgrenze" else "fester Wartezeit"))
                done()
            } else handler.postDelayed({ poll() }, 400L)
        }
        handler.postDelayed({ poll() }, 600L)
    }

    /** Autostart-Apps nacheinander öffnen: jede erst, wenn ihre Startzeit erreicht und die vorige vollständig gestartet ist */
    fun runAutostart(list: List<String>, manual: Boolean) {
        lastAutostart = android.os.SystemClock.elapsedRealtime()
        if (!manual) AutostartState.begin(this)
        // Ein neuer Lauf löst den alten ab, sonst öffnen nach erneutem Schlaf beide die Apps
        val run = ++autostartRun
        Logger.log(this, "Autostart: " + list.size + " App(s)" + (if (manual) " (manuell)" else "") + (if (hasUsageAccess()) ", genaues Warten" else ", feste Wartezeit"))
        val t0 = android.os.SystemClock.elapsedRealtime()
        val base = if (manual) 300L else 3000L
        val queue = java.util.ArrayDeque(list.sortedBy { prefs.autostartDelay(it) })
        fun finish() {
            if (run != autostartRun) return
            if (!manual) AutostartState.end(this)
            if (!prefs.autostartReturn) return
            // Zum Schluss wieder den Launcher zeigen, die Apps laufen im Hintergrund weiter
            handler.postDelayed({
                if (run != autostartRun) return@postDelayed
                Logger.log(this, "Autostart: zurück zum Launcher")
                try {
                    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                } catch (e: Exception) {
                    Logger.log(this, "Autostart: Rückkehr nicht möglich (" + e.javaClass.simpleName + ")")
                }
                // Kam der Launcher nicht nach vorn, noch einmal über den Home-Weg versuchen
                handler.postDelayed({
                    if (!NavInfo.homeVisible) {
                        Logger.log(this, "Autostart: Launcher nicht vorn, zweiter Versuch")
                        try {
                            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: Exception) {
                            Logger.log(this, "Autostart: zweiter Versuch fehlgeschlagen (" + e.javaClass.simpleName + ")")
                        }
                    }
                }, 2500L)
            }, 3000L)
        }
        fun next() {
            val entry = queue.pollFirst()
            if (entry == null) { finish(); return }
            val at = t0 + base + prefs.autostartDelay(entry) * 1000L
            val wait = maxOf(0L, at - android.os.SystemClock.elapsedRealtime())
            handler.postDelayed({
                if (run != autostartRun) return@postDelayed
                try {
                    val isLast = entry == LAST_PLAYED
                    val pkg = if (isLast) prefs.lastPlayed else entry
                    if (pkg.isEmpty()) {
                        Logger.log(this, "Autostart: noch keine zuletzt gespielte App bekannt")
                        next(); return@postDelayed
                    }
                    if (isPlayingNow(pkg)) {
                        Logger.log(this, "Autostart: $pkg übersprungen, Wiedergabe läuft schon")
                        next(); return@postDelayed
                    }
                    val intent = packageManager.getLaunchIntentForPackage(pkg)
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        val since = System.currentTimeMillis()
                        startActivity(intent)
                        Logger.log(this, "Autostart: $pkg geöffnet" + (if (isLast) " (zuletzt gespielt)" else ""))
                        if (isLast && prefs.autostartResume) resumePlayback(pkg)
                        waitUntilFront(pkg, since) { next() }
                    } else {
                        Logger.log(this, "Autostart: $pkg nicht installiert")
                        next()
                    }
                } catch (e: Exception) {
                    Logger.log(this, "Autostart: $entry nicht gestartet (" + e.javaClass.simpleName + ")")
                    next()
                }
            }, wait)
        }
        next()
    }

    /** Wiedergabe der gestarteten App fortsetzen: wartet bis zu 20 Sekunden auf ihre Medien-Sitzung, dann "Play" */
    private fun resumePlayback(pkg: String) {
        var tries = 0
        val step = object : Runnable {
            override fun run() {
                tries++
                try {
                    val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager
                    val c = msm.getActiveSessions(ComponentName(this@MainActivity, MediaListener::class.java))
                        .firstOrNull { it.packageName == pkg }
                    if (c != null) {
                        if (c.playbackState?.state != android.media.session.PlaybackState.STATE_PLAYING) {
                            c.transportControls.play()
                            Logger.log(this@MainActivity, "Autostart: Wiedergabe fortgesetzt ($pkg)")
                        }
                        return
                    }
                } catch (e: Exception) {
                    Logger.log(this@MainActivity, "Autostart: Wiedergabe nicht fortsetzbar (" + e.javaClass.simpleName + ")")
                    return
                }
                if (tries < 13) handler.postDelayed(this, 1500L)
                else Logger.log(this@MainActivity, "Autostart: $pkg meldet keine Medien-Sitzung, Wiedergabe nicht fortgesetzt")
            }
        }
        handler.postDelayed(step, 2500L)
    }

    /** Spielt die App gerade Musik oder Radio? (über die Medien-Sitzungen, braucht den Benachrichtigungszugriff) */
    private fun isPlayingNow(pkg: String): Boolean {
        return try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as android.media.session.MediaSessionManager
            msm.getActiveSessions(ComponentName(this, MediaListener::class.java)).any {
                it.packageName == pkg && (it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING ||
                    it.playbackState?.state == android.media.session.PlaybackState.STATE_BUFFERING)
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Mindestdauer des Schlafs, ab der nach dem Aufwachen der Autostart läuft */
    private val WAKE_MIN_MS = 5000L

    private val LAST_PLAYED = SettingsPage.AUTOSTART_LAST
    private var screenOffAt = 0L
    private var lastSleepMs = -1L

    /** Zeit, die das Gerät im Tiefschlaf verbracht hat (Laufzeit ohne und mit Schlaf) */
    private fun sleepMs() = android.os.SystemClock.elapsedRealtime() - android.os.SystemClock.uptimeMillis()

    /** Aufwachen aus dem Schlafmodus: Autostart erneut ausführen, wenn gewünscht */
    private fun onWake(why: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        lastSleepMs = sleepMs()
        saveSleepMark()
        screenOffAt = 0L
        if (!prefs.autostartWake || prefs.autostart.isEmpty() || !prefs.setupDone) {
            Logger.log(this, "Aufgewacht ($why), Autostart nach Schlaf ist aus oder die Liste leer")
            return
        }
        if (now - lastAutostart < 15000L) return
        Logger.log(this, "Autostart nach Schlafmodus ($why)")
        prefs.pendingTries = 0
        runAutostart(prefs.autostart, false)
    }

    private val wakeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            when (i?.action) {
                Intent.ACTION_SCREEN_OFF -> screenOffAt = android.os.SystemClock.elapsedRealtime()
                Intent.ACTION_SCREEN_ON -> {
                    val off = screenOffAt
                    screenOffAt = 0L
                    if (off > 0 && android.os.SystemClock.elapsedRealtime() - off > WAKE_MIN_MS) onWake("Bildschirm an")
                }
            }
        }
    }

    private fun launchApp(pkg: String) {
        // Das FM-Radio meldet keine Wiedergabe: Media-Kachel zeigt dann das feste Radio-Logo
        if (pkg == MediaTile.RADIO_PKG) prefs.radioOpenedAt = System.currentTimeMillis()
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) startActivity(intent)
    }

    private fun addFavorite(after: (() -> Unit)? = null) {
        showAppPicker(this, "Favorit hinzufügen") { app ->
            val list = prefs.favorites.toMutableList()
            if (!list.contains(app.pkg)) {
                list.add(app.pkg)
                prefs.favorites = list
                refreshFavorites()
            }
            after?.invoke()
        }
    }

    private fun confirmRemove(pkg: String, after: (() -> Unit)? = null) {
        showBigMenu(
            this, "Aus dem Dock entfernen?",
            listOf(
                MenuItemDef("Entfernen", accent = true) {
                    prefs.favorites = prefs.favorites.filter { it != pkg }
                    refreshFavorites()
                    after?.invoke()
                },
                MenuItemDef("Abbrechen") {}
            ),
            showClose = false
        )
    }

    /** Koppelcode der Handy-App eingeben (Nachrichten vom Handy per WLAN-Hotspot). */
    fun choosePhone() {
        val input = android.widget.EditText(this).apply {
            setText(prefs.phoneCode)
            hint = tr("Code aus der Handy-App")
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine()
        }
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        box.addView(
            android.widget.TextView(this).apply {
                text = tr("Die Handy-App „MiQu Nachrichten“ zeigt einen Code. Die HU muss mit dem Handy per Bluetooth gekoppelt sein oder im Hotspot des Handys hängen.")
            }
        )
        box.addView(input)
        android.app.AlertDialog.Builder(this)
            .setTitle(tr("Handy für Nachrichten"))
            .setView(box)
            .setPositiveButton(tr("Speichern")) { _, _ ->
                prefs.phoneCode = Crypt.normalize(input.text.toString())
                PhoneBridge.restart()
                refreshBell()
                settings?.refresh()
                wizard?.refresh()
            }
            .setNeutralButton(tr("Aus")) { _, _ ->
                prefs.phoneCode = ""
                PhoneBridge.restart()
                refreshBell()
                settings?.refresh()
                wizard?.refresh()
            }
            .setNegativeButton(tr("Abbrechen"), null)
            .show()
    }

    private val HIDDEN_ENTRY = "de.miqu.launcher.hidden-entry"

    /** Letztes Symbol im Raster: öffnet die Liste der versteckten Apps (nur wenn es welche gibt). */
    private fun hiddenEntry(): AppEntry? {
        if (prefs.hidden.isEmpty()) return null
        val ic = android.graphics.drawable.LayerDrawable(
            arrayOf(
                android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Colors.WHITE_20)
                },
                android.graphics.drawable.InsetDrawable(getDrawable(R.drawable.ic_hidden), dp(18))
            )
        )
        return AppEntry(tr("Versteckte Apps"), HIDDEN_ENTRY, ic)
    }

    fun showAllApps() {
        val list = loadApps(this) + listOfNotNull(hiddenEntry())
        showAppPicker(this, "Alle Apps", list, onLongPress = { app ->
            if (app.pkg == HIDDEN_ENTRY) showHiddenLaunch() else showAppMenu(app)
        }) { app ->
            if (app.pkg == HIDDEN_ENTRY) showHiddenLaunch() else launchApp(app.pkg)
        }
    }

    /** Versteckte Apps: Tippen startet die App, langer Tipp blendet sie wieder ein. */
    fun showHiddenLaunch() {
        val hiddenApps = loadApps(this, true).filter { it.pkg in prefs.hidden }
        if (hiddenApps.isEmpty()) {
            showAllApps()
            return
        }
        showAppPicker(this, "Versteckte Apps", hiddenApps, onLongPress = { app ->
            showBigMenu(
                this, app.label,
                listOf(
                    MenuItemDef("Wieder einblenden", accent = true) {
                        prefs.hidden = prefs.hidden - app.pkg
                        settings?.refresh()
                        Toast.makeText(this, tr("%s wird wieder angezeigt").format(app.label), Toast.LENGTH_SHORT).show()
                        showAllApps()
                    },
                    MenuItemDef("App-Info öffnen") { openAppInfo(app.pkg) },
                    MenuItemDef("Zurück") { showHiddenLaunch() }
                ),
                showClose = false
            )
        }) { app ->
            launchApp(app.pkg)
        }
    }

    /** Langer Tipp auf eine App in der Übersicht: App-Info oder verstecken. */
    /** Nur Apps, die der Nutzer selbst installiert hat (oder deren Update), lassen sich deinstallieren. */
    private fun canUninstall(pkg: String): Boolean {
        if (pkg == packageName) return false
        return try {
            val f = packageManager.getApplicationInfo(pkg, 0).flags
            (f and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0 ||
                (f and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (e: Exception) {
            false
        }
    }

    private fun uninstallApp(app: AppEntry) {
        try {
            startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Toast.makeText(this, tr("Deinstallieren nicht möglich"), Toast.LENGTH_LONG).show()
        }
    }

    private fun showAppMenu(app: AppEntry) {
        val items = mutableListOf(
                MenuItemDef("App-Info öffnen", accent = true) { openAppInfo(app.pkg) },
                MenuItemDef("Aus der Übersicht verstecken") {
                    prefs.hidden = prefs.hidden + app.pkg
                    settings?.refresh()
                    Toast.makeText(this, tr("%s versteckt").format(app.label), Toast.LENGTH_SHORT).show()
                    showAllApps()
                },
                MenuItemDef("Zurück zur Übersicht") { showAllApps() }
        )
        val auto = app.pkg in prefs.autostart
        items.add(1, MenuItemDef(if (auto) "Autostart entfernen" else "Autostart App") {
            if (!auto) {
                // Neue App startet 3 Sekunden nach der zuletzt eingetragenen
                val last = prefs.autostart.maxOfOrNull { prefs.autostartDelay(it) }
                prefs.setAutostartDelay(app.pkg, if (last == null) 0 else last + 3)
            }
            prefs.autostart = if (auto) prefs.autostart - app.pkg else prefs.autostart + app.pkg
            settings?.refresh()
            Toast.makeText(
                this,
                tr(if (auto) "%s startet nicht mehr automatisch" else "%s startet jetzt automatisch nach dem Einschalten").format(app.label),
                Toast.LENGTH_LONG
            ).show()
            showAllApps()
        })
        if (canUninstall(app.pkg)) {
            // Vor "Zurück zur Übersicht" einfügen
            items.add(items.size - 1, MenuItemDef("App deinstallieren") { uninstallApp(app) })
        }
        showBigMenu(this, app.label, items, showClose = false)
    }

    /** Autostart-Einstellungen öffnen */
    fun showAutostartApps() {
        showSettings(SettingsPage.PAGE_AUTOSTART)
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
        if (requestCode == REQ_REPLY) {
            val t = if (resultCode == RESULT_OK) {
                data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            } else null
            val cb = replyCallback
            replyCallback = null
            Logger.log(
                this,
                "Antwort: Spracheingabe zurück, Ergebnis=" + (if (resultCode == RESULT_OK) "ok" else "abgebrochen/Fehler ($resultCode)") +
                    ", Text=" + (if (t.isNullOrBlank()) "leer" else "${t.length} Zeichen") +
                    (if (cb == null) ", ABER Rückruf fehlt (Launcher wurde zwischendurch neu gestartet)" else "")
            )
            cb?.invoke(t?.trim()?.takeIf { it.isNotEmpty() })
            return
        }
        if (requestCode == REQ_SPEECH) {
            onSpeechResult(resultCode, data)
            return
        }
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
            val y = s.scroll
            s.close()
            showSettings(p, y)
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
        val sizes = listOf(48 to "Klein", 64 to "Mittel", 72 to "Mittel-groß", 80 to "Groß", 96 to "Sehr groß")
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

    /** Symbol und Farbe der eigenen Position in der Karte wählen, mit Vorschau. */
    fun choosePuck() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val shapeTiles = ArrayList<Pair<String, LinearLayout>>()
        val previews = ArrayList<View>()
        val colorDots = ArrayList<Pair<Int, View>>()
        fun selBg(on: Boolean) =
            roundedBg(if (on) ((Colors.TEAL and 0x00FFFFFF) or 0x66000000) else Colors.CARD, dp(16).toFloat())
        fun refreshSel() {
            for ((k, t) in shapeTiles) t.background = selBg(k == prefs.puckStyle)
            for ((c, v) in colorDots) v.background = roundedBg(c, dp(24).toFloat()).also {
                if (c == prefs.puckColor) it.setStroke(dp(4), Colors.TEAL) else it.setStroke(dp(1), 0x66FFFFFF)
            }
            for (v in previews) v.invalidate()
        }
        box.addView(label(tr("Form"), 18f, Colors.TEXT, true).apply { setPadding(dp(4), 0, 0, dp(8)) })
        val perRow = 3
        var rowLayout: LinearLayout? = null
        for ((i, st) in PuckArt.STYLES.withIndex()) {
            if (i % perRow == 0) {
                rowLayout = LinearLayout(this)
                rowLayout.orientation = LinearLayout.HORIZONTAL
                box.addView(rowLayout, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
            }
            val tile = LinearLayout(this)
            tile.orientation = LinearLayout.VERTICAL
            tile.gravity = Gravity.CENTER_HORIZONTAL
            tile.setPadding(dp(6), dp(8), dp(6), dp(8))
            tile.isClickable = true
            val pv = object : View(this) {
                override fun onDraw(canvas: android.graphics.Canvas) {
                    PuckArt.draw(canvas, width / 2f, height / 2f, minOf(width, height).toFloat(), st.first, prefs.puckColor)
                }
            }
            val pvBox = FrameLayout(this)
            pvBox.background = roundedBg(0xFF3A4654.toInt(), dp(12).toFloat())
            pvBox.addView(pv, FrameLayout.LayoutParams(MATCH, MATCH))
            previews.add(pv)
            tile.addView(pvBox, LinearLayout.LayoutParams(MATCH, dp(84)))
            val name = label(tr(st.second), 14f, Colors.TEXT)
            name.gravity = Gravity.CENTER
            name.setPadding(0, dp(6), 0, 0)
            tile.addView(name, LinearLayout.LayoutParams(MATCH, WRAP))
            tile.setOnClickListener {
                prefs.puckStyle = st.first
                refreshSel()
                applyBackground()
            }
            shapeTiles.add(st.first to tile)
            rowLayout!!.addView(tile, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        box.addView(label(tr("Farbe"), 18f, Colors.TEXT, true).apply { setPadding(dp(4), dp(12), 0, dp(8)) })
        val colorRow = LinearLayout(this)
        colorRow.orientation = LinearLayout.HORIZONTAL
        colorRow.gravity = Gravity.CENTER
        for (c in PuckArt.COLORS) {
            val dot = View(this)
            dot.isClickable = true
            dot.setOnClickListener {
                prefs.puckColor = c
                refreshSel()
                applyBackground()
            }
            colorDots.add(c to dot)
            colorRow.addView(dot, LinearLayout.LayoutParams(dp(44), dp(44)).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        box.addView(colorRow, LinearLayout.LayoutParams(MATCH, WRAP))
        refreshSel()
        val scroll = ScrollView(this)
        scroll.addView(box)
        styledDialog(this, "Standort-Symbol", scroll, 640)
    }

    fun refreshSettings() {
        settings?.refresh()
    }

    /** Einmaliger Hinweis nach der Installation, danach geht es mit der Einrichtung weiter. */
    private fun showSafetyHint(next: () -> Unit) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val msg = label(SAFETY_HINT, 20f, Colors.TEXT)
        msg.setPadding(dp(8), 0, dp(8), dp(8))
        box.addView(msg)
        lateinit var dlg: android.app.Dialog
        box.addView(
            bigButton(this, "Verstanden") { dlg.dismiss() },
            LinearLayout.LayoutParams(MATCH, dp(64)).apply { topMargin = dp(16) }
        )
        dlg = styledDialog(this, "Sicherheitshinweis", box, 560, showClose = false)
        dlg.setCancelable(false)
        dlg.setOnDismissListener {
            prefs.safetyHintShown = true
            next()
        }
    }

    fun showSetup() {
        val w = SetupWizard(this)
        wizard = w
        w.show()
    }

    // ------------------------------------------------------------ Einstellungen

    fun showSettings(startPage: Int = -1, startScroll: Int = 0) {
        val page = SettingsPage(this, startPage, startScroll)
        settings = page
        page.show()
    }

    // ------------------------------------------------------------ Protokoll

    private fun yesNo(v: Boolean): String = if (v) "ja" else "nein"

    private fun buildReport(): String {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            "?"
        }
        val dm = resources.displayMetrics
        val navPkg = prefs.navPackage ?: NavApps.default(this)
        val sb = StringBuilder()
        sb.append("MiQu Car Launcher $version, Protokoll\n")
        sb.append("Kennung: ${Origin.ID} ${Origin.TAG} ${Origin.BUILD_SIGN}\n")
        sb.append("Gerät: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})\n")
        sb.append("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.DISPLAY}\n")
        sb.append("Anzeige: ${dm.widthPixels}x${dm.heightPixels}, ${dm.densityDpi} dpi\n")
        sb.append("Navi-App: ${navPkg ?: "keine"}\n")
        sb.append("Maps installiert: ${yesNo(packageManager.getLaunchIntentForPackage("com.google.android.apps.maps") != null)}, ")
        sb.append("Waze installiert: ${yesNo(packageManager.getLaunchIntentForPackage("com.waze") != null)}\n")
        sb.append("Musik-App: ${prefs.mediaPackage ?: "keine"}\n")
        sb.append("Kacheln: ")
        for (i in 0 until Prefs.SLOT_COUNT) sb.append(prefs.slot(i).id).append(if (i < Prefs.SLOT_COUNT - 1) ", " else "\n")
        sb.append("Standort-Recht: ${yesNo(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)}\n")
        sb.append("Benachrichtigungszugriff: ${yesNo(NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName))}\n")
        sb.append("\n--- Ereignisse ---\n")
        sb.append(Logger.read(this).takeLast(20000))
        return sb.toString()
    }

    fun copyLog() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("MiQu Car Launcher Protokoll", buildReport()))
        Toast.makeText(this, tr("Protokoll kopiert"), Toast.LENGTH_SHORT).show()
    }

    /** Adresse des Entwicklers für Protokolle */
    private val DEV_MAIL = "miqudev84@gmail.com"

    /** Schreibt das Protokoll als Textdatei und gibt die Freigabe-Adresse zurück. */
    private fun logFileUri(): android.net.Uri {
        val dir = java.io.File(cacheDir, "protokoll")
        dir.mkdirs()
        val file = java.io.File(dir, "MiQu_Launcher_Protokoll.txt")
        file.writeText(buildReport())
        return androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
    }

    /** Protokoll teilen: direkt per E-Mail an den Entwickler oder über die normale Teilen-Auswahl. */
    fun shareLog() {
        showBigMenu(
            this, "Protokoll teilen",
            listOf(
                MenuItemDef(tr("Per E-Mail an den Entwickler"), accent = true) { mailLog() },
                MenuItemDef(tr("Anders teilen")) { shareLogOther() }
            ),
            message = tr("Das Protokoll geht an miqudev84@gmail.com. Hat das Gerät kein Mail-Programm, wähle „Anders teilen“, speichere die Datei und schicke sie von einem anderen Gerät an diese Adresse.")
        )
    }

    /** Öffnet das E-Mail-Programm mit Empfänger, Betreff und dem Protokoll als Anhang. */
    private fun mailLog() {
        try {
            val uri = logFileUri()
            val mail = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
            mail.putExtra(Intent.EXTRA_EMAIL, arrayOf(DEV_MAIL))
            mail.putExtra(Intent.EXTRA_SUBJECT, "MiQu Car Launcher Protokoll")
            mail.putExtra(Intent.EXTRA_TEXT, "Protokoll im Anhang.\n\nWas ist passiert (bitte kurz beschreiben):\n")
            mail.putExtra(Intent.EXTRA_STREAM, uri)
            mail.clipData = ClipData.newRawUri("Protokoll", uri)
            mail.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(mail)
        } catch (e: Exception) {
            // Kein E-Mail-Programm auf dem Gerät: normale Teilen-Auswahl
            Toast.makeText(this, tr("Kein E-Mail-Programm gefunden"), Toast.LENGTH_LONG).show()
            shareLogOther()
        }
    }

    /** Protokoll als Textdatei teilen (statt nur den Text zu senden). */
    private fun shareLogOther() {
        try {
            val uri = logFileUri()
            val send = Intent(Intent.ACTION_SEND)
            send.type = "text/plain"
            send.putExtra(Intent.EXTRA_SUBJECT, "MiQu Car Launcher Protokoll")
            send.putExtra(Intent.EXTRA_STREAM, uri)
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
        ).plus(
            if (android.os.Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyList()
        ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1)
    }
}
