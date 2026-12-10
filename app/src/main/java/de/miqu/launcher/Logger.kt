package de.miqu.launcher

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Einfaches Ereignisprotokoll in einer Datei, damit Fehler leicht geteilt werden koennen. */
object Logger {
    private const val FILE = "launcher.log"
    private const val MAX = 60000

    @Synchronized
    fun log(ctx: Context, msg: String) {
        try {
            val f = File(ctx.filesDir, FILE)
            if (f.length() > MAX) {
                f.writeText(f.readText().takeLast(MAX / 2))
            }
            val time = SimpleDateFormat("dd.MM. HH:mm:ss", Locale.GERMANY).format(Date())
            f.appendText("$time  $msg\n")
        } catch (e: Exception) {
            // Protokoll darf nie zum Absturz fuehren
        }
    }

    @Synchronized
    fun read(ctx: Context): String =
        try {
            File(ctx.filesDir, FILE).readText()
        } catch (e: Exception) {
            ""
        }
}
