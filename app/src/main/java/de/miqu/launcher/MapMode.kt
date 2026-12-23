package de.miqu.launcher

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * Google-Maps-Modus: Maps läuft als normale Vollbild-App, der Launcher legt Dock (links) und eine
 * Kachel-Spalte (rechts) als Überlagerung darüber. Außerhalb dieser Flächen gehen Berührungen an Maps.
 * Vorne ist Maps: Dock und Spalte sichtbar. Vorne ist eine andere App: nur ein kleiner Rückkehr-Knopf.
 */
class MapMode(private val a: MainActivity) {
    private val wm = a.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var active = false
    private var state = 0 // 0 = nichts, 1 = Dock und Spalte, 2 = nur Knopf
    private var dock: View? = null
    private var column: LinearLayout? = null
    private var mini: View? = null
    private val tiles = ArrayList<Tile>()
    private var tilesRunning = false

    private val poll = object : Runnable {
        override fun run() {
            tick()
            if (active) handler.postDelayed(this, 1500L)
        }
    }

    fun start() {
        if (active) return
        active = true
        setState(2)
        handler.post(poll)
    }

    fun stop() {
        if (!active) return
        active = false
        handler.removeCallbacks(poll)
        setState(0)
        for (t in tiles) {
            try { t.onDestroy() } catch (e: Exception) { }
        }
        tiles.clear()
        column = null
    }

    /** Dock und Kacheln neu aufbauen (z. B. nach geänderten Favoriten) */
    fun refresh() {
        if (!active) return
        val s = state
        setState(0)
        setState(s)
    }

    private fun tick() {
        val pkg = foreground() ?: return
        val nav = a.prefs.navPackage ?: NavApps.default(a)
        setState(if (pkg == nav) 1 else 2)
    }

