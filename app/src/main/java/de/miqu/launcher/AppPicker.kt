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

data class AppEntry(val label: String, val pkg: String, val icon: Drawable)

fun loadApps(ctx: Context, includeHidden: Boolean = false): List<AppEntry> {
    val pm = ctx.packageManager
    val hidden = if (includeHidden) emptySet() else Prefs(ctx).hidden
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
        .filter { it.pkg != ctx.packageName && it.pkg !in hidden }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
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

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val app = apps[position]
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ctx.dp(6), ctx.dp(10), ctx.dp(6), ctx.dp(10))
            addView(
                ImageView(ctx).apply { setImageDrawable(app.icon) },
                LinearLayout.LayoutParams(iconPx, iconPx)
            )
            addView(ctx.label(app.label, labelSp).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setPadding(0, ctx.dp(4), 0, 0)
            })
        }
    }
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
