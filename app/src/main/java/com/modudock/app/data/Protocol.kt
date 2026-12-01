package com.modudock.app.data

import android.net.Uri
import org.json.JSONObject

/**
 * Protocolo do ModuDock na rede local — o mesmo que o desktop implementa em
 * `modules/phoneLinkProtocol.js` e `modules/phoneLinkCore.js`.
 *
 * Descoberta por UDP na 53319 (multicast 224.0.0.167 + broadcast), pareamento
 * HTTP com PIN na 53320 (`POST /api/pair`) e sessão WebSocket autenticada pela
 * chave compartilhada em `/ws` (`modudock.hello` → `modudock.welcome`).
 */
object Protocol {
    const val VERSION = 1

    const val UDP_PORT = 53319
    const val SERVER_PORT = 53320

    const val MULTICAST_GROUP = "224.0.0.167"
    const val BROADCAST_ADDRESS = "255.255.255.255"

    const val ANNOUNCE_INTERVAL_MS = 5_000L
    const val PEER_TTL_MS = 20_000L
    const val PIN_LENGTH = 6

    const val MAX_JSON_BYTES = 64 * 1024
    const val MAX_TEXT = 16 * 1024
    const val CHUNK_SIZE = 32 * 1024

    /** Tipos de mensagem do envelope `{"t": "modudock.…"}`. */
    object Msg {
        const val ANNOUNCE = "modudock.announce"
        const val DISCOVER = "modudock.discover"
        const val HELLO = "modudock.hello"
        const val WELCOME = "modudock.welcome"
        const val BATTERY = "modudock.battery"
        const val PING = "modudock.ping"
        const val PONG = "modudock.pong"
        const val EVENT = "modudock.event"

        const val FILE_OFFER = "modudock.file.offer"
        const val FILE_ACCEPT = "modudock.file.accept"
        const val FILE_REJECT = "modudock.file.reject"
        const val FILE_BEGIN = "modudock.file.begin"
        const val FILE_END = "modudock.file.end"
        const val FILE_DONE = "modudock.file.done"
        const val FILE_CANCEL = "modudock.file.cancel"
        const val FILE_PROGRESS = "modudock.file.progress"

        const val CLIPBOARD_SYNC = "modudock.clipboard.sync"
        const val CLIPBOARD_SET = "modudock.clipboard.set"
        const val CLIPBOARD_OPEN = "modudock.clipboard.open"

        const val NOTIFICATION_POST = "modudock.notification.post"
        const val NOTIFICATION_LIST = "modudock.notification.list"
        const val NOTIFICATION_DISMISS = "modudock.notification.dismiss"
        const val NOTIFICATION_DISMISSED = "modudock.notification.dismissed"
        const val NOTIFICATION_REPLY = "modudock.notification.reply"

        const val SMS_REQUEST = "modudock.sms.request"
        const val SMS_THREADS = "modudock.sms.threads"
        const val SMS_SEND = "modudock.sms.send"
        const val SMS_SENT = "modudock.sms.sent"
        const val SMS_RECEIVED = "modudock.sms.received"

        const val MEDIA_COMMAND = "modudock.media.command"
        const val MEDIA_REQUEST = "modudock.media.request"
        const val MEDIA_STATE = "modudock.media.state"
        const val VOLUME_SET = "modudock.volume.set"
        const val VOLUME_MUTE = "modudock.volume.mute"
        const val VOLUME_REQUEST = "modudock.volume.request"
        const val VOLUME_STATE = "modudock.volume.state"

        const val CALL_RINGING = "modudock.call.ringing"
        const val CALL_ACTIVE = "modudock.call.active"
        const val CALL_ENDED = "modudock.call.ended"
        const val CALL_MUTE = "modudock.call.mute"
        const val CALL_REJECT = "modudock.call.reject"
        const val CALL_ANSWER = "modudock.call.answer"

        const val RING_START = "modudock.ring.start"
        const val RING_STOP = "modudock.ring.stop"
        const val RING_STATE = "modudock.ring.state"

        const val STORAGE_INFO = "modudock.storage.info"
        const val STORAGE_REQUEST = "modudock.storage.request"
        const val STORAGE_STATE = "modudock.storage.state"

        const val SCREEN_OFFER = "modudock.screen.offer"
        const val SCREEN_START = "modudock.screen.start"
        const val SCREEN_STOP = "modudock.screen.stop"
        const val SCREEN_STATE = "modudock.screen.state"
    }

    /** Eventos que o desktop copia para os celulares conectados. */
    object Event {
        const val DEVICE_CONNECTED = "device.connected"
        const val DEVICE_DISCONNECTED = "device.disconnected"
        const val DEVICE_BATTERY = "device.battery"
        const val DEVICE_EVENT = "device.event"
        const val CLIPBOARD_RECEIVED = "connect.clipboard.received"
        const val CLIPBOARD_SENT = "connect.clipboard.sent"
        const val CLIPBOARD_SYNCED = "connect.clipboard.synced"
        const val FILES_OFFER = "connect.files.offer"
        const val FILES_UPDATE = "connect.files.update"
        const val FILES_DONE = "connect.files.done"
        const val FILES_ERROR = "connect.files.error"
        const val MEDIA_STATE = "connect.media.state"
    }

