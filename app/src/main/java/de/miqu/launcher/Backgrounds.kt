package de.miqu.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.View
import android.widget.ImageView
import java.io.File
import java.io.FileOutputStream

/** Hintergründe: selbst erzeugte Muster und Farbverläufe (lizenzfrei) oder ein eigenes Bild. */
object Backgrounds {
    class Preset(val name: String, val make: (Context) -> Drawable)

    private fun grad(c1: Int, c2: Int): (Context) -> Drawable = {
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2))
    }

    /** Die Reihenfolge bleibt fest, die Nummer wird gespeichert. Neue Hintergründe nur hinten anhängen. */
    val presets = listOf(
        Preset("Standard") { ColorDrawable(Colors.BG) },
        Preset("Tiefsee", grad(0xFF04121F.toInt(), 0xFF0E4A5C.toInt())),
        Preset("Nordlicht", grad(0xFF06161C.toInt(), 0xFF138A72.toInt())),
        Preset("Dämmerung", grad(0xFF140A28.toInt(), 0xFF5A2D82.toInt())),
        Preset("Glut", grad(0xFF140808.toInt(), 0xFF8A2F1A.toInt())),
        Preset("Wald", grad(0xFF06120B.toInt(), 0xFF2F6B3F.toInt())),
        Preset("Graphit", grad(0xFF0E0F11.toInt(), 0xFF3A3F45.toInt())),
        Preset("3D Würfel") { CubesDrawable(it.dp(34).toFloat()) },
        Preset("3D Tunnel") { TunnelDrawable() },
        Preset("Carbon") { carbon(it) }
    )

    const val CUSTOM = "custom"

    private fun customFile(ctx: Context) = File(ctx.filesDir, "background.jpg")

    fun hasCustom(ctx: Context): Boolean = customFile(ctx).exists()

    /** Erzeugt die Hintergrund-Ansicht für die gewählte Einstellung. */
    fun createView(ctx: Context, prefs: Prefs): View {
        val id = prefs.background
        if (id == CUSTOM) {
            val f = customFile(ctx)
            if (f.exists()) {
                val bmp = BitmapFactory.decodeFile(f.path)
                if (bmp != null) {
                    val iv = ImageView(ctx)
                    iv.scaleType = ImageView.ScaleType.CENTER_CROP
                    iv.setImageBitmap(bmp)
                    return iv
                }
            }
        }
        val p = presets.getOrNull(id.toIntOrNull() ?: 0) ?: presets[0]
        val v = View(ctx)
        v.background = p.make(ctx)
        return v
    }

    /** Kopiert das gewählte Bild verkleinert in den App-Speicher. */
    fun importImage(ctx: Context, uri: Uri): Boolean {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 2400 || bounds.outHeight / sample > 1400) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return false
            FileOutputStream(customFile(ctx)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Carbon-Optik: kleines Köper-Muster, das sich wiederholt. */
    private fun carbon(ctx: Context): Drawable {
        val c = ctx.dp(5).coerceAtLeast(3)
        val bmp = Bitmap.createBitmap(c * 2, c * 2, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Paint()
        val hi = 0xFF3C3C3F.toInt()
        val lo = 0xFF0A0A0B.toInt()
        fun cell(x: Int, y: Int, horizontal: Boolean) {
            val l = (x * c).toFloat()
            val t = (y * c).toFloat()
            p.shader = if (horizontal) {
                LinearGradient(l, t, l + c, t, hi, lo, Shader.TileMode.CLAMP)
            } else {
                LinearGradient(l, t, l, t + c, hi, lo, Shader.TileMode.CLAMP)
            }
            cv.drawRect(l, t, l + c, t + c, p)
        }
        cell(0, 0, true)
        cell(1, 1, true)
        cell(1, 0, false)
        cell(0, 1, false)
        val d = BitmapDrawable(ctx.resources, bmp)
        d.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        return d
    }
}

/** Isometrische Würfel in drei Helligkeiten, wirkt räumlich. */
private class CubesDrawable(private val s: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    private fun quad(
        c: Canvas, color: Int,
        x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, x4: Float, y4: Float
    ) {
        path.reset()
        path.moveTo(x1, y1)
        path.lineTo(x2, y2)
        path.lineTo(x3, y3)
        path.lineTo(x4, y4)
        path.close()
        paint.color = color
        c.drawPath(path, paint)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawColor(0xFF0A121A.toInt())
        val w = (Math.sqrt(3.0) * s).toFloat()
        val rowH = 1.5f * s
        var row = 0
        var y = b.top - s
        while (y < b.bottom + s) {
            var x = b.left - w + (if (row % 2 == 0) 0f else w / 2f)
            while (x < b.right + w) {
                // oben, links, rechts
                quad(canvas, 0xFF22364A.toInt(), x, y - s, x + w / 2, y - s / 2, x, y, x - w / 2, y - s / 2)
                quad(canvas, 0xFF152433.toInt(), x - w / 2, y - s / 2, x, y, x, y + s, x - w / 2, y + s / 2)
                quad(canvas, 0xFF0D1824.toInt(), x, y, x + w / 2, y - s / 2, x + w / 2, y + s / 2, x, y + s)
                x += w
            }
            y += rowH
            row++
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/** Tunnel mit Tiefenwirkung: ineinander geschachtelte Rahmen, nach innen dunkler. */
private class TunnelDrawable : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val steps = 16

    private fun shade(base: Int, k: Int): Int {
        var f = 1f - 0.88f * k / steps
        if (k % 2 == 1) f *= 0.8f
        val r = ((base shr 16 and 0xFF) * f).toInt()
        val g = ((base shr 8 and 0xFF) * f).toInt()
        val bl = ((base and 0xFF) * f).toInt()
        return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or bl
    }

    private fun quad(
        c: Canvas, color: Int,
        x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, x4: Float, y4: Float
    ) {
        path.reset()
        path.moveTo(x1, y1)
        path.lineTo(x2, y2)
        path.lineTo(x3, y3)
        path.lineTo(x4, y4)
        path.close()
        paint.color = color
        c.drawPath(path, paint)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawColor(0xFF02080B.toInt())
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        val hw = b.width() / 2f
        val hh = b.height() / 2f
        fun scale(k: Int): Float {
            val t = 1f - k.toFloat() / steps
            return t * t * 0.9f + t * 0.1f
        }
        for (k in 0 until steps) {
            val a = scale(k)
            val n = scale(k + 1)
            val l0 = cx - hw * a
            val r0 = cx + hw * a
            val t0 = cy - hh * a
            val b0 = cy + hh * a
            val l1 = cx - hw * n
            val r1 = cx + hw * n
            val t1 = cy - hh * n
            val b1 = cy + hh * n
            quad(canvas, shade(0xFF1A5E6A.toInt(), k), l0, t0, r0, t0, r1, t1, l1, t1) // oben
            quad(canvas, shade(0xFF0C3138.toInt(), k), l0, b0, r0, b0, r1, b1, l1, b1) // unten
            quad(canvas, shade(0xFF124852.toInt(), k), l0, t0, l1, t1, l1, b1, l0, b0) // links
            quad(canvas, shade(0xFF124852.toInt(), k), r0, t0, r1, t1, r1, b1, r0, b0) // rechts
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
