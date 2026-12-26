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

    private val prefs = Prefs(ctx)

    /** Uhr und Wetter, nebeneinander oder untereinander */
    private val pair = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(clock.view, LinearLayout.LayoutParams(0, MATCH, 1f))
        addView(weather.view, LinearLayout.LayoutParams(0, MATCH, 1f))
    }

    /** Darunter: das Datum über die ganze Breite, wenn Uhr und Wetter nebeneinander stehen */
    private val dateHolder = android.widget.FrameLayout(ctx).apply {
        // Etwas Luft unten, damit das Datum nicht am Kachelrand klebt
        setPadding(0, 0, 0, ctx.dp(18))
    }

    private val box = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        // Die beiden Hälften sind eckig, die Kachel rundet die Außenkanten ab
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, ctx.tileRadius())
            }
        }
        clipToOutline = true
        // Ein gemeinsamer Hintergrund in der Farbe der Uhr
        background = clockBackground(ctx, ctx.tileRadius()).tileFade(ctx)
        addView(pair, LinearLayout.LayoutParams(MATCH, 0, 1f))
        addView(dateHolder, LinearLayout.LayoutParams(MATCH, 0, 0f))
    }

    override val view: View = box

    override fun onResized(w: Int, h: Int) {
        // Nebeneinander nur, wenn jede Hälfte breit genug für Uhr und Wetter ist
        val horizontal = w >= h * 1.25f && w / 2 >= ctx.dp(150)
        // Datum über die ganze Breite unter Uhrzeit und Wetter, solange die Kachel hoch genug dafür ist
        val wideDate = horizontal && !clock.isAnalog && prefs.dateFormat != "off" && h >= ctx.dp(80)
        // Hohe Kachel (große Navi-Karte): Uhrzeit, Wochentag, Datum untereinander, die Uhr bekommt dafür mehr Platz
        val stacked = !horizontal && !clock.isAnalog && prefs.dateFormat != "off" && h >= ctx.dp(150)
        clock.stacked = stacked
        pair.orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        for (v in listOf(clock.view, weather.view)) {
            v.layoutParams = if (horizontal) LinearLayout.LayoutParams(0, MATCH, 1f)
            else LinearLayout.LayoutParams(MATCH, 0, if (stacked && v === clock.view) 1.6f else 1f)
        }
        pair.layoutParams = LinearLayout.LayoutParams(MATCH, 0, if (wideDate) 3f else 1f)
        dateHolder.layoutParams = LinearLayout.LayoutParams(MATCH, 0, if (wideDate) 1f else 0f)
        if (wideDate) {
            val dv = clock.detachDate()
            if (dv.parent !== dateHolder) {
                (dv.parent as? android.view.ViewGroup)?.removeView(dv)
                dateHolder.addView(dv, android.widget.FrameLayout.LayoutParams(MATCH, MATCH))
            }
        } else {
            clock.attachDate()
        }
        val cw = if (horizontal) w / 2 else w
        val ch = when {
            wideDate -> h * 3 / 4
            horizontal -> h
            stacked -> h * 8 / 13
            else -> h / 2
        }
        clock.onResized(cw, ch)
        weather.onResized(cw, if (stacked) h - ch else ch)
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
