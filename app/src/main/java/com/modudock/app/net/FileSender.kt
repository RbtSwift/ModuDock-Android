package com.modudock.app.net

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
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
 * Envio pelo Módulo 1: vários arquivos, pastas inteiras (via Storage Access
 * Framework) e APKs, sem compressão. A oferta leva os metadados de cada
 * arquivo com o caminho relativo, o PC aceita e o conteúdo viaja cru em
 * quadros binários de 32 KiB até `modudock.file.done`.
 */
class FileSender(
    private val context: Context,
    private val selfName: () -> String,
    private val send: (JSONObject) -> Boolean,
    private val sendBytes: (ByteArray) -> Boolean,
    private val onItem: (TransferItem) -> Unit,
    private val onFinished: (String) -> Unit,
) {
    private data class Entry(val uri: Uri, val name: String, val rel: String, val size: Long)
    private data class Offer(val id: String, val entries: List<Entry>)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, Offer>()

    fun send(uri: Uri) = send(listOf(uri))

    fun send(uris: List<Uri>) {
        if (uris.isEmpty()) return

        scope.launch {
            val entries = collect(uris)
            if (entries.isEmpty()) {
                onFinished("Não foi possível ler esses arquivos.")
                return@launch
            }

            val id = UUID.randomUUID().toString()
            val offer = Offer(id, entries)
            pending[id] = offer

            entries.forEach { entry ->
                onItem(TransferItem(id = "$id:${entry.rel}", name = entry.name, size = entry.size))
            }

            val files = JSONArray()
            entries.forEach { entry ->
                files.put(
                    JSONObject()
                        .put("name", entry.name)
                        .put("rel", entry.rel)
                        .put("size", entry.size),
                )
            }

            val packet = JSONObject()
                .put("t", Protocol.Msg.FILE_OFFER)
                .put("id", id)
                .put("device", selfName())
                .put("total", entries.sumOf { it.size })
                .put("files", files)

            if (!send(packet)) {
                pending.remove(id)
                entries.forEach { entry ->
                    onItem(
                        TransferItem(
                            id = "$id:${entry.rel}",
                            name = entry.name,
                            size = entry.size,
                            failed = "Sem conexão com o PC",
                        ),
                    )
                }
                onFinished("Conecte um computador para enviar arquivos.")
            }
        }
    }

    /** Respostas do receptor para a oferta em andamento. */
    fun onPacket(packet: JSONObject) {
        val id = packet.optString("id")
        val offer = pending[id] ?: return

        when (packet.optString("t")) {
            Protocol.Msg.FILE_ACCEPT -> scope.launch { stream(offer) }

            Protocol.Msg.FILE_REJECT -> {
                pending.remove(id)
                fail(offer, "Recusado pelo PC")
                onFinished("O PC recusou ${offer.entries.first().name}.")
            }

            Protocol.Msg.FILE_CANCEL -> {
                pending.remove(id)
                fail(offer, "Cancelado")
            }
        }
    }

    private suspend fun stream(offer: Offer) {
        val total = offer.entries.sumOf { it.size }.coerceAtLeast(1L)
        var sent = 0L
        var chunks = 0

        for ((index, entry) in offer.entries.withIndex()) {
            if (!pending.containsKey(offer.id)) return

            val began = send(
                JSONObject()
                    .put("t", Protocol.Msg.FILE_BEGIN)
                    .put("id", offer.id)
                    .put("index", index),
            )
            if (!began) {
                pending.remove(offer.id)
                fail(offer, "Conexão encerrada")
                onFinished("Envio interrompido.")
                return
            }

            val opened = runCatching { context.contentResolver.openInputStream(entry.uri) }.getOrNull()
            if (opened == null) {
                pending.remove(offer.id)
                fail(offer, "Arquivo indisponível")
                send(
                    JSONObject()
                        .put("t", Protocol.Msg.FILE_CANCEL)
                        .put("id", offer.id)
                        .put("reason", "unreadable"),
                )
                return
            }

            var done = false

            opened.use { input ->
                val buffer = ByteArray(Protocol.CHUNK_SIZE)

                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break

                    if (!sendBytes(buffer.copyOf(read))) {
                        done = true
                        break
                    }

                    sent += read
                    chunks++

                    // Dá fôlego ao WebSocket em vez de enfileirar o arquivo inteiro.
                    if (chunks % 8 == 0) delay(6)
                    if (chunks % 16 == 0) {
                        onItem(
                            TransferItem(
                                id = "${offer.id}:${entry.rel}",
                                name = entry.name,
                                size = entry.size,
                                progress = ((sent * 100) / total).coerceIn(0, 99).toInt(),
                            ),
                        )
                    }
                }
            }

            if (done) {
                pending.remove(offer.id)
                fail(offer, "Conexão encerrada")
                onFinished("Envio interrompido.")
                return
            }

            send(
                JSONObject()
                    .put("t", Protocol.Msg.FILE_END)
                    .put("id", offer.id)
                    .put("index", index),
            )

            onItem(
                TransferItem(
                    id = "${offer.id}:${entry.rel}",
                    name = entry.name,
                    size = entry.size,
                    progress = 100,
                    done = true,
                ),
            )
        }

        send(JSONObject().put("t", Protocol.Msg.FILE_DONE).put("id", offer.id))
        send(
            JSONObject()
                .put("t", Protocol.Msg.FILE_PROGRESS)
                .put("id", offer.id)
                .put("received", total)
                .put("total", total),
        )

        pending.remove(offer.id)
        onFinished(
            if (offer.entries.size == 1) "${offer.entries.first().name} enviado."
            else "${offer.entries.size} arquivos enviados.",
        )
    }

    private fun fail(offer: Offer, reason: String) {
        offer.entries.forEach { entry ->
            onItem(
                TransferItem(
                    id = "${offer.id}:${entry.rel}",
                    name = entry.name,
                    size = entry.size,
                    failed = reason,
                ),
            )
        }
    }

    /* ------------------------------------------------------------ leitura */

    private fun collect(uris: List<Uri>): List<Entry> {
        val out = mutableListOf<Entry>()

        for (uri in uris) {
            if (out.size >= MAX_FILES) break

            if (isTree(uri)) {
                val root = treeName(uri)
                walk(uri, DocumentsContract.getTreeDocumentId(uri), root, out, 0)
            } else {
                describe(uri)?.let { out += it }
            }
        }

        return out
    }

    private fun isTree(uri: Uri): Boolean =
        runCatching { DocumentsContract.isTreeUri(uri) }.getOrDefault(false)

    private fun treeName(uri: Uri): String {
        val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("")
        return id.substringAfterLast('/').ifBlank { "pasta" }.take(80)
    }

    private fun walk(
        tree: Uri,
        documentId: String,
        prefix: String,
        out: MutableList<Entry>,
        depth: Int,
    ) {
        if (depth > MAX_DEPTH || out.size >= MAX_FILES) return

        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )

        runCatching {
            context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext() && out.size < MAX_FILES) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1)?.take(200) ?: "arquivo"
                    val mime = cursor.getString(2).orEmpty()
                    val size = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                    val rel = if (prefix.isBlank()) name else "$prefix/$name"

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        walk(tree, id, rel, out, depth + 1)
                    } else {
                        out += Entry(
                            uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                            name = name,
                            rel = rel,
                            size = size.coerceAtLeast(0L),
                        )
                    }
                }
            }
        }
    }

    private fun describe(uri: Uri): Entry? {
        val resolver = context.contentResolver
        var name = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "arquivo" }
        var size = 0L

        runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use

                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) name = cursor.getString(nameIndex)?.take(200) ?: name

                val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
            }
        }

        return Entry(uri = uri, name = name, rel = name, size = size.coerceAtLeast(0L))
    }

    private companion object {
        const val MAX_FILES = 500
        const val MAX_DEPTH = 12
    }
}
