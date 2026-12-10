package de.miqu.launcher

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView

/** Einrichtungs-Assistent: führt durch alle Rechte und Hilfen, ohne Root. */
class SetupWizard(private val a: MainActivity) {

    private class Step(
        val title: String,
        val text: () -> String,
        val check: (() -> Boolean)? = null,
        val actions: List<Pair<String, () -> Unit>> = emptyList()
    )

    private val red = 0xFFFF6B6B.toInt()

    private val steps: List<Step> = listOf(
        Step(
            "Willkommen",
            {
                "In wenigen Schritten richtest du alle Rechte und Hilfen ein. " +
                    "Alles geht ohne Root. Jeden Schritt kannst du überspringen und später " +
                    "unter Einstellungen > Einrichtung nachholen."
            }
        ),
        Step(
            "Standard-Startbildschirm",
            {
                "Damit die Home-Taste den MiQu Launcher öffnet, wähle ihn als " +
                    "Startbildschirm und dann „Immer“."
            },
            { Status.isDefaultLauncher(a) },
            listOf("Startbildschirm wählen" to {
                a.openSafely(Intent(Settings.ACTION_HOME_SETTINGS))
            })
        ),
        Step(
            "Standort",
            { "Für den Tacho (km/h), die eingebaute Karte und das Wetter." },
            { Status.hasLocation(a) },
            listOf(
                "Standort erlauben" to { a.requestLocationIfNeeded() },
                "App-Info öffnen (falls nichts passiert)" to { a.openAppInfo(a.packageName) }
            )
        ),
        Step(
            "Benachrichtigungszugriff",
            {
                "Damit die Musik-Kachel Titel, Cover und Tasten der laufenden Musik-App zeigt. " +
                    "Schalte „MiQu Launcher“ ein. Ist der Schalter grau: In der App-Info oben " +
                    "rechts die drei Punkte öffnen, „Eingeschränkte Einstellungen zulassen“ " +
                    "wählen und dann zurückgehen."
            },
            { Status.hasNotifAccess(a) },
            listOf(
                "Benachrichtigungszugriff öffnen" to {
                    a.openSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                "App-Info öffnen (Eingeschränkte Einstellungen)" to { a.openAppInfo(a.packageName) }
            )
        ),
        Step(
            "Bedienungshilfe",
            {
                "Damit der Launcher das Navi-Fenster auf die Navi-Kachel schieben kann. " +
                    "Der Dienst liest nur, welche App in welchem Fenster läuft. Schalte " +
                    "„MiQu Launcher“ ein. Ist der Schalter grau, hilft wieder „Eingeschränkte " +
                    "Einstellungen zulassen“ in der App-Info."
            },
            { Status.a11yEnabled(a) },
            listOf(
                "Bedienungshilfe öffnen" to {
                    a.openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                "App-Info öffnen (Eingeschränkte Einstellungen)" to { a.openAppInfo(a.packageName) }
            )
        ),
        Step(
            "Freeform-Fenster (optional)",
            {
                "Damit Maps oder Waze als schwebendes Fenster in der Navi-Kachel läuft, muss " +
                    "Freeform an sein: Entwickleroptionen > „Freiform-Fenster aktivieren“ und " +
                    "„Aktivitätengröße darf immer angepasst werden“, danach neu starten. " +
                    "Ohne Freeform nutzt du die eingebaute Karte, sie läuft ohne all das."
            },
            { Status.freeformOn(a) },
            listOf(
                "Entwickleroptionen öffnen" to { a.openDeveloperOptions() },
                "Freeform-Status anzeigen" to { a.showFreeformStatus() }
            )
        ),
        Step(
            "Navigation und Musik",
            {
                "Wähle deine Navigations-App (Maps, Waze, ...) und deine Musik-App. " +
                    "Ein Tipp auf die Musik-Kachel öffnet dann diese App."
            },
            null,
            listOf(
                "Navigations-App wählen" to { a.chooseNavApp() },
                "Musik-App wählen" to { a.chooseMediaApp() }
            )
        ),
        Step(
            "Fertig",
            { summary() }
        )
    )

    private var idx = 0
    private lateinit var dialog: Dialog
    private lateinit var body: LinearLayout

    private fun summary(): String {
        val sb = StringBuilder()
        for (s in steps) {
            val c = s.check ?: continue
            sb.append(tr(if (c()) "Erledigt" else "Offen")).append(": ").append(tr(s.title)).append("\n")
        }
        sb.append("\n").append(tr("Alles Offene findest du jederzeit unter Einstellungen > Einrichtung."))
        return sb.toString()
    }

    fun show() {
        a.prefs.setupDone = true
        body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(a)
        scroll.addView(body)
        dialog = styledDialog(a, "Einrichtung", scroll, 780, false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnDismissListener { if (a.wizard === this) a.wizard = null }
        render()
    }

    /** Aktualisiert den Schritt, z. B. nach der Rückkehr aus den Systemeinstellungen. */
    fun refresh() {
        if (::dialog.isInitialized && dialog.isShowing) render()
    }

    private fun finish() {
        dialog.dismiss()
        a.wizard = null
        a.refreshSettings()
    }

    private fun render() {
        body.removeAllViews()
        val s = steps[idx]
        val last = idx == steps.size - 1

        val count = a.label(tr("Schritt %1\$d von %2\$d").format(idx + 1, steps.size), 15f, Colors.WHITE_70)
        count.setPadding(a.dp(8), 0, 0, a.dp(4))
        body.addView(count)

        val title = a.label(s.title, 26f, Colors.TEAL, true)
        title.setPadding(a.dp(8), 0, 0, a.dp(12))
        body.addView(title)

        val text = a.label(s.text(), 18f, Colors.TEXT)
        text.setPadding(a.dp(8), 0, a.dp(8), a.dp(16))
        body.addView(text)

        val ok = s.check?.invoke()
        if (ok != null && !last) {
            val st = a.label(
                "● " + tr(if (ok) "Erledigt" else "Noch offen"), 20f,
                if (ok) Colors.TEAL else red, true
            )
            st.setPadding(a.dp(8), 0, 0, a.dp(16))
            body.addView(st)
        }

        for ((label, act) in s.actions) {
            val lp = LinearLayout.LayoutParams(minOf(a.dp(440), a.dialogWidth(780) - a.dp(80)), a.dp(64))
            lp.bottomMargin = a.dp(10)
            lp.gravity = Gravity.CENTER_HORIZONTAL
            val btn = bigButton(a, label) { act() }
            btn.gravity = Gravity.CENTER
            body.addView(btn, lp)
        }

        val nav = LinearLayout(a)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER_HORIZONTAL
        val navW = minOf(a.dp(210), (a.dialogWidth(780) - a.dp(100)) / 2)
        if (idx > 0) {
            val lp = LinearLayout.LayoutParams(navW, a.dp(64))
            lp.rightMargin = a.dp(12)
            val backBtn = bigButton(a, "Zurück") {
                idx--
                render()
            }
            backBtn.gravity = Gravity.CENTER
            nav.addView(backBtn, lp)
        }
        val nextLabel = when {
            last -> "Fertig"
            ok == false -> "Überspringen"
            else -> "Weiter"
        }
        val nextBtn = bigButton(a, nextLabel, accent = ok != false) {
            if (last) {
                finish()
            } else {
                idx++
                render()
            }
        }
        nextBtn.gravity = Gravity.CENTER
        nav.addView(nextBtn, LinearLayout.LayoutParams(navW, a.dp(64)))
        val navLp = LinearLayout.LayoutParams(MATCH, WRAP)
        navLp.topMargin = a.dp(10)
        body.addView(nav, navLp)

        if (!last) {
            val quit = a.label("Einrichtung beenden", 16f, Colors.WHITE_70)
            quit.gravity = Gravity.CENTER
            quit.setPadding(0, a.dp(16), 0, a.dp(8))
            quit.isClickable = true
            quit.setOnClickListener { finish() }
            body.addView(quit, LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }
}
