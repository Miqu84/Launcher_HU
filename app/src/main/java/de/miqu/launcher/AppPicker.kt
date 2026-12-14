package de.miqu.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout

data class AppEntry(val label: String, val pkg: String, val icon: Drawable, val system: Boolean = false)

/**
 * Zwischenspeicher für die App-Liste (Namen und Symbole). Das Laden aller Symbole dauert
 * mehrere Sekunden, deshalb passiert es einmal im Hintergrund und nicht bei jedem Öffnen.
 */
object AppCache {
    @Volatile
    private var all: List<AppEntry>? = null
    @Volatile
    private var loading = false

    private fun build(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map {
                val sys = (it.activityInfo.applicationInfo.flags and
                    (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm), sys)
            }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    /** Liste im Hintergrund vorbereiten (beim Start und nach Installation oder Entfernung von Apps). */
    fun warm(ctx: Context) {
        if (all != null || loading) return
        loading = true
        val app = ctx.applicationContext
        Thread {
            try {
                all = build(app)
            } catch (e: Exception) {
                // beim nächsten Öffnen erneut versuchen
            } finally {
                loading = false
            }
        }.start()
    }

    fun invalidate(ctx: Context) {
        all = null
        warm(ctx)
    }

    fun get(ctx: Context): List<AppEntry> {
        all?.let { return it }
        val list = build(ctx)
        all = list
        return list
    }
}

/** Eingebaute Datei-App des Systems (an Paketname oder Name erkannt). */
private fun isSystemFileManager(e: AppEntry): Boolean {
    if (!e.system) return false
    val p = e.pkg.lowercase()
    val parts = listOf("documentsui", "filemanager", "fileexplorer", "file.manager", "filebrowser", "nbu.files", "explorer")
    if (parts.any { p.contains(it) }) return true
    return e.label.lowercase().trim() in setOf("dateien", "files", "dateimanager", "datei-manager", "file manager", "filemanager", "datei manager")
}

fun loadApps(ctx: Context, includeHidden: Boolean = false): List<AppEntry> {
    val prefs = Prefs(ctx)
    val hidden = if (includeHidden) emptySet() else prefs.hidden
    // Eigener Dateimanager gewählt: die Datei-Apps des Systems im Raster ausblenden
    val all = AppCache.get(ctx)
    val fm = if (includeHidden) null else prefs.fileManagerFrom(all)
    return all.filter {
        it.pkg !in hidden && !(fm != null && it.pkg != fm && isSystemFileManager(it))
    }
}

private class AppAdapter(
    private val ctx: Context,
    private val apps: List<AppEntry>,
    private val iconPx: Int,
    private val labelSp: Float
) : BaseAdapter() {
    override fun getCount(): Int = apps.size
    override fun getItem(position: Int): Any = apps[position]
    override fun getItemId(position: Int): Long = position.toLong()

    private class Holder(val icon: ImageView, val name: android.widget.TextView)

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val app = apps[position]
        val row: View
        val h: Holder
        if (convertView != null && convertView.tag is Holder) {
            row = convertView
            h = convertView.tag as Holder
        } else {
            val icon = ImageView(ctx)
            val name = ctx.label("", labelSp).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setPadding(0, ctx.dp(4), 0, 0)
            }
            row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(ctx.dp(6), ctx.dp(10), ctx.dp(6), ctx.dp(10))
                addView(icon, LinearLayout.LayoutParams(iconPx, iconPx))
                addView(name)
            }
            h = Holder(icon, name)
            row.tag = h
        }
        h.icon.setImageDrawable(app.icon)
        h.name.text = app.label
        return row
    }
}

private object AppPickerGuard {
    var current: android.app.Dialog? = null
    var shownAt = 0L
}

/**
 * Zeigt die Apps als Raster. Mit [onLongPress] öffnet ein langer Tipp statt der Auswahl
 * ein eigenes Menü (z. B. App-Info, Verstecken).
 */
fun showAppPicker(
    activity: Activity,
    title: String,
    source: List<AppEntry>? = null,
    onLongPress: ((AppEntry) -> Unit)? = null,
    onPick: (AppEntry) -> Unit
) {
    // Mehrfaches Tippen darf die Übersicht nicht mehrfach öffnen
    val now = android.os.SystemClock.uptimeMillis()
    if (AppPickerGuard.current?.isShowing == true || now - AppPickerGuard.shownAt < 600L) return
    AppPickerGuard.shownAt = now
    val apps = source ?: loadApps(activity)
    val grid = GridView(activity)
    val cols = Prefs(activity).appColumns.coerceIn(3, 8)
    val widthDp = (cols * 150).coerceAtLeast(820)
    val colPx = activity.dialogWidth(widthDp) / cols
    val iconPx = (colPx * 0.52f).toInt().coerceIn(activity.dp(32), activity.dp(96))
    val labelSp = when {
        cols <= 5 -> 15f
        cols == 6 -> 13f
        else -> 12f
    }
    grid.numColumns = cols
    grid.adapter = AppAdapter(activity, apps, iconPx, labelSp)
    val dialog = styledDialog(activity, title, grid, widthDp)
    AppPickerGuard.current = dialog
    AppPickerGuard.shownAt = android.os.SystemClock.uptimeMillis()
    grid.setOnItemClickListener { _, _, position, _ ->
        dialog.dismiss()
        onPick(apps[position])
    }
    if (onLongPress != null) {
        grid.setOnItemLongClickListener { _, _, position, _ ->
            dialog.dismiss()
            onLongPress(apps[position])
            true
        }
    }
}
