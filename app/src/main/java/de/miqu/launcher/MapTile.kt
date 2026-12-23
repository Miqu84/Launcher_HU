package de.miqu.launcher
// Herkunft: MiQu Car Launcher (Miqu84), 0d1abbc273f9218e

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Eingebaute Vektorkarte (OpenFreeMap / OpenStreetMap, MapLibre): dunkel, gekippt, mit 3D-Gebäuden
 * und der Fahrtrichtung nach oben. Braucht kein Root und kein Freeform-Fenster.
 * Unten liegt eine halbtransparente Leiste mit dem aktuellen Hinweis aus der Navi-Benachrichtigung.
 * Tippen öffnet die Navi-App, langes Tippen wechselt die Kachel.
 */
class MapTile(ctx: Context, onOpenNav: () -> Unit, onChoose: () -> Unit) : Tile(ctx) {

    private val prefs = Prefs(ctx)
    private val main = Handler(Looper.getMainLooper())
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var map: MapLibreMap? = null
    private var styleReady = false
    private var gotFix = false
    private var running = false
    private var destroyed = false
    private var bearing = 0.0
    private var lastW = 0
    private var lastH = 0
    private var rawStyle: String? = null
    private var hasPos = false
    private var posLat = 0.0
    private var posLon = 0.0
    private var nightApplied: Boolean? = null

    /** Anordnung "Karte als Hintergrund": rechts liegen Kacheln über der Karte, der Pfeil rückt nach links */
    private var rightFrac = 0f
    private var bigMode = false

    private val mapView: MapView

