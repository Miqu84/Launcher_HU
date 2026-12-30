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

/** Zifferblätter der analogen Uhr */
object ClockFaces {
    val names = listOf("Klassisch", "Ziffern", "Minimal", "Strichmarken", "Römisch", "Balken")
    val ROMAN = listOf("XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI")
}

/** Analoge Uhr mit Ziffernblatt, Stunden-, Minuten- und Sekundenzeiger (alle Zeiger in einer Farbe). */
class AnalogClockView(ctx: Context) : View(ctx) {
    /** Index in ClockFaces.names */
    var face: Int = 0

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
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xF2FFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun line(c: Canvas, cx: Float, cy: Float, angleDeg: Double, from: Float, to: Float, p: Paint) {
        val a = Math.toRadians(angleDeg - 90.0)
        c.drawLine(
            cx + (cos(a) * from).toFloat(), cy + (sin(a) * from).toFloat(),
            cx + (cos(a) * to).toFloat(), cy + (sin(a) * to).toFloat(), p
        )
    }

    private fun point(c: Canvas, cx: Float, cy: Float, angleDeg: Double, rad: Float, size: Float) {
        val a = Math.toRadians(angleDeg - 90.0)
        c.drawCircle(cx + (cos(a) * rad).toFloat(), cy + (sin(a) * rad).toFloat(), size, dot)
    }

    private fun label(c: Canvas, cx: Float, cy: Float, angleDeg: Double, rad: Float, text: String) {
        val a = Math.toRadians(angleDeg - 90.0)
        val fm = num.fontMetrics
        c.drawText(
            text,
            cx + (cos(a) * rad).toFloat(),
            cy + (sin(a) * rad).toFloat() - (fm.ascent + fm.descent) / 2f,
            num
        )
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - context.dp(6)
        if (r <= 0f) return
        val d = context.dp(1).toFloat()

        // Länge der Zeiger je nach Zifferblatt (bei Ziffern bleibt mehr Platz außen)
        var hourLen = 0.5f
        var minLen = 0.75f
        var secLen = 0.85f

        when (face) {
            1, 4 -> {
                ring.strokeWidth = 2 * d
                canvas.drawCircle(cx, cy, r, ring)
                num.textSize = r * (if (face == 4) 0.20f else 0.24f)
                for (i in 0 until 12) {
                    val t = if (face == 4) ClockFaces.ROMAN[i] else (if (i == 0) "12" else i.toString())
                    label(canvas, cx, cy, i * 30.0, r * 0.76f, t)
                }
                hourLen = 0.38f
                minLen = 0.58f
                secLen = 0.64f
            }
            2 -> {
                for (i in 0 until 12) {
                    point(canvas, cx, cy, i * 30.0, r * 0.92f, if (i % 3 == 0) 3.5f * d else 2f * d)
                }
            }
            3 -> {
                ring.strokeWidth = 2 * d
                canvas.drawCircle(cx, cy, r, ring)
                for (i in 0 until 60) {
                    val big = i % 5 == 0
                    tick.strokeWidth = (if (big) 3.5f else 1.5f) * d
                    line(canvas, cx, cy, i * 6.0, r * (if (big) 0.84f else 0.90f), r * 0.96f, tick)
                }
                hourLen = 0.48f
                minLen = 0.74f
                secLen = 0.84f
            }
            5 -> {
                for (i in 0 until 12) {
                    val quarter = i % 3 == 0
                    tick.strokeWidth = (if (quarter) 7f else 4f) * d
                    tick.strokeCap = Paint.Cap.BUTT
                    line(canvas, cx, cy, i * 30.0, r * (if (quarter) 0.74f else 0.82f), r * 0.95f, tick)
                }
                tick.strokeCap = Paint.Cap.ROUND
            }
            else -> {
                ring.strokeWidth = 3 * d
                canvas.drawCircle(cx, cy, r, ring)
                for (i in 0 until 12) {
                    val big = i % 3 == 0
                    tick.strokeWidth = (if (big) 4 else 2) * d
                    line(canvas, cx, cy, i * 30.0, r * (if (big) 0.80f else 0.88f), r * 0.95f, tick)
                }
            }
        }

        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND)
        val min = cal.get(Calendar.MINUTE) + sec / 60f
        val hour = (cal.get(Calendar.HOUR) % 12) + min / 60f

