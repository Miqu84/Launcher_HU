package de.miqu.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** Alle Anordnungen des Startbildschirms: welche Kachel-Plätze es gibt und wie sie liegen. */
object Layouts {
    val names = listOf(
        "Große Kachel links",
        "Große Kachel rechts",
        "Große Kachel in der Mitte",
        "Große Kachel links, rechts zwei kleine über einer breiten",
        "Große Kachel rechts, links zwei kleine über einer breiten",
        "Zwei große Kacheln nebeneinander",
        "Zwei große Kacheln, darunter drei gleich große",
        "Große Kachel rechts, links zwei kleine, eine breite und eine flache",
        "Große Kachel links, rechts zwei kleine, eine breite und eine flache",
        "Schmale Spalte links, große Kachel, rechts zwei Kacheln und ein schmales Dock"
    )
    val COUNT = names.size

    // Gewichte, damit Vorschau und echter Bildschirm gleich aufgeteilt sind
    const val BIG = 1.3f
    const val TOP_LOW = 0.75f
    const val BOTTOM_WIDE = 1.25f
    const val ROW_BIG = 2.2f
    const val ROW_NARROW = 1f

    // Anordnung 7: große Kachel rechts, links zwei kleine, eine breite und eine flache
    const val BIG7 = 1.06f
    const val L7_TOP = 2.2f
    const val L7_MID = 2.6f
    const val L7_LOW = 1.0f

    // Anordnung 9: schmale Spalte, große Kachel, rechts zwei Kacheln und das Dock darunter
    const val COL9 = 0.3f
    const val BIG9 = 1.0f
    const val RIGHT9 = 1.7f
    const val R9_TOP = 1.0f
    const val R9_MID = 1.4f

    /** Schlüssel für das Dock in [rects] (nur Anordnung 9: das Dock liegt im rechten Teil) */
    const val DOCK = 99

    /** Plätze (Slots), die eine Anordnung benutzt. Die übrigen bleiben unsichtbar. */
    fun slots(mode: Int): List<Int> = when (mode) {
        3, 4 -> listOf(0, 1, 2, 3)
        5 -> listOf(0, 3)
        9 -> listOf(4, 0, 1, 3)
        6 -> listOf(0, 3, 1, 2, 4)
        else -> listOf(0, 1, 2, 3, 4)
    }

