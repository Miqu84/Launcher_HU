package de.miqu.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/** Kleine Skizze einer Anordnung: große Kachel (Akzentfarbe), kleine Kacheln und Dock. */
class LayoutPreview(ctx: Context, private val mode: Int) : View(ctx) {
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
        val l = pad
        val t = pad
        val r = w - pad
        val bot = h - pad - dockH - g
        val big = Colors.TEAL
        val small = (Colors.TEXT and 0xFFFFFF) or 0x66000000

        fun rect(x1: Float, y1: Float, x2: Float, y2: Float, col: Int) {
            paint.color = col
            c.drawRoundRect(x1, y1, x2, y2, rr, rr, paint)
        }

        val my = (t + bot) / 2f
        fun column(x1: Float, x2: Float) {
            rect(x1, t, x2, my - g / 2, small)
            rect(x1, my + g / 2, x2, bot, small)
        }

        fun grid(x1: Float, x2: Float) {
            val mx = (x1 + x2) / 2f
            rect(x1, t, mx - g / 2, my - g / 2, small)
            rect(mx + g / 2, t, x2, my - g / 2, small)
            rect(x1, my + g / 2, mx - g / 2, bot, small)
            rect(mx + g / 2, my + g / 2, x2, bot, small)
        }

        val total = r - l
        when (mode) {
            1 -> {
                val gw = (total - g) / 2.3f
                grid(l, l + gw)
                rect(l + gw + g, t, r, bot, big)
            }
            2 -> {
                val unit = (total - 2 * g) / 2.3f
                val sw = unit * 0.5f
                column(l, l + sw)
                rect(l + sw + g, t, l + sw + g + unit * 1.3f, bot, big)
                column(r - sw, r)
            }
            else -> {
                val bw = (total - g) * 1.3f / 2.3f
                rect(l, t, l + bw, bot, big)
                grid(l + bw + g, r)
            }
        }
        rect(l, h - pad - dockH, r, h - pad, small)
    }
}