        hand.strokeWidth = 6 * d
        line(canvas, cx, cy, hour * 30.0, 0f, r * hourLen, hand)
        hand.strokeWidth = 4 * d
        line(canvas, cx, cy, min * 6.0, 0f, r * minLen, hand)
        // Sekundenzeiger in derselben Farbe wie Stunde und Minute
        hand.strokeWidth = 2 * d
        line(canvas, cx, cy, sec * 6.0, -r * 0.12f, r * secLen, hand)
        canvas.drawCircle(cx, cy, 6 * d, dot)
    }
}

/** Uhr: digital oder analog, mit wählbarem Datumsformat. */
class ClockTile(ctx: Context, private val embedded: Boolean = false) : Tile(ctx) {
    /** In der kombinierten Kachel eckig, die äußere Kachel rundet ab */
    private val radius = if (embedded) 0f else ctx.tileRadius()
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

    private val analogView = AnalogClockView(ctx).apply { face = prefs.clockFace }

    /** Analoge Uhr hat kein großes Datum unter der Uhrzeit */
    val isAnalog: Boolean get() = analog

    private var dateOut = false

    /** Uhr steht über dem Wetter in einer hohen Kachel: Wochentag und Datum in eigene Zeilen */
    var stacked = false

    /**
     * Nimmt das Datum aus der Uhr heraus (die kombinierte Kachel zeigt es dann über die ganze Breite)
     * und gibt es zurück. Es ist dann auch größer als in der Uhr allein.
     */
    fun detachDate(): TextView {
        if (!dateOut && !analog) {
            dateOut = true
            (dateView.parent as? android.view.ViewGroup)?.removeView(dateView)
            dateView.translationY = 0f
            dateView.setAutoSizeTextTypeUniformWithConfiguration(
                (11 * UiScale.f).toInt(), (24 * UiScale.f).toInt(), 1, TypedValue.COMPLEX_UNIT_SP
            )
            update()
        }
        return dateView
    }

    /** Datum wieder in die Uhr zurücksetzen */
    fun attachDate() {
        if (!dateOut) return
        dateOut = false
        (dateView.parent as? android.view.ViewGroup)?.removeView(dateView)
        dateView.setAutoSizeTextTypeUniformWithConfiguration(
            (11 * UiScale.f).toInt(), (22 * UiScale.f).toInt(), 1, TypedValue.COMPLEX_UNIT_SP
        )
        (view as LinearLayout).addView(dateView, LinearLayout.LayoutParams(MATCH, 0, 1f))
        update()
    }

