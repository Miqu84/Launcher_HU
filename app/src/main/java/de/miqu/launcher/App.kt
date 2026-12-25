package de.miqu.launcher

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Protokolliert jeden Neustart der App und warum der vorige Prozess beendet wurde. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        I18n.lang = I18n.resolve(Prefs(this).language)
        Logger.log(this, "App-Prozess gestartet")
        logLastExit()
        // Den Aufwach-Dienst schon hier starten: nach einem Zwangsbeenden ist der Launcher oft noch nicht sichtbar
        WakeService.sync(this)
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            val at = e.stackTrace.firstOrNull { it.className.startsWith("de.miqu") }
            Logger.log(this, "Absturz: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120) +
                (if (at != null) " (" + at.fileName + ":" + at.lineNumber + ")" else ""))
            next?.uncaughtException(t, e)
        }
    }

    private fun logLastExit() {
        if (Build.VERSION.SDK_INT < 30) return
        try {
            val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
            val x = am.getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull() ?: return
            val time = SimpleDateFormat("dd.MM. HH:mm:ss", Locale.GERMANY).format(Date(x.timestamp))
            Logger.log(this, "Voriger Prozess beendet um " + time + ": Grund " + x.reason +
                ", Status " + x.status + " (" + (x.description ?: "ohne Angabe") + ")")
        } catch (e: Exception) {
            Logger.log(this, "Grund des Neustarts nicht lesbar (" + e.javaClass.simpleName + ")")
        }
    }
}
