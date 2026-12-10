package de.miqu.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat

/** Prüft, welche Rechte und Hilfen schon eingerichtet sind. */
object Status {
    fun isDefaultLauncher(ctx: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = ctx.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return info?.activityInfo?.packageName == ctx.packageName
    }

    fun hasLocation(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun hasNotifAccess(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun a11yEnabled(ctx: Context): Boolean {
        if (WindowPlacerService.instance != null) return true
        val list = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return list.contains(ctx.packageName + "/")
    }

    fun freeformOn(ctx: Context): Boolean =
        Settings.Global.getInt(ctx.contentResolver, "enable_freeform_support", 0) == 1

    fun secureSettings(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
}

fun Context.openSafely(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(
            this, tr("Diese Einstellung ist auf dieser Head Unit nicht erreichbar"),
            Toast.LENGTH_LONG
        ).show()
    }
}

fun Context.openAppInfo(pkg: String) {
    openSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
}

fun Context.appLabel(pkg: String?): String {
    if (pkg == null) return "Nicht festgelegt, zum Auswählen tippen"
    return try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }
}
