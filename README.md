# MiQu Launcher (Launcher_Hu)

Android-Auto-ähnlicher Launcher für Head Units. Paketname: `de.miqu.launcher`. Läuft ohne Root.

## Funktionen

- Frei tauschbare Kacheln: Karte, Uhr (digital oder analog, mehrere Zifferblätter), Wetter, Musik, km/h
- Acht Anordnungen des Startbildschirms, Kachel lange drücken zum Tauschen
- Dock unten: Favoriten-Apps, App-Übersicht, Telefon, Sprachsuche, Einstellungen
- Hell, Dunkel oder automatisch nach Uhrzeit; Sprachen: System, Deutsch, Englisch, Spanisch
- Eigene Hintergründe, Skalierung von Text und Darstellung, Vollbildmodus

## Karte

- Eigene Karte (MapLibre mit OpenFreeMap-Daten, © OpenStreetMap): 3D-Gebäude, gekippte Ansicht, Fahrtrichtung oben
- Kartenfarbe: Automatisch nach Tageszeit, wie der Launcher, immer Tag oder immer Nacht
- Die Karte funktioniert nur online korrekt: Kartenkacheln werden aus dem Internet geladen und nur teilweise zwischengespeichert. Eine Offline-Karte gibt es nicht.
- Tippen auf die Karte oder auf „Start …“ oben öffnet die gewählte Navi-App

### Navi-Hinweise (Pfeil und Wegbeschreibung)

Unten in der Karte erscheinen der nächste Abbiegehinweis, Restkilometer, Restzeit und Ankunft. Das klappt **nur mit Google Maps und OsmAnd**. Beide zeigen ihre Hinweise in einer Benachrichtigung, die der Launcher mitliest (Einstellungen > Karte > Benachrichtigungszugriff).

Andere Navi-Apps funktionieren zum Starten und Navigieren wie gewohnt, liefern aber nur einen Platzhalter ohne Navi-Daten und bleiben deshalb in der Leiste leer: Waze, Sygic, HERE WeGo, Magic Earth, Yandex Maps.

## Einrichtung

> **Hinweis zu Google Play Protect:** Die APKs sind selbst signiert und nicht im Play Store. Play Protect kann die Installation deshalb blockieren oder warnen („Unbekannte App“). Dann bei der Warnung „Trotzdem installieren“ wählen oder Play Protect vorübergehend ausschalten: Play Store > Profilbild > Play Protect > Zahnrad > „Apps mit Play Protect scannen“ aus. Nach der Installation wieder einschalten.

1. APK installieren, Launcher öffnen, als Standard-Launcher wählen.
2. Standort-Recht erlauben (Karte, km/h, Wetter).
3. Benachrichtigungszugriff für „MiQu Launcher“ erlauben (Musik-Kachel und Navi-Hinweise).
4. Navi-App wählen (Einstellungen > Karte > Navigations-App).
5. Nach einem App-Update den Benachrichtigungszugriff bei Bedarf einmal aus- und wieder einschalten.

Hilfe bei Problemen: Einstellungen > Hilfe > Protokoll teilen (erzeugt eine TXT-Datei).

## Nachrichten vom Handy (MiQu Nachrichten)

Die Begleit-App „MiQu Nachrichten“ läuft auf dem Handy und gibt Nachrichten (WhatsApp, SMS, Telegram ...) verschlüsselt über das WLAN an den Launcher weiter. Die HU muss dafür im Hotspot des Handys hängen. Alles läuft direkt zwischen Handy und Auto, nichts über das Internet.

1. App „MiQu Nachrichten“ auf dem Handy installieren (liegt im Release des Launchers und im eigenen Release `phone-v...`).
2. Benachrichtigungszugriff erlauben. **Nach jedem Update der Handy-App den Zugriff einmal aus- und wieder einschalten**, sonst läuft der Dienst nicht.
3. Den angezeigten 8-stelligen Koppelcode im Launcher unter Einstellungen > Apps > „Handy für Nachrichten“ (oder im Einrichtungs-Assistenten) eingeben.
4. Mit „Testnachricht ans Auto schicken“ in der Handy-App prüfen.

## Rechtliches

- [Impressum](IMPRESSUM.md)
- [Datenschutzerklärung](DATENSCHUTZ.md)

Beides ist auch in der App unter Einstellungen > Info und Hilfe zu finden.

## Fehler melden

Bei Fehlern oder Wünschen bitte das Protokoll schicken: im Launcher unter Einstellungen > Info und Hilfe > „Protokoll teilen“. Es enthält Gerät, Android-Version und die letzten Ereignisse, aber keine Nachrichteninhalte.

E-Mail: miqudev84@gmail.com

Hat das Gerät (z. B. die HU) kein Mail-Programm, dort „Anders teilen“ wählen, die Datei speichern und von einem anderen Gerät an diese Adresse schicken.

## Noch nicht enthalten

- Android-Widgets von anderen Apps als Kacheln

## Datenquellen und Lizenzen

Der Launcher lädt Daten von diesen Diensten. Die Rechte an den Daten liegen bei den jeweiligen Anbietern:

- **Karte:** © OpenStreetMap-Mitwirkende (Open Database License, ODbL). Kacheln von [OpenFreeMap](https://openfreemap.org), Kartendarstellung mit [MapLibre Native](https://maplibre.org) (BSD-Lizenz).
- **Tempolimit:** Straßendaten und Geschwindigkeitsangaben aus OpenStreetMap, abgerufen über die Overpass API (ODbL). Wo in OpenStreetMap kein Limit eingetragen ist, zeigt der Launcher auch keins an.
- **Wetter, Auswahl in den Einstellungen:**
  - Daten von [MET Norway](https://api.met.no) (Lizenz CC BY 4.0 und NLOD).
  - [Open-Meteo](https://open-meteo.com) (CC BY 4.0).
  - Quelle: Deutscher Wetterdienst (DWD), bereitgestellt über [Bright Sky](https://brightsky.dev).
- **Bibliotheken:** AndroidX und Kotlin (Apache-Lizenz 2.0).

Die Hinweise zu den Diensten sind eine Zusammenfassung. Maßgeblich sind die Bedingungen der Anbieter. Die Lizenz dieses Projekts (siehe unten) gilt nur für den Code und die Bilder des Projekts selbst, nicht für diese Daten.

## Bilder und Marken

- Die sechs Hintergrundbilder (`bg_*.jpg`) sind selbst per Code erzeugt und gehören dem Projekt.
- Das Spenden-Symbol (Kaffeetasse mit Herz) ist selbst gezeichnet und gehört dem Projekt.

## Lizenz

Alle Rechte vorbehalten, siehe `LICENSE`. Weitergabe, Vorinstallation (z. B. als Standard-Launcher auf Head Units) und Neu-Signieren nur mit schriftlicher Zustimmung des Urhebers.
