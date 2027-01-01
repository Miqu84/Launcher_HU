# MiQu Car Launcher

🇬🇧 English · 🇩🇪 [Deutsch](README.de.md)

Android-Auto-style launcher for head units. Package `de.miqu.launcher`. **No root required.**

## Features

- Swappable tiles: map, clock (digital/analog), weather, music, speed, status; eight home screen layouts (long-press a tile to swap)
- Dock at the bottom (vertical on the left with the map as background): favorites, app grid, phone, voice input (destination or call), navigation, settings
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

### 1. Launcher on the head unit

1. Install `MiQu-Car-Launcher-….apk` from the [latest release](https://github.com/Miqu84/Launcher_HU/releases/latest) and open it. The setup wizard guides you, every step can be skipped. Run it again later: Settings > Setup.
2. **Default home screen:** choose MiQu Car Launcher and tap "Always".
3. Allow **location** (map, speed, weather).
4. Switch on **notification access** (music tile, navi hints). If the switch is greyed out: app info, three dots top right, "Allow restricted settings".
5. Choose your **navigation app and music app**.
6. After an update, switch notification access off and on once if needed.

**Optional:**

- **Autostart** (Settings > Autostart): apps that open one after another after switching on.
- **Usage access** (Settings > Autostart > allow exact waiting): autostart waits until an app is really in front, and the media tile recognizes the FM radio even if it was not opened from the launcher.
- **Layout, tiles, dock:** long-press a tile to swap, everything else under Settings > Home screen.

### 2. Phone app "MiQu Nachrichten" (optional)

Needed for messages, replies, calls and contact addresses. Everything goes encrypted and directly between phone and car, nothing through the internet. The phone app is currently in German; its sections are numbered:

1. Install `MiQu-Nachrichten-….apk` from the same release on the phone.
2. Allow **notification access** (greyed out: see above). **After every phone app update, switch it off and on once.**
3. Enter the **pairing code** in the launcher: Settings > Apps > "Phone for messages".
4. **Connection:** via Bluetooth (head unit paired with the phone, allow the Bluetooth permission) or the phone's Wi-Fi hotspot. Map and traffic need the hotspot.
5. Set **battery** to unrestricted and allow autostart, otherwise the phone stops the service.
6. Check with **"Testnachricht ans Auto schicken"** (send test message).

### 3. Features with the phone app

| Feature | On the phone | In the car |
| --- | --- | --- |
| Read and answer messages | steps above | tap the bell, have it read aloud, reply by voice |
| Addresses from your contacts | section 6: allow contacts access | long-press the navigation arrow, load addresses from the phone book |
| Call by voice | section 7: "Anrufen erlauben" (allow calls) | tap the microphone, say "call Anna" |
| Automatic hotspot (test) | section 8, see below | nothing to do |

For calls the phone looks up and dials the contact itself, phone numbers are not sent to the car. The launcher must use speech input, not a voice assistant (long-press the microphone). Anything else you say goes to the navigation app as destination.

**Automatic hotspot:** put the hotspot tile into the quick settings (preferably first page), switch on the automation in the app, choose the car's Bluetooth device and enable the accessibility service "MiQu Hotspot automatisch". Then check with the two test buttons.

Problems? Settings > Info and Help > Share log.

## Report a bug

Send the log from Settings > Info and Help > "Share log". It contains device, Android version and recent events, but no message contents.
E-mail: miqudev84@gmail.com. If the head unit has no mail app, save the file and send it from another device.

## Not included yet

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
