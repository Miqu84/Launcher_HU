# MiQu Car Launcher

🇩🇪 Deutsch · 🇬🇧 [English](README.md)

Android-Auto-ähnlicher Launcher für Head Units. Paketname `de.miqu.launcher`. **Läuft ohne Root.**

## Funktionen

- Frei tauschbare Kacheln: Karte, Uhr (digital/analog), Wetter, Musik, km/h, Status; acht Anordnungen des Startbildschirms (Kachel lange drücken zum Tauschen)
- Dock unten, links oder rechts: Favoriten, App-Übersicht, Telefon, Sprachsuche, Navigation, Einstellungen
- Eigene Navi-Karte (MapLibre + OpenFreeMap, © OpenStreetMap): 3D-Gebäude, gekippte Ansicht, wählbares Standort-Symbol (Pfeil, Auto, …), Tempolimit-Schild, das bei zu schneller Fahrt blinkt, Gefahrenschilder (Bahnübergänge, Gefahrenstellen)
- Abbiege-Hinweise aus Google Maps und OsmAnd in der Karte, dazu ein Warnsymbol für einmalige Hinweise (Baustelle, Stau)
- Musik-Kachel mit Cover, Titel und Tasten
- Benachrichtigungs-Glocke: Nachrichten vorlesen
- Nachtdimmen, Hell/Dunkel/Automatisch, eigene Hintergründe, Skalierung der Darstellung
- Sprachen: System, Deutsch, Englisch, Spanisch

Die Karte braucht Internet (Kacheln nur teilweise zwischengespeichert, keine Offline-Karte). Tippen auf die Karte öffnet die gewählte Navi-App.

**Navi-Hinweise gibt es nur mit Google Maps und OsmAnd.** Andere Apps (Waze, Sygic, HERE WeGo, Magic Earth, Yandex Maps) navigieren normal, senden aber nur einen Platzhalter, die Leiste bleibt leer.

## Einrichtung

> **Google Play Protect:** Die APKs sind selbst signiert und nicht im Play Store. Play Protect kann die Installation bei manchen Android-Versionen warnen oder blockieren. Dann „Trotzdem installieren“ wählen oder Play Protect kurz ausschalten: Play Store > Profilbild > Play Protect > Zahnrad > „Apps mit Play Protect scannen“. Danach wieder einschalten. Die App ist nicht gefährlich.

1. APK installieren, Launcher öffnen, als Standard-Launcher wählen.
2. Standort-Recht erlauben (Karte, km/h, Wetter).
3. Benachrichtigungszugriff für „MiQu Car Launcher“ erlauben (Musik-Kachel, Navi-Hinweise). Falls nötig, vorher in der App-Info (drei Punkte oben rechts) „Eingeschränkte Einstellungen zulassen“ wählen.
4. Navi-App wählen (Einstellungen > Karte).
5. Nach einem App-Update den Benachrichtigungszugriff bei Bedarf einmal aus- und wieder einschalten.

Probleme? Einstellungen > Hilfe > Protokoll teilen (erzeugt eine TXT-Datei).

## Nachrichten vom Handy (MiQu Nachrichten)

Die Begleit-App läuft auf dem Handy und gibt Nachrichten (WhatsApp, SMS, Telegram, …) verschlüsselt über den Hotspot des Handys an den Launcher weiter. Alles bleibt zwischen Handy und Auto, nichts läuft über das Internet.

1. „MiQu Nachrichten“ auf dem Handy installieren (im Release des Launchers und im eigenen Release `phone-v…`).
2. Benachrichtigungszugriff erlauben. **Nach jedem Update der Handy-App den Zugriff einmal aus- und wieder einschalten.**
3. 8-stelligen Koppelcode im Launcher eingeben: Einstellungen > Apps > „Handy für Nachrichten“ (oder im Einrichtungs-Assistenten).
4. Mit „Testnachricht ans Auto schicken“ in der Handy-App prüfen.

## Fehler melden

Protokoll schicken: Einstellungen > Info und Hilfe > „Protokoll teilen“. Es enthält Gerät, Android-Version und letzte Ereignisse, aber keine Nachrichteninhalte.
E-Mail: miqudev84@gmail.com. Hat die HU kein Mail-Programm, die Datei speichern und von einem anderen Gerät schicken.

## Noch nicht enthalten

- Antworten auf Nachrichten per Sprache (in Arbeit)
- Android-Widgets anderer Apps als Kacheln

## Datenquellen und Lizenzen

Die Rechte an den Daten liegen bei den Anbietern (Zusammenfassung, maßgeblich sind deren Bedingungen):

- **Karte:** © OpenStreetMap-Mitwirkende (ODbL). Kacheln von [OpenFreeMap](https://openfreemap.org), Darstellung mit [MapLibre Native](https://maplibre.org) (BSD).
- **Tempolimit und Gefahrenstellen:** OpenStreetMap über die Overpass API (ODbL). Wo dort nichts eingetragen ist, zeigt der Launcher nichts an.
- **Wetter (wählbar):** [MET Norway](https://api.met.no) (CC BY 4.0, NLOD), [Open-Meteo](https://open-meteo.com) (CC BY 4.0), Deutscher Wetterdienst über [Bright Sky](https://brightsky.dev).
- **Bibliotheken:** AndroidX und Kotlin (Apache 2.0).

Bilder: Die sechs Hintergrundbilder (`bg_*.jpg`) und das Spenden-Symbol sind selbst erstellt und gehören dem Projekt.

## Rechtliches

[Impressum](IMPRESSUM.md) und [Datenschutzerklärung](DATENSCHUTZ.md), auch in der App unter Einstellungen > Info und Hilfe.

## Lizenz

Alle Rechte vorbehalten, siehe `LICENSE`. Weitergabe, Vorinstallation (z. B. als Standard-Launcher auf Head Units) und Neu-Signieren nur mit schriftlicher Zustimmung des Urhebers. Die Lizenz gilt nur für Code und Bilder des Projekts, nicht für die oben genannten Daten.
