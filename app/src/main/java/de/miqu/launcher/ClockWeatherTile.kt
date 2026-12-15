package de.miqu.launcher

import android.content.Context
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.LinearLayout

/**
 * Uhr und Wetter in einer Kachel. In breiten Kacheln liegen beide nebeneinander,
 * in hohen untereinander. Beide behalten ihre Einstellungen (Farbe, Zifferblatt, Anbieter).
 */
class ClockWeatherTile(ctx: Context) : Tile(ctx) {
    private val clock = ClockTile(ctx, embedded = true)
    private val weather = WeatherTile(ctx, embedded = true)

    private val box = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        // Die beiden Hälften sind eckig, die Kachel rundet die Außenkanten ab
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, ctx.tileRadius())
            }
        }
        clipToOutline = true
        // Ein gemeinsamer Hintergrund in der Farbe der Uhr
        background = clockBackground(ctx, ctx.tileRadius()).tileFade(ctx)
        addView(clock.view, LinearLayout.LayoutParams(0, MATCH, 1f))
        addView(weather.view, LinearLayout.LayoutParams(0, MATCH, 1f))
    }

    override val view: View = box

    override fun onResized(w: Int, h: Int) {
        // Nebeneinander nur, wenn jede Hälfte breit genug für Uhr und Wetter ist
        val horizontal = w >= h * 1.25f && w / 2 >= ctx.dp(150)
        box.orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        for (v in listOf(clock.view, weather.view)) {
            v.layoutParams = if (horizontal) LinearLayout.LayoutParams(0, MATCH, 1f)
            else LinearLayout.LayoutParams(MATCH, 0, 1f)
        }
        val cw = if (horizontal) w / 2 else w
        val ch = if (horizontal) h else h / 2
        clock.onResized(cw, ch)
        weather.onResized(cw, ch)
    }

    override fun onTap() {
        openSettings(SettingsPage.PAGE_CLOCK)
    }

    override fun onStart() {
        clock.onStart()
        weather.onStart()
    }

    override fun onStop() {
        clock.onStop()
        weather.onStop()
    }

    override fun onDestroy() {
        clock.onDestroy()
        weather.onDestroy()
    }
}