    private val tick = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 1000L - System.currentTimeMillis() % 1000L)
        }
    }

    override val view: View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        // In der kombinierten Kachel zeichnet die äußere Kachel den Hintergrund
        background = if (embedded) null else clockBackground(ctx, radius).tileFade(ctx)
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
        val txt = if (sk == "off") "" else DateFormats.example(sk, locale)
        // Uhr und Wetter in kleiner Kachel: nur wenn das Datum einzeilig verkleinert werden müsste,
        // steht der Wochentag oben und Zahl mit Monat darunter
        val splitDay = stacked && !dateOut && txt.contains(", ")
        val twoLines = splitDay || (embedded && flatMode && !dateOut && txt.contains(", ") && !fitsOneLine(txt))
        dateView.text = when {
            splitDay -> txt.replaceFirst(", ", "\n")
            twoLines -> txt.replaceFirst(", ", ",\n")
            else -> txt
        }
        val lines = if (twoLines) 2 else 1
        if (dateView.maxLines != lines) dateView.maxLines = lines
        alignDate(twoLines)
    }

    private var tileW = 0

    /** Passt das Datum bei voller Schriftgröße in die Breite seiner Hälfte? */
    private fun fitsOneLine(txt: String): Boolean {
        val paint = android.text.TextPaint(dateView.paint)
        paint.textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 22f * UiScale.f, ctx.resources.displayMetrics
        )
        val avail = (tileW - ctx.dp(20)) * 1.3f / 2.3f
        return paint.measureText(txt) <= avail
    }

    /** Einzeiliges Datum sitzt mit der Grundlinie der Uhrzeit auf einer Höhe. */
    private fun alignDate(twoLines: Boolean) {
        if (twoLines || !embedded || !flatMode || dateOut) {
            dateView.translationY = 0f
            return
        }
        dateView.post {
            if (timeView.layout != null && dateView.layout != null) {
                dateView.translationY =
                    ((timeView.top + timeView.baseline) - (dateView.top + dateView.baseline)).toFloat()
            }
        }
    }

    /** In niedrigen Kacheln weniger Rand, bei der analogen Uhr ohne Datum. */
    override fun onResized(w: Int, h: Int) {
        val compact = h < ctx.dp(110)
        val box = view as LinearLayout
        // Gestapelt: oben mehr Luft, damit die Uhrzeit nicht am oberen Rand klebt
        if (stacked) box.setPadding(ctx.dp(10), ctx.dp(18), ctx.dp(10), ctx.dp(2))
        else if (compact) box.setPadding(ctx.dp(10), ctx.dp(5), ctx.dp(10), ctx.dp(5))
        else box.setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(12))
        if (analog) dateView.visibility = if (compact) View.GONE else View.VISIBLE
        if (!analog) {
            val flat = !dateOut && h < ctx.dp(62) && w >= h * 3f
            if (flat != flatMode) {
                flatMode = flat
                if (flat) {
                    box.orientation = LinearLayout.HORIZONTAL
                    timeView.layoutParams = LinearLayout.LayoutParams(0, MATCH, 1f)
                    dateView.layoutParams = LinearLayout.LayoutParams(0, MATCH, 1.3f)
                } else {
                    box.orientation = LinearLayout.VERTICAL
                    timeView.layoutParams = LinearLayout.LayoutParams(MATCH, 0, 2f)
                    dateView.layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f)
                }
                dateView.gravity = Gravity.CENTER
                box.requestLayout()
            }
            // Mit zwei Datumszeilen bekommt das Datum mehr Höhe
            if (!flatMode) {
                (timeView.layoutParams as LinearLayout.LayoutParams).weight = if (stacked) 1.25f else 2f
                timeView.requestLayout()
            }
            tileW = w
            if (embedded) update()
        }
    }

    private var flatMode = false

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

/**
 * Kachel neben der Uhr. Auf der Karte (Anordnung "Karte als Hintergrund") bekommt sie dieselbe Farbe wie die Uhr
 * und keinen eigenen Alpha-Anteil, damit die eingestellte Transparenz bei allen gleich wirkt.
 */
fun mapTileBackground(ctx: Context, radius: Float, normal: Int): android.graphics.drawable.GradientDrawable {
    if (TileFade.fixed < 0) return roundedBg(normal, radius)
    // Im hellen Design bleibt die Kachel hell, sonst wäre die dunkle Schrift nicht lesbar
    val dark = Color.red(Colors.TILE) < 128
    return if (dark && Prefs(ctx).clockBg != 0) clockBackground(ctx, radius)
    else roundedBg(normal or 0xFF000000.toInt(), radius)
}

/** Hintergrund der Uhr nach den Einstellungen (auch für die kombinierte Kachel). */
fun clockBackground(ctx: Context, radius: Float): android.graphics.drawable.GradientDrawable {
    val bg = Prefs(ctx).clockBg
    if (bg == 0) return gradientBg(0xFF7B4DFF.toInt(), 0xFF4A2BC2.toInt(), radius)
    val dark = Color.rgb(
        (Color.red(bg) * 0.6f).toInt(), (Color.green(bg) * 0.6f).toInt(), (Color.blue(bg) * 0.6f).toInt()
    )
    return gradientBg(bg, dark, radius)
}
