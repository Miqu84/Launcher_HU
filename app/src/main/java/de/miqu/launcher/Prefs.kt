package de.miqu.launcher

import android.content.Context
import android.content.SharedPreferences

class Prefs(ctx: Context) {
    private val sp: SharedPreferences =
        ctx.getSharedPreferences("miqu_launcher", Context.MODE_PRIVATE)

    fun slot(i: Int): TileType =
        TileType.fromId(sp.getString("slot_$i", null) ?: DEFAULT_SLOTS[i])

    fun setSlot(i: Int, type: TileType) {
        sp.edit().putString("slot_$i", type.id).apply()
    }

    /** Element Nr. i (0 bis 4) der Status-Kachel; leer = nicht belegt. Standard: WLAN und Helligkeit */
    fun statusItem(i: Int): String =
        sp.getString("status_item_$i", null) ?: when (i) { 0 -> "speed"; 1 -> "wifi"; 2 -> "bright"; else -> "" }

    fun setStatusItem(i: Int, id: String) {
        sp.edit().putString("status_item_$i", id).apply()
    }

    /** Einmalig: die Geschwindigkeit war früher fest in der Status-Kachel und wird jetzt als erstes Element gewählt. */
    fun migrateStatusSpeed() {
        if (sp.getBoolean("status_speed_mig", false)) return
        sp.edit().putBoolean("status_speed_mig", true).apply()
        val cur = (0 until StatusItems.MAX).map { statusItem(it) }.filter { it.isNotEmpty() }
        if ("speed" in cur) return
        val list = (listOf("speed") + cur).take(StatusItems.MAX)
        for (i in 0 until StatusItems.MAX) setStatusItem(i, list.getOrElse(i) { "" })
    }

    /** Gewählte Elemente der Status-Kachel in der Reihenfolge der Anzeige */
    fun statusItems(): List<String> = (0 until StatusItems.MAX).map { statusItem(it) }.filter { it.isNotEmpty() }

    /** Maps-Hinweis ausblenden, solange der Startbildschirm vorne ist (Versuch, das System kann es verweigern) */
    var hideNavNotif: Boolean
        get() = sp.getBoolean("hide_nav_notif", false)
        set(v) { sp.edit().putBoolean("hide_nav_notif", v).apply() }

    /** Gespeicherte Ziele für den Pfeil im Dock: Name und Adresse */
    /** contact = true: aus dem Telefonbuch des Handys geladen, wird beim nächsten Laden ersetzt */
    class Destination(val name: String, val address: String, val contact: Boolean = false)

    fun destinations(): List<Destination> = try {
        val a = org.json.JSONArray(sp.getString("destinations", "[]"))
        (0 until a.length()).map { val o = a.getJSONObject(it); Destination(o.optString("n"), o.optString("a"), o.optBoolean("c")) }
            .filter { it.address.isNotBlank() }
    } catch (e: Exception) { emptyList() }

    fun setDestinations(list: List<Destination>) {
        val a = org.json.JSONArray()
        for (x in list) a.put(org.json.JSONObject().put("n", x.name).put("a", x.address).put("c", x.contact))
        sp.edit().putString("destinations", a.toString()).apply()
    }

    var navPackage: String?
        get() = sp.getString("nav_pkg", null)
        set(v) {
            sp.edit().putString("nav_pkg", v).apply()
        }

    /** 0 = Kachel links, 1 = rechts, 2 = Mitte, 3 und 4 = zwei niedrige oben, 5 = zwei große, 6 = zwei große mit drei gleich großen darunter */
    var layoutMode: Int
        get() = sp.getInt("layout_mode", 0).let { if (it > 9) 0 else it }
        set(v) {
            sp.edit().putInt("layout_mode", v).apply()
        }

    /** Helligkeit: "auto" (nach Sonnenstand), "day" oder "night" */
    var dimMode: String
        get() = sp.getString("dim_mode", "auto") ?: "auto"
        set(v) { sp.edit().putString("dim_mode", v).apply() }

    /** Dimm-Methode: "overlay" (Überlagerung) oder "system" (Systemhelligkeit) */
    var dimMethod: String
        get() = sp.getString("dim_method", "overlay") ?: "overlay"
        set(v) { sp.edit().putString("dim_method", v).apply() }

    /** Helligkeit bei Nacht in Prozent */
    var dimLevel: Int
        get() = sp.getInt("dim_level", 30)
        set(v) { sp.edit().putInt("dim_level", v).apply() }

