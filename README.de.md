# MiQu Car Launcher

🇩🇪 Deutsch · 🇬🇧 [English](README.md)

Android-Auto-ähnlicher Launcher für Head Units. Paketname `de.miqu.launcher`. **Läuft ohne Root.**

## Funktionen

- Frei tauschbare Kacheln: Karte, Uhr (digital/analog), Wetter, Musik, km/h, Status; acht Anordnungen des Startbildschirms (Kachel lange drücken zum Tauschen)
- Dock unten (bei „Karte als Hintergrund“ links hochkant): Favoriten, App-Übersicht, Telefon, Spracheingabe (Ziel oder Anruf), Navigation, Einstellungen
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

### 1. Launcher auf der Head Unit

1. `MiQu-Car-Launcher-….apk` aus dem [neuesten Release](https://github.com/Miqu84/Launcher_HU/releases/latest) installieren und öffnen. Der Einrichtungs-Assistent führt durch die Schritte, jeden kann man überspringen. Später erneut starten: Einstellungen > Einrichtung.
2. **Standard-Startbildschirm:** MiQu Car Launcher wählen und „Immer“ antippen.
3. **Standort** erlauben (Karte, km/h, Wetter).
4. **Benachrichtigungszugriff** einschalten (Musik-Kachel, Navi-Hinweise). Ist der Schalter grau: App-Info, drei Punkte oben rechts, „Eingeschränkte Einstellungen zulassen“.
5. **Navigations-App und Musik-App** wählen.
6. Nach einem Update den Benachrichtigungszugriff bei Bedarf einmal aus- und wieder einschalten.

**Freiwillig:**

- **Autostart** (Einstellungen > Autostart): Apps, die sich nach dem Einschalten nacheinander öffnen.
- **Nutzungszugriff** (Einstellungen > Autostart > „Genaues Warten erlauben“): Der Autostart wartet, bis eine App wirklich vorn ist, und die Media-Kachel erkennt das FM-Radio auch, wenn es nicht über den Launcher geöffnet wurde.
- **Anordnung, Kacheln, Dock:** Kachel lange drücken zum Tauschen, alles Weitere unter Einstellungen > Startbildschirm.

### 2. Handy-App „MiQu Nachrichten“ (freiwillig)

Nötig für Nachrichten, Antworten, Anrufe und Kontakt-Adressen. Alles läuft verschlüsselt direkt zwischen Handy und Auto, nichts über das Internet. Die Punkte in der App sind nummeriert:

1. `MiQu-Nachrichten-….apk` aus demselben Release auf dem Handy installieren.
2. **Benachrichtigungszugriff** erlauben (grauer Schalter: siehe oben). **Nach jedem Update der Handy-App einmal aus- und wieder einschalten.**
3. **Koppelcode** im Launcher eingeben: Einstellungen > Apps > „Handy für Nachrichten“.
4. **Verbindung:** per Bluetooth (HU mit dem Handy gekoppelt, Bluetooth-Recht erlauben) oder über den WLAN-Hotspot des Handys. Karte und Verkehr brauchen den Hotspot.
5. **Akku** auf „Keine Einschränkungen“ stellen und Autostart erlauben, sonst beendet das Handy den Dienst.
6. Mit **„Testnachricht ans Auto schicken“** prüfen.

### 3. Funktionen mit der Handy-App

| Funktion | Am Handy | Im Auto |
| --- | --- | --- |
| Nachrichten lesen und beantworten | Schritte oben | Glocke antippen, vorlesen lassen, per Sprache antworten |
| Adressen aus dem Telefonbuch | Punkt 6: Zugriff auf Kontakte erlauben | Navi-Pfeil lange drücken > „Adressen aus Telefonbuch laden“ |
| Anrufen per Sprache | Punkt 7: „Anrufen erlauben“ | Mikrofon antippen, „Ruf Anna an“ oder „Anna anrufen“ sagen |
| Hotspot automatisch (Test) | Punkt 8, siehe unten | nichts zu tun |

Beim Anrufen sucht und wählt das Handy selbst, Telefonnummern werden nicht ins Auto übertragen. Dafür muss im Launcher die Spracheingabe (nicht ein Sprachassistent) gewählt sein: Mikrofon lange drücken. Alles andere, was man sagt, geht als Ziel an die Navi-App.

**Hotspot automatisch einrichten:** Hotspot-Kachel in die Schnelleinstellungen legen (am besten erste Seite), in der App die Automatik einschalten, das Bluetooth-Gerät im Auto wählen und die Bedienungshilfe „MiQu Hotspot automatisch“ aktivieren. Danach mit den beiden Test-Knöpfen prüfen.

Probleme? Einstellungen > Info und Hilfe > Protokoll teilen.

## Fehler melden

Protokoll schicken: Einstellungen > Info und Hilfe > „Protokoll teilen“. Es enthält Gerät, Android-Version und letzte Ereignisse, aber keine Nachrichteninhalte.
E-Mail: miqudev84@gmail.com. Hat die HU kein Mail-Programm, die Datei speichern und von einem anderen Gerät schicken.

## Noch nicht enthalten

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
