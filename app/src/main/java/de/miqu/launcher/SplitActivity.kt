package de.miqu.launcher

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

/** Rechte Hälfte im geteilten Bildschirm: Dock und Kacheln neben Google Maps (links). */
class SplitActivity : Activity() {
    companion object {
        @Volatile
        var alive = false
    }

    private val tiles = ArrayList<Tile>()
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        I18n.lang = I18n.resolve(prefs.language)
        UiScale.setUser(prefs.uiSize)
        UiScale.update(this)
        Colors.apply(MainActivity.instance?.isLightNow() ?: false)
        alive = true
        setContentView(build())
    }

    override fun onStart() {
        super.onStart()
        for (t in tiles) { try { t.onStart() } catch (e: Exception) { } }
    }

    override fun onStop() {
        for (t in tiles) { try { t.onStop() } catch (e: Exception) { } }
        super.onStop()
    }

    override fun onDestroy() {
        alive = false
        for (t in tiles) { try { t.onDestroy() } catch (e: Exception) { } }
        tiles.clear()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // bleibt stehen
    }

    private fun holder(t: Tile): FrameLayout {
        tiles.add(t)
        val h = FrameLayout(this)
        h.addView(t.view, FrameLayout.LayoutParams(MATCH, MATCH))
        h.addOnLayoutChangeListener { _, l, tp, r, b, _, _, _, _ -> t.onResized(r - l, b - tp) }
        h.setOnClickListener { t.onTap() }
        return h
    }

    private fun button(res: Int, size: Int, onClick: () -> Unit): ImageButton =
        ImageButton(this).apply {
            setImageResource(res)
            setColorFilter(Colors.TEXT)
            background = roundedBg(Colors.WHITE_20, dp(28).toFloat())
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = (size * 0.2f).toInt()
            setPadding(pad, pad, pad, pad)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(size, size)
        }

    private fun build(): View {
        val m = dp(12)
        val root = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btn = (dp(prefs.dockIcon) * 0.88f).toInt()
        val gap = dp(8)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = roundedBg((Colors.DOCK_T and 0x00FFFFFF) or ((prefs.dockOpacity * 255 / 100) shl 24), dp(32).toFloat())
            setPadding(dp(6), dp(10), dp(6), dp(10))
        }
        bar.addView(button(R.drawable.ic_apps, btn) { MainActivity.instance?.runFromMap("apps") })
        bar.addView(View(this), LinearLayout.LayoutParams(1, gap))
        bar.addView(button(R.drawable.ic_phone, btn) { MainActivity.instance?.openPhone() })
        bar.addView(View(this), LinearLayout.LayoutParams(1, gap))
        val favs = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val icon = dp(prefs.dockIcon)
        for (pkg in prefs.favorites) {
            val d = try { packageManager.getApplicationIcon(pkg) } catch (e: Exception) { continue }
            val iv = ImageView(this).apply {
                setImageDrawable(d)
                setPadding(dp(6), dp(6), dp(6), dp(6))
                setOnClickListener {
                    packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
                }
            }
            favs.addView(iv, LinearLayout.LayoutParams(icon, icon).apply { topMargin = dp(4); bottomMargin = dp(4) })
        }
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        scroll.addView(favs, FrameLayout.LayoutParams(MATCH, WRAP))
        bar.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        bar.addView(View(this), LinearLayout.LayoutParams(1, gap))
        bar.addView(button(R.drawable.ic_gear, btn) { MainActivity.instance?.runFromMap("settings") })
        root.addView(bar, LinearLayout.LayoutParams(dp(prefs.dockIcon) + dp(20), MATCH).apply { setMargins(m, m, 0, m) })

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        top.addView(holder(StatusTile(this) { }), LinearLayout.LayoutParams(0, MATCH, 1f).apply { rightMargin = m / 2 })
        top.addView(holder(ClockWeatherTile(this)), LinearLayout.LayoutParams(0, MATCH, 1f).apply { leftMargin = m / 2 })
        col.addView(top, LinearLayout.LayoutParams(MATCH, 0, 0.42f).apply { bottomMargin = m })
        col.addView(holder(MediaTile(this)), LinearLayout.LayoutParams(MATCH, 0, 0.58f))
        root.addView(col, LinearLayout.LayoutParams(0, MATCH, 1f).apply { setMargins(m, m, m, m) })

        val frame = FrameLayout(this)
        frame.addView(Backgrounds.createView(this, prefs), FrameLayout.LayoutParams(MATCH, MATCH))
        frame.addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        return frame
    }
}
