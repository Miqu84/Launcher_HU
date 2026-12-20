package de.miqu.launcher

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Freiwillige Spende über Ko-fi (Assistent und Einstellungen > Info und Hilfe). */
object Donate {
    const val KOFI_URL = "https://ko-fi.com/miqu84"
    private val AMOUNTS = listOf(1, 2, 5, 10)

    /** Betrag wählen, dann weiter zu Ko-fi. Der Betrag wird an die Ko-fi-Adresse angehängt (Ko-fi: "Add /(amount)"). */
    fun show(a: MainActivity) {
        var chosen = 0
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.addView(a.label(
            tr("Der Launcher ist kostenlos. Eine Spende ist freiwillig und läuft über Ko-fi."),
            17f, Colors.WHITE_70
        ).apply { setPadding(0, 0, 0, a.dp(14)) })

        val tiles = mutableListOf<Pair<TextView, Int>>()
        val input = android.widget.EditText(a)
        var go: TextView? = null
        fun refresh() {
            for ((v, amt) in tiles) {
                val on = amt == chosen
                v.background = roundedBg(if (on) Colors.TEAL else Colors.CARD, a.dp(14).toFloat())
                v.setTextColor(if (on) Colors.ON_ACCENT else Colors.TEXT)
            }
            go?.alpha = if (chosen > 0) 1f else 0.4f
        }
        val grid = LinearLayout(a)
        grid.orientation = LinearLayout.HORIZONTAL
        for (amt in AMOUNTS) {
            val t = a.label("$amt €", 24f, Colors.TEXT, true).apply {
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener {
                    chosen = amt
                    input.setText("")
                    refresh()
                }
            }
            tiles.add(t to amt)
            grid.addView(t, LinearLayout.LayoutParams(0, a.dp(64), 1f).apply { marginEnd = a.dp(8) })
        }
        box.addView(grid)

        input.hint = tr("Eigenen Betrag eingeben (€)")
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        input.setSingleLine()
        input.setTextColor(Colors.TEXT)
        input.setHintTextColor(Colors.WHITE_70)
        input.textSize = 20f
        input.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12))
        input.background = roundedBg(Colors.CARD, a.dp(14).toFloat())
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val n = s?.toString()?.trim()?.toIntOrNull() ?: 0
                if (n > 0) {
                    chosen = n.coerceAtMost(500)
                    refresh()
                } else if (!s.isNullOrEmpty()) {
                    chosen = 0
                    refresh()
                }
            }
        })
        box.addView(input, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = a.dp(12) })

        var dlg: android.app.Dialog? = null
        val goBtn = bigButton(a, tr("Weiter zu Ko-fi"), true) {
            if (chosen > 0) {
                dlg?.dismiss()
                a.openSafely(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("$KOFI_URL/$chosen")))
            }
        }
        goBtn.gravity = Gravity.CENTER
        go = goBtn
        box.addView(goBtn, LinearLayout.LayoutParams(MATCH, a.dp(64)).apply { topMargin = a.dp(16) })
        refresh()
        dlg = styledDialog(a, tr("Freiwillig spenden"), box, 640)
    }
}

/** Einrichtungs-Assistent: führt durch alle Rechte und Hilfen, ohne Root. */
class SetupWizard(private val a: MainActivity) {

    private class Step(
        val title: String,
        val text: () -> String,
        val check: (() -> Boolean)? = null,
        val actions: List<Pair<String, () -> Unit>> = emptyList(),
        val icon: Int? = null
    )

    private val red = 0xFFFF6B6B.toInt()

