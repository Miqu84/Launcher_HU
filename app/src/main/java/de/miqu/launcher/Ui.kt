package de.miqu.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.TextView

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Skalierung der Oberfläche passend zur Bildschirmgröße (Referenz: 640 dp kleinste Breite). */
object UiScale {
    var f = 1f

    /** Wunsch des Nutzers: Text und Darstellung klein, mittel oder groß */
    var user = 1f

    fun setUser(size: String) {
        user = when (size) {
            "small" -> 0.88f
            "medlarge" -> 1.07f
            "large" -> 1.15f
            else -> 1f
        }
    }

    fun update(ctx: Context) {
        val sw = ctx.resources.configuration.smallestScreenWidthDp
        val base = if (sw <= 0) 1f else (sw / 640f).coerceIn(0.8f, 1.3f)
        f = (base * user).coerceIn(0.7f, 1.5f)
    }
}

/** Farben für das dunkle und das helle Design. [apply] stellt um, danach die Oberfläche neu aufbauen. */
object Colors {
    var light = false

    var BG = 0xFF0B1116.toInt()
    var DOCK = 0xFF18222B.toInt()
    var CARD = 0xFF1C2630.toInt()
    var CARD_PRESSED = 0xFF2B3B48.toInt()
    var TEAL = 0xFF2EE6C5.toInt()
    var BLUE = 0xFF2E7BFF.toInt()
    var TEXT = Color.WHITE
    var WHITE_70 = 0xB3FFFFFF.toInt()
    var WHITE_20 = 0x33FFFFFF
    var TILE = 0xCC1C2630.toInt()
    var DOCK_T = 0xE618222B.toInt()

    /** Text auf Knöpfen in der Akzentfarbe */
    val ON_ACCENT = 0xFF0B1116.toInt()

    /** Text auf farbigen Kacheln (Uhr, Wetter, Navi): immer weiß */
    val ON_TILE = Color.WHITE
    val ON_TILE_70 = 0xB3FFFFFF.toInt()

    fun apply(isLight: Boolean) {
        light = isLight
        if (isLight) {
            BG = 0xFFEAF0F5.toInt()
            DOCK = 0xFFF7FAFC.toInt()
            CARD = 0xFFFFFFFF.toInt()
            CARD_PRESSED = 0xFFDCE6EE.toInt()
            TEAL = 0xFF00917B.toInt()
            BLUE = 0xFF1D63D8.toInt()
            TEXT = 0xFF0F1B24.toInt()
            WHITE_70 = 0xB30F1B24.toInt()
            WHITE_20 = 0x1F0F1B24
            TILE = 0xE6FFFFFF.toInt()
            DOCK_T = 0xF2FFFFFF.toInt()
        } else {
            BG = 0xFF0B1116.toInt()
            DOCK = 0xFF18222B.toInt()
            CARD = 0xFF1C2630.toInt()
            CARD_PRESSED = 0xFF2B3B48.toInt()
            TEAL = 0xFF2EE6C5.toInt()
            BLUE = 0xFF2E7BFF.toInt()
            TEXT = Color.WHITE
            WHITE_70 = 0xB3FFFFFF.toInt()
            WHITE_20 = 0x33FFFFFF
            TILE = 0xCC1C2630.toInt()
            DOCK_T = 0xE618222B.toInt()
        }
    }
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density * UiScale.f).toInt()

/** Eckenradius der Kacheln */
fun Context.tileRadius(): Float = dp(18).toFloat()

/** Dialogbreite: gewünschte Breite, aber höchstens 92 % des Bildschirms. */
fun Context.dialogWidth(widthDp: Int): Int =
    minOf(dp(widthDp), (resources.displayMetrics.widthPixels * 0.92f).toInt())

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
    color: Int = Colors.TEXT,
    bold: Boolean = false
): TextView = TextView(this).apply {
    this.text = tr(text)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp * UiScale.f)
    setTextColor(color)
    if (bold) typeface = Typeface.DEFAULT_BOLD
}

/** Macht einen Kachel-Hintergrund entsprechend der eingestellten Transparenz durchsichtig. */
/** Eigene Durchsichtigkeit für die Kacheln, die gerade gebaut werden (Anordnung "Karte als Hintergrund"); -1 = normale Einstellung */
object TileFade {
    @JvmField
    var fixed = -1
}

fun <T : android.graphics.drawable.Drawable> T.tileFade(ctx: android.content.Context): T {
    alpha = 255 - 255 * (if (TileFade.fixed >= 0) TileFade.fixed else Prefs(ctx).tileTransp).coerceIn(0, 90) / 100
    return this
}

/** Sicherheitshinweis: einmal nach der Installation und dauerhaft unter Info und Hilfe */
const val SAFETY_HINT =
    "Bitte Einstellungen und Einrichtung nur im Stand vornehmen, nicht während der Fahrt. Die Bedienung lenkt ab. Der Fahrer bleibt jederzeit selbst für sicheres Fahren verantwortlich."

/** Gemeinsame Höhe der Infoleiste unten: Titelfeld der Medien-Kachel und Hinweisleiste der Karte */
const val INFO_BAR_DP = 64
