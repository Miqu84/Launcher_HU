package de.miqu.launcher

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

/** Merkt einen begonnenen Autostart, falls die HU die App mittendrin beendet. */
object AutostartState {
    private const val MAX_AGE_MS = 120000L
    private const val MAX_TRIES = 2

    /** Läuft der Autostart in diesem Prozess? Nach einem Neustart der App ist das wieder false. */
    @Volatile var running = false

    private fun boot(ctx: Context) = Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, -1)

    fun begin(ctx: Context) {
        val p = Prefs(ctx)
        running = true
        p.pendingBoot = boot(ctx)
        p.pendingAt = SystemClock.elapsedRealtime()
    }

    fun end(ctx: Context) {
        val p = Prefs(ctx)
        running = false
        p.pendingAt = -1L
        p.pendingTries = 0
    }

    /** Wurde ein Autostart abgebrochen, der noch nachgeholt werden soll? */
    fun interrupted(ctx: Context): Boolean {
        if (running) return false
        val p = Prefs(ctx)
        val at = p.pendingAt
        if (at < 0 || p.pendingBoot != boot(ctx) || p.pendingTries >= MAX_TRIES) return false
        return SystemClock.elapsedRealtime() - at in 0..MAX_AGE_MS
    }
}