    var dimSaved: Boolean
        get() = sp.getBoolean("dim_saved", false)
        set(v) { sp.edit().putBoolean("dim_saved", v).apply() }
    var dimOrigMode: Int
        get() = sp.getInt("dim_orig_mode", 0)
        set(v) { sp.edit().putInt("dim_orig_mode", v).apply() }
    var dimOrigValue: Int
        get() = sp.getInt("dim_orig_value", 128)
        set(v) { sp.edit().putInt("dim_orig_value", v).apply() }

    /** Kippwinkel der eingebauten Karte in Grad (0 = flach von oben) */
    /** Zoom nach Geschwindigkeit: "strong" (Stadt nah, Autobahn weit), "light" oder "off" */
    var mapZoomMode: String
        get() = sp.getString("map_zoom_mode", "strong") ?: "strong"
        set(v) {
            sp.edit().putString("map_zoom_mode", v).apply()
        }

    /** Tempolimit der aktuellen Straße in der Karte zeigen */
    var showSpeedLimit: Boolean
        get() = sp.getBoolean("show_speed_limit", true)
        set(v) { sp.edit().putBoolean("show_speed_limit", v).apply() }

    /** Zu schnell: das Tempolimit-Schild blinkt */
    var speedWarn: Boolean
        get() = sp.getBoolean("speed_warn", true)
        set(v) { sp.edit().putBoolean("speed_warn", v).apply() }

    /** Gefahrzeichen voraus (Bahnübergang, Wildwechsel ...) in der Karte zeigen */
    var showHazards: Boolean
        get() = sp.getBoolean("show_hazards", true)
        set(v) { sp.edit().putBoolean("show_hazards", v).apply() }

    /** Symbol für die eigene Position in der Karte: dot, arrow, sharp, compass, car */
    var puckStyle: String
        get() = sp.getString("puck_style", "dot") ?: "dot"
        set(v) { sp.edit().putString("puck_style", v).apply() }

    var puckColor: Int
        get() = sp.getInt("puck_color", 0xFF2F9BFF.toInt())
        set(v) { sp.edit().putInt("puck_color", v).apply() }

    /** Koppelcode der Handy-App "MiQu Nachrichten" (leer = Nachrichten vom Handy aus) */
    var phoneCode: String
        get() = sp.getString("phone_code", "") ?: ""
        set(v) { sp.edit().putString("phone_code", v).apply() }

    var mapTilt: Int
        get() = sp.getInt("map_tilt", 60)
        set(v) {
            sp.edit().putInt("map_tilt", v).apply()
        }

    /** Kartenfarbe: "sun" (nach Tageszeit), "auto" (wie der Launcher), "day" oder "night" */
    var mapTheme: String
        get() = sp.getString("map_theme", "auto") ?: "auto"
        set(v) {
            sp.edit().putString("map_theme", v).apply()
        }

    /** Zeitpunkt, an dem das FM-Radio vom Launcher aus geöffnet wurde (0 = nicht); das Radio meldet keine Wiedergabe */
    var radioOpenedAt: Long
        get() = sp.getLong("radio_opened", 0L)
        set(v) { sp.edit().putLong("radio_opened", v).apply() }

    var mediaPackage: String?
        get() = sp.getString("media_pkg", null)
        set(v) {
            sp.edit().putString("media_pkg", v).apply()
        }

    var favorites: List<String>
        get() = (sp.getString("favs", "") ?: "").split(",").filter { it.isNotBlank() }
        set(v) {
            sp.edit().putString("favs", v.joinToString(",")).apply()
        }

    /** Apps, die nach dem Start des Fahrzeugs automatisch geöffnet werden (in dieser Reihenfolge) */
    var autostart: List<String>
        get() = (sp.getString("autostart_apps", "") ?: "").split(",").filter { it.isNotBlank() }
        set(v) { sp.edit().putString("autostart_apps", v.distinct().joinToString(",")).apply() }

    /** App, die zuletzt Wiedergabe geliefert hat (für den Autostart-Eintrag "Zuletzt gespielte App") */
    var lastPlayed: String
        get() = sp.getString("last_played", "") ?: ""
        set(v) { sp.edit().putString("last_played", v).apply() }

    /** Beim Autostart der zuletzt gespielten App die Wiedergabe fortsetzen */
    var autostartResume: Boolean
        get() = sp.getBoolean("autostart_resume", true)
        set(v) { sp.edit().putBoolean("autostart_resume", v).apply() }

