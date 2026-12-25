package de.miqu.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.view.View

/**
 * Leere Tastatur, die nie benutzt wird. Sie ist nur angemeldet: Die Aufräum-Funktion mancher Head Units
 * beendet beim Ausschalten keine Apps, die eine Tastatur mitbringen (bewährt in "Telefon und Kontakte").
 * Angemeldet ist sie nur, solange der Autostart nach dem Schlafmodus gewünscht ist.
 */
class HuInputMethodService : InputMethodService() {
    override fun onCreateInputView(): View? = null

    companion object {
        fun setEnabled(ctx: Context, on: Boolean) {
            try {
                val pm = ctx.packageManager
                val cn = ComponentName(ctx, HuInputMethodService::class.java)
                val want = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                if (pm.getComponentEnabledSetting(cn) == want) return
                pm.setComponentEnabledSetting(cn, want, PackageManager.DONT_KILL_APP)
                Logger.log(ctx, "Tastatur-Schutz: " + (if (on) "angemeldet" else "abgemeldet"))
            } catch (e: Exception) {
                Logger.log(ctx, "Tastatur-Schutz: " + e.javaClass.simpleName)
            }
        }
    }
}
