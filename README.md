# MiQu Launcher (Launcher_Hu)

Android-Auto-ähnlicher Launcher für Head Units. Paketname: `de.miqu.launcher`. Läuft ohne Root.

## Funktionen

- Große Kachel links (Standard: Navi), vier Kacheln rechts (Uhr, Wetter, Musik, km/h)
- Jede Kachel ist frei tauschbar: **Kachel lange drücken**, dann Typ wählen
- Dock unten: Favoriten-Apps (+ zum Hinzufügen, Icon lange drücken zum Entfernen), Alle-Apps-Taste, Einstellungen
- Navi-Fenster: Google Maps, Waze oder eine andere Navi-App wird als freies Fenster genau auf die Navi-Kachel gelegt

## Navi-Fenster (Freeform)

Das Fenster klappt nur, wenn Android Freeform-Fenster erlaubt. Einmalig aktivieren, eines davon:

1. In den Entwickleroptionen "Freeform-Fenster aktivieren" und "Größenänderung erzwingen" einschalten, neu starten.
2. Per ADB (ohne Root), danach im Launcher unter Einstellungen "Freeform aktivieren" und neu starten:
   `adb shell pm grant de.miqu.launcher android.permission.WRITE_SECURE_SETTINGS`
3. Mit Root-Terminal:
   `settings put global enable_freeform_support 1`
   `settings put global force_resizable_activities 1`

Ohne Freeform öffnet die Navi-App im Vollbild.

## Einrichtung auf der Head Unit

1. APK installieren, Launcher öffnen, als Standard-Launcher wählen (Einstellungen > Standard-Launcher).
2. Standort-Recht erlauben (km/h, Wetter).
3. Musik-Kachel: Benachrichtigungszugriff für "MiQu Launcher" erlauben.
4. Navi-App wählen (Einstellungen > Navigations-App wählen).

## Bauen mit GitHub

- Jeder Push auf `main` baut die APK. Download unter Actions > letzter Lauf > Artifacts.
- Ein Tag wie `v0.1.0` erstellt zusätzlich ein Release mit der APK:
  `git tag v0.1.0 && git push origin v0.1.0`

Die APK ist mit dem Schlüssel `app/miqu.keystore` signiert, damit Updates über die installierte Version möglich sind. Für eine öffentliche Verteilung sollte dieser Schlüssel durch einen privaten aus GitHub-Secrets ersetzt werden.

## Noch nicht enthalten

- Android-Widgets von anderen Apps als Kacheln
- Dock-Favoriten per Drag and Drop sortieren
- Accessibility-Service (z. B. Dock über anderen Apps, Fenster automatisch verkleinern)
