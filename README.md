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

1. APK installieren, Launcher öffnen, als Standard-Launcher wählen.
2. Standort-Recht erlauben (Karte, km/h, Wetter).
3. Benachrichtigungszugriff für „MiQu Launcher“ erlauben (Musik-Kachel und Navi-Hinweise).
4. Navi-App wählen (Einstellungen > Karte > Navigations-App).
5. Nach einem App-Update den Benachrichtigungszugriff bei Bedarf einmal aus- und wieder einschalten.

Hilfe bei Problemen: Einstellungen > Hilfe > Protokoll teilen (erzeugt eine TXT-Datei).

## Bauen mit GitHub

- Jeder Push auf `main` baut die APK. Download unter Actions > letzter Lauf > Artifacts.
- Ein Tag wie `v0.1.0` erstellt zusätzlich ein Release mit der APK:
  `git tag v0.1.0 && git push origin v0.1.0`

Die APK wird mit deinem eigenen Schlüssel signiert (siehe „Signieren mit eigenem Schlüssel“), damit Updates über die installierte Version möglich sind.

## Noch nicht enthalten

- Android-Widgets von anderen Apps als Kacheln
- Dock-Favoriten per Drag and Drop sortieren

## Signieren mit eigenem Schlüssel

Der Build signiert mit deinem privaten Schlüssel aus GitHub-Secrets (Repo → Settings → Secrets and variables → Actions):

- `MIQU_KEYSTORE_BASE64`: die Keystore-Datei als Base64
- `MIQU_STORE_PASSWORD`, `MIQU_KEY_ALIAS`, `MIQU_KEY_PASSWORD`

Schlüssel erzeugen (z. B. in Termux oder am PC):

```
keytool -genkeypair -v -keystore miqu.jks -alias miqu -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 miqu.jks
```

Die Keystore-Datei und die Passwörter nie ins Repo legen. Ohne Secrets signiert der Build mit dem Android-Debug-Schlüssel. Ein Wechsel des Schlüssels erfordert einmal Deinstallieren der alten Version.

## Lizenz

Alle Rechte vorbehalten, siehe `LICENSE`. Weitergabe, Vorinstallation (z. B. als Standard-Launcher auf Head Units) und Neu-Signieren nur mit schriftlicher Zustimmung des Urhebers.