    /** Startzeit je Autostart-App in Sekunden nach dem Einschalten */
    fun autostartDelay(pkg: String): Int =
        (sp.getString("autostart_delays", "") ?: "").split(",").mapNotNull {
            val p = it.split("=")
            if (p.size == 2 && p[0] == pkg) p[1].toIntOrNull() else null
        }.firstOrNull()?.coerceIn(0, 30) ?: 0

    fun setAutostartDelay(pkg: String, sec: Int) {
        val m = (sp.getString("autostart_delays", "") ?: "").split(",").filter { it.contains("=") && !it.startsWith("$pkg=") }
        sp.edit().putString("autostart_delays", (m + "$pkg=$sec").joinToString(",")).apply()
    }

    /** Autostart auch nach dem Aufwachen aus dem Schlafmodus */
    var autostartWake: Boolean
        get() = sp.getBoolean("autostart_wake", false)
        set(v) { sp.edit().putBoolean("autostart_wake", v).apply() }

    /** Nach dem Autostart wieder den Launcher zeigen */
    var autostartReturn: Boolean
        get() = sp.getBoolean("autostart_return", true)
        set(v) { sp.edit().putBoolean("autostart_return", v).apply() }

    /** Merkt den Tiefschlaf-Stand (Schlafzeit in ms) und den Startzähler, damit ein im Schlaf beendeter Launcher den Schlaf nicht vergisst */
    var sleepMark: Long
        get() = sp.getLong("sleep_mark", -1L)
        set(v) { sp.edit().putLong("sleep_mark", v).apply() }
    var sleepMarkBoot: Int
        get() = sp.getInt("sleep_mark_boot", -1)
        set(v) { sp.edit().putInt("sleep_mark_boot", v).apply() }

    /** Laufender automatischer Autostart (Zeit seit Gerätestart, -1 = keiner), damit er einen Neustart der App übersteht */
    var pendingAt: Long
        get() = sp.getLong("autostart_pending_at", -1L)
        set(v) { sp.edit().putLong("autostart_pending_at", v).apply() }
    var pendingBoot: Int
        get() = sp.getInt("autostart_pending_boot", -1)
        set(v) { sp.edit().putInt("autostart_pending_boot", v).apply() }
    var pendingTries: Int
        get() = sp.getInt("autostart_pending_tries", 0)
        set(v) { sp.edit().putInt("autostart_pending_tries", v).apply() }

    /** Startzähler des Geräts beim letzten Autostart, damit er je Neustart nur einmal läuft */
    var autostartBoot: Int
        get() = sp.getInt("autostart_boot", -1)
        set(v) { sp.edit().putInt("autostart_boot", v).apply() }

    /** Apps, die in der App-Übersicht nicht erscheinen */
    var hidden: Set<String>
        get() = (sp.getString("hidden_apps", "") ?: "").split(",").filter { it.isNotBlank() }.toSet()
        set(v) {
            sp.edit().putString("hidden_apps", v.joinToString(",")).apply()
        }

    /** Aktueller Schritt des Einrichtungs-Assistenten, -1 = nicht offen (damit er nach dem Wechsel des Standard-Launchers weitergeht) */
    var wizardStep: Int
        get() = sp.getInt("wizard_step", -1)
        set(v) { sp.edit().putInt("wizard_step", v).apply() }

    /** Einrichtungs-Assistent wurde schon einmal gezeigt */
    /** Der Sicherheitshinweis nach der Installation wurde bestätigt */
    var safetyHintShown: Boolean
        get() = sp.getBoolean("safety_hint_shown", false)
        set(v) {
            sp.edit().putBoolean("safety_hint_shown", v).apply()
        }

    /** Hinweis "Nachrichten-App aktualisieren" (ab 1.76) wurde bestätigt */
    var companionNoteSeen: Boolean
        get() = sp.getBoolean("companion_note_176", false)
        set(v) {
            sp.edit().putBoolean("companion_note_176", v).apply()
        }

    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(v) {
            sp.edit().putBoolean("setup_done", v).apply()
        }

    /** "custom" oder Nummer eines mitgelieferten Hintergrunds */
    var background: String
        get() {
            val v = sp.getString("background", "0") ?: "0"
            if (sp.getBoolean("bg_v2", false)) return v
            // Einmalig: Nummern der alten Liste (Glut, Wald, Würfel, Tunnel, Carbon sind entfallen)
            val n = when (v) {
                "custom" -> "custom"
                "0", "1", "2", "3" -> v
                "6" -> "4"
                else -> "0"
            }
            sp.edit().putString("background", n).putBoolean("bg_v2", true).apply()
            return n
        }
        set(v) {
            sp.edit().putString("background", v).putBoolean("bg_v2", true).apply()
        }

