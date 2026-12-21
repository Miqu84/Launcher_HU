# MiQu Car Launcher

🇬🇧 English · 🇩🇪 [Deutsch](README.de.md)

Android-Auto-style launcher for head units. Package `de.miqu.launcher`. **No root required.**

## Features

- Swappable tiles: map, clock (digital/analog), weather, music, speed, status; eight home screen layouts (long-press a tile to swap)
- Dock at the bottom, left or right: favorites, app grid, phone, voice search, navigation, settings
- Own navigation map (MapLibre + OpenFreeMap, © OpenStreetMap): 3D buildings, tilted view, selectable position symbol (arrow, car, …), speed-limit sign that blinks when you are too fast, hazard signs (level crossings, danger zones)
- Turn-by-turn hints from Google Maps and OsmAnd shown in the map, plus a warning icon for one-off alerts (roadworks, traffic jams)
- Music tile with cover, title and controls
- Notification bell: read messages aloud
- Night dimming, light/dark/auto theme, own backgrounds, UI scaling
- Languages: System, German, English, Spanish

The map needs an internet connection (tiles are only partly cached, there is no offline map). Tapping the map opens your chosen navigation app.

**Navi hints work with Google Maps and OsmAnd only.** Other apps (Waze, Sygic, HERE WeGo, Magic Earth, Yandex Maps) navigate normally but only send a placeholder notification, so the bar stays empty.

## Setup

> **Google Play Protect:** The APKs are self-signed and not on the Play Store, so Play Protect may warn or block the installation on some Android versions. Choose "Install anyway", or briefly turn it off: Play Store > profile picture > Play Protect > gear > "Scan apps with Play Protect". Turn it back on afterwards. The app is not harmful.

1. Install the APK, open the launcher, set it as the default launcher.
2. Allow location (map, speed, weather).
3. Allow notification access for "MiQu Car Launcher" (music tile, navi hints). If asked, first allow "restricted settings" in the app info (three dots, top right).
4. Choose your navigation app (Settings > Map).
5. After an app update, switch notification access off and on once if needed.

Problems? Settings > Help > Share log (creates a TXT file).

## Messages from your phone (MiQu Nachrichten)

The companion app runs on your phone and forwards messages (WhatsApp, SMS, Telegram, …) encrypted to the launcher over the phone's hotspot. Everything stays between phone and car, nothing goes through the internet.

1. Install "MiQu Nachrichten" on the phone (attached to the launcher release and to its own `phone-v…` release).
2. Allow notification access. **After every phone app update, switch it off and on once.**
3. Enter the 8-digit pairing code in the launcher: Settings > Apps > "Phone for messages" (or in the setup wizard).
4. Check with "Send test message to car" in the phone app.

## Report a bug

Send the log from Settings > Info and Help > "Share log". It contains device, Android version and recent events, but no message contents.
E-mail: miqudev84@gmail.com. If the head unit has no mail app, save the file and send it from another device.

## Not included yet

- Replying to messages by voice (in progress)
- Widgets from other apps as tiles

## Data sources and licenses

Rights to the data belong to the respective providers (summary, their terms apply):

- **Map:** © OpenStreetMap contributors (ODbL). Tiles by [OpenFreeMap](https://openfreemap.org), rendering with [MapLibre Native](https://maplibre.org) (BSD).
- **Speed limits and hazards:** OpenStreetMap data via the Overpass API (ODbL). Where OSM has no entry, nothing is shown.
- **Weather (selectable):** [MET Norway](https://api.met.no) (CC BY 4.0, NLOD), [Open-Meteo](https://open-meteo.com) (CC BY 4.0), Deutscher Wetterdienst via [Bright Sky](https://brightsky.dev).
- **Libraries:** AndroidX and Kotlin (Apache 2.0).

Images: the six backgrounds (`bg_*.jpg`) and the donation icon are self-made and belong to the project.

## Legal

[Impressum](IMPRESSUM.md) and [Datenschutzerklärung](DATENSCHUTZ.md) (privacy policy, in German), also available in the app under Settings > Info and Help.

## License

All rights reserved, see `LICENSE`. Redistribution, preinstalling (e.g. as the default launcher on head units) and re-signing only with the author's written permission. The license covers the project's own code and images, not the data listed above.