    /** Lê um pacote recebido; devolve null quando não é do protocolo. */
    fun parse(raw: String?): JSONObject? {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("{")) return null
        return try {
            val packet = JSONObject(text)
            val type = packet.optString("t")
            if (!type.startsWith("modudock.")) null else packet
        } catch (_: Exception) {
            null
        }
    }

    fun battery(level: Int?, charging: Boolean): JSONObject = JSONObject().apply {
        if (level != null) put("level", level.coerceIn(0, 100))
        put("charging", charging)
    }

    fun announce(
        id: String,
        name: String,
        port: Int = SERVER_PORT,
        battery: BatterySnapshot,
    ): JSONObject = JSONObject()
        .put("t", Msg.ANNOUNCE)
        .put("v", VERSION)
        .put("id", id)
        .put("name", name)
        .put("type", "mobile")
        .put("port", port)
        .put("battery", battery(level = battery.level, charging = battery.charging))

    fun discover(id: String): JSONObject = JSONObject()
        .put("t", Msg.DISCOVER)
        .put("v", VERSION)
        .put("id", id)
        .put("port", UDP_PORT)

    fun hello(
        id: String,
        name: String,
        key: String,
        battery: BatterySnapshot,
    ): JSONObject = JSONObject()
        .put("t", Msg.HELLO)
        .put("v", VERSION)
        .put("id", id)
        .put("name", name)
        .put("type", "mobile")
        .put("port", SERVER_PORT)
        .put("key", key)
        .put("battery", battery(level = battery.level, charging = battery.charging))

    fun batteryPacket(battery: BatterySnapshot): JSONObject = JSONObject()
        .put("t", Msg.BATTERY)
        .apply {
            battery.level?.let { put("level", it.coerceIn(0, 100)) }
            put("charging", battery.charging)
        }

    /**
     * Link do QR Code que o PC mostra no popover do Celular. O app lê host,
     * porta e PIN de uma vez.
     */
    fun pairingUri(
        host: String,
        port: Int,
        pin: String,
        id: String?,
        name: String,
        hosts: List<String> = emptyList(),
    ): String {
        val params = mutableListOf(
            "host=${Uri.encode(host)}",
            "port=$port",
            "pin=${Uri.encode(pin)}",
        )
        if (!id.isNullOrBlank()) params += "id=${Uri.encode(id)}"
        if (name.isNotBlank()) params += "name=${Uri.encode(name)}"

        // Vários IPs do mesmo PC (cabo + Wi‑Fi) vão numa lista só, sem
        // escapar a vírgula para o QR Code caber no limite do codificador.
        val all = (listOf(host) + hosts).filter { it.isNotBlank() }.distinct()
        if (all.size > 1) params += "hosts=${all.joinToString(",")}"

        return "modudock://pair?${params.joinToString("&")}"
    }

    /** Aceita `modudock://pair?…` e também um link http com os mesmos campos. */
    fun parsePairingUri(raw: String?): PairTarget? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null

        val uri = try {
            Uri.parse(text)
        } catch (_: Exception) {
            return null
        }

        val isModuDock = uri.scheme.equals("modudock", ignoreCase = true)
        val pairPath = uri.host.equals("pair", ignoreCase = true) ||
            uri.path.orEmpty().trim('/').equals("pair", ignoreCase = true)
        if (!isModuDock && uri.scheme?.startsWith("http") != true) return null
        if (isModuDock && !pairPath) return null

        val host = uri.getQueryParameter("host")?.trim().orEmpty()
        val pin = uri.getQueryParameter("pin")?.trim().orEmpty()
        if (host.isEmpty() || pin.isEmpty()) return null

        val port = uri.getQueryParameter("port")?.toIntOrNull() ?: SERVER_PORT
        if (port !in 1..65535) return null

        // `hosts` lista todos os endereços do PC; o app testa cada um até
        // achar o que responde (o do cabo pode estar isolado do Wi‑Fi).
        val listed = uri.getQueryParameter("hosts")
            .orEmpty()
            .split(',', ';', ' ')
            .map { it.trim() }
            .filter { isHostLike(it) }

        return PairTarget(
            host = host,
            port = port,
            pin = pin,
            id = uri.getQueryParameter("id"),
            name = uri.getQueryParameter("name"),
            hosts = (listOf(host) + listed).distinct(),
        )
    }

    private fun isHostLike(value: String): Boolean =
        value.isNotBlank() && value.length <= 253 && value.matches(Regex("[A-Za-z0-9._-]+"))

    /** PIN de 6 dígitos, com zeros à esquerda quando o PC mostra `048291`. */
    fun normalizePin(raw: String?): String {
        val digits = raw.orEmpty().filter { it.isDigit() }.take(PIN_LENGTH)
        return digits
    }
}

data class PairTarget(
    val host: String,
    val port: Int,
    val pin: String,
    val id: String? = null,
    val name: String? = null,
    /** Todos os IPs anunciados pelo PC (host incluído), na ordem de teste. */
    val hosts: List<String> = emptyList(),
)

data class Identity(val id: String, val name: String)

data class BatterySnapshot(val level: Int?, val charging: Boolean)