    init {
        MapLibre.getInstance(ctx)
        // Texturmodus, damit die Karte mit abgerundeten Ecken beschnitten werden kann
        val options = MapLibreMapOptions.createFromAttributes(ctx).textureMode(true)
        mapView = MapView(ctx, options)
        mapView.onCreate(null)
        mapView.getMapAsync { m ->
            map = m
            m.uiSettings.setAllGesturesEnabled(false)
            m.uiSettings.isCompassEnabled = false
            m.uiSettings.isLogoEnabled = false
            m.uiSettings.isAttributionEnabled = true
            m.uiSettings.attributionGravity = Gravity.TOP or Gravity.END
            m.uiSettings.setAttributionMargins(0, ctx.dp(6), ctx.dp(6), 0)
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(51.16, 10.45)).zoom(5.0).tilt(0.0).bearing(0.0).build()
            applyPadding()
            loadStyle()
        }
    }

    // ------------------------------------------------------------ Oberfläche

    private val title = ctx.label("", 22f, Color.WHITE, true).apply {
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val text = ctx.label("", 17f, Colors.ON_TILE_70).apply {
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val sub = ctx.label("", 17f, Colors.ON_TILE_70).apply {
        gravity = Gravity.END
        maxLines = 2
    }
    private val dest: TextView = ctx.label("", 17f, Color.WHITE).apply {
        gravity = Gravity.END
        maxLines = 1
        compoundDrawablePadding = ctx.dp(6)
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_flag, 0, 0, 0)
        visibility = View.GONE
    }
    private val icon = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        visibility = View.GONE
    }

    private var stopIntent: android.app.PendingIntent? = null

    /** Beendet die Navigation über die Aktion der Benachrichtigung. */
    private val stopBtn: TextView = ctx.label("✕", 24f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(0xB3D32F2F.toInt())
        }
        contentDescription = "Navigation beenden"
        visibility = View.GONE
        isClickable = true
        setOnClickListener { stopNav() }
    }

    /** Navigation beenden über die Aktion der Benachrichtigung */
    private fun stopNav() {
        try {
            stopIntent?.send()
            Logger.log(ctx, "Navigation beenden: Aktion gesendet")
        } catch (e: Exception) {
            Logger.log(ctx, "Navigation beenden: " + e.javaClass.simpleName)
            android.widget.Toast.makeText(
                ctx, tr("Navigation lässt sich von hier nicht beenden. Bitte in Maps beenden."),
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
        // Leiste sofort ausblenden, auch wenn die Meldung kurz weiterläuft
        MediaListener.instance?.dismissCurrent()
    }

    private val bar = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(0xA00B1219.toInt())
        setPadding(ctx.dp(14), ctx.dp(3), ctx.dp(14), ctx.dp(3))
        visibility = View.GONE
        addView(icon, LinearLayout.LayoutParams(ctx.dp(48), ctx.dp(48)).apply { rightMargin = ctx.dp(12) })
        addView(
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(title)
                addView(text)
            },
            LinearLayout.LayoutParams(0, WRAP, 1f)
        )
        addView(
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
                addView(sub)
                addView(dest, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = ctx.dp(2) })
            },
            LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = ctx.dp(12) }
        )
        addView(stopBtn, LinearLayout.LayoutParams(ctx.dp(46), ctx.dp(46)).apply { leftMargin = ctx.dp(12) })
    }

    // ---- Große Navi-Anzeige (Anordnung "Karte als Hintergrund"): oben Abbiegepfeil und nächste Straße, unten Ankunft
    private val bigIcon = ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val bigTitle = ctx.label("", 34f, Color.WHITE, true).apply {
        maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val bigText = ctx.label("", 24f, 0xFFDDEEE9.toInt()).apply {
        maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val bigCard = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = roundedBg(0xF0105C4C.toInt(), ctx.dp(20).toFloat())
        setPadding(ctx.dp(18), ctx.dp(12), ctx.dp(18), ctx.dp(12))
        visibility = View.GONE
        addView(bigIcon, LinearLayout.LayoutParams(ctx.dp(88), ctx.dp(88)).apply { rightMargin = ctx.dp(16) })
        addView(
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(bigTitle)
                addView(bigText)
            },
            LinearLayout.LayoutParams(0, WRAP, 1f)
        )
    }
    private val etaDur = ctx.label("", 34f, 0xFF7CE0A0.toInt(), true)
    private val etaDist = ctx.label("", 26f, Color.WHITE)
    private val etaSub = ctx.label("", 20f, Colors.ON_TILE_70)
    private val bigStop: TextView = ctx.label("✕", 30f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(0xB3D32F2F.toInt())
        }
        visibility = View.GONE
        isClickable = true
        setOnClickListener { stopNav() }
    }
    private val bottomCard = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = roundedBg(0xE60B1219.toInt(), ctx.dp(20).toFloat())
        setPadding(ctx.dp(18), ctx.dp(10), ctx.dp(14), ctx.dp(10))
        visibility = View.GONE
        addView(
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.BOTTOM
                        addView(etaDur)
                        addView(etaDist, LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = ctx.dp(16) })
                    }
                )
                addView(etaSub)
            },
            LinearLayout.LayoutParams(0, WRAP, 1f)
        )
        addView(bigStop, LinearLayout.LayoutParams(ctx.dp(56), ctx.dp(56)).apply { leftMargin = ctx.dp(12) })
    }

    private val gpsHint: TextView = ctx.label("GPS wird gesucht …", 13f, Color.WHITE).apply {
        background = roundedBg(0xA00B1219.toInt(), ctx.dp(14).toFloat())
        setPadding(ctx.dp(12), ctx.dp(6), ctx.dp(12), ctx.dp(6))
    }

    /** Eigene Position: fester Punkt auf dem Bildschirm, die Karte bewegt sich darunter (kein Hüpfen). */
    private val puck = object : View(ctx) {
        override fun onDraw(canvas: android.graphics.Canvas) {
            // Spitze nach oben: Die Karte dreht sich so, dass vorne oben ist
            PuckArt.draw(canvas, width / 2f, height / 2f, width.toFloat(), prefs.puckStyle, prefs.puckColor)
        }
    }.apply { visibility = View.GONE }

    /** Kleiner Hinweis oben: startet die gewählte Navi-App (sichtbar auch ohne Kartentipp). */
    private val startChip: TextView = ctx.label("Start Navigation", 13f, Color.WHITE, true).apply {
        background = roundedBg(0xA00B1219.toInt(), ctx.dp(14).toFloat())
        setPadding(ctx.dp(12), ctx.dp(6), ctx.dp(12), ctx.dp(6))
        setOnClickListener { onOpenNav() }
    }

    private fun updateStartChip() {
        val pkg = Prefs(ctx).navPackage ?: NavApps.default(ctx)
        val name = try {
            if (pkg == null) null
            else ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            null
        }
        startChip.text = if (name.isNullOrEmpty()) tr("Start Navigation") else tr("Start") + " " + name
    }

    private val touch = View(ctx).apply {
        setOnClickListener { onOpenNav() }
        setOnLongClickListener {
            onChoose()
            true
        }
    }

    /** Tempolimit der aktuellen Straße, oben rechts */
    private val limitSign = SpeedSign(ctx)
    private val limitFinder = SpeedLimitFinder(ctx) { limitSign.limit = if (prefs.showSpeedLimit) it else null }
    private val hazardSign = HazardSign(ctx)

    /** Warnsymbol für einmalige Hinweise der Navi-App (Baustelle, Stau), über der Leiste unten rechts */
    private val alertBadge = AlertBadge(ctx)
    private val alertListener: (String, String) -> Unit = { t, x ->
        Handler(Looper.getMainLooper()).post { alertBadge.show(t, x) }
    }

    init {
        limitFinder.onHazard = { label, d -> hazardSign.show(if (prefs.showHazards) label else null, d) }
    }

    override val view: View = FrameLayout(ctx).apply {
        background = roundedBg(Colors.CARD, ctx.tileRadius())
        clipToOutline = true
        addView(mapView, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(touch, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(bar, FrameLayout.LayoutParams(MATCH, ctx.dp(INFO_BAR_DP), Gravity.BOTTOM))
        addView(
            bigCard,
            FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP or Gravity.START)
                .apply { setMargins(ctx.dp(12), ctx.dp(12), ctx.dp(12), 0) }
        )
        addView(
            bottomCard,
            FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM or Gravity.START)
                .apply { setMargins(ctx.dp(12), 0, ctx.dp(12), ctx.dp(12)) }
        )
        addView(
            gpsHint,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START)
                .apply { setMargins(ctx.dp(12), ctx.dp(54), 0, 0) }
        )
        addView(
            startChip,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START)
                .apply { setMargins(ctx.dp(12), ctx.dp(12), 0, 0) }
        )
        addView(puck, FrameLayout.LayoutParams(ctx.dp(44), ctx.dp(44), Gravity.TOP or Gravity.START))
        addView(
            limitSign,
            FrameLayout.LayoutParams(ctx.dp(56), ctx.dp(56), Gravity.TOP or Gravity.END)
                .apply { setMargins(0, ctx.dp(40), ctx.dp(12), 0) }
        )
        addView(
            alertBadge,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(ctx.dp(12), 0, ctx.dp(12), ctx.dp(INFO_BAR_DP + 8)) }
        )
        addView(
            hazardSign,
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END)
                .apply { setMargins(0, ctx.dp(104), ctx.dp(12), 0) }
        )
    }

    // ------------------------------------------------------------ Hinweis aus der Navi-App

    private val navListener: (NavInfo.Info?) -> Unit = { render(it) }

    private fun render(info: NavInfo.Info?) {
        if (bigMode) {
            renderBig(info)
            return
        }
        if (info == null) {
            bar.visibility = View.GONE
            return
        }
        val first = if (info.title.isNotEmpty()) info.title else info.text
        val second = if (info.title.isNotEmpty()) info.text else ""
        title.text = first
        text.text = second
        text.visibility = if (second.isEmpty()) View.GONE else View.VISIBLE
        sub.text = info.sub
        sub.visibility = if (info.sub.isEmpty()) View.GONE else View.VISIBLE
        val rest = listOf(info.dist, info.dur).filter { it.isNotEmpty() }.joinToString("  ·  ")
        dest.text = rest
        dest.visibility = if (rest.isEmpty()) View.GONE else View.VISIBLE
        if (info.icon != null) {
            icon.setImageBitmap(info.icon)
            // Einfarbige (schwarze) Pfeile weiß einfärben, damit sie auf der dunklen Leiste lesbar sind
            if (isMono(info.icon)) icon.setColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
            else icon.clearColorFilter()
            icon.visibility = View.VISIBLE
        } else {
            icon.visibility = View.GONE
        }
        stopIntent = info.stop
        stopBtn.visibility = if (info.stop != null) View.VISIBLE else View.GONE
        bar.visibility = View.VISIBLE
        applyPadding()
    }

    /** Große Anzeige: Abbiegepfeil, Abstand und nächste Straße oben, Restzeit, Strecke und Ankunft unten */
    private fun renderBig(info: NavInfo.Info?) {
        bar.visibility = View.GONE
        if (info == null) {
            bigCard.visibility = View.GONE
            bottomCard.visibility = View.GONE
            startChip.visibility = View.VISIBLE
            applyInsets()
            applyPadding()
            return
        }
        val first = if (info.title.isNotEmpty()) info.title else info.text
        val second = if (info.title.isNotEmpty()) info.text else ""
        bigTitle.text = first
        bigText.text = second
        bigText.visibility = if (second.isEmpty()) View.GONE else View.VISIBLE
        if (info.icon != null) {
            bigIcon.setImageBitmap(info.icon)
            if (isMono(info.icon)) bigIcon.setColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
            else bigIcon.clearColorFilter()
            bigIcon.visibility = View.VISIBLE
        } else {
            bigIcon.visibility = View.GONE
        }
        val arrival = Regex("\\d{1,2}:\\d{2}").find(info.sub)?.value
        if (info.dur.isEmpty() && info.dist.isEmpty()) {
            etaDur.text = info.sub
            etaDist.text = ""
            etaSub.text = ""
        } else {
            etaDur.text = info.dur
            etaDist.text = info.dist
            etaSub.text = if (arrival != null) tr("Ankunft") + " " + arrival else ""
        }
        etaSub.visibility = if (etaSub.text.isEmpty()) View.GONE else View.VISIBLE
        stopIntent = info.stop
        bigStop.visibility = if (info.stop != null) View.VISIBLE else View.GONE
        startChip.visibility = View.GONE
        bigCard.visibility = View.VISIBLE
        bottomCard.visibility = View.VISIBLE
        applyInsets()
        // Höhe der unteren Karte erst nach dem Layout bekannt: dann Pfeil und Hinweise darüber setzen
        bottomCard.post {
            applyInsets()
            applyPadding()
        }
    }

    /** Ist das Bild einfarbig (nur Grautöne mit Transparenz)? Dann ist es ein Symbol, das man einfärben darf. */
    private fun isMono(b: android.graphics.Bitmap): Boolean {
        val step = maxOf(1, minOf(b.width, b.height) / 12)
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                val c = b.getPixel(x, y)
                if (Color.alpha(c) > 40) {
                    val r = Color.red(c)
                    val g = Color.green(c)
                    val bl = Color.blue(c)
                    if (maxOf(r, g, bl) - minOf(r, g, bl) > 40) return false
                }
                x += step
            }
            y += step
        }
        return true
    }

    // ------------------------------------------------------------ Karte

    private fun wantNight(): Boolean = when (prefs.mapTheme) {
        "day" -> false
        "night" -> true
        "sun" -> isNightByTime()
        else -> !Colors.light
    }

    /** Nacht, wenn die Sonne am Standort unter dem Horizont steht (Dämmerung eingerechnet). */
    private fun isNightByTime(): Boolean {
        if (!hasPos) {
            val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            return h < 7 || h >= 19
        }
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        val n = cal.get(java.util.Calendar.DAY_OF_YEAR)
        val utcH = cal.get(java.util.Calendar.HOUR_OF_DAY) + cal.get(java.util.Calendar.MINUTE) / 60.0
        val g = 2 * Math.PI / 365.0 * (n - 1 + (utcH - 12) / 24.0)
        val eqTime = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g) -
            0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g))
        val decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g) -
            0.006758 * Math.cos(2 * g) + 0.000907 * Math.sin(2 * g) -
            0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g)
        val solarMin = utcH * 60.0 + eqTime + 4.0 * posLon
        val ha = Math.toRadians(solarMin / 4.0 - 180.0)
        val lat = Math.toRadians(posLat)
        val sinElev = Math.sin(lat) * Math.sin(decl) + Math.cos(lat) * Math.cos(decl) * Math.cos(ha)
        val elev = Math.toDegrees(Math.asin(sinElev.coerceIn(-1.0, 1.0)))
        return elev < -1.0
    }

    private fun styleFile() = File(ctx.filesDir, "map_style.json")

    /** Lädt den Kartenstil (mit Zwischenspeicher für Fahrten ohne Internet) und färbt ihn dunkel ein. */
    private fun loadStyle() {
        thread {
            var raw: String? = null
            try {
                val c = URL(STYLE_URL).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("User-Agent", ctx.packageName)
                raw = c.inputStream.bufferedReader().use { it.readText() }
                try {
                    styleFile().writeText(raw)
                } catch (e: Exception) {
                    // Zwischenspeicher ist nur eine Zugabe
                }
            } catch (e: Exception) {
                try {
                    raw = styleFile().readText()
                } catch (e2: Exception) {
                    Logger.log(ctx, "Karte: Stil nicht ladbar (" + e.javaClass.simpleName + ")")
                }
            }
            if (raw != null) main.post { if (!destroyed) { rawStyle = raw; applyStyle() } }
        }
    }

    private fun applyStyle() {
        val m = map ?: return
        val raw = rawStyle ?: return
        val night = wantNight()
        val json = try {
            restyle(raw, night)
        } catch (e: Exception) {
            Logger.log(ctx, "Karte: Stil nicht umfärbbar (" + e.javaClass.simpleName + ")")
            raw
        }
        nightApplied = night
        styleReady = false
        m.setStyle(Style.Builder().fromJson(json)) { style ->
            styleReady = true
            Logger.log(ctx, "Karte: Stil geladen (" + (if (night) "Nacht" else "Tag") + ")")
            lastLocation()?.let { onFix(it, true) }
        }
    }

    /** Färbt den hellen OpenFreeMap-Stil in dunkle Launcher-Farben um (Straßen heller, Hauptstraßen mit Akzent). */
    private fun restyle(raw: String, night: Boolean): String {
        val st = JSONObject(raw)
        val layers: JSONArray = st.getJSONArray("layers")
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            val id = l.optString("id")
            val type = l.optString("type")
            val paint = l.optJSONObject("paint") ?: JSONObject().also { l.put("paint", it) }
            if (!night) {
                // Tagesansicht: Originalfarben, nur Namen früher zeigen
                if (type == "symbol" && l.has("minzoom")) {
                    l.put("minzoom", maxOf(0.0, l.optDouble("minzoom") - 1.5))
                }
                continue
            }
            when (type) {
                "background" -> paint.put("background-color", "#0D141C")
                "fill" -> {
                    paint.remove("fill-pattern")
                    val c = when {
                        Regex("water").containsMatchIn(id) -> "#123049"
                        Regex("park|wood|forest|grass|landcover|nature|garden|golf|pitch").containsMatchIn(id) -> "#12301F"
                        Regex("building").containsMatchIn(id) -> "#26364A"
                        Regex("aeroway|runway|taxiway").containsMatchIn(id) -> "#1A2430"
                        else -> "#141D27"
                    }
                    paint.put("fill-color", c)
                }
                "fill-extrusion" -> {
                    paint.put("fill-extrusion-color", "#33506E")
                    paint.put("fill-extrusion-opacity", 0.92)
                }
                "line" -> {
                    val c = when {
                        Regex("water").containsMatchIn(id) -> "#123049"
                        Regex("rail|aeroway|boundary|ferry").containsMatchIn(id) -> "#2A3A4C"
                        Regex("casing").containsMatchIn(id) -> "#070C12"
                        Regex("motorway|trunk|primary").containsMatchIn(id) -> "#35C9D6"
                        Regex("secondary|tertiary").containsMatchIn(id) -> "#7C9CC2"
                        Regex("path|track|pedestrian|footway|cycleway").containsMatchIn(id) -> "#34495E"
                        else -> "#5A738E"
                    }
                    paint.put("line-color", c)
                }
                "symbol" -> {
                    paint.put("text-color", "#D2DCE6")
                    paint.put("text-halo-color", "#0D141C")
                    paint.put("text-halo-width", 1.4)
                    // Orts- und Straßennamen schon etwas früher zeigen
                    if (l.has("minzoom")) l.put("minzoom", maxOf(0.0, l.optDouble("minzoom") - 1.5))
                }
            }
        }
        return st.toString()
    }

    /** Das eigene Fahrzeug liegt im unteren Drittel, so sieht man mehr von der Strecke voraus. */
    private fun applyPadding() {
        val m = map ?: return
        if (lastH <= 0) return
        val padR = (lastW * rightFrac).toInt()
        val barH = if (bigMode) {
            if (bottomCard.visibility == View.VISIBLE) bottomCard.height + ctx.dp(12) else 0
        } else if (bar.visibility == View.VISIBLE) bar.height else 0
        val tilt = prefs.mapTilt
        val top = if (tilt > 0) (lastH * 0.34f).toInt() else 0
        m.setPadding(0, top, padR, barH)
        placePuck(top, barH, padR)
    }

    /** Anordnung "Karte als Hintergrund": Kacheln liegen rechts darüber, Karte und Pfeil rücken nach links */
    fun setBackdrop(rightFraction: Float) {
        rightFrac = rightFraction
        bigMode = rightFraction > 0f
        applyInsets()
        applyPadding()
    }

    /** Schilder, Hinweise und die große Anzeige enden links von der Kachel-Spalte */
    private fun applyInsets() {
        if (!bigMode) return
        val padR = (lastW * rightFrac).toInt()
        val side = ctx.dp(12) + padR
        (bigCard.layoutParams as? FrameLayout.LayoutParams)?.let { it.rightMargin = side; bigCard.layoutParams = it }
        (bottomCard.layoutParams as? FrameLayout.LayoutParams)?.let { it.rightMargin = side; bottomCard.layoutParams = it }
        val signTop = if (bigCard.visibility == View.VISIBLE) ctx.dp(150) else ctx.dp(40)
        (limitSign.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.rightMargin = side
            it.topMargin = signTop
            limitSign.layoutParams = it
        }
        (hazardSign.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.rightMargin = side
            it.topMargin = signTop + ctx.dp(64)
            hazardSign.layoutParams = it
        }
        (alertBadge.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.rightMargin = side
            it.bottomMargin = ctx.dp(8) + (if (bottomCard.visibility == View.VISIBLE) maxOf(bottomCard.height, ctx.dp(80)) + ctx.dp(12) else 0)
            alertBadge.layoutParams = it
        }
        map?.uiSettings?.setAttributionMargins(0, ctx.dp(6), side, 0)
    }

    /** Der Punkt sitzt in der Mitte des freien Kartenbereichs (dort liegt der Kamerapunkt). */
    private fun placePuck(top: Int, barH: Int, padR: Int) {
        val size = ctx.dp(44)
        puck.translationX = (lastW - padR) / 2f - size / 2f
        puck.translationY = top + (lastH - top - barH) / 2f - size / 2f
    }

    override fun onResized(w: Int, h: Int) {
        lastW = w
        lastH = h
        applyInsets()
        applyPadding()
    }

    // ------------------------------------------------------------ Standort

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onFix(location, false)
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        }
    }

    private fun hasPermission() =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun lastLocation(): Location? {
        if (!hasPermission()) return null
        return try {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        } catch (e: Exception) {
            null
        }
    }

    // Weiche Bewegung: Zwischen zwei GPS-Meldungen (etwa jede Sekunde) wird die Kamera
    // mit rund 30 Bildern pro Sekunde mitgeführt und danach in Fahrtrichtung weitergeschätzt.
    private var curLat = 0.0
    private var curLon = 0.0
    private var curBear = 0.0
    private var curZoom = 17.0
    private var fromLat = 0.0
    private var fromLon = 0.0
    private var toLat = 0.0
    private var toLon = 0.0
    private var velLat = 0.0
    private var velLon = 0.0
    private var targetBear = 0.0
    private var targetZoom = 17.0
    private var targetTilt = 60.0
    private var fixStart = 0L
    private var fixDur = 1000L
    private var lastFixAt = 0L
    private var lastFrame = 0L
    private var animating = false

    private val frameCb = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!animating) return
            android.view.Choreographer.getInstance().postFrameCallback(this)
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastFrame < 30L) return
            lastFrame = now
            stepCamera(now)
        }
    }

    private fun stepCamera(now: Long) {
        val m = map ?: return
        val el = now - fixStart
        val lat: Double
        val lon: Double
        if (el <= fixDur) {
            val t = el / fixDur.toDouble()
            lat = fromLat + (toLat - fromLat) * t
            lon = fromLon + (toLon - fromLon) * t
        } else {
            // Weiter in Fahrtrichtung schätzen, bis die nächste Meldung kommt (höchstens 2,5 s)
            val extra = ((el - fixDur) / 1000.0).coerceAtMost(2.5)
            lat = toLat + velLat * extra
            lon = toLon + velLon * extra
        }
        curLat = lat
        curLon = lon
        var diff = targetBear - curBear
        while (diff > 180) diff -= 360
        while (diff < -180) diff += 360
        curBear = (curBear + diff * 0.15 + 360.0) % 360.0
        curZoom += (targetZoom - curZoom) * 0.08
        val cp = CameraPosition.Builder()
            .target(LatLng(curLat, curLon))
            .zoom(curZoom).tilt(targetTilt).bearing(if (targetTilt > 0) curBear else 0.0)
            .build()
        m.moveCamera(CameraUpdateFactory.newCameraPosition(cp))
    }

    private fun startAnimation() {
        if (animating) return
        animating = true
        android.view.Choreographer.getInstance().postFrameCallback(frameCb)
    }

    private fun stopAnimation() {
        animating = false
        android.view.Choreographer.getInstance().removeFrameCallback(frameCb)
    }

    private fun onFix(loc: Location, first: Boolean) {
        if (map == null) return
        hasPos = true
        posLat = loc.latitude
        posLon = loc.longitude
        puck.invalidate()
        limitFinder.wantHazards = prefs.showHazards
        if (prefs.showSpeedLimit || prefs.showHazards) {
            limitFinder.update(
                loc.latitude, loc.longitude,
                if (loc.hasBearing() && loc.speed > 3f) loc.bearing.toDouble() else null, loc.speed
            )
        }
        if (!prefs.showSpeedLimit && limitSign.limit != null) limitSign.limit = null
        if (!prefs.showHazards) hazardSign.show(null, 0)
        // Zu schnell: Schild blinkt (ab 3 km/h drüber, bis die Geschwindigkeit wieder passt)
        val lim = limitSign.limit
        val kmhNow = if (loc.hasSpeed()) {
            // Wie im Tacho angezeigt (mit Korrektur), in km/h umgerechnet
            prefs.shownSpeed(loc.speed).toDouble() / (if (prefs.speedUnit == "mph") 0.621371 else 1.0)
        } else 0.0
        limitSign.warn = prefs.speedWarn && lim != null && lim > 0 &&
            kmhNow > lim + (if (limitSign.warn) 0 else 3)
        if (styleReady && nightApplied != wantNight()) {
            applyStyle()
            return
        }
        if (!styleReady) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (loc.hasBearing() && loc.speed > 1.5f) bearing = loc.bearing.toDouble()
        targetBear = bearing
        targetTilt = prefs.mapTilt.toDouble()
        // Je schneller, desto weiter heraus: langsam in der Stadt nah, auf der Autobahn weit
        val kmh = if (loc.hasSpeed()) loc.speed * 3.6 else 0.0
        targetZoom = when (prefs.mapZoomMode) {
            "off" -> 17.2
            "light" -> (17.6 - (kmh / 100.0) * 1.3).coerceIn(16.0, 17.6)
            else -> (17.8 - (kmh - 20.0).coerceAtLeast(0.0) / 100.0 * 3.0).coerceIn(14.6, 17.8)
        }
        if (!gotFix) {
            gotFix = true
            gpsHint.visibility = View.GONE
            puck.visibility = View.VISIBLE
            curLat = loc.latitude
            curLon = loc.longitude
            curBear = bearing
            curZoom = targetZoom
            fromLat = curLat
            fromLon = curLon
        } else {
            fromLat = curLat
            fromLon = curLon
        }
        // Geschwindigkeit in Grad pro Sekunde, nur bei echter Fahrt
        if (loc.hasSpeed() && loc.speed > 1.5f && loc.hasBearing()) {
            val b = Math.toRadians(loc.bearing.toDouble())
            velLat = loc.speed * Math.cos(b) / 111320.0
            velLon = loc.speed * Math.sin(b) / (111320.0 * Math.cos(Math.toRadians(loc.latitude)).coerceAtLeast(0.1))
        } else {
            velLat = 0.0
            velLon = 0.0
        }
        // Die Karte zeigt die Position etwas voraus: Die Meldung ist schon alt, wenn sie ankommt,
        // und die Kamera fährt erst innerhalb einer Sekunde dorthin
        val lead = prefs.mapLead / 1000.0
        toLat = loc.latitude + velLat * lead
        toLon = loc.longitude + velLon * lead
        fixDur = if (lastFixAt == 0L || first) 1000L else (now - lastFixAt).coerceIn(400L, 3000L)
        lastFixAt = now
        fixStart = now
        applyPadding()
        if (first || !running) {
            curLat = toLat
            curLon = toLon
            fromLat = toLat
            fromLon = toLon
            stepCamera(now)
        }
        if (running) startAnimation()
    }

    // ------------------------------------------------------------ Lebenszyklus

    @SuppressLint("MissingPermission")
    override fun onStart() {
        if (destroyed) return
        running = true
        mapView.onStart()
        mapView.onResume()
        NavInfo.add(navListener)
        NavInfo.addAlert(alertListener)
        updateStartChip()
        render(NavInfo.current)
        if (styleReady && nightApplied != wantNight()) applyStyle()
        if (!hasPermission()) {
            gpsHint.text = tr("GPS-Recht fehlt")
            return
        }
        gpsHint.visibility = if (gotFix) View.GONE else View.VISIBLE
        if (gotFix) startAnimation()
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        } catch (e: Exception) {
            gpsHint.text = tr("Kein GPS")
        }
        lastLocation()?.let { onFix(it, true) }
    }

    override fun onStop() {
        if (destroyed || !running) return
        running = false
        stopAnimation()
        NavInfo.remove(navListener)
        NavInfo.removeAlert(alertListener)
        try {
            lm.removeUpdates(listener)
        } catch (e: Exception) {
            // ignorieren
        }
        mapView.onPause()
        mapView.onStop()
    }

    override fun onDestroy() {
        if (destroyed) return
        if (running) onStop()
        destroyed = true
        mapView.onDestroy()
    }

    companion object {
        private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
    }
}


