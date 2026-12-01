package com.modudock.app.net

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import org.json.JSONObject

/**
 * Módulo 6, lado do celular: cada mudança de chamada vira
 * `modudock.call.ringing/active/ended` para a dock mostrar o aviso. As ações
 * da dock voltam como `modudock.call.answer/reject/mute` e quem atende,
 * recusa ou silencia é o próprio Android.
 *
 * O nome do contato só aparece com acesso a contatos; sem ele vai o número
 * (ou "Ligação"). Nada é lido sem a permissão de estado do telefone.
 */
class CallWatcher(
    private val context: Context,
    private val onPacket: (JSONObject) -> Unit,
    private val onHistory: (title: String, detail: String) -> Unit,
) {
    private var listener: PhoneStateListener? = null
    private var registered = false
    private var currentId: String? = null
    private var currentName = ""
    private var currentNumber = ""
    private var ringing = false
    private var muted = false

    fun start() {
        if (registered) return
        if (!granted(Manifest.permission.READ_PHONE_STATE)) return

        val manager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return

        val watcher = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                handle(state, phoneNumber.orEmpty())
            }
        }

        runCatching {
            @Suppress("DEPRECATION")
            manager.listen(watcher, PhoneStateListener.LISTEN_CALL_STATE)
            listener = watcher
            registered = true
        }
    }

    fun stop() {
        val manager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val watcher = listener

        if (manager != null && watcher != null) {
            runCatching {
                @Suppress("DEPRECATION")
                manager.listen(watcher, PhoneStateListener.LISTEN_NONE)
            }
        }

        listener = null
        registered = false
        ringing = false
        currentId = null
        currentName = ""
        currentNumber = ""
    }

    /* --------------------------------------------------------- protocolo */

    fun answer(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        if (!granted(Manifest.permission.ANSWER_PHONE_CALLS)) return false

        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
        val ok = runCatching { telecom.acceptRingingCall() }.isSuccess
        if (ok) onHistory("Chamada atendida", "Pelo PC")
        return ok
    }

    fun reject(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        if (!granted(Manifest.permission.ANSWER_PHONE_CALLS)) return false

        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return false
        val ok = runCatching { telecom.endCall() }.isSuccess
        if (ok) onHistory("Chamada recusada", "Pelo PC")
        return ok
    }

    /** Silencia o microfone da ligação, como o botão de mudo do discador. */
    fun mute(): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        muted = !muted
        return runCatching { audio.isMicrophoneMute = muted }.isSuccess
    }

    fun state(): JSONObject = JSONObject()
        .put("t", "modudock.call.state")
        .put("ringing", ringing)

    /* ----------------------------------------------------------- eventos */

    private fun handle(state: Int, number: String) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                val name = lookup(number)
                val id = number.ifBlank { "call-${System.currentTimeMillis()}" }

                currentId = id
                currentNumber = number
                currentName = name.ifBlank { "Ligação" }
                ringing = true

                onPacket(
                    JSONObject()
                        .put("t", "modudock.call.ringing")
                        .put("id", id)
                        .put("name", currentName)
                        .put("number", number)
                        .put("state", "ringing"),
                )
                onHistory("Chamada recebida", currentName)
            }

            TelephonyManager.CALL_STATE_OFFHOOK -> {
                val id = currentId ?: "call-${System.currentTimeMillis()}"

                currentId = id
                ringing = false

                onPacket(
                    JSONObject()
                        .put("t", "modudock.call.active")
                        .put("id", id)
                        .put("name", currentName.ifBlank { "Ligação" })
                        .put("number", currentNumber),
                )
            }

            else -> {
                val id = currentId ?: return

                currentId = null
                ringing = false
                muted = false

                onPacket(
                    JSONObject()
                        .put("t", "modudock.call.ended")
                        .put("id", id)
                        .put("reason", "ended"),
                )
                onHistory("Chamada encerrada", currentName.ifBlank { "Ligação" })

                currentName = ""
                currentNumber = ""
            }
        }
    }

    private fun lookup(number: String): String {
        if (number.isBlank() || !granted(Manifest.permission.READ_CONTACTS)) return ""

        return runCatching {
            val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI.buildUpon()
                .appendPath(number)
                .build()

            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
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
}
