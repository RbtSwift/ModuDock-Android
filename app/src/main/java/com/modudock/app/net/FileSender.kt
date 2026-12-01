package com.modudock.app.net

import android.content.Context
import android.net.Uri
import com.modudock.app.data.Protocol
import com.modudock.app.data.TransferItem
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Envio de arquivo pelo Módulo 1 do protocolo: oferta com os metadados, o
 * receptor aceita e o conteúdo viaja cru em quadros binários de 32 KiB até
 * `modudock.file.done`.
 */
class FileSender(
    private val context: Context,
    private val selfName: () -> String,
    private val send: (JSONObject) -> Boolean,
    private val sendBytes: (ByteArray) -> Boolean,
    private val onItem: (TransferItem) -> Unit,
    private val onFinished: (String) -> Unit,
) {
    private data class Offer(val uri: Uri, val name: String, val size: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, Offer>()

    fun send(uri: Uri) {
        scope.launch {
            val meta = describe(uri)
            if (meta == null) {
                onFinished("Não foi possível ler esse arquivo.")
                return@launch
            }

            val id = UUID.randomUUID().toString()
            val offer = Offer(uri, meta.first, meta.second)
            pending[id] = offer
            onItem(TransferItem(id = id, name = offer.name, size = offer.size, progress = 0))

            val packet = JSONObject()
                .put("t", Protocol.Msg.FILE_OFFER)
                .put("id", id)
                .put("device", selfName())
                .put("total", offer.size)
                .put(
                    "files",
                    JSONArray().put(
                        JSONObject()
                            .put("name", offer.name)
                            .put("rel", offer.name)
                            .put("size", offer.size),
                    ),
                )

            if (!send(packet)) {
                pending.remove(id)
                onItem(TransferItem(id, offer.name, offer.size, failed = "Sem conexão com o PC"))
                onFinished("Conecte um computador para enviar arquivos.")
            }
        }
    }

    /** Respostas do receptor para a oferta em andamento. */
    fun onPacket(packet: JSONObject) {
        val id = packet.optString("id")
        val offer = pending[id] ?: return

        when (packet.optString("t")) {
            Protocol.Msg.FILE_ACCEPT -> scope.launch { stream(id, offer) }
            Protocol.Msg.FILE_REJECT -> {
                pending.remove(id)
                onItem(TransferItem(id, offer.name, offer.size, failed = "Recusado pelo PC"))
                onFinished("O PC recusou ${offer.name}.")
            }
            Protocol.Msg.FILE_CANCEL -> {
                pending.remove(id)
                onItem(TransferItem(id, offer.name, offer.size, failed = "Cancelado"))
            }
        }
    }

    private suspend fun stream(id: String, offer: Offer) {
        val began = send(
            JSONObject().put("t", Protocol.Msg.FILE_BEGIN).put("id", id).put("index", 0),
        )
        if (!began) {
            pending.remove(id)
            onItem(TransferItem(id, offer.name, offer.size, failed = "Conexão encerrada"))
            return
        }

        var sent = 0L
        var chunks = 0
        var failed = false

        val opened = runCatching { context.contentResolver.openInputStream(offer.uri) }.getOrNull()
        if (opened == null) {
            pending.remove(id)
            onItem(TransferItem(id, offer.name, offer.size, failed = "Arquivo indisponível"))
            send(JSONObject().put("t", Protocol.Msg.FILE_CANCEL).put("id", id).put("reason", "unreadable"))
            return
        }

        opened.use { input ->
            val buffer = ByteArray(Protocol.CHUNK_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break

                if (!sendBytes(buffer.copyOf(read))) {
                    failed = true
                    break
                }

                sent += read
                chunks++

                // Dá fôlego ao WebSocket em vez de enfileirar o arquivo inteiro.
                if (chunks % 8 == 0) delay(6)
                if (chunks % 16 == 0) {
                    onItem(
                        TransferItem(
                            id = id,
                            name = offer.name,
                            size = offer.size,
                            progress = progress(sent, offer.size),
                        ),
                    )
                }
            }
        }

        if (failed) {
            pending.remove(id)
            onItem(TransferItem(id, offer.name, offer.size, failed = "Conexão encerrada"))
            onFinished("Envio de ${offer.name} interrompido.")
            return
        }

        send(JSONObject().put("t", Protocol.Msg.FILE_END).put("id", id).put("index", 0))
        send(JSONObject().put("t", Protocol.Msg.FILE_DONE).put("id", id))
        send(
            JSONObject()
                .put("t", Protocol.Msg.FILE_PROGRESS)
                .put("id", id)
                .put("received", offer.size)
                .put("total", offer.size),
        )

        pending.remove(id)
        onItem(TransferItem(id, offer.name, offer.size, progress = 100, done = true))
        onFinished("${offer.name} enviado.")
    }

    private fun progress(sent: Long, total: Long): Int {
        if (total <= 0) return 0
        return ((sent * 100) / total).coerceIn(0, 99).toInt()
    }

    private fun describe(uri: Uri): Pair<String, Long>? {
        val resolver = context.contentResolver
        var name = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "arquivo" }

        runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) name = cursor.getString(index) ?: name
                }
            }
        }

        val size = runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use 0L
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (index >= 0) cursor.getLong(index) else 0L
            } ?: 0L
        }.getOrDefault(0L)

        return name to size
    }
}
