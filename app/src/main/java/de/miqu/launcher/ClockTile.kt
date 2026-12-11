package de.miqu.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Auswahl der Datumsformate (Muster-Kürzel für die Systemsprache) */
object DateFormats {
    val SKELETONS = listOf("EEEEdMMMM", "EEEdMMM", "dMMyyyy", "EEEdMMyyyy", "off")

    fun pattern(skeleton: String, locale: Locale): String =
        DateFormat.getBestDateTimePattern(locale, skeleton)

    /** Beispiel für die Auswahl, z. B. "Donnerstag, 10. Dezember" */
    fun example(skeleton: String, locale: Locale): String =
        if (skeleton == "off") "" else SimpleDateFormat(pattern(skeleton, locale), locale).format(Date())
}

/** Analoge Uhr mit Ziffernblatt, Stunden-, Minuten- und Sekundenzeiger. */
class AnalogClockView(ctx: Context) : View(ctx) {
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x66FFFFFF
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xCCFFFFFF.toInt()
    }
    private val hand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xFFFFFFFF.toInt()
    }
    private val secondHand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xFFFFC93C.toInt()
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFC93C.toInt()
    }

    private fun line(c: Canvas, cx: Float, cy: Float, angleDeg: Double, from: Float, to: Float, p: Paint) {
        val a = Math.toRadians(angleDeg - 90.0)
        c.drawLine(
            cx + (cos(a) * from).toFloat(), cy + (sin(a) * from).toFloat(),
            cx + (cos(a) * to).toFloat(), cy + (sin(a) * to).toFloat(), p
        )
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - context.dp(6)
        if (r <= 0f) return

        ring.strokeWidth = context.dp(3).toFloat()
        canvas.drawCircle(cx, cy, r, ring)

        for (i in 0 until 12) {
            val big = i % 3 == 0
            tick.strokeWidth = context.dp(if (big) 4 else 2).toFloat()
            line(canvas, cx, cy, i * 30.0, r * (if (big) 0.80f else 0.88f), r * 0.95f, tick)
        }

        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND)
        val min = cal.get(Calendar.MINUTE) + sec / 60f
        val hour = (cal.get(Calendar.HOUR) % 12) + min / 60f

        hand.strokeWidth = context.dp(6).toFloat()
        line(canvas, cx, cy, hour * 30.0, 0f, r * 0.5f, hand)
        hand.strokeWidth = context.dp(4).toFloat()
        line(canvas, cx, cy, min * 6.0, 0f, r * 0.75f, hand)
        secondHand.strokeWidth = context.dp(2).toFloat()
        line(canvas, cx, cy, sec * 6.0, -r * 0.12f, r * 0.85f, secondHand)
        canvas.drawCircle(cx, cy, context.dp(6).toFloat(), dot)
    }
}

/** Uhr: digital oder analog, mit wählbarem Datumsformat. */
class ClockTile(ctx: Context) : Tile(ctx) {
    private val prefs = Prefs(ctx)
    private val locale = I18n.locale()
    private val analog = prefs.clockAnalog
    private val handler = Handler(Looper.getMainLooper())

    private val timeView = TextView(ctx).apply {
        setTextColor(Colors.ON_TILE)
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        gravity = Gravity.CENTER
        maxLines = 1
        includeFontPadding = false
        // Schrift passt sich der Kachel an, damit die Uhrzeit nie abgeschnitten wird
        setAutoSizeTextTypeUniformWithConfiguration(
            (24 * UiScale.f).toInt(), (72 * UiScale.f).toInt(), 2, TypedValue.COMPLEX_UNIT_SP
        )
    }

    private val dateView = TextView(ctx).apply {
        setTextColor(Colors.ON_TILE_70)
        gravity = Gravity.CENTER
        maxLines = 1
        includeFontPadding = false
        if (analog) {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * UiScale.f)
        } else {
            setAutoSizeTextTypeUniformWithConfiguration(
                (11 * UiScale.f).toInt(), (22 * UiScale.f).toInt(), 1, TypedValue.COMPLEX_UNIT_SP
            )
        }
    }

    private val analogView = AnalogClockView(ctx)

    private val tick = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 1000L - System.currentTimeMillis() % 1000L)
        }
    }

    override val view: View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        val bg = prefs.clockBg
        background = if (bg == 0) {
            gradientBg(0xFF7B4DFF.toInt(), 0xFF4A2BC2.toInt(), ctx.tileRadius())
        } else {
            val dark = Color.rgb(
                (Color.red(bg) * 0.6f).toInt(), (Color.green(bg) * 0.6f).toInt(), (Color.blue(bg) * 0.6f).toInt()
            )
            gradientBg(bg, dark, ctx.tileRadius())
        }
        setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(12))
        if (analog) {
            addView(analogView, LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(dateView, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = ctx.dp(4) })
        } else {
            addView(timeView, LinearLayout.LayoutParams(MATCH, 0, 2f))
            addView(dateView, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }
    }

    init {
        update()
    }

    private fun update() {
        val now = Date()
        if (analog) {
            analogView.invalidate()
        } else {
            val pattern = if (prefs.clock24) "HH:mm" else "h:mm a"
            timeView.text = SimpleDateFormat(pattern, locale).format(now)
        }
        val sk = prefs.dateFormat
        dateView.text = if (sk == "off") "" else DateFormats.example(sk, locale)
    }

    /** In niedrigen Kacheln weniger Rand, bei der analogen Uhr ohne Datum. */
    override fun onResized(w: Int, h: Int) {
        val compact = h < ctx.dp(110)
        val box = view as LinearLayout
        if (compact) box.setPadding(ctx.dp(10), ctx.dp(5), ctx.dp(10), ctx.dp(5))
        else box.setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(12))
        if (analog) dateView.visibility = if (compact) View.GONE else View.VISIBLE
    }

    /** Tippen öffnet die Einstellungen für Uhr und Wetter. */
    override fun onTap() {
        openSettings(SettingsPage.PAGE_CLOCK)
    }

    override fun onStart() {
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onStop() {
        handler.removeCallbacks(tick)
    }
}
