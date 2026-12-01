package com.modudock.app.net

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.modudock.app.ModuDockApp

/**
 * Módulo 4 do Connect, lado do celular: o que chega em
 * `modudock.notification.post` vira notificação nativa no GNOME. O serviço só
 * roda depois que o usuário concede acesso a notificações em Configurações.
 */
class NotificationForwarder : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return

        val app = application as? ModuDockApp ?: return
        val extras = sbn.notification?.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = buildString {
            append(extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty())
            val sub = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            if (sub.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(sub)
            }
        }

        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0))
                .toString()
        }.getOrDefault(sbn.packageName)

        app.repository.forwardNotification(
            packageName = sbn.packageName,
            appName = appName,
            title = title,
            text = text,
            ongoing = sbn.isOngoing,
        )
    }
}
