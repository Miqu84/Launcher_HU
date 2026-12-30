package de.miqu.launcher
// Herkunft: MiQu Car Launcher (Miqu84), 4266d5ce2bb6f3a1

/** Übersetzungen: deutscher Originaltext -> (Englisch, Spanisch). */
object Dict {
    val map: Map<String, Pair<String, String>> = HashMap<String, Pair<String, String>>().also { m ->
        fun e(de: String, en: String, es: String) {
            m[de] = Pair(en, es)
        }
        e("Große Kachel links",
          "Large tile on the left",
          "Mosaico grande a la izquierda")
        e("Große Kachel rechts",
          "Large tile on the right",
          "Mosaico grande a la derecha")
        e("Große Kachel in der Mitte",
          "Large tile in the middle",
          "Mosaico grande en el centro")
        e("aktiv",
          "active",
          "activo")
        e("Anordnung ändern",
          "Change layout",
          "Cambiar disposición")
        e("Kachel wählen",
          "Choose tile",
          "Elegir mosaico")
        e("Navi konnte nicht gestartet werden",
          "Navigation could not be started",
          "No se pudo iniciar la navegación")
        e("Navigations-App wählen",
          "Choose navigation app",
          "Elegir app de navegación")
        e("Musik-App wählen",
          "Choose music app",
          "Elegir app de música")
        e("Favorit hinzufügen",
          "Add favorite",
          "Añadir favorito")
        e("Aus dem Dock entfernen?",
          "Remove from dock?",
          "¿Quitar del dock?")
        e("Entfernen",
          "Remove",
          "Quitar")
        e("Abbrechen",
          "Cancel",
          "Cancelar")
        e("Alle Apps",
          "All apps",
          "Todas las apps")
        e("App-Info öffnen",
          "Open app info",
          "Abrir info de la app")
        e("Aus der Übersicht verstecken",
          "Hide from overview",
          "Ocultar de la vista general")
        e("Zurück zur Übersicht",
          "Back to overview",
          "Volver a la vista general")
        e("Versteckte Apps",
          "Hidden apps",
          "Apps ocultas")
        e("Es sind keine Apps versteckt. In der App-Übersicht lange auf eine App tippen, um sie zu verstecken.",
          "No apps are hidden. Long-press an app in the app overview to hide it.",
          "No hay apps ocultas. Mantén pulsada una app en la vista general para ocultarla.")
        e("Versteckte Apps: Tippen zum Einblenden",
          "Hidden apps: tap to show again",
          "Apps ocultas: toca para mostrar")
        e("Keine Bilderauswahl gefunden",
          "No image picker found",
          "No se encontró selector de imágenes")
        e("Bild konnte nicht geladen werden",
          "Image could not be loaded",
          "No se pudo cargar la imagen")
        e("Aktiv",
          "Active",
          "Activo")
        e("Noch nicht aktiv",
          "Not active yet",
          "Aún no activo")
        e("Bedienungshilfe",
          "Accessibility",
          "Accesibilidad")
        e("Bedienungshilfe-Einstellungen öffnen",
          "Open accessibility settings",
          "Abrir ajustes de accesibilidad")
        e("App-Info öffnen (eingeschränkte Einstellungen)",
          "Open app info (restricted settings)",
          "Abrir info de la app (ajustes restringidos)")
        e("Schalte „MiQu Car Launcher“ in der Liste ein. Ist der Schalter grau, wähle in der App-Info über die drei Punkte „Eingeschränkte Einstellungen zulassen“. Der Dienst liest nur, welche App in welchem Fenster läuft, und verschiebt das Navi-Fenster.",
          "Switch on “MiQu Car Launcher” in the list. If the switch is greyed out, open the app info, tap the three dots and choose “Allow restricted settings”. The service only reads which app is in which window and moves the navigation window.",
          "Activa «MiQu Car Launcher» en la lista. Si el interruptor está en gris, abre la info de la app, toca los tres puntos y elige «Permitir ajustes restringidos». El servicio solo lee qué app está en qué ventana y mueve la ventana de navegación.")
        e("Entwickleroptionen nicht direkt erreichbar. Hier mehrmals auf die Build-Nummer tippen.",
          "Developer options are not directly reachable. Tap the build number here several times.",
          "No se puede acceder directamente a las opciones de desarrollador. Toca varias veces el número de compilación aquí.")
        e("Nicht erreichbar",
          "Not reachable",
          "No accesible")
        e("Die Systemeinstellungen dieser Head Unit lassen den direkten Aufruf nicht zu.",
          "This head unit's system settings do not allow direct access.",
          "Los ajustes del sistema de esta unidad no permiten el acceso directo.")
        e("Freeform wurde aktiviert. Bitte die Head Unit jetzt neu starten.",
          "Freeform was enabled. Please restart the head unit now.",
          "Freeform se activó. Reinicia ahora la unidad.")
        e("Berechtigung fehlt",
          "Permission missing",
          "Falta el permiso")
        e("Einmalig dieses Recht per ADB vom PC vergeben:\n\nadb shell pm grant de.miqu.launcher android.permission.WRITE_SECURE_SETTINGS\n\nDanach diesen Menüpunkt noch einmal wählen.",
          "Grant this permission once via ADB from a PC:\n\nadb shell pm grant de.miqu.launcher android.permission.WRITE_SECURE_SETTINGS\n\nThen choose this menu item again.",
          "Concede este permiso una vez por ADB desde un PC:\n\nadb shell pm grant de.miqu.launcher android.permission.WRITE_SECURE_SETTINGS\n\nDespués elige de nuevo esta opción.")
        e("Protokoll kopiert",
          "Log copied",
          "Registro copiado")
        e("Protokoll teilen",
          "Share log",
          "Compartir registro")
        e("Kein Teilen-Ziel gefunden, Protokoll wurde kopiert",
          "No share target found, log was copied",
          "No hay destino para compartir, el registro se copió")
        e("Protokoll",
          "Log",
          "Registro")
        e("Einrichtung",
          "Setup",
          "Configuración")
        e("Startbildschirm",
          "Home screen",
          "Pantalla de inicio")
        e("Darstellung",
          "Appearance",
          "Apariencia")
        e("Hintergründe",
          "Backgrounds",
          "Fondos")
        e("Uhr & Wetter",
          "Clock & weather",
          "Reloj y tiempo")
        e("Apps",
          "Apps",
          "Apps")
        e("Navi-Fenster",
          "Navigation window",
          "Ventana de navegación")
        e("Hilfe",
          "Help",
          "Ayuda")
        e("Einstellungen",
          "Settings",
          "Ajustes")
        e("Einrichtungs-Assistent starten",
          "Start setup assistant",
          "Iniciar asistente de configuración")
        e("Führt Schritt für Schritt durch alle Rechte und Hilfen",
          "Guides you step by step through all permissions and helpers",
          "Te guía paso a paso por todos los permisos y ayudas")
        e("Status",
          "Status",
          "Estado")
        e("Standard-Startbildschirm",
          "Default home screen",
          "Pantalla de inicio predeterminada")
        e("Nicht aktiv, tippen zum Auswählen",
          "Not active, tap to choose",
          "No activo, toca para elegir")
        e("Standort",
          "Location",
          "Ubicación")
        e("Erlaubt",
          "Allowed",
          "Permitido")
        e("Nicht erlaubt, tippen zum Erlauben",
          "Not allowed, tap to allow",
          "No permitido, toca para permitir")
        e("Benachrichtigungszugriff (Musik und Navigation)",
          "Notification access (music and navigation)",
          "Acceso a notificaciones (música y navegación)")
        e("Nicht aktiv, tippen zum Einschalten",
          "Not active, tap to switch on",
          "No activo, toca para activar")
        e("Bedienungshilfe (Navi-Fenster ausrichten)",
          "Accessibility (align navigation window)",
          "Accesibilidad (alinear ventana de navegación)")
        e("Freeform-Fenster (für schwebendes Navi-Fenster)",
          "Freeform windows (for floating navigation window)",
          "Ventanas flotantes (para la ventana de navegación flotante)")
        e("An",
          "On",
          "Activado")
        e("Aus, nur für das Navi-Fenster nötig",
          "Off, only needed for the navigation window",
          "Desactivado, solo necesario para la ventana de navegación")
        e("Tipp: Lange auf eine Kachel tippen, um sie zu tauschen.",
          "Tip: Long-press a tile to swap it.",
          "Consejo: mantén pulsado un mosaico para cambiarlo.")
        e("Kacheln",
          "Tiles",
          "Mosaicos")
        e("Große Kachel",
          "Large tile",
          "Mosaico grande")
        e("Kachel %d",
          "Tile %d",
          "Mosaico %d")
        e("Eigenes Bild wählen",
          "Choose your own image",
          "Elegir imagen propia")
        e("Aktiv, tippen zum Ändern",
          "Active, tap to change",
          "Activo, toca para cambiar")
        e("Aus Galerie oder Dateien",
          "From gallery or files",
          "De la galería o archivos")
        e("Zuletzt gewähltes Bild wieder nutzen",
          "Use last chosen image again",
          "Usar de nuevo la última imagen")
        e("Die mitgelieferten Hintergründe sind selbst erzeugte Farbverläufe und frei von Lizenzen. Eigene Bilder bleiben auf diesem Gerät.",
          "The included backgrounds are self-made patterns and gradients and free of licenses. Your own images stay on this device.",
          "Los fondos incluidos son patrones y degradados propios, libres de licencias. Tus imágenes se quedan en este dispositivo.")
        e("Dunkel",
          "Dark",
          "Oscuro")
        e("Hell",
          "Light",
          "Claro")
        e("Automatisch (System)",
          "Automatic (system)",
          "Automático (sistema)")
        e("Nach Uhrzeit (Tag/Nacht)",
          "By time of day (day/night)",
          "Según la hora (día/noche)")
        e("Design",
          "Theme",
          "Tema")
        e("Nach Uhrzeit: hell von 7 bis 19 Uhr, sonst dunkel. Automatisch folgt dem Design des Systems.",
          "By time of day: light from 7 am to 7 pm, otherwise dark. Automatic follows the system theme.",
          "Según la hora: claro de 7 a 19 h, si no oscuro. Automático sigue el tema del sistema.")
        e("Sprache",
          "Language",
          "Idioma")
        e("Vollbildmodus",
          "Fullscreen mode",
          "Modo pantalla completa")
        e("Statusleiste ausblenden",
          "Hide the status bar",
          "Ocultar la barra de estado")
        e("Uhr",
          "Clock",
          "Reloj")
        e("Digital",
          "Digital",
          "Digital")
        e("Analog",
          "Analog",
          "Analógico")
        e("Anzeige",
          "Display",
          "Visualización")
        e("Kein Datum",
          "No date",
          "Sin fecha")
        e("Datumsformat",
          "Date format",
          "Formato de fecha")
        e("24-Stunden-Anzeige",
          "24-hour display",
          "Formato de 24 horas")
        e("Gilt für die digitale Uhr",
          "Applies to the digital clock",
          "Vale para el reloj digital")
        e("Wetter",
          "Weather",
          "Tiempo")
        e("Wetteranbieter",
          "Weather provider",
          "Proveedor del tiempo")
        e("Alle Anbieter sind kostenlos und brauchen keinen Schlüssel. Bright Sky nutzt Daten des Deutschen Wetterdienstes.",
          "All providers are free and need no key. Bright Sky uses data from the German Weather Service.",
          "Todos los proveedores son gratuitos y no necesitan clave. Bright Sky usa datos del Servicio Meteorológico Alemán.")
        e("Navigation",
          "Navigation",
          "Navegación")
        e("Musik",
          "Music",
          "Música")
        e("Keine",
          "None",
          "Ninguna")
        e("Tipp: In der App-Übersicht lange auf eine App tippen, um sie zu verstecken oder die App-Info zu öffnen.",
          "Tip: Long-press an app in the app overview to hide it or open its app info.",
          "Consejo: mantén pulsada una app en la vista general para ocultarla o abrir su info.")
        e("%d versteckt, tippen zum Einblenden",
          "%d hidden, tap to show",
          "%d ocultas, toca para mostrar")
        e("%s versteckt",
          "%s hidden",
          "%s oculta")
        e("%s wird wieder angezeigt",
          "%s is shown again",
          "%s se muestra de nuevo")
        e("Fenster ausrichten",
          "Align window",
          "Alinear ventana")
        e("Die Bedienungshilfe schiebt das Navi-Fenster auf die Kachel",
          "Accessibility moves the navigation window onto the tile",
          "Accesibilidad mueve la ventana de navegación al mosaico")
        e("Automatisch starten",
          "Start automatically",
          "Iniciar automáticamente")
        e("Navi-Fenster beim Öffnen des Launchers starten (nur mit Freeform)",
          "Start the navigation window when the launcher opens (Freeform only)",
          "Iniciar la ventana de navegación al abrir el launcher (solo con Freeform)")
        e("Freeform aktivieren",
          "Enable Freeform",
          "Activar Freeform")
        e("Braucht einmalig ein ADB-Recht",
          "Needs a one-time ADB permission",
          "Necesita un permiso ADB una sola vez")
        e("Freeform-Status anzeigen",
          "Show Freeform status",
          "Mostrar estado de Freeform")
        e("Entwickleroptionen öffnen",
          "Open developer options",
          "Abrir opciones de desarrollador")
        e("Diagnose an den Entwickler schicken",
          "Send diagnostics to the developer",
          "Enviar diagnóstico al desarrollador")
        e("Protokoll kopieren",
          "Copy log",
          "Copiar registro")
        e("Protokoll anzeigen",
          "Show log",
          "Mostrar registro")
        e("Info",
          "Info",
          "Info")
        e("Willkommen",
          "Welcome",
          "Bienvenido")
        e("In wenigen Schritten richtest du alle Rechte und Hilfen ein. Alles geht ohne Root. Jeden Schritt kannst du überspringen und später unter Einstellungen > Einrichtung nachholen.",
          "In a few steps you set up all permissions and helpers. Everything works without root. You can skip any step and catch up later under Settings > Setup.",
          "En pocos pasos configuras todos los permisos y ayudas. Todo funciona sin root. Puedes omitir cualquier paso y completarlo luego en Ajustes > Configuración.")
        e("Damit die Home-Taste den MiQu Car Launcher öffnet, wähle ihn als Startbildschirm und dann „Immer“.",
          "So the Home button opens MiQu Car Launcher, choose it as the home screen and then “Always”.",
          "Para que el botón Inicio abra MiQu Car Launcher, elígelo como pantalla de inicio y luego «Siempre».")
        e("Startbildschirm wählen",
          "Choose home screen",
          "Elegir pantalla de inicio")
        e("Für den Tacho (km/h), die eingebaute Karte und das Wetter.",
          "For the speedometer (km/h), the built-in map and the weather.",
          "Para el velocímetro (km/h), el mapa integrado y el tiempo.")
        e("Standort erlauben",
          "Allow location",
          "Permitir ubicación")
        e("App-Info öffnen (falls nichts passiert)",
          "Open app info (if nothing happens)",
          "Abrir info de la app (si no pasa nada)")
        e("Benachrichtigungszugriff",
          "Notification access",
          "Acceso a notificaciones")
        e("Damit die Musik-Kachel Titel, Cover und Tasten zeigt und die Karte den nächsten Navi-Hinweis einblendet. Zuerst: In der App-Info oben rechts die drei Punkte öffnen, „Eingeschränkte Einstellungen zulassen“ wählen und zurückgehen. Danach den Benachrichtigungszugriff öffnen und „MiQu Car Launcher“ einschalten.",
          "So the music tile shows title, cover and buttons of the running music app. First: in the app info open the three dots at the top right, choose “Allow restricted settings” and go back. Then open notification access and switch on “MiQu Car Launcher”.",
          "Para que el mosaico de música muestre título, carátula y botones de la app de música. Primero: en la info de la app abre los tres puntos arriba a la derecha, elige «Permitir ajustes restringidos» y vuelve. Después abre el acceso a notificaciones y activa «MiQu Car Launcher».")
        e("Benachrichtigungszugriff öffnen",
          "Open notification access",
          "Abrir acceso a notificaciones")
        e("App-Info öffnen (Eingeschränkte Einstellungen)",
          "Open app info (restricted settings)",
          "Abrir info de la app (ajustes restringidos)")
        e("Damit der Launcher das Navi-Fenster auf die Navi-Kachel schieben kann. Der Dienst liest nur, welche App in welchem Fenster läuft. Schalte „MiQu Car Launcher“ ein. Ist der Schalter grau, hilft wieder „Eingeschränkte Einstellungen zulassen“ in der App-Info.",
          "So the launcher can move the navigation window onto the navigation tile. The service only reads which app is in which window. Switch on “MiQu Car Launcher”. If the switch is greyed out, “Allow restricted settings” in the app info helps again.",
          "Para que el launcher pueda mover la ventana de navegación al mosaico de navegación. El servicio solo lee qué app está en qué ventana. Activa «MiQu Car Launcher». Si el interruptor está en gris, vuelve a ayudar «Permitir ajustes restringidos» en la info de la app.")
        e("Bedienungshilfe öffnen",
          "Open accessibility",
          "Abrir accesibilidad")
        e("Freeform-Fenster (optional)",
          "Freeform windows (optional)",
          "Ventanas flotantes (opcional)")
        e("Damit Maps oder Waze als schwebendes Fenster in der Navi-Kachel läuft, muss Freeform an sein: Entwickleroptionen > „Freiform-Fenster aktivieren“ und „Aktivitätengröße darf immer angepasst werden“, danach neu starten. Ohne Freeform nutzt du die eingebaute Karte, sie läuft ohne all das.",
          "So Maps or Waze runs as a floating window in the navigation tile, Freeform must be on: Developer options > “Enable freeform windows” and “Force activities to be resizable”, then restart. Without Freeform you use the built-in map, which works without any of this.",
          "Para que Maps o Waze se ejecute como ventana flotante en el mosaico de navegación, Freeform debe estar activado: Opciones de desarrollador > «Activar ventanas de forma libre» y «Forzar que las actividades sean redimensionables», luego reinicia. Sin Freeform usas el mapa integrado, que funciona sin nada de esto.")
        e("Navigation und Musik",
          "Navigation and music",
          "Navegación y música")
        e("Wähle deine Navigations-App (Maps, Waze, ...) und deine Musik-App. Ein Tipp auf die Musik-Kachel öffnet dann diese App.",
          "Choose your navigation app (Maps, Waze, ...) and your music app. Tapping the music tile then opens that app.",
          "Elige tu app de navegación (Maps, Waze, ...) y tu app de música. Tocar el mosaico de música abre entonces esa app.")
        e("Fertig",
          "Done",
          "Listo")
        e("Erledigt",
          "Done",
          "Hecho")
        e("Offen",
          "Open",
          "Pendiente")
        e("Alles Offene findest du jederzeit unter Einstellungen > Einrichtung.",
          "You can find everything still open at any time under Settings > Setup.",
          "Todo lo pendiente lo encuentras siempre en Ajustes > Configuración.")
        e("Schritt %1\$d von %2\$d",
          "Step %1\$d of %2\$d",
          "Paso %1\$d de %2\$d")
        e("Noch offen",
          "Still open",
          "Aún pendiente")
        e("Zurück",
          "Back",
          "Atrás")
        e("Überspringen",
          "Skip",
          "Omitir")
        e("Weiter",
          "Next",
          "Siguiente")
        e("Einrichtung beenden",
          "End setup",
          "Terminar configuración")
        e("Karte (eingebaut)",
          "Map (built-in)",
          "Mapa (integrado)")
        e("Navi-Fenster (Freeform)",
          "Navigation window (Freeform)",
          "Ventana de navegación (Freeform)")
        e("Geschwindigkeit",
          "Speed",
          "Velocidad")
        e("Leer",
          "Empty",
          "Vacío")
        e("Lange drücken zum Belegen",
          "Long-press to assign",
          "Mantén pulsado para asignar")
        e("Lange drücken: Navi-App wählen",
          "Long-press: choose navigation app",
          "Mantén pulsado: elegir app de navegación")
        e("Freeform aus: Tippen öffnet die Navi im Vollbild",
          "Freeform off: tap opens navigation fullscreen",
          "Freeform desactivado: tocar abre la navegación a pantalla completa")
        e("Tippen: Karte hier öffnen",
          "Tap: open map here",
          "Tocar: abrir mapa aquí")
        e("GPS-Recht fehlt",
          "GPS permission missing",
          "Falta permiso de GPS")
        e("Kein GPS",
          "No GPS",
          "Sin GPS")
        e("Keine Wiedergabe",
          "No playback",
          "Sin reproducción")
        e("Tippen: Benachrichtigungszugriff erlauben",
          "Tap: allow notification access",
          "Tocar: permitir acceso a notificaciones")
        e("Schließen",
          "Close",
          "Cerrar")
        e("Diese Einstellung ist auf dieser Head Unit nicht erreichbar",
          "This setting is not reachable on this head unit",
          "Este ajuste no es accesible en esta unidad")
        e("Nicht festgelegt, zum Auswählen tippen",
          "Not set, tap to choose",
          "Sin definir, toca para elegir")
        e("Lade…",
          "Loading…",
          "Cargando…")
        e("Kein Standort",
          "No location",
          "Sin ubicación")
        e("Wetter offline",
          "Weather offline",
          "Tiempo sin conexión")
        e("Klar",
          "Clear",
          "Despejado")
        e("Teils bewölkt",
          "Partly cloudy",
          "Parcialmente nublado")
        e("Bewölkt",
          "Cloudy",
          "Nublado")
        e("Nebel",
          "Fog",
          "Niebla")
        e("Regen",
          "Rain",
          "Lluvia")
        e("Schnee",
          "Snow",
          "Nieve")
        e("Schneeregen",
          "Sleet",
          "Aguanieve")
        e("Gewitter",
          "Thunderstorm",
          "Tormenta")
        e("Standard",
          "Default",
          "Predeterminado")
        e("Tiefsee",
          "Deep sea",
          "Mar profundo")
        e("Nordlicht",
          "Northern lights",
          "Aurora boreal")
        e("Dämmerung",
          "Dusk",
          "Crepúsculo")
        e("Glut",
          "Embers",
          "Brasas")
        e("Wald",
          "Forest",
          "Bosque")
        e("Graphit",
          "Graphite",
          "Grafito")
        e("3D Würfel",
          "3D cubes",
          "Cubos 3D")
        e("3D Tunnel",
          "3D tunnel",
          "Túnel 3D")
        e("Carbon",
          "Carbon",
          "Carbono")
        e("Dock-Symbolgröße",
          "Dock icon size",
          "Tamaño de iconos del dock")
        e("Klein",
          "Small",
          "Pequeño")
        e("Mittel",
          "Medium",
          "Mediano")
        e("Groß",
          "Large",
          "Grande")
        e("Sehr groß",
          "Very large",
          "Muy grande")
        e("Größe von Text und Darstellung",
          "Text and display size",
          "Tamaño de texto y pantalla")
        e("App-Raster",
          "App grid",
          "Cuadrícula de apps")
        e("%d pro Reihe",
          "%d per row",
          "%d por fila")
        e("Einheit",
          "Unit",
          "Unidad")
        e("Höchstgeschwindigkeit",
          "Maximum speed",
          "Velocidad máxima")
        e("Farbe des Zeigers",
          "Needle colour",
          "Color de la aguja")
        e("Grün",
          "Green",
          "Verde")
        e("Türkis",
          "Turquoise",
          "Turquesa")
        e("Blau",
          "Blue",
          "Azul")
        e("Orange",
          "Orange",
          "Naranja")
        e("Rot",
          "Red",
          "Rojo")
        e("Gelb",
          "Yellow",
          "Amarillo")
        e("Weiß",
          "White",
          "Blanco")
        e("Violett",
          "Violet",
          "Violeta")
        e("Die Skala passt sich der Höchstgeschwindigkeit an. Tippen auf die Geschwindigkeits-Kachel öffnet diese Seite.",
          "The scale adapts to the maximum speed. Tapping the speed tile opens this page.",
          "La escala se adapta a la velocidad máxima. Al tocar el mosaico de velocidad se abre esta página.")
        e("Hintergrundfarbe der Uhr",
          "Clock background colour",
          "Color de fondo del reloj")
        e("Standard (Violett)",
          "Default (violet)",
          "Predeterminado (violeta)")
        e("Grau",
          "Grey",
          "Gris")
        e("Schwarz",
          "Black",
          "Negro")
        e("Systemeinstellungen nicht gefunden",
          "System settings not found",
          "No se encontraron los ajustes del sistema")
        e("Einheitlicher Symbolhintergrund",
          "Uniform icon background",
          "Fondo de iconos uniforme")
        e("Alle Dock-Symbole auf gleichem Hintergrund, weniger bunt",
          "All dock icons on the same background, less colourful",
          "Todos los iconos del dock con el mismo fondo, menos colorido")
        e("Startart der Navi",
          "Navigation launch mode",
          "Modo de inicio de navegación")
        e("Standard (App-Symbol)",
          "Default (app icon)",
          "Predeterminado (icono de la app)")
        e("Karten-Link",
          "Map link",
          "Enlace de mapa")
        e("Eigener Task",
          "Separate task",
          "Tarea propia")
        e("Wenn die Navi nicht in der Kachel erscheint, andere Startarten probieren und danach das Protokoll teilen.",
          "If the navigation does not appear in the tile, try other launch modes and then share the log.",
          "Si la navegación no aparece en el mosaico, prueba otros modos de inicio y comparte el registro.")
        e("Keine Telefon-App gefunden",
          "No phone app found",
          "No se encontró ninguna app de teléfono")
        e("Zurück-Taste im Navi-Fenster sperren",
          "Block back key in the navigation window",
          "Bloquear la tecla Atrás en la ventana de navegación")
        e("Verhindert, dass Zurück die Navi-App beendet, solange sie in der Kachel läuft",
          "Stops Back from closing the navigation app while it runs in the tile",
          "Evita que Atrás cierre la app de navegación mientras está en el mosaico")
        e("Große Kachel links, rechts zwei kleine über einer breiten",
          "Big tile left, two small tiles above a wide one on the right",
          "Mosaico grande a la izquierda, a la derecha dos pequeños sobre uno ancho")
        e("Große Kachel rechts, links zwei kleine über einer breiten",
          "Big tile right, two small tiles above a wide one on the left",
          "Mosaico grande a la derecha, a la izquierda dos pequeños sobre uno ancho")
        e("Zwei große Kacheln nebeneinander",
          "Two big tiles side by side",
          "Dos mosaicos grandes uno al lado del otro")
        e("Zwei große Kacheln, darunter drei gleich große",
          "Two big tiles with three equal tiles below",
          "Dos mosaicos grandes y debajo tres iguales")
        e("Kein Sprachassistent gefunden",
          "No voice assistant found",
          "No se encontró ningún asistente de voz")
        e("Telefon-App wählen",
          "Choose phone app",
          "Elegir app de teléfono")
        e("Telefon",
          "Phone",
          "Teléfono")
        e("Automatisch",
          "Automatic",
          "Automático")
        e("Sprachassistent wählen",
          "Choose voice assistant",
          "Elegir asistente de voz")
        e("GPS wird gesucht …",
          "Searching for GPS …",
          "Buscando GPS …")
        e("Kartenansicht",
          "Map view",
          "Vista del mapa")
        e("Gekippt 3D (60°)",
          "Tilted 3D (60°)",
          "Inclinado 3D (60°)")
        e("Leicht gekippt (35°)",
          "Slightly tilted (35°)",
          "Ligeramente inclinado (35°)")
        e("Flach von oben",
          "Flat from above",
          "Plano desde arriba")
        e("Karte",
          "Map",
          "Mapa")
        e("Kartenfarbe",
          "Map colors",
          "Colores del mapa")
        e("Automatisch (wie der Launcher)",
          "Automatic (like the launcher)",
          "Automático (como el launcher)")
        e("Tag (hell)",
          "Day (light)",
          "Día (claro)")
        e("Nacht (dunkel)",
          "Night (dark)",
          "Noche (oscuro)")
        e("Zifferblatt",
          "Clock face",
          "Esfera")
        e("Klassisch",
          "Classic",
          "Clásico")
        e("Ziffern",
          "Numbers",
          "Números")
        e("Minimal",
          "Minimal",
          "Mínimo")
        e("Strichmarken",
          "Tick marks",
          "Marcas")
        e("Römisch",
          "Roman",
          "Romano")
        e("Balken",
          "Bars",
          "Barras")
        e("Automatisch nach Tageszeit",
          "Automatic by time of day",
          "Automático según la hora")
        e("Nach Tageszeit: Die Karte ist tagsüber hell und nachts dunkel (nach Sonnenstand am Standort), unabhängig vom Design des Launchers.",
          "By time of day: the map is light during the day and dark at night (based on the sun at your location), independent of the launcher theme.",
          "Según la hora: el mapa es claro de día y oscuro de noche (según el sol en tu ubicación), independiente del tema del launcher.")
        e("Navigations-App",
          "Navigation app",
          "App de navegación")
        e("Unten in der Karte erscheint der nächste Hinweis aus Google Maps und anderen Navi-Apps (Waze liefert keine). Dafür muss der Benachrichtigungszugriff aktiv sein. Tippen auf die Karte öffnet die Navi-App.",
          "The next instruction from Google Maps and other navigation apps (Waze provides none) appears at the bottom of the map. This needs notification access. Tapping the map opens the navigation app.",
          "La siguiente indicación de Google Maps y otras apps de navegación (Waze no ofrece ninguna) aparece abajo en el mapa. Requiere acceso a notificaciones. Tocar el mapa abre la app de navegación.")
        e("Sprachsuche",
          "Voice search",
          "Búsqueda por voz")
        e("Sprachassistent in Android einstellen",
          "Set voice assistant in Android",
          "Ajustar asistente de voz en Android")
        e("Spracheingabe: Ziel oder Anruf",
          "Voice input: destination or call",
          "Entrada de voz: destino o llamada")
        e("Ziel oder Anruf sprechen",
          "Say a destination or whom to call",
          "Di un destino o a quién llamar")
        e("Anruf an",
          "Calling",
          "Llamando a")
        e("Wen anrufen?",
          "Whom to call?",
          "¿A quién llamar?")
        e("Bitte in MiQu Nachrichten am Handy das Anrufen aus dem Auto erlauben.",
          "Please allow calls from the car in MiQu Nachrichten on your phone.",
          "Permite las llamadas desde el coche en MiQu Nachrichten en el móvil.")
        e("Kontakt nicht gefunden",
          "Contact not found",
          "Contacto no encontrado")
        e("Anruf nicht möglich",
          "Call not possible",
          "No se puede llamar")
        e("Ziel",
          "Destination",
          "Destino")
        e("Hintergrundfarbe des Wetters",
          "Weather background colour",
          "Color de fondo del tiempo")
        e("Automatisch (nach Wetter)",
          "Automatic (by weather)",
          "Automático (según el tiempo)")
        e("Start Navigation",
          "Start navigation",
          "Iniciar navegación")
        e("Start",
          "Start",
          "Iniciar")
        e("Die Karte funktioniert nur online korrekt (OpenFreeMap, © OpenStreetMap). Kacheln werden nur teilweise zwischengespeichert, eine Offline-Karte gibt es nicht.",
          "The map only works properly online (OpenFreeMap, © OpenStreetMap). Tiles are only partly cached, there is no offline map.",
          "El mapa solo funciona correctamente en línea (OpenFreeMap, © OpenStreetMap). Los mosaicos solo se guardan en parte en caché, no hay mapa sin conexión.")
        e("Info und Hilfe",
          "Info and help",
          "Info y ayuda")
        e("Freiwillig spenden",
          "Donate voluntarily",
          "Donar voluntariamente")
        e("Über Ko-fi. Danke für die Unterstützung!",
          "Via Ko-fi. Thank you for your support!",
          "Con Ko-fi. ¡Gracias por tu apoyo!")
        e("Unterstützen",
          "Support",
          "Apoyar")
        e("Freiwillige Spende",
          "Voluntary donation",
          "Donación voluntaria")
        e("Der Launcher ist kostenlos. Wenn er dir gefällt, freue ich mich über eine freiwillige Spende über Ko-fi. Das ist völlig optional, du kannst den Schritt einfach überspringen. Den Link findest du jederzeit unter Einstellungen > Info und Hilfe.",
          "The launcher is free. If you like it, I would appreciate a voluntary donation via Ko-fi. This is completely optional, you can simply skip this step. You can always find the link under Settings > Info and help.",
          "El launcher es gratuito. Si te gusta, agradezco una donación voluntaria por Ko-fi. Es totalmente opcional, puedes omitir este paso. Siempre encontrarás el enlace en Ajustes > Info y ayuda.")
        e("Über Ko-fi spenden",
          "Donate via Ko-fi",
          "Donar por Ko-fi")
        e("Große Kachel rechts, links zwei kleine, eine breite und eine flache",
          "Big tile right, two small tiles, a wide and a flat one on the left",
          "Mosaico grande a la derecha, a la izquierda dos pequeños, uno ancho y uno plano")
        e("Status (km/h, WLAN, Helligkeit)", "Status (km/h, Wi-Fi, brightness)", "Estado (km/h, Wi-Fi, brillo)")
        e("Display dimmen (Status-Kachel)", "Dim display (status tile)", "Atenuar pantalla (mosaico de estado)")
        e("Dimm-Methode", "Dimming method", "Método de atenuación")
        e("Überlagerung (empfohlen)", "Overlay (recommended)", "Superposición (recomendado)")
        e("Systemhelligkeit", "System brightness", "Brillo del sistema")
        e("Helligkeit bei Nacht", "Brightness at night", "Brillo de noche")
        e("Freigabe zum Dimmen", "Permission for dimming", "Permiso para atenuar")
        e("Erteilt", "Granted", "Concedido")
        e("Fehlt, tippen zum Erteilen", "Missing, tap to grant", "Falta, toca para conceder")
        e("Sonne mit A schaltet automatisch nach Sonnenstand, der Mond dimmt immer, die Sonne nie. Die Überlagerung braucht „Über anderen Apps einblenden“, die Systemhelligkeit „Systemeinstellungen ändern“. Beides geht ohne Root.", "Sun with A switches automatically by the sun's position, the moon always dims, the sun never. The overlay needs \"Display over other apps\", system brightness needs \"Modify system settings\". Both work without root.", "El sol con A cambia automáticamente según el sol, la luna siempre atenúa, el sol nunca. La superposición necesita «Mostrar sobre otras apps», el brillo del sistema «Modificar ajustes del sistema». Ambos funcionan sin root.")
        e("Diese Freigabe lässt sich auf dem Gerät nicht öffnen", "This permission page cannot be opened on this device", "Esta página de permisos no se puede abrir en este dispositivo")
        e("Einstellungen lassen sich nicht öffnen", "Settings cannot be opened", "No se pueden abrir los ajustes")
        e("Bitte die Freigabe zum Dimmen erteilen", "Please grant the dimming permission", "Concede el permiso para atenuar")
        e("Dateimanager", "File manager", "Gestor de archivos")
        e("Dateimanager wählen", "Choose file manager", "Elegir gestor de archivos")
        e("Keiner", "None", "Ninguno")
        e("App ändern", "Change app", "Cambiar app")
        e("Zurücksetzen, Datei-Apps des Systems wieder zeigen", "Reset, show the system file apps again", "Restablecer, mostrar de nuevo las apps de archivos del sistema")
        e("Mit einem gewählten Dateimanager werden die Datei-Apps des Systems im App-Raster ausgeblendet. Dein Dateimanager erscheint dort wie jede andere App.", "With a file manager selected, the system file apps are hidden in the app grid. Your file manager appears there like any other app.", "Con un gestor de archivos elegido, las apps de archivos del sistema se ocultan en la cuadrícula. Tu gestor aparece como cualquier otra app.")
        e("Der Standort ist schon erlaubt", "Location is already allowed", "La ubicación ya está permitida")
        e("Dock-Symbole in Graustufen", "Dock icons in grayscale", "Iconos del dock en escala de grises")
        e("Alle Symbole im Dock schwarz-weiß statt bunt", "All dock icons black and white instead of colour", "Todos los iconos del dock en blanco y negro")
        e("Dock-Symbolstil", "Dock icon style", "Estilo de iconos del dock")
        e("Einfarbig", "Single colour", "Un solo color")
        e("Graustufen", "Grayscale", "Escala de grises")
        e("Bunt", "Colourful", "Colorido")
        e("Hintergründe und Display", "Backgrounds and display", "Fondos y pantalla")
        e("Hintergrund", "Background", "Fondo")
        e("Hintergrund wählen", "Choose background", "Elegir fondo")
        e("Eigenes Bild", "Own picture", "Imagen propia")
        e("Eigene Bilder bleiben auf diesem Gerät.", "Your own pictures stay on this device.", "Tus imágenes se quedan en este dispositivo.")
        e("Schwarzer Sand", "Black sand", "Arena negra")
        e("Blaue Glut", "Blue glow", "Brillo azul")
        e("Neon-Strömung", "Neon flow", "Flujo de neón")
        e("Sechsecke", "Hexagons", "Hexágonos")
        e("Nachtblau", "Night blue", "Azul noche")
        e("Nachtblau 2", "Night blue 2", "Azul noche 2")
        e("Dock-Transparenz", "Dock transparency", "Transparencia del dock")
        e("Deckkraft", "Opacity", "Opacidad")
        e("0 % = ganz durchsichtig, 100 % = deckend", "0 % = fully transparent, 100 % = opaque", "0 % = totalmente transparente, 100 % = opaco")
        e("Kachel-Transparenz", "Tile transparency", "Transparencia de los mosaicos")
        e("Transparenz", "Transparency", "Transparencia")
        e("Gilt für alle Kacheln außer der Karte (0 bis 100 %)", "Applies to all tiles except the map (0 to 100 %)", "Vale para todos los mosaicos salvo el mapa (0 a 100 %)")
        e("Große Kachel links, rechts zwei kleine, eine breite und eine flache", "Big tile on the left, two small, one wide and one flat on the right", "Mosaico grande a la izquierda, a la derecha dos pequeños, uno ancho y uno plano")
        e("Beenden", "End", "Terminar")
        e("Maps-Hinweis auf dem Startbildschirm ausblenden (Test)", "Hide Maps notice on the home screen (test)", "Ocultar el aviso de Maps en la pantalla de inicio (prueba)")
        e("Versucht, die grüne Navi-Meldung zu verbergen, solange der Launcher vorne ist", "Tries to hide the green navigation notice while the launcher is in front", "Intenta ocultar el aviso verde de navegación mientras el launcher está delante")
        e("Android erlaubt es Apps nicht immer, laufende Navi-Meldungen zu entfernen. Wenn die Meldung bleibt, geht es auf diesem Gerät nicht.", "Android does not always let apps remove ongoing navigation notices. If the notice stays, it does not work on this device.", "Android no siempre permite quitar avisos de navegación en curso. Si el aviso sigue, no funciona en este dispositivo.")
        e("Mittel-groß", "Medium-large", "Mediano-grande")
        e("Die Meldung wird zurückgestellt, solange der Launcher vorne ist, und kommt wieder, sobald du eine andere App öffnest. Die Karte zeigt weiter alles an.", "The notice is snoozed while the launcher is in front and comes back when you open another app. The map keeps showing everything.", "El aviso se pospone mientras el launcher está delante y vuelve al abrir otra app. El mapa sigue mostrando todo.")
        e("Banner der Navi-Meldung (Systemeinstellung)", "Navigation notice banner (system setting)", "Banner del aviso de navegación (ajuste del sistema)")
        e("Öffnet die Android-Einstellung der Maps-Meldung, dort Banner/Einblenden ausschalten", "Opens the Android setting of the Maps notice, turn off banner/pop-up there", "Abre el ajuste de Android del aviso de Maps, desactiva allí el banner/aviso emergente")
        e("Das ist der sichere Weg, falls das Ausblenden auf deinem Gerät nicht klappt. Der Kanal der Meldung ist erst bekannt, während navigiert wird.", "This is the safe way if hiding does not work on your device. The channel of the notice is only known while navigating.", "Esta es la vía segura si ocultarlo no funciona en tu dispositivo. El canal del aviso solo se conoce mientras se navega.")
        e("Startbildschirm und Darstellung", "Home screen and appearance", "Pantalla de inicio y apariencia")
        e("Automatisch (nach Kachelform)", "Automatic (by tile shape)", "Automático (según la forma del mosaico)")
        e("Digital (nur Zahl)", "Digital (number only)", "Digital (solo número)")
        e("Mit Nadel (Rundskala)", "With needle (round dial)", "Con aguja (escala redonda)")
        e("Die Skala passt sich der Höchstgeschwindigkeit an. Tippen auf die Geschwindigkeits-Kachel öffnet diese Seite. Automatisch zeigt in breiten oder flachen Kacheln nur die Zahl.", "The scale adapts to the top speed. Tapping the speed tile opens this page. Automatic shows only the number in wide or flat tiles.", "La escala se adapta a la velocidad máxima. Tocar el mosaico de velocidad abre esta página. Automático muestra solo el número en mosaicos anchos o planos.")
        e("Kachel tauschen", "Swap a tile", "Cambiar mosaico")
        e("Lange auf eine Kachel tippen, um sie zu tauschen oder neu zu belegen.", "Long-press a tile to swap it or assign something else.", "Mantén pulsado un mosaico para cambiarlo o asignarle otra cosa.")
        e("Uhr und Wetter", "Clock and weather", "Reloj y tiempo")
        e("Maps hat die Navigation nicht beendet. Bitte in Maps beenden.", "Maps did not end the navigation. Please end it in Maps.", "Maps no ha terminado la navegación. Termínala en Maps.")
        e("Navigation lässt sich von hier nicht beenden. Bitte in Maps beenden.", "Navigation can't be ended from here. Please end it in Maps.", "No se puede terminar la navegación desde aquí. Termínala en Maps.")
        e("Sicherheitshinweis", "Safety notice", "Aviso de seguridad")
        e("Verstanden", "Got it", "Entendido")
        e("Bitte Einstellungen und Einrichtung nur im Stand vornehmen, nicht während der Fahrt. Die Bedienung lenkt ab. Der Fahrer bleibt jederzeit selbst für sicheres Fahren verantwortlich.", "Please change settings and run the setup only while the vehicle is stationary, not while driving. Using the device is distracting. The driver remains responsible for driving safely at all times.", "Cambia los ajustes y realiza la configuración solo con el vehículo parado, no durante la marcha. Usar el dispositivo distrae. El conductor es siempre responsable de conducir con seguridad.")
        e("WLAN / Internet", "Wi-Fi / Internet", "Wi-Fi / Internet")
        e("Helligkeit", "Brightness", "Brillo")
        e("Bluetooth", "Bluetooth", "Bluetooth")
        e("Satelliten", "Satellites", "Satélites")
        e("Höhe", "Altitude", "Altitud")
        e("Fahrzeit (heute)", "Driving time (today)", "Tiempo de conducción (hoy)")
        e("Uhrzeit", "Time", "Hora")
        e("Sprachbefehl", "Voice command", "Comando de voz")
        e("Element", "Item", "Elemento")
        e("Status-Kachel", "Status tile", "Mosaico de estado")
        e("Bis zu fünf Elemente, frei wählbar. Sie erscheinen in der gewählten Reihenfolge. Die Kachel wählst du per langem Druck auf eine Kachel. In flachen Kacheln erscheinen neben der Geschwindigkeit nur die ersten drei.", "Up to five items, freely selectable. They appear in the chosen order. Choose the tile by long-pressing a tile. In flat tiles only the first three appear next to the speed.", "Hasta cinco elementos, a tu elección. Aparecen en el orden elegido. El mosaico se elige con una pulsación larga. En los mosaicos planos solo aparecen los tres primeros junto a la velocidad.")
        e("Fahrzeit zählt im Hintergrund, solange sich das Fahrzeug bewegt, und beginnt jeden Tag bei null. Dafür läuft ein kleiner Dienst mit einer Benachrichtigung.", "Driving time is counted in the background while the vehicle moves and restarts at zero every day. A small service with a notification runs for this.", "El tiempo de conducción se cuenta en segundo plano mientras el vehículo se mueve y empieza de cero cada día. Para ello se ejecuta un pequeño servicio con una notificación.")
        e("Fahrzeit", "Driving time", "Tiempo de conducción")
        e("MiQu Car Launcher", "MiQu Car Launcher", "MiQu Car Launcher")
        e("Fahrzeit wird erfasst", "Driving time is being recorded", "Se está registrando el tiempo de conducción")
        e("Media", "Media", "Multimedia")
        e("Zoom nach Geschwindigkeit", "Zoom by speed", "Zoom según velocidad")
        e("Stark (Stadt nah, Autobahn weit)", "Strong (close in town, far on the motorway)", "Fuerte (cerca en ciudad, lejos en autopista)")
        e("Leicht", "Light", "Suave")
        e("Aus (fester Zoom)", "Off (fixed zoom)", "Desactivado (zoom fijo)")
        e("Tempolimit anzeigen", "Show speed limit", "Mostrar límite de velocidad")
        e("Zeigt oben rechts die erlaubte Höchstgeschwindigkeit der Straße (OpenStreetMap, braucht Internet, nicht überall eingetragen)", "Shows the speed limit of the current road at the top right (OpenStreetMap, needs internet, not recorded everywhere)", "Muestra arriba a la derecha el límite de velocidad de la vía (OpenStreetMap, requiere internet, no está registrado en todas partes)")
        e("Benachrichtigungen", "Notifications", "Notificaciones")
        e("Keine neuen Nachrichten", "No new messages", "Sin mensajes nuevos")
        e("Alle vorlesen", "Read all aloud", "Leer todo en voz alta")
        e("Nachricht von", "Message from", "Mensaje de")
        e("Zugriff erlauben", "Allow access", "Permitir acceso")
        e("Der Benachrichtigungszugriff fehlt. Ohne ihn kann der Launcher keine Nachrichten anzeigen.", "Notification access is missing. Without it the launcher cannot show messages.", "Falta el acceso a las notificaciones. Sin él el launcher no puede mostrar mensajes.")
        e("Sprachausgabe für diese Sprache fehlt", "Text-to-speech is not available for this language", "Falta la síntesis de voz para este idioma")
        e("Antwort an", "Reply to", "Respuesta a")
        e("Nichts verstanden", "Nothing understood", "No se entendió nada")
        e("Senden", "Send", "Enviar")
        e("Nochmal sprechen", "Speak again", "Hablar de nuevo")
        e("Antwort senden?", "Send reply?", "¿Enviar respuesta?")
        e("Antwort gesendet", "Reply sent", "Respuesta enviada")
        e("Senden nicht möglich, bitte in der App antworten", "Could not send, please reply in the app", "No se pudo enviar, responde en la app")
        e("Spracheingabe nicht verfügbar", "Voice input not available", "Entrada de voz no disponible")
        e("App deinstallieren", "Uninstall app", "Desinstalar app")
        e("Deinstallieren nicht möglich", "Cannot uninstall", "No se puede desinstalar")
        e("Wieder einblenden", "Show again", "Mostrar de nuevo")
        e("Handy für Nachrichten", "Phone for messages", "Móvil para mensajes")
        e("Keines (aus)", "None (off)", "Ninguno (desactivado)")
        e("Bluetooth-Recht erlauben, danach nochmal tippen", "Allow Bluetooth permission, then tap again", "Permite el permiso de Bluetooth y vuelve a tocar")
        e("Es sind keine gekoppelten Geräte vorhanden. Bitte das Handy zuerst in den Bluetooth-Einstellungen koppeln.", "No paired devices. Please pair the phone in the Bluetooth settings first.", "No hay dispositivos emparejados. Empareja primero el móvil en los ajustes de Bluetooth.")
        e("Auf dem Handy muss die App „MiQu Nachrichten“ eingerichtet sein.", "The app 'MiQu Nachrichten' must be set up on the phone.", "La app 'MiQu Nachrichten' debe estar configurada en el móvil.")
        e("Aus", "Off", "Desactivado")
        e("Code aus der Handy-App", "Code from the phone app", "Código de la app del móvil")
        e("Die Handy-App „MiQu Nachrichten“ zeigt einen Code. Die HU muss mit dem Handy per Bluetooth gekoppelt sein oder im Hotspot des Handys hängen.", "The phone app 'MiQu Nachrichten' shows a code. The head unit must be paired with the phone via Bluetooth or connected to its hotspot.", "La app 'MiQu Nachrichten' muestra un código. La unidad debe estar emparejada con el móvil por Bluetooth o conectada a su hotspot.")
        e("Speichern", "Save", "Guardar")
        e("Verbunden", "Connected", "Conectado")
        e("Nicht verbunden", "Not connected", "No conectado")
        e("Nachrichten vom Handy", "Messages from your phone", "Mensajes del móvil")
        e("Optional: Nachrichten (WhatsApp, SMS ...) vom Handy im Launcher lesen und per Sprache beantworten. Installiere dazu auf dem Handy die App „MiQu Nachrichten“ (sie liegt im selben GitHub-Release wie dieser Launcher), öffne sie, erlaube dort den Benachrichtigungszugriff und gib hier den angezeigten Code ein. Die HU muss im Hotspot des Handys hängen. Wichtig: Nach einem Update der Handy-App den Benachrichtigungszugriff am Handy einmal aus- und wieder einschalten.", "Optional: read messages (WhatsApp, SMS ...) from your phone in the launcher and answer them by voice. Install the app 'MiQu Nachrichten' on your phone (it is in the same GitHub release as this launcher), open it, allow notification access there and enter the code it shows here. The head unit must be connected to the phone's hotspot. Important: after updating the phone app, switch notification access off and on once on the phone.", "Opcional: leer en el launcher los mensajes del móvil (WhatsApp, SMS ...) y responder por voz. Instala en el móvil la app 'MiQu Nachrichten' (está en la misma versión de GitHub que este launcher), ábrela, permite el acceso a las notificaciones y escribe aquí el código que muestra. La unidad debe estar conectada al hotspot del móvil. Importante: tras actualizar la app del móvil, desactiva y vuelve a activar una vez el acceso a las notificaciones.")
        e("Code eingeben", "Enter code", "Introducir código")
        e("Per E-Mail an den Entwickler", "By email to the developer", "Por correo al desarrollador")
        e("Anders teilen", "Share another way", "Compartir de otra forma")
        e("Kein E-Mail-Programm gefunden", "No email app found", "No se encontró ninguna app de correo")
        e("Das Protokoll geht an miqudev84@gmail.com. Hat das Gerät kein Mail-Programm, wähle „Anders teilen“, speichere die Datei und schicke sie von einem anderen Gerät an diese Adresse.", "The log goes to miqudev84@gmail.com. If this device has no mail app, choose 'Share another way', save the file and send it to this address from another device.", "El registro se envía a miqudev84@gmail.com. Si el dispositivo no tiene app de correo, elige 'Compartir de otra forma', guarda el archivo y envíalo a esta dirección desde otro dispositivo.")
        e("Fehler oder Wünsche bitte mit dem Protokoll an miqudev84@gmail.com schicken.", "Please send bugs or wishes with the log to miqudev84@gmail.com.", "Envía errores o deseos con el registro a miqudev84@gmail.com.")
        e("Rechtliches", "Legal", "Aspectos legales")
        e("Impressum", "Legal notice", "Aviso legal")
        e("Angaben zum Anbieter", "Details about the provider", "Datos del proveedor")
        e("Datenschutz", "Privacy policy", "Política de privacidad")
        e("Welche Daten die App verarbeitet", "What data the app processes", "Qué datos procesa la app")
        e("Antwort gesendet an", "Reply sent to", "Respuesta enviada a")
        e("Keine Rückmeldung vom Handy. Die Antwort kam vermutlich nicht an, bitte erneut senden.", "No response from the phone. The reply probably did not arrive, please send it again.", "Sin respuesta del móvil. Probablemente la respuesta no llegó, envíala de nuevo.")
        e("Handy nicht verbunden. Die Antwort wird gesendet, sobald die Verbindung steht.", "Phone not connected. The reply will be sent as soon as the connection is back.", "Móvil sin conexión. La respuesta se enviará en cuanto vuelva la conexión.")
        e("Der Launcher ist kostenlos. Eine Spende ist freiwillig und läuft über Ko-fi.", "The launcher is free. Donating is voluntary and goes through Ko-fi.", "El launcher es gratuito. Donar es voluntario y se hace a través de Ko-fi.")
        e("Eigenen Betrag eingeben (€)", "Enter your own amount (€)", "Introduce otro importe (€)")
        e("Weiter zu Ko-fi", "Continue to Ko-fi", "Continuar a Ko-fi")
        e("Blinken bei zu hoher Geschwindigkeit", "Flash when speeding", "Parpadear al exceder la velocidad")
        e("Das Tempolimit-Schild blinkt, wenn du mehr als 3 km/h zu schnell bist", "The speed limit sign flashes when you are more than 3 km/h over the limit", "La señal de límite parpadea si superas el límite en más de 3 km/h")
        e("Gefahrzeichen anzeigen", "Show hazard signs", "Mostrar señales de peligro")
        e("Zeigt Bahnübergänge, Wildwechsel, Kinder und ähnliche Gefahrzeichen voraus (OpenStreetMap, braucht Internet, nicht überall eingetragen)", "Shows level crossings, wildlife, children and similar hazard signs ahead (OpenStreetMap, needs internet, not mapped everywhere)", "Muestra pasos a nivel, fauna, niños y señales de peligro similares (OpenStreetMap, requiere internet, no está en todas partes)")
        e("Bahnübergang", "Level crossing", "Paso a nivel")
        e("Gefahrstelle", "Danger ahead", "Peligro")
        e("Kurve", "Curve", "Curva")
        e("Gefälle", "Downhill", "Pendiente")
        e("Steigung", "Uphill", "Subida")
        e("Unebene Fahrbahn", "Uneven road", "Calzada irregular")
        e("Schleudergefahr", "Slippery road", "Peligro de derrape")
        e("Steinschlag", "Falling rocks", "Caída de piedras")
        e("Engstelle", "Road narrows", "Estrechamiento")
        e("Baustelle", "Roadworks", "Obras")
        e("Stau", "Traffic jam", "Atasco")
        e("Gegenverkehr", "Oncoming traffic", "Tráfico en sentido contrario")
        e("Ampel", "Traffic lights", "Semáforo")
        e("Fußgänger", "Pedestrians", "Peatones")
        e("Kinder", "Children", "Niños")
        e("Radfahrer", "Cyclists", "Ciclistas")
        e("Viehtrieb", "Livestock", "Ganado")
        e("Wildwechsel", "Wildlife", "Fauna")
        e("Bodenwelle", "Speed bump", "Resalto")
        e("Standort-Symbol", "Position icon", "Símbolo de posición")
        e("Form", "Shape", "Forma")
        e("Farbe", "Color", "Color")
        e("Punkt", "Dot", "Punto")
        e("Pfeil", "Arrow", "Flecha")
        e("Spitzer Pfeil", "Sharp arrow", "Flecha puntiaguda")
        e("Kompass-Pfeil", "Compass arrow", "Flecha brújula")
        e("Auto", "Car", "Coche")
        e("Dock links, hochkant", "Dock on the left, vertical", "Dock a la izquierda, vertical")
        e("Das Dock steht senkrecht am linken Rand statt unten", "The dock stands vertically on the left edge instead of the bottom", "El dock va en vertical en el borde izquierdo en lugar de abajo")
        e("Dock-Position", "Dock position", "Posición del dock")
        e("Unten", "Bottom", "Abajo")
        e("Links, hochkant", "Left, vertical", "Izquierda, vertical")
        e("Rechts, hochkant", "Right, vertical", "Derecha, vertical")
        e("Beim senkrechten Dock liegen die Favoriten hinter dem Herz-Symbol, dort kannst du sie auch hinzufügen. Das Navi-Symbol öffnet die Navi-App, langer Tipp wählt eine andere.",
          "With a vertical dock the favorites are behind the heart icon, where you can also add them. The navigation icon opens the navigation app, a long press chooses another one.",
          "Con el dock vertical los favoritos están tras el icono del corazón, donde también puedes añadirlos. El icono de navegación abre la app de navegación, una pulsación larga elige otra.")
        e("Favoriten",
          "Favorites",
          "Favoritos")
        e("Hinzufügen",
          "Add",
          "Añadir")
        e("Noch keine Favoriten. Tippe auf „Hinzufügen“.",
          "No favorites yet. Tap “Add”.",
          "Aún no hay favoritos. Toca «Añadir».")
        e("Anzeige angleichen", "Adjust display", "Ajustar indicación")
        e("Anzeige angleichen (Differenz zum Tacho im Auto)", "Adjust display (difference to the car's speedometer)", "Ajustar indicación (diferencia con el velocímetro del coche)")
        e("Karten-Vorlauf (Position voraus)", "Map lead (position ahead)", "Adelanto del mapa (posición adelantada)")
        e("Lautstärke beim Vorlesen anheben", "Raise volume while reading aloud", "Subir el volumen al leer en voz alta")
        e("Autostart App", "Autostart app", "Iniciar app automáticamente")
        e("Autostart entfernen", "Remove autostart", "Quitar inicio automático")
        e("%s startet nicht mehr automatisch", "%s no longer starts automatically", "%s ya no se inicia automáticamente")
        e("%s startet jetzt automatisch nach dem Einschalten", "%s now starts automatically after switch-on", "%s ahora se inicia automáticamente al encender")
        e("Autostart", "Autostart", "Inicio automático")
        e("Keine Apps", "No apps", "Sin apps")
        e("%d App(s)", "%d app(s)", "%d app(s)")
        e("Autostart jetzt ausführen", "Run autostart now", "Ejecutar inicio automático ahora")
        e("Autostart: Tippen zum Entfernen", "Autostart: tap to remove", "Inicio automático: toca para quitar")
        e("Es ist keine App für den Autostart eingetragen. In der App-Übersicht lange auf eine App tippen und \"Autostart App\" wählen. Die Apps öffnen sich dann nach jedem Einschalten nacheinander.", "No app is set for autostart. Long-press an app in the app list and choose \"Autostart app\". The apps then open one after another after every switch-on.", "No hay apps en el inicio automático. Mantén pulsada una app en la lista y elige \"Iniciar app automáticamente\". Las apps se abren una tras otra cada vez que se enciende.")
        e("sek", "sec", "s")
        e("Auch nach dem Schlafmodus starten", "Also start after sleep mode", "Iniciar también tras el modo de suspensión")
        e("Danach zurück zum Launcher", "Then return to the launcher", "Después volver al launcher")
        e("Es ist keine App eingetragen. In der App-Übersicht lange auf eine App tippen und \"Autostart App\" wählen.", "No app added. Long-press an app in the app list and choose \"Autostart app\".", "No hay apps. Mantén pulsada una app en la lista y elige \"Iniciar app automáticamente\".")
        e("Tippen auf eine App ändert die Startzeit oder nimmt sie heraus.", "Tap an app to change its start time or remove it.", "Toca una app para cambiar su hora de inicio o quitarla.")
        e("Startzeit nach dem Einschalten", "Start time after switch-on", "Hora de inicio tras encender")
        e("Sekunden nach dem Einschalten, bis die App startet", "Seconds after switch-on until the app starts", "Segundos tras encender hasta que se inicia la app")
        e("Zuletzt gespielte App", "Last played app", "Última app reproducida")
        e("Zuletzt gespielte App hinzufügen", "Add last played app", "Añadir última app reproducida")
        e("Zuletzt gespielte App entfernen", "Remove last played app", "Quitar última app reproducida")
        e("Wiedergabe fortsetzen", "Resume playback", "Reanudar reproducción")
        e("Diese Apps öffnen sich nach jedem Einschalten der HU, jede zu ihrer Startzeit. Läuft eine App mit Wiedergabe schon, wird sie übersprungen.", "These apps open after every switch-on of the head unit, each at its start time. An app that is already playing is skipped.", "Estas apps se abren cada vez que se enciende la unidad, cada una a su hora. Si una app ya está reproduciendo, se omite.")
        e("Die App, die zuletzt Wiedergabe geliefert hat", "The app that played most recently", "La app que reprodujo por última vez")
        e("Noch keine App eingetragen.", "No app added yet.", "Aún no hay apps.")
        e("App hinzufügen", "Add app", "Añadir app")
        e("Aus allen installierten Apps wählen", "Choose from all installed apps", "Elegir entre todas las apps instaladas")
        e("Autostart: App wählen", "Autostart: choose app", "Inicio automático: elegir app")
        e("Startet die App, die zuletzt Musik oder Radio abgespielt hat", "Starts the app that last played music or radio", "Inicia la app que reprodujo música o radio por última vez")
        e("Optionen", "Options", "Opciones")
        e("Auch nach kurzen Pausen, sobald der Bildschirm wieder angeht", "Also after short breaks, as soon as the screen turns on again", "También tras pausas cortas, en cuanto vuelve a encenderse la pantalla")
        e("Dafür meldet der Launcher eine leere Tastatur an, die nie benutzt wird. Sie soll verhindern, dass die HU ihn beim Ausschalten beendet.", "For this the launcher registers an empty keyboard that is never used. It is meant to stop the head unit from closing the launcher when it shuts down.", "Para ello el launcher registra un teclado vacío que nunca se usa. Sirve para que la unidad no cierre el launcher al apagarse.")
        e("Ein: Die Apps laufen im Hintergrund weiter. Aus: Die zuletzt gestartete App bleibt vorn", "On: The apps keep running in the background. Off: The last started app stays in front", "Activado: Las apps siguen en segundo plano. Desactivado: La última app iniciada se queda delante")
        e("Schickt der zuletzt gespielten App nach dem Start „Play“", "Sends \"Play\" to the last played app after it starts", "Envía \"Play\" a la última app reproducida tras iniciarla")
        e("Zum Testen, ohne die HU neu zu starten", "For testing, without restarting the head unit", "Para probar sin reiniciar la unidad")
        e("Diese Apps öffnen sich nach jedem Einschalten der HU nacheinander. Die nächste App startet erst, wenn die vorige vollständig vorn ist, frühestens zu ihrer eingestellten Zeit. Läuft eine App mit Wiedergabe schon, wird sie übersprungen.", "These apps open one after another each time the head unit is switched on. The next app starts only once the previous one is fully in front, at the earliest at its set time. An app that is already playing is skipped.", "Estas apps se abren una tras otra cada vez que se enciende la unidad. La siguiente app arranca cuando la anterior está totalmente delante, como pronto a su hora ajustada. Si una app ya está reproduciendo, se omite.")
        e("Genaues Warten ist aktiv.", "Exact waiting is active.", "La espera exacta está activa.")
        e("Genaues Warten erlauben", "Allow exact waiting", "Permitir espera exacta")
        e("Ohne Erlaubnis wartet der Launcher pro App feste 6 Sekunden. Mit „Nutzungszugriff“ erkennt er, wann die App wirklich vorn ist", "Without permission the launcher waits a fixed 6 seconds per app. With \"Usage access\" it detects when the app is really in front", "Sin permiso el launcher espera 6 segundos fijos por app. Con «Acceso de uso» detecta cuándo la app está realmente delante")
        e("Karte als Hintergrund, Dock links, drei Kacheln rechts", "Map as background, dock on the left, three tiles on the right", "Mapa de fondo, dock a la izquierda, tres mosaicos a la derecha")
        e("Ankunft", "Arrival", "Llegada")
        e("Kachel", "Tile", "Mosaico")
        e("Adressen aus Telefonbuch laden", "Load addresses from phone book", "Cargar direcciones de la agenda")
        e("Adressen werden geladen …", "Loading addresses …", "Cargando direcciones …")
        e("Keine Kontakte mit Adresse gefunden", "No contacts with an address found", "No hay contactos con dirección")
        e("Nachrichten-App aktualisieren", "Update the messages app", "Actualiza la app de mensajes")
        e("Bitte MiQu Nachrichten auf dem Handy aktualisieren. Nur mit der neuen Version lassen sich Adressen aus dem Telefonbuch laden. Danach am Handy den Benachrichtigungszugriff einmal aus- und wieder einschalten.", "Please update MiQu Nachrichten on your phone. Only the new version can load addresses from your phone book. Afterwards, turn notification access on the phone off and on again.", "Actualiza MiQu Nachrichten en el teléfono. Solo la nueva versión permite cargar direcciones de la agenda. Después, desactiva y vuelve a activar el acceso a las notificaciones en el teléfono.")
        e("Handy nicht verbunden.", "Phone not connected.", "Teléfono no conectado.")
        e("Bitte in MiQu Nachrichten am Handy den Zugriff auf die Kontakte erlauben.", "Please allow contacts access in MiQu Nachrichten on your phone.", "Permite el acceso a los contactos en MiQu Nachrichten en el teléfono.")
        e("Keine Antwort vom Handy. Bitte MiQu Nachrichten am Handy aktualisieren.", "No reply from the phone. Please update MiQu Nachrichten on your phone.", "El teléfono no responde. Actualiza MiQu Nachrichten en el teléfono.")
        e("Ziele", "Destinations", "Destinos")
        e("Autostart nach Schlaf", "Autostart after sleep", "Inicio automático tras suspensión")
        e("Wartet auf das Aufwachen der HU", "Waiting for the head unit to wake up", "Esperando a que la unidad despierte")
        e("Ziel hinzufügen", "Add destination", "Añadir destino")
        e("Ziel löschen", "Delete destination", "Eliminar destino")
        e("Name (z. B. Zuhause)", "Name (e.g. Home)", "Nombre (p. ej. Casa)")
        e("Adresse (z. B. Hauptstraße 1, Berlin)", "Address (e.g. Main Street 1, Berlin)", "Dirección (p. ej. Calle Mayor 1, Madrid)")
        e("Navigation konnte nicht gestartet werden", "Navigation could not be started", "No se pudo iniciar la navegación")
        e("Symbole bearbeiten", "Edit icons", "Editar iconos")
        e("Transparenz der Kacheln auf der Karte", "Transparency of the tiles on the map", "Transparencia de los mosaicos sobre el mapa")
    }
}
