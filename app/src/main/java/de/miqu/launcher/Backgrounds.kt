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
    class Preset(val name: String, val res: Int = 0, val make: (Context) -> Drawable = { ColorDrawable(Colors.BG) })

    private fun grad(c1: Int, c2: Int): (Context) -> Drawable = {
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2))
    }

    /**
     * Die Reihenfolge bleibt fest, die Nummer wird gespeichert. Neue Hintergründe nur hinten anhängen.
     * (Nummern vor Version 1.10: 0 Standard, 1 Tiefsee, 2 Nordlicht, 3 Dämmerung, 6 Graphit, siehe Prefs.background)
     */
    val presets = listOf(
        Preset("Standard") { ColorDrawable(Colors.BG) },
        Preset("Tiefsee", make = grad(0xFF04121F.toInt(), 0xFF0E4A5C.toInt())),
        Preset("Nordlicht", make = grad(0xFF06161C.toInt(), 0xFF138A72.toInt())),
        Preset("Dämmerung", make = grad(0xFF140A28.toInt(), 0xFF5A2D82.toInt())),
        Preset("Graphit", make = grad(0xFF0E0F11.toInt(), 0xFF3A3F45.toInt())),
        Preset("Schwarzer Sand", R.drawable.bg_sand),
        Preset("Blaue Glut", R.drawable.bg_blueorange),
        Preset("Neon-Strömung", R.drawable.bg_neon),
        Preset("Sechsecke", R.drawable.bg_hex),
        Preset("Nachtblau", R.drawable.bg_night),
        Preset("Nachtblau 2", R.drawable.bg_night2)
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
        if (p.res != 0) {
            val iv = ImageView(ctx)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setImageResource(p.res)
            return iv
        }
        val v = View(ctx)
        v.background = p.make(ctx)
        return v
    }

    /** Kleine Vorschau eines Hintergrunds ([key] = Nummer oder "custom") mit runden Ecken. */
    fun thumb(ctx: Context, key: String, wPx: Int, hPx: Int): View {
        val iv = ImageView(ctx)
        iv.background = roundedBg(Colors.CARD, ctx.dp(10).toFloat())
        iv.clipToOutline = true
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
        fun decode(load: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            load(b)
            var sample = 1
            while (b.outWidth / (sample * 2) >= wPx * 2 && b.outHeight / (sample * 2) >= hPx * 2) sample *= 2
            return load(BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (key == CUSTOM) {
            val f = customFile(ctx)
            val bmp = if (f.exists()) decode { BitmapFactory.decodeFile(f.path, it) } else null
            if (bmp != null) iv.setImageBitmap(bmp)
            return iv
        }
        val p = presets.getOrNull(key.toIntOrNull() ?: 0) ?: presets[0]
        if (p.res != 0) {
            val bmp = decode { BitmapFactory.decodeResource(ctx.resources, p.res, it) }
            if (bmp != null) iv.setImageBitmap(bmp)
        } else {
            iv.scaleType = ImageView.ScaleType.FIT_XY
            iv.setImageDrawable(p.make(ctx))
        }
        return iv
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
}