    /** Rechtecke aller Plätze in einer Fläche l/t bis r/b mit Abstand g. */
    fun rects(mode: Int, l: Float, t: Float, r: Float, b: Float, g: Float): Map<Int, RectF> {
        val out = LinkedHashMap<Int, RectF>()
        val total = r - l
        val my = (t + b) / 2f

        fun grid(x1: Float, x2: Float, s: Int) {
            val mx = (x1 + x2) / 2f
            out[s] = RectF(x1, t, mx - g / 2, my - g / 2)
            out[s + 1] = RectF(mx + g / 2, t, x2, my - g / 2)
            out[s + 2] = RectF(x1, my + g / 2, mx - g / 2, b)
            out[s + 3] = RectF(mx + g / 2, my + g / 2, x2, b)
        }

        fun topTwoBottomOne(x1: Float, x2: Float) {
            val mx = (x1 + x2) / 2f
            val th = (b - t - g) * TOP_LOW / (TOP_LOW + BOTTOM_WIDE)
            out[1] = RectF(x1, t, mx - g / 2, t + th)
            out[2] = RectF(mx + g / 2, t, x2, t + th)
            out[3] = RectF(x1, t + th + g, x2, b)
        }

        val bw = (total - g) * BIG / (BIG + 1f)
        when (mode) {
            1 -> {
                val gw = total - g - bw
                grid(l, l + gw, 1)
                out[0] = RectF(l + gw + g, t, r, b)
            }
            2 -> {
                val unit = (total - 2 * g) / 2.3f
                val sw = unit * 0.5f
                out[1] = RectF(l, t, l + sw, my - g / 2)
                out[2] = RectF(l, my + g / 2, l + sw, b)
                out[0] = RectF(l + sw + g, t, l + sw + g + unit * 1.3f, b)
                out[3] = RectF(r - sw, t, r, my - g / 2)
                out[4] = RectF(r - sw, my + g / 2, r, b)
            }
            3 -> {
                val hw = (total - g) / 2f
                out[0] = RectF(l, t, l + hw, b)
                topTwoBottomOne(l + hw + g, r)
            }
            4 -> {
                val hw = (total - g) / 2f
                topTwoBottomOne(l, r - hw - g)
                out[0] = RectF(r - hw, t, r, b)
            }
            7 -> {
                val bigW = (total - g) * BIG7 / (BIG7 + 1f)
                val lx = r - bigW - g
                out[0] = RectF(r - bigW, t, r, b)
                val u = (b - t - 2 * g) / (L7_TOP + L7_MID + L7_LOW)
                val mx = (l + lx) / 2f
                val y1 = t + L7_TOP * u
                val y2 = y1 + g + L7_MID * u
                out[1] = RectF(l, t, mx - g / 2, y1)
                out[2] = RectF(mx + g / 2, t, lx, y1)
                out[3] = RectF(l, y1 + g, lx, y2)
                out[4] = RectF(l, y2 + g, lx, b)
            }
            8 -> {
                val bigW = (total - g) * BIG7 / (BIG7 + 1f)
                val rx = l + bigW + g
                out[0] = RectF(l, t, l + bigW, b)
                val u = (b - t - 2 * g) / (L7_TOP + L7_MID + L7_LOW)
                val mx = (rx + r) / 2f
                val y1 = t + L7_TOP * u
                val y2 = y1 + g + L7_MID * u
                out[1] = RectF(rx, t, mx - g / 2, y1)
                out[2] = RectF(mx + g / 2, t, r, y1)
                out[3] = RectF(rx, y1 + g, r, y2)
                out[4] = RectF(rx, y2 + g, r, b)
            }
            9 -> {
                val u = (total - 2 * g) / (COL9 + BIG9 + RIGHT9)
                val cw = u * COL9
                val bigW = u * BIG9
                out[4] = RectF(l, t, l + cw, b)
                out[0] = RectF(l + cw + g, t, l + cw + g + bigW, b)
                val rx = l + cw + g + bigW + g
                val dockH = (b - t) * 0.2f
                val v = (b - t - dockH - 3 * g) / (R9_TOP + R9_MID)
                out[1] = RectF(rx, t, r, t + v * R9_TOP)
                out[3] = RectF(rx, t + v * R9_TOP + g, r, t + v * R9_TOP + g + v * R9_MID)
                out[DOCK] = RectF(rx, b - dockH, r, b)
            }
            5 -> {
                out[0] = RectF(l, t, l + bw, b)
                out[3] = RectF(l + bw + g, t, r, b)
            }
            6 -> {
                val mx = (l + r) / 2f
                val th = (b - t - g) * ROW_BIG / (ROW_BIG + ROW_NARROW)
                out[0] = RectF(l, t, mx - g / 2, t + th)
                out[3] = RectF(mx + g / 2, t, r, t + th)
                val tw = (r - l - 2 * g) / 3f
                out[1] = RectF(l, t + th + g, l + tw, b)
                out[2] = RectF(l + tw + g, t + th + g, l + 2 * tw + g, b)
                out[4] = RectF(l + 2 * tw + 2 * g, t + th + g, r, b)
            }
            else -> {
                out[0] = RectF(l, t, l + bw, b)
                grid(l + bw + g, r, 1)
            }
        }
        return out
    }
}

/**
 * Kleine Skizze einer Anordnung mit Dock. Der Platz [highlight] ist in Akzentfarbe,
 * ohne Angabe die große Kachel.
 */
class LayoutPreview(ctx: Context, private val mode: Int, private val highlight: Int = 0) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val rad = context.dp(5).toFloat()
        val rr = context.dp(3).toFloat()
        paint.style = Paint.Style.FILL
        paint.color = Colors.BG
        c.drawRoundRect(0f, 0f, w, h, rad, rad, paint)

        val pad = context.dp(5).toFloat()
        val g = context.dp(3).toFloat()
        val dockH = context.dp(9).toFloat()
        // Anordnung 9 bringt ihr Dock selbst mit, sonst liegt es unten über die ganze Breite
        val own = mode == 9
        val bot = if (own) h - pad else h - pad - dockH - g
        val small = (Colors.TEXT and 0xFFFFFF) or 0x66000000

        for ((slot, rect) in Layouts.rects(mode, pad, pad, w - pad, bot, g)) {
            paint.color = if (slot == highlight) Colors.TEAL else small
            c.drawRoundRect(rect, rr, rr, paint)
        }
        if (!own) {
            paint.color = small
            c.drawRoundRect(pad, h - pad - dockH, w - pad, h - pad, rr, rr, paint)
        }
    }
}