    private val baseSteps: List<Step> = listOf(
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
                "Damit die Home-Taste den MiQu Car Launcher öffnet, wähle ihn als " +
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
                "Standort erlauben" to {
                    if (Status.hasLocation(a)) {
                        android.widget.Toast.makeText(a, tr("Der Standort ist schon erlaubt"), android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        a.requestLocationIfNeeded()
                    }
                },
                "App-Info öffnen (falls nichts passiert)" to { a.openAppInfo(a.packageName) }
            )
        ),
        Step(
            "Benachrichtigungszugriff",
            {
                "Damit die Musik-Kachel Titel, Cover und Tasten zeigt und die Karte den nächsten Navi-Hinweis einblendet. " +
                    "Zuerst: In der App-Info oben rechts die drei Punkte öffnen, „Eingeschränkte Einstellungen zulassen“ " +
                    "wählen und zurückgehen. Danach den Benachrichtigungszugriff öffnen und „MiQu Car Launcher“ einschalten."
            },
            { Status.hasNotifAccess(a) },
            listOf(
                "App-Info öffnen (Eingeschränkte Einstellungen)" to { a.openAppInfo(a.packageName) },
                "Benachrichtigungszugriff öffnen" to {
                    a.openSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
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
            "Nachrichten vom Handy",
            {
                "Optional: Nachrichten (WhatsApp, SMS ...) vom Handy im Launcher lesen und per Sprache beantworten. " +
                    "Installiere dazu auf dem Handy die App „MiQu Nachrichten“ (sie liegt im selben GitHub-Release wie dieser Launcher), " +
                    "öffne sie, erlaube dort den Benachrichtigungszugriff und gib hier den angezeigten Code ein. " +
                    "Die HU muss im Hotspot des Handys hängen. " +
                    "Wichtig: Nach einem Update der Handy-App den Benachrichtigungszugriff am Handy einmal aus- und wieder einschalten."
            },
            { a.prefs.phoneCode.isNotEmpty() },
            listOf("Code eingeben" to { a.choosePhone() })
        ),
        Step(
            "Fertig",
            { summary() }
        )
    )

    /** Nur bei der Ersteinrichtung: freiwillige Spende vor dem Abschluss */
    private val donateStep = Step(
        "Freiwillige Spende",
        {
            "Der Launcher ist kostenlos. Wenn er dir gefällt, freue ich mich über eine freiwillige " +
                "Spende über Ko-fi. Das ist völlig optional, du kannst den Schritt einfach überspringen. " +
                "Den Link findest du jederzeit unter Einstellungen > Info und Hilfe."
        },
        null,
        listOf("Über Ko-fi spenden" to { Donate.show(a) }),
        R.drawable.ic_donate
    )

    private var steps: List<Step> = baseSteps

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
        steps = if (!a.prefs.setupDone) {
            baseSteps.dropLast(1) + donateStep + baseSteps.last()
        } else {
            baseSteps
        }
        // Nach dem Wechsel des Standard-Launchers startet die App neu: dann beim gleichen Schritt weitermachen
        idx = a.prefs.wizardStep.coerceIn(0, steps.size - 1)
        a.prefs.wizardStep = idx
        body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(a)
        scroll.addView(body)
        dialog = styledDialog(a, "Einrichtung", scroll, 780, false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnDismissListener {
            if (a.wizard === this) a.wizard = null
            a.prefs.wizardStep = -1
            a.prefs.setupDone = true
        }
        render()
    }

    /** Aktualisiert den Schritt, z. B. nach der Rückkehr aus den Systemeinstellungen. */
    fun refresh() {
        if (::dialog.isInitialized && dialog.isShowing) render()
    }

    private fun finish() {
        a.prefs.wizardStep = -1
        a.prefs.setupDone = true
        dialog.dismiss()
        a.wizard = null
        a.refreshSettings()
    }

    private fun render() {
        a.prefs.wizardStep = idx
        body.removeAllViews()
        val s = steps[idx]
        val last = idx == steps.size - 1

        val count = a.label(tr("Schritt %1\$d von %2\$d").format(idx + 1, steps.size), 15f, Colors.WHITE_70)
        count.setPadding(a.dp(8), 0, 0, a.dp(4))
        body.addView(count)

        val title = a.label(s.title, 26f, Colors.TEAL, true)
        title.setPadding(a.dp(8), 0, 0, a.dp(12))
        body.addView(title)

        if (s.icon != null) {
            val img = android.widget.ImageView(a)
            img.setImageResource(s.icon)
            body.addView(img, LinearLayout.LayoutParams(a.dp(72), a.dp(72)).apply {
                leftMargin = a.dp(8); bottomMargin = a.dp(12)
            })
        }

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
