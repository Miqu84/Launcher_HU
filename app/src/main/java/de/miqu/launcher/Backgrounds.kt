package de.miqu.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** Hintergründe: selbst erzeugte Farbverläufe (lizenzfrei) oder ein eigenes Bild. */
object Backgrounds {
    class Preset(val name: String, val c1: Int, val c2: Int)

    val presets = listOf(
        Preset("Nachtblau (Standard)", 0xFF0B1116.toInt(), 0xFF0B1116.toInt()),
        Preset("Tiefsee", 0xFF04121F.toInt(), 0xFF0E4A5C.toInt()),
        Preset("Nordlicht", 0xFF06161C.toInt(), 0xFF138A72.toInt()),
        Preset("Dämmerung", 0xFF140A28.toInt(), 0xFF5A2D82.toInt()),
        Preset("Glut", 0xFF140808.toInt(), 0xFF8A2F1A.toInt()),
        Preset("Wald", 0xFF06120B.toInt(), 0xFF2F6B3F.toInt()),
        Preset("Graphit", 0xFF0E0F11.toInt(), 0xFF3A3F45.toInt())
    )

    const val CUSTOM = "custom"

    private fun customFile(ctx: Context) = File(ctx.filesDir, "background.jpg")

    fun hasCustom(ctx: Context): Boolean = customFile(ctx).exists()

    fun drawable(ctx: Context, prefs: Prefs): Drawable {
        val id = prefs.background
        if (id == CUSTOM) {
            val f = customFile(ctx)
            if (f.exists()) {
                val bmp = BitmapFactory.decodeFile(f.path)
                if (bmp != null) return BitmapDrawable(ctx.resources, bmp)
            }
        }
        val p = presets.getOrNull(id.toIntOrNull() ?: 0) ?: presets[0]
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(p.c1, p.c2))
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
