package com.modudock.app.net

import com.modudock.app.data.BatterySnapshot
import com.modudock.app.data.PairedDevice
import com.modudock.app.data.Protocol
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject

/** Cliente OkHttp compartilhado: uma sessão longa e sem timeout de leitura. */
object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
}

/**
 * Sessão WebSocket autenticada (`GET /ws`). O app manda `modudock.hello` com a
 * chave do pareamento assim que a conexão abre; o desktop responde
 * `modudock.welcome` e só então a sessão vale.
 */
class LinkClient(
    device: PairedDevice,
    private val selfId: String,
    private val selfName: String,
    private val battery: BatterySnapshot,
    private val listener: Listener,
) {
    interface Listener {
        fun onWelcome(packet: JSONObject)
        fun onPacket(packet: JSONObject)
        fun onBinary(bytes: ByteArray)
        fun onClosed(reason: String)
    }

    private val finished = AtomicBoolean(false)
    private val socket: WebSocket

    init {
        val request = Request.Builder()
            .url("ws://${device.host}:${device.port}/ws")
            .build()

        socket = Http.client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(
                    Protocol.hello(selfId, selfName, device.key, battery).toString(),
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val packet = Protocol.parse(text) ?: return

                if (packet.optString("t") == Protocol.Msg.WELCOME) {
                    listener.onWelcome(packet)
                } else {
                    listener.onPacket(packet)
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                listener.onBinary(bytes.toByteArray())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (finished.compareAndSet(false, true)) {
                    listener.onClosed(reason.ifBlank { "Sessão encerrada" })
                }
            }

            override fun onFailure(webSocket: WebSocket, throwable: Throwable, response: Response?) {
                if (finished.compareAndSet(false, true)) {
                    listener.onClosed(throwable.message ?: "Falha na conexão")
                }
            }
        })
    }

    fun send(packet: JSONObject): Boolean = runCatching { socket.send(packet.toString()) }.getOrDefault(false)

    fun sendBytes(bytes: ByteArray): Boolean =
        runCatching { socket.send(ByteString.of(*bytes)) }.getOrDefault(false)

    fun close() {
        runCatching { socket.close(1000, "bye") }
    }
}