    @Suppress("DEPRECATION")
    private fun foreground(): String? = try {
        val usm = a.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val ev = usm.queryEvents(now - 10 * 60 * 1000L, now)
        val e = UsageEvents.Event()
        var cur: String? = null
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) cur = e.packageName
            else if (e.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND && e.packageName == cur) cur = null
        }
        cur
    } catch (e: Exception) { null }

    private fun params(w: Int, h: Int, gravity: Int, x: Int, y: Int): WindowManager.LayoutParams {
        val lp = WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = gravity
        lp.x = x
        lp.y = y
        return lp
    }

    private fun remove(v: View?) {
        if (v == null) return
        try { if (v.parent != null) wm.removeView(v) } catch (e: Exception) { }
    }

    private fun setState(s: Int) {
        if (s == state) return
        remove(dock); remove(column); remove(mini)
        dock = null
        if (tilesRunning && s != 1) {
            tilesRunning = false
            for (t in tiles) { try { t.onStop() } catch (e: Exception) { } }
        }
        state = s
        val dm = a.resources.displayMetrics
        val m = a.dp(12)
        try {
            if (s == 1) {
                val d = buildDock()
                dock = d
                val dockW = a.dp(a.prefs.dockIcon) + a.dp(20)
                val right = a.prefs.mapDockSide == "right"
                wm.addView(d, params(dockW, dm.heightPixels - 2 * m, Gravity.TOP or (if (right) Gravity.END else Gravity.START), m, m))
                val c = column ?: buildColumn().also { column = it }
                val gapTop = dm.heightPixels * a.prefs.mapTopGap / 100
                // Rechtes Dock: die Spalte rückt links daneben
                wm.addView(c, params((dm.widthPixels * a.prefs.mapColWidth / 100f).toInt(), dm.heightPixels - 2 * m - gapTop,
                    Gravity.TOP or Gravity.END, if (right) 2 * m + dockW else m, m + gapTop))
                if (!tilesRunning) {
                    tilesRunning = true
                    for (t in tiles) { try { t.onStart() } catch (e: Exception) { } }
                }
            } else if (s == 2) {
                val b = mini ?: buildMini().also { mini = it }
                wm.addView(b, params(a.dp(60), a.dp(60), Gravity.BOTTOM or Gravity.START, m, m))
            }
            if (s != 0) Dimmer.raise(a)
        } catch (e: Exception) {
            Logger.log(a, "Maps-Modus: Fenster nicht angezeigt (" + e.javaClass.simpleName + ")")
        }
    }

    private fun button(res: Int, size: Int, onClick: () -> Unit): ImageButton =
        ImageButton(a).apply {
            setImageResource(res)
            setColorFilter(Colors.TEXT)
            background = roundedBg(Colors.WHITE_20, a.dp(28).toFloat())
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = (size * 0.2f).toInt()
            setPadding(pad, pad, pad, pad)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(size, size)
        }

    private fun buildMini(): View {
        val size = a.dp(60)
        val b = button(R.drawable.ic_navigate, size) { a.openMaps() }
        b.background = roundedBg((Colors.DOCK_T and 0x00FFFFFF) or 0xE6000000.toInt(), a.dp(30).toFloat())
        return b
    }

    private fun buildDock(): View {
        val btn = (a.dp(a.prefs.dockIcon) * 0.88f).toInt()
        val gap = a.dp(8)
        val bar = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = roundedBg((Colors.DOCK_T and 0x00FFFFFF) or ((a.prefs.dockOpacity * 255 / 100) shl 24), a.dp(32).toFloat())
            setPadding(a.dp(6), a.dp(10), a.dp(6), a.dp(10))
        }
        bar.addView(button(R.drawable.ic_apps, btn) { a.runFromMap("apps") })
        bar.addView(View(a), LinearLayout.LayoutParams(1, gap))
        bar.addView(button(R.drawable.ic_phone, btn) { a.openPhone() })
        bar.addView(View(a), LinearLayout.LayoutParams(1, gap))
        // Favoriten direkt im Dock
        val favs = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val icon = a.dp(a.prefs.dockIcon)
        for (pkg in a.prefs.favorites) {
            val d = try { a.packageManager.getApplicationIcon(pkg) } catch (e: Exception) { continue }
            val iv = ImageView(a).apply {
                setImageDrawable(d)
                setPadding(a.dp(6), a.dp(6), a.dp(6), a.dp(6))
                setOnClickListener { a.launchApp(pkg) }
            }
            favs.addView(iv, LinearLayout.LayoutParams(icon, icon).apply { topMargin = a.dp(4); bottomMargin = a.dp(4) })
        }
        val scroll = ScrollView(a).apply { isVerticalScrollBarEnabled = false }
        scroll.addView(favs, FrameLayout.LayoutParams(MATCH, WRAP))
        bar.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        bar.addView(View(a), LinearLayout.LayoutParams(1, gap))
        bar.addView(button(R.drawable.ic_gear, btn) { a.runFromMap("settings") })
        return bar
    }

    private fun holder(t: Tile): FrameLayout {
        tiles.add(t)
        val h = FrameLayout(a)
        h.addView(t.view, FrameLayout.LayoutParams(MATCH, MATCH))
        h.addOnLayoutChangeListener { _, l, tp, r, b, _, _, _, _ -> t.onResized(r - l, b - tp) }
        h.setOnClickListener { t.onTap() }
        return h
    }

    /** Rechte Spalte: oben Status und Uhr mit Wetter nebeneinander, darunter die Medien-Kachel */
    private fun buildColumn(): LinearLayout {
        val m = a.dp(12)
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        top.addView(holder(StatusTile(a) { }), LinearLayout.LayoutParams(0, MATCH, 1f).apply { rightMargin = m / 2 })
        top.addView(holder(ClockWeatherTile(a)), LinearLayout.LayoutParams(0, MATCH, 1f).apply { leftMargin = m / 2 })
        col.addView(top, LinearLayout.LayoutParams(MATCH, 0, 0.42f).apply { bottomMargin = m })
        col.addView(holder(MediaTile(a)), LinearLayout.LayoutParams(MATCH, 0, 0.58f))
        return col
    }
}
