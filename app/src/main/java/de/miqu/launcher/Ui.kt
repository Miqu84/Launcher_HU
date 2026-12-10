package de.miqu.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.widget.TextView

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

object Colors {
    val BG = 0xFF0B1116.toInt()
    val DOCK = 0xFF18222B.toInt()
    val CARD = 0xFF1C2630.toInt()
    val TEAL = 0xFF2EE6C5.toInt()
    val BLUE = 0xFF2E7BFF.toInt()
    val WHITE_70 = 0xB3FFFFFF.toInt()
    val WHITE_20 = 0x33FFFFFF
    val TILE = 0xCC1C2630.toInt()
    val DOCK_T = 0xE618222B.toInt()
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun roundedBg(color: Int, radiusPx: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx
    }

fun gradientBg(c1: Int, c2: Int, radiusPx: Float): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
        cornerRadius = radiusPx
    }

fun Context.label(
    text: String,
    sizeSp: Float,
    color: Int = Color.WHITE,
    bold: Boolean = false
): TextView = TextView(this).apply {
    this.text = text
    textSize = sizeSp
    setTextColor(color)
    if (bold) typeface = Typeface.DEFAULT_BOLD
}
