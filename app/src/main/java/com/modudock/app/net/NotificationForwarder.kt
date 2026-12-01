package com.modudock.app.net

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.modudock.app.ModuDockApp
import org.json.JSONArray
import org.json.JSONObject

/**
 * Módulo 5, lado das notificações: o que chega no Android vira
 * `modudock.notification.post` na dock; o que o usuário dispensa no celular vira
 * `modudock.notification.dismiss`, e o PC pode dispensar (`…dismissed`) ou
 * responder (`…reply`) pela Resposta Rápida (`RemoteInput`), sem abrir o app.
 *
 * O serviço só roda depois que o usuário concede acesso a notificações em
 * Configurações; sem isso nada é lido nem encaminhado.
 */
class NotificationForwarder : NotificationListenerService() {
    private data class Posted(
        val id: String,
        val title: String,
        val text: String,
        val app: String,
        val packageName: String,
        val time: Long,
        val notification: Notification?,
    )

    private val posted = LinkedHashMap<String, Posted>()

    override fun onListenerConnected() {
        instance = this
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        posted.clear()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return

        val repo = (application as? ModuDockApp)?.repository ?: return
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

        val id = sbn.key.take(160)
        posted[id] = Posted(
            id = id,
            title = title,
            text = text,
            app = appName,
            packageName = sbn.packageName,
            time = sbn.postTime,
            notification = sbn.notification,
        )

        while (posted.size > MAX) {
            posted.remove(posted.keys.first())
        }

        repo.forwardNotification(
            id = id,
            packageName = sbn.packageName,
            appName = appName,
            title = title,
            text = text,
            ongoing = sbn.isOngoing,
            time = sbn.postTime,
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val id = sbn.key.take(160)
        if (posted.remove(id) == null) return

        val repo = (application as? ModuDockApp)?.repository ?: return
        repo.notificationDismissed(id)
    }

    /* ------------------------------------------------------------ ações */

    /** Envia a Resposta Rápida do PC (`modudock.notification.reply`). */
    fun reply(id: String, text: String): Boolean {
        val item = posted[id] ?: return false
        val notification = item.notification ?: return false
        val body = text.trim()
        if (body.isEmpty()) return false

        for (action in notification.actions.orEmpty()) {
            val inputs = action.remoteInputs ?: continue
            val input = inputs.firstOrNull { it.allowFreeFormInput } ?: continue

            val intent = Intent()
            val results = Bundle().apply { putCharSequence(input.resultKey, body) }
            RemoteInput.addResultsToIntent(inputs, intent, results)

            val sent = runCatching { action.actionIntent.send(this, 0, intent) }.isSuccess
            if (!sent) continue

            runCatching { cancelNotification(id) }
            posted.remove(id)
            return true
        }

        return false
    }

    /** O PC dispensou (`modudock.notification.dismissed`): some no celular também. */
    fun dismiss(id: String): Boolean {
        posted.remove(id)
        return runCatching { cancelNotification(id) }.isSuccess
    }

    /** Lista para a dock quando a sessão abre. */
    fun list(): JSONArray = JSONArray().also { array ->
        posted.values.toList().takeLast(MAX_RECENT).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("app", item.app)
                    .put("title", item.title)
                    .put("text", item.text)
                    .put("package", item.packageName)
                    .put("time", item.time)
                    .put("ongoing", false),
            )
        }
    }

    companion object {
        private const val MAX = 80
        private const val MAX_RECENT = 20

        /** Instância viva do serviço, usada pelo repositório para as ações. */
        @Volatile
        var instance: NotificationForwarder? = null
    }
}
