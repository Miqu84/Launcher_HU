package de.miqu.launcher

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Gibt die aktuelle Dimm-Stufe als einzelne Zahl bekannt (0 = nicht gedimmt, sonst Deckkraft der
 * Überlagerung bis 235), damit die Lautstärkeleiste (Modul „VolumeBar AV“) sich mit abdunkeln kann.
 * Es werden keine weiteren Daten herausgegeben.
 */
class DimProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor {
        val c = MatrixCursor(arrayOf("alpha"))
        c.addRow(arrayOf<Any>(context?.let { Dimmer.currentAlpha(it) } ?: 0))
        return c
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
