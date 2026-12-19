package de.miqu.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Gezeichnete Symbole für die eigene Position in der Karte (Spitze zeigt nach oben). */
object PuckArt {
    val STYLES = listOf(
        "dot" to "Punkt",
        "arrow" to "Pfeil",
        "sharp" to "Spitzer Pfeil",
        "compass" to "Kompass-Pfeil",
        "car" to "Auto"
    )

    val COLORS = listOf(
        0xFF2F9BFF.toInt(), // Blau
        0xFFE53935.toInt(), // Rot
        0xFFFFFFFF.toInt(), // Weiß
        0xFF263238.toInt(), // Schwarz
        0xFFFFC107.toInt(), // Gelb
        0xFF43A047.toInt(), // Grün
        0xFFFF7A00.toInt(), // Orange
        0xFFB0BEC5.toInt()  // Silber
    )

    private fun shade(c: Int, f: Float) =
        Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())

    /** Zeichnet das Symbol mittig in ein Quadrat der Kantenlänge s. */
    fun draw(c: Canvas, cx: Float, cy: Float, s: Float, style: String, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val outline = Color.WHITE
        fun outlined(path: Path, fill: Int) {
            p.style = Paint.Style.STROKE
            p.strokeJoin = Paint.Join.ROUND
            p.strokeWidth = s * 0.13f
            p.color = outline
            c.drawPath(path, p)
            p.style = Paint.Style.FILL
            p.color = fill
            c.drawPath(path, p)
        }
        when (style) {
            "arrow" -> {
                val path = Path()
                path.moveTo(cx, cy - s * 0.46f)
                path.lineTo(cx + s * 0.36f, cy + s * 0.40f)
                path.lineTo(cx, cy + s * 0.20f)
                path.lineTo(cx - s * 0.36f, cy + s * 0.40f)
                path.close()
                outlined(path, color)
            }
            "sharp" -> {
                val path = Path()
                path.moveTo(cx, cy - s * 0.48f)
                path.lineTo(cx + s * 0.28f, cy + s * 0.40f)
                path.lineTo(cx - s * 0.28f, cy + s * 0.40f)
                path.close()
                outlined(path, color)
            }
            "compass" -> {
                val whole = Path()
                whole.moveTo(cx, cy - s * 0.48f)
                whole.lineTo(cx + s * 0.27f, cy + s * 0.10f)
                whole.lineTo(cx, cy + s * 0.46f)
                whole.lineTo(cx - s * 0.27f, cy + s * 0.10f)
                whole.close()
                outlined(whole, color)
                val right = Path()
                right.moveTo(cx, cy - s * 0.48f)
                right.lineTo(cx + s * 0.27f, cy + s * 0.10f)
                right.lineTo(cx, cy + s * 0.46f)
                right.close()
                p.style = Paint.Style.FILL
                p.color = shade(color, 0.62f)
                c.drawPath(right, p)
            }
            "car" -> {
                val w = s * 0.46f
                val l = s * 0.92f
                val body = RectF(cx - w / 2f, cy - l / 2f, cx + w / 2f, cy + l / 2f)
                // Räder
                p.style = Paint.Style.FILL
                p.color = 0xFF111111.toInt()
                val ww = s * 0.07f
                val wl = s * 0.17f
                for (sx in listOf(-1f, 1f)) {
                    for (sy in listOf(-0.27f, 0.27f)) {
                        val x = cx + sx * w / 2f
                        val y = cy + sy * s
                        c.drawRoundRect(RectF(x - ww, y - wl / 2f, x + ww, y + wl / 2f), ww / 2f, ww / 2f, p)
                    }
                }
                // Karosserie mit weißem Rand
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.07f
                p.color = outline
                c.drawRoundRect(body, s * 0.14f, s * 0.14f, p)
                p.style = Paint.Style.FILL
                p.color = color
                c.drawRoundRect(body, s * 0.14f, s * 0.14f, p)
                val glass = 0xDD1B2630.toInt()
                // Frontscheibe, Dach, Heckscheibe
                p.color = glass
                c.drawRoundRect(RectF(cx - w * 0.36f, cy - l * 0.22f, cx + w * 0.36f, cy - l * 0.06f), s * 0.04f, s * 0.04f, p)
                c.drawRoundRect(RectF(cx - w * 0.34f, cy + l * 0.20f, cx + w * 0.34f, cy + l * 0.31f), s * 0.04f, s * 0.04f, p)
                p.color = shade(color, 0.82f)
                c.drawRoundRect(RectF(cx - w * 0.34f, cy - l * 0.04f, cx + w * 0.34f, cy + l * 0.18f), s * 0.03f, s * 0.03f, p)
                // Scheinwerfer
                p.color = 0xFFFFF3B0.toInt()
                for (sx in listOf(-1f, 1f)) c.drawCircle(cx + sx * w * 0.30f, cy - l * 0.43f, s * 0.035f, p)
            }
            else -> {
                // Punkt mit Spitze, wie bisher
                val r = s * 0.34f
                val tip = Path()
                tip.moveTo(cx, cy - r * 1.75f)
                tip.lineTo(cx - r * 0.85f, cy - r * 0.55f)
                tip.lineTo(cx + r * 0.85f, cy - r * 0.55f)
                tip.close()
                p.style = Paint.Style.FILL
                p.color = 0xEBFFFFFF.toInt()
                c.drawPath(tip, p)
                c.drawCircle(cx, cy, r, p)
                p.color = color
                c.drawCircle(cx, cy, r * 0.68f, p)
            }
        }
    }
}