/**
 * Gelbes Warndreieck für einmalige Hinweise der Navi-App (Baustelle, Stau, Unfall).
 * Der Text steht zuerst kurz daneben, danach bleibt das Dreieck; Antippen zeigt den Text wieder.
 */
class AlertBadge(private val ctx: Context) : LinearLayout(ctx) {
    private val handler = Handler(Looper.getMainLooper())
    private val msg = TextView(ctx)
    private val tri = object : View(ctx) {
        private val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val path = android.graphics.Path()
        override fun onDraw(c: android.graphics.Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val m = h * 0.1f
            path.reset()
            path.moveTo(w / 2f, m)
            path.lineTo(w - m, h - m)
            path.lineTo(m, h - m)
            path.close()
            tp.style = android.graphics.Paint.Style.FILL
            tp.color = 0xFFFFC107.toInt()
            c.drawPath(path, tp)
            tp.style = android.graphics.Paint.Style.STROKE
            tp.color = Color.BLACK
            tp.strokeWidth = h * 0.08f
            tp.strokeJoin = android.graphics.Paint.Join.ROUND
            c.drawPath(path, tp)
            tp.style = android.graphics.Paint.Style.FILL
            tp.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            tp.textAlign = android.graphics.Paint.Align.CENTER
            tp.textSize = h * 0.55f
            c.drawText("!", w / 2f, h * 0.84f - (tp.ascent() + tp.descent()) / 2f - h * 0.17f, tp)
        }
    }
    private val hideText = Runnable { msg.visibility = GONE }
    private val hideAll = Runnable { visibility = GONE }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL or Gravity.END
        visibility = GONE
        msg.setTextColor(Color.WHITE)
        msg.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f * UiScale.f)
        msg.maxLines = 3
        msg.maxWidth = ctx.dp(300)
        msg.setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(10), ctx.dp(6))
        msg.background = roundedBg(0xDD000000.toInt(), ctx.dp(10).toFloat())
        msg.visibility = GONE
        addView(msg, LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = ctx.dp(8) })
        addView(tri, LinearLayout.LayoutParams(ctx.dp(52), ctx.dp(46)))
        setOnClickListener {
            if (msg.visibility == VISIBLE) {
                msg.visibility = GONE
            } else {
                msg.visibility = VISIBLE
                handler.removeCallbacks(hideText)
                handler.postDelayed(hideText, 10000L)
            }
        }
    }

    fun show(title: String, text: String) {
        msg.text = listOf(title, text).filter { it.isNotEmpty() }.joinToString("\n")
        visibility = VISIBLE
        msg.visibility = VISIBLE
        handler.removeCallbacks(hideText)
        handler.removeCallbacks(hideAll)
        handler.postDelayed(hideText, 12000L)
        handler.postDelayed(hideAll, 60000L)
    }
}
