package com.modudock.app.net

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Módulo 5, lado do SMS: o PC pede as conversas
 * (`modudock.sms.request` → `modudock.sms.threads`), envia
 * (`modudock.sms.send` → `modudock.sms.sent`) e o que chega no celular vira
 * `modudock.sms.received`. Só funciona com as permissões de SMS concedidas
 * pelo usuário; sem elas o app responde o motivo em vez de fingir.
 */
class SmsBridge(
    private val context: Context,
    private val send: (JSONObject) -> Boolean,
    private val onHistory: (title: String, detail: String) -> Unit,
    private val onToast: (String) -> Unit,
) {
    private var receiver: BroadcastReceiver? = null

    fun canRead(): Boolean = granted(Manifest.permission.READ_SMS)

    fun canSend(): Boolean = granted(Manifest.permission.SEND_SMS)

    /** Escuta o SMS que chega enquanto a sessão está aberta. */
    fun register() {
        if (receiver != null) return
        if (!granted(Manifest.permission.RECEIVE_SMS)) return

        val listener = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent == null) return
                incoming(intent)
            }
        }

        runCatching {
            ContextCompat.registerReceiver(
                context,
                listener,
                IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION),
                ContextCompat.RECEIVER_EXPORTED,
            )
            receiver = listener
        }
    }

    fun unregister() {
        val listener = receiver ?: return
        receiver = null
        runCatching { context.unregisterReceiver(listener) }
    }

    /** Responde `modudock.sms.threads` com as conversas e as últimas mensagens. */
    fun sendThreads() {
        if (!canRead()) {
            send(
                JSONObject()
                    .put("t", "modudock.sms.threads")
                    .put("items", JSONArray())
                    .put("error", "sem_permissao"),
            )
            onToast("Conceda acesso a SMS para ler as conversas.")
            return
        }

        val threads = runCatching { read() }.getOrElse { emptyList() }
        val items = JSONArray()
        threads.forEach { thread -> items.put(thread) }

        send(JSONObject().put("t", "modudock.sms.threads").put("items", items))
    }

    /** Envia um SMS e registra em Enviados, com o id devolvido ao PC. */
    fun send(to: String, text: String): Boolean {
        val address = to.trim()
        val body = text.trim()

        if (address.isEmpty() || body.isEmpty()) return false
        if (!canSend()) {
            onToast("Conceda acesso para enviar SMS.")
            return false
        }

        val ok = runCatching {
            val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: return false

            val parts = manager.divideMessage(body)
            if (parts.size <= 1) {
                manager.sendTextMessage(address, null, body, null, null)
            } else {
                manager.sendMultipartTextMessage(address, null, parts, null, null)
            }
        }.isSuccess

        if (!ok) {
            onToast("Não foi possível enviar o SMS.")
            return false
        }

        val id = UUID.randomUUID().toString()
        val time = System.currentTimeMillis()
        store(address, body, time, Telephony.Sms.MESSAGE_TYPE_SENT)

        send(
            JSONObject()
                .put("t", "modudock.sms.sent")
                .put("id", id)
                .put("to", address)
                .put("text", body.take(400))
                .put("time", time),
        )

        onHistory("SMS enviado", address)
        return true
    }

    /* ------------------------------------------------------------ leitura */

    private fun read(): List<JSONObject> {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
        )

        val conversations = linkedMapOf<String, MutableList<JSONObject>>()

        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(Telephony.Sms._ID)
            val addressIndex = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIndex = cursor.getColumnIndex(Telephony.Sms.BODY)
            val dateIndex = cursor.getColumnIndex(Telephony.Sms.DATE)
            val typeIndex = cursor.getColumnIndex(Telephony.Sms.TYPE)

            while (cursor.moveToNext() && conversations.size <= MAX_THREADS) {
                val address = cursor.getString(addressIndex)?.trim().orEmpty()
                if (address.isEmpty()) continue

                val list = conversations.getOrPut(address) { mutableListOf() }
                if (list.size >= MAX_PER_THREAD) continue

                val type = if (typeIndex >= 0) cursor.getInt(typeIndex) else 0
                list += JSONObject()
                    .put("id", if (idIndex >= 0) cursor.getLong(idIndex).toString() else "")
                    .put("address", address)
                    .put("body", cursor.getString(bodyIndex).orEmpty().take(600))
                    .put("time", if (dateIndex >= 0) cursor.getLong(dateIndex) else 0L)
                    .put("incoming", type == Telephony.Sms.MESSAGE_TYPE_INBOX)
            }
        }

        return conversations.map { (address, messages) ->
            JSONObject()
                .put("address", address)
                .put("name", nameOf(address))
                .put("count", messages.size)
                .put("time", messages.maxOfOrNull { it.optLong("time") } ?: 0L)
                .put(
                    "preview",
                    messages.maxByOrNull { it.optLong("time") }
                        ?.optString("body")
                        ?.take(90)
                        .orEmpty(),
                )
                .put("messages", JSONArray().also { array -> messages.forEach { array.put(it) } })
        }.sortedByDescending { it.optLong("time") }
    }

    private fun incoming(intent: Intent) {
        val messages = runCatching {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        }.getOrNull().orEmpty()

        for (message in messages) {
            val address = message.originatingAddress?.trim().orEmpty()
            val body = message.messageBody.orEmpty()
            if (address.isEmpty() || body.isEmpty()) continue

            val time = message.timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()

            send(
                JSONObject()
                    .put("t", "modudock.sms.received")
                    .put("id", UUID.randomUUID().toString())
                    .put("from", address)
                    .put("name", nameOf(address))
                    .put("text", body.take(400))
                    .put("time", time),
            )

            onHistory("SMS recebido", address)
        }
    }

    private fun store(address: String, body: String, time: Long, type: Int) {
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, time)
                put(Telephony.Sms.TYPE, type)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }

            val uri = Uri.parse("content://sms/sent")
            context.contentResolver.insert(uri, values)
        }
    }

    private fun nameOf(address: String): String {
        if (!granted(Manifest.permission.READ_CONTACTS)) return ""

        return runCatching {
            val uri = Uri.withAppendedPath(
                android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(address),
            )

            context.contentResolver.query(
                uri,
                arrayOf(android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val MAX_THREADS = 40
        const val MAX_PER_THREAD = 30
    }
}