    /** "auto", "de", "en", "es" */
    var language: String
        get() = sp.getString("language", "auto") ?: "auto"
        set(v) {
            sp.edit().putString("language", v).apply()
        }

    /** "dark", "light", "auto" (System), "time" (Tag/Nacht nach Uhrzeit) */
    var themeMode: String
        get() = sp.getString("theme_mode", "dark") ?: "dark"
        set(v) {
            sp.edit().putString("theme_mode", v).apply()
        }

    /** Statusleiste ausblenden */
    var fullscreen: Boolean
        get() = sp.getBoolean("fullscreen", false)
        set(v) {
            sp.edit().putBoolean("fullscreen", v).apply()
        }

    var clockAnalog: Boolean
        get() = sp.getBoolean("clock_analog", false)
        set(v) {
            sp.edit().putBoolean("clock_analog", v).apply()
        }

    /** Zifferblatt der analogen Uhr (Index in ClockFaces.names) */
    var clockFace: Int
        get() = sp.getInt("clock_face", 0)
        set(v) {
            sp.edit().putInt("clock_face", v).apply()
        }

    var clock24: Boolean
        get() = sp.getBoolean("clock_24", true)
        set(v) {
            sp.edit().putBoolean("clock_24", v).apply()
        }

    /** Datumsformat als Muster-Kürzel (siehe DateFormats), "off" = kein Datum */
    var dateFormat: String
        get() = sp.getString("date_format", "EEEEdMMMM") ?: "EEEEdMMMM"
        set(v) {
            sp.edit().putString("date_format", v).apply()
        }

    /** "metno", "openmeteo", "brightsky" */
    var weatherProvider: String
        get() = sp.getString("weather_provider", "metno") ?: "metno"
        set(v) {
            sp.edit().putString("weather_provider", v).apply()
        }

    /** Apps pro Reihe in der App-Übersicht (5, 6 oder 7) */
    var appColumns: Int
        get() = sp.getInt("app_cols", 5)
        set(v) {
            sp.edit().putInt("app_cols", v).apply()
        }

    /** "small", "medium", "medlarge", "large" */
    var uiSize: String
        get() = sp.getString("ui_size", "medium") ?: "medium"
        set(v) {
            sp.edit().putString("ui_size", v).apply()
        }

    /** Stil der Dock-Symbole: "gray" (Graustufen) oder "color" (bunt) */
    var dockStyle: String
        get() = sp.getString("dock_style", "color").let { if (it == "gray") "gray" else "color" }
        set(v) { sp.edit().putString("dock_style", v).apply() }

    /** Alle Dock-Symbole in Graustufen (schwarz-weiß) zeigen */
    var dockGray: Boolean
        get() = sp.getBoolean("dock_gray", false)
        set(v) { sp.edit().putBoolean("dock_gray", v).apply() }

    /** Alle Dock-Symbole auf gleichem Hintergrund zeigen */
    var dockUniform: Boolean
        get() = sp.getBoolean("dock_uniform", true)
        set(v) {
            sp.edit().putBoolean("dock_uniform", v).apply()
        }

    /** Deckkraft des Dock-Hintergrunds in Prozent (0 = durchsichtig, 100 = deckend) */
    var dockOpacity: Int
        get() = sp.getInt("dock_opacity", 90)
        set(v) { sp.edit().putInt("dock_opacity", v.coerceIn(0, 100)).apply() }

    /** Transparenz der Kachel-Hintergründe in Prozent (0 bis 100), Karte ausgenommen */
    var tileTransp: Int
        get() = sp.getInt("tile_transp", 0).coerceIn(0, 100)
        set(v) { sp.edit().putInt("tile_transp", v.coerceIn(0, 100)).apply() }

    /** Durchsichtigkeit der Kacheln auf der Karte in der Anordnung "Karte als Hintergrund" (0 bis 90 %) */
    var topTransp: Int
        get() = sp.getInt("top_transp", 65).coerceIn(0, 90)
        set(v) { sp.edit().putInt("top_transp", v.coerceIn(0, 90)).apply() }

