package de.miqu.launcher

import android.service.notification.NotificationListenerService

/**
 * Leerer Listener. Er wird nur gebraucht, damit Android der App den Zugriff auf
 * aktive Medien-Sitzungen (Musik-Kachel) erlaubt, sobald der Nutzer
 * "Benachrichtigungszugriff" freigibt.
 */
class MediaListener : NotificationListenerService()
