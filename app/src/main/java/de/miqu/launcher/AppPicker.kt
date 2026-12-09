package de.miqu.launcher

import android.app.Activity
import android.app.AlertDialog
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

fun loadApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
        .filter { it.pkg != ctx.packageName }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

private class AppAdapter(private val ctx: Context, private val apps: List<AppEntry>) : BaseAdapter() {
    override fun getCount(): Int = apps.size
    override fun getItem(position: Int): Any = apps[position]
    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val app = apps[position]
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ctx.dp(6), ctx.dp(8), ctx.dp(6), ctx.dp(8))
            addView(
                ImageView(ctx).apply { setImageDrawable(app.icon) },
                LinearLayout.LayoutParams(ctx.dp(52), ctx.dp(52))
            )
            addView(ctx.label(app.label, 12f).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
            })
        }
    }
}

fun showAppPicker(activity: Activity, title: String, onPick: (AppEntry) -> Unit) {
    val apps = loadApps(activity)
    val grid = GridView(activity)
    grid.numColumns = 5
    grid.adapter = AppAdapter(activity, apps)
    val dialog = AlertDialog.Builder(activity)
        .setTitle(title)
        .setView(grid)
        .setNegativeButton("Abbrechen", null)
        .create()
    grid.setOnItemClickListener { _, _, position, _ ->
        dialog.dismiss()
        onPick(apps[position])
    }
    dialog.show()
    dialog.window?.setLayout(activity.dp(720), WRAP)
}