    /** Lage des Docks: bottom (unten), left oder right (senkrecht am Rand) */
    var dockSide: String
        get() = sp.getString("dock_side", null) ?: if (sp.getBoolean("dock_left", false)) "left" else "bottom"
        set(v) { sp.edit().putString("dock_side", v).apply() }

    val dockVertical: Boolean get() = dockSide != "bottom"

    /** Symbolgröße im Dock in dp */
    var dockIcon: Int
        get() = sp.getInt("dock_icon", 64)
        set(v) {
            sp.edit().putInt("dock_icon", v).apply()
        }

    /** Hintergrundfarbe der Uhr-Kachel; 0 = Standard (Violett) */
    var clockBg: Int
        get() = sp.getInt("clock_bg", 0)
        set(v) {
            sp.edit().putInt("clock_bg", v).apply()
        }

    /** Hintergrundfarbe der Wetter-Kachel; 0 = automatisch nach Wetter */
    var weatherBg: Int
        get() = sp.getInt("weather_bg", 0)
        set(v) {
            sp.edit().putInt("weather_bg", v).apply()
        }

    /** Gewählte Telefon-App für den Dock-Knopf (leer = automatisch) */
    var phonePackage: String?
        get() = sp.getString("phone_pkg", null)
        set(v) {
            sp.edit().putString("phone_pkg", v).apply()
        }

    /** Gewählter Sprachassistent als "Aktion|Paket" (leer = automatisch) */
    var voiceChoice: String?
        get() = sp.getString("voice_choice", null)
        set(v) {
            sp.edit().putString("voice_choice", v).apply()
        }

    /** "kmh" oder "mph" */
    var speedUnit: String
        get() = sp.getString("speed_unit", "kmh") ?: "kmh"
        set(v) {
            sp.edit().putString("speed_unit", v).apply()
        }

    /** Höchster Wert der Tacho-Skala (in der gewählten Einheit) */
    var speedMax: Int
        get() = sp.getInt("speed_max", 240)
        set(v) {
            sp.edit().putInt("speed_max", v).apply()
        }

    /** Beim Vorlesen die Medienlautstärke um so viel Prozent der Skala anheben (danach wieder zurück) */
    var speechBoost: Int
        get() = sp.getInt("speech_boost", 30).coerceIn(0, 80)
        set(v) { sp.edit().putInt("speech_boost", v.coerceIn(0, 80)).apply() }

    /** Korrektur der angezeigten Geschwindigkeit (in der gewählten Einheit), z. B. -3: 63 km/h GPS zeigen 60 */
    var speedOffset: Int
        get() = sp.getInt("speed_offset", 0).coerceIn(-5, 5)
        set(v) { sp.edit().putInt("speed_offset", v.coerceIn(-5, 5)).apply() }

    /** Angezeigte Geschwindigkeit aus der GPS-Geschwindigkeit in m/s (Einheit und Korrektur eingerechnet) */
    fun shownSpeed(ms: Float): Float {
        val mph = speedUnit == "mph"
        val v = ms * (if (mph) 2.23694f else 3.6f)
        // Im Stand bleibt es bei 0, sonst würde eine positive Korrektur dort etwas anzeigen
        return if (ms < 0.5f) 0f else (v + speedOffset).coerceAtLeast(0f)
    }

    /** Vorlauf der Karte in Millisekunden: Gleicht aus, dass die Position der Karte hinterherhängt */
    var mapLead: Int
        get() = sp.getInt("map_lead", 0).coerceIn(0, 3000)
        set(v) { sp.edit().putInt("map_lead", v.coerceIn(0, 3000)).apply() }

    /** Tacho-Anzeige: "auto" (nach Kachelform), "digital" (nur Zahl) oder "needle" (Rundskala mit Nadel) */
    var speedStyle: String
        get() = sp.getString("speed_style", "auto") ?: "auto"
        set(v) {
            sp.edit().putString("speed_style", v).apply()
        }

    /** Farbe des Zeigers im Tacho */
    var speedColor: Int
        get() = sp.getInt("speed_color", 0xFF7BD81F.toInt())
        set(v) {
            sp.edit().putInt("speed_color", v).apply()
        }

    companion object {
        // Slot 0 = grosse Kachel links, Slot 1-4 = 2x2 rechts
        const val OWN_FILES = "de.miqu.files"
        val DEFAULT_SLOTS = listOf("map", "clock", "weather", "media", "speed")
        const val SLOT_COUNT = 5
    }
}
