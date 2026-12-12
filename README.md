# MiQu Launcher (Launcher_Hu)

Android-Auto-ähnlicher Launcher für Head Units. Paketname: `de.miqu.launcher`. Läuft ohne Root.

## Funktionen

- Frei tauschbare Kacheln: Karte, Uhr (digital oder analog, mehrere Zifferblätter), Wetter, Musik, km/h
- Sieben Anordnungen des Startbildschirms, Kachel lange drücken zum Tauschen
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

Die APK ist mit dem Schlüssel `app/miqu.keystore` signiert, damit Updates über die installierte Version möglich sind.

## Noch nicht enthalten

- Android-Widgets von anderen Apps als Kacheln
- Dock-Favoriten per Drag and Drop sortieren
