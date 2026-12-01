package com.modudock.app.net

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.modudock.app.data.Protocol
import com.modudock.app.data.TransferItem
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * Recebimento do Módulo 1: o PC oferece arquivos/pastas, o app aceita e grava
 * em `Downloads/ModuDock` preservando a estrutura de pastas. APK, foto, vídeo e
 * pasta são só arquivos — nada é renomeado nem recomprimido, e cada arquivo
 * recebido entra no Histórico.
 */
class FileReceiver(
    private val context: Context,
    private val send: (JSONObject) -> Boolean,
    private val autoAccept: () -> Boolean,
    private val onItem: (TransferItem) -> Unit,
    private val onHistory: (name: String, detail: String) -> Unit,
    private val onToast: (String) -> Unit,
) {
    private data class Entry(val name: String, val rel: String, val size: Long)
    private data class Offer(val id: String, val entries: List<Entry>, val total: Long)

    private class Sink(
        val stream: OutputStream,
        val uri: Uri?,
        val path: String,
    )

    private var offer: Offer? = null
    private var sink: Sink? = null
    private var current: Entry? = null
    private var written = 0L
    private var chunks = 0

    @Volatile
    var busy = false
        private set

    /** Ofertas que o PC mandou e o app aceitou (uma por vez). */
    fun onPacket(packet: JSONObject) {
        when (packet.optString("t")) {
            Protocol.Msg.FILE_OFFER -> receive(packet)

            Protocol.Msg.FILE_BEGIN -> begin(packet.optInt("index", 0))

            Protocol.Msg.FILE_END -> end()

            Protocol.Msg.FILE_DONE -> finish()

            Protocol.Msg.FILE_CANCEL -> {
                abort()
                onToast("O PC cancelou o envio.")
            }
        }
    }

    /** Quadros binários do PC só fazem sentido no meio de um arquivo. */
    fun onBinary(bytes: ByteArray): Boolean {
        val output = sink?.stream ?: return false

        return runCatching {
            output.write(bytes)
            written += bytes.size
            chunks++

            if (chunks % 16 == 0) {
                val entry = current
                val offer = offer
                if (entry != null && offer != null) {
                    onItem(
                        TransferItem(
                            id = "${offer.id}:${entry.rel}",
                            name = entry.name,
                            size = entry.size,
                            progress = progress(offer),
                        ),
                    )
                    send(
                        JSONObject()
                            .put("t", Protocol.Msg.FILE_PROGRESS)
                            .put("id", offer.id)
                            .put("received", written)
                            .put("total", offer.total),
                    )
                }
            }

            true
        }.getOrDefault(false)
    }

    private fun receive(packet: JSONObject) {
        val id = packet.optString("id")
        if (id.isBlank()) return

        abort()

        val array = packet.optJSONArray("files") ?: JSONArray()
        val entries = (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val name = clean(item.optString("name"))
            if (name.isBlank()) return@mapNotNull null
            val rel = cleanPath(item.optString("rel").ifBlank { name })
            Entry(name, rel, item.optLong("size", 0L).coerceAtLeast(0L))
        }

        if (entries.isEmpty()) return

        if (!autoAccept()) {
            reject(id, "automatico")
            onToast("Recebimento automático está desligado.")
            return
        }

        val total = packet.optLong("total", entries.sumOf { it.size }).coerceAtLeast(1L)
        offer = Offer(id, entries, total)
        busy = true

        entries.forEach { entry ->
            onItem(TransferItem(id = "$id:${entry.rel}", name = entry.name, size = entry.size))
        }

        if (!send(JSONObject().put("t", Protocol.Msg.FILE_ACCEPT).put("id", id))) {
            offer = null
            busy = false
            onToast("A sessão com o PC caiu.")
        }
    }

    private fun begin(index: Int) {
        val offer = offer ?: return
        val entry = offer.entries.getOrNull(index) ?: return

        closeSink()
        current = entry
        written = 0L
        chunks = 0

        val opened = open(entry)
        if (opened == null) {
            send(
                JSONObject()
                    .put("t", Protocol.Msg.FILE_CANCEL)
                    .put("id", offer.id)
                    .put("reason", "unwritable"),
            )
            onToast("Não consegui salvar ${entry.name}.")
            abort()
            return
        }

        sink = opened
        onItem(
            TransferItem(
                id = "${offer.id}:${entry.rel}",
                name = entry.name,
                size = entry.size,
                progress = 0,
            ),
        )
    }

    private fun end() {
        val offer = offer ?: return
        val entry = current ?: return
        val path = sink?.path.orEmpty()

        closeSink()

        onItem(
            TransferItem(
                id = "${offer.id}:${entry.rel}",
                name = entry.name,
                size = entry.size,
                progress = 100,
                done = true,
            ),
        )
        onHistory(entry.name, "Recebido do PC · $path")
    }

    private fun finish() {
        val offer = offer ?: return

        closeSink()
        this.offer = null
        current = null
        busy = false
        written = 0L
        chunks = 0

        onToast(
            if (offer.entries.size == 1) "${offer.entries.first().name} recebido."
            else "${offer.entries.size} arquivos recebidos.",
        )
    }

    private fun abort() {
        closeSink()
        offer = null
        current = null
        busy = false
        written = 0L
        chunks = 0
    }

    private fun reject(id: String, reason: String) {
        send(
            JSONObject()
                .put("t", Protocol.Msg.FILE_REJECT)
                .put("id", id)
                .put("reason", reason),
        )
    }

    private fun closeSink() {
        val current = sink ?: return
        sink = null

        runCatching { current.stream.flush() }
        runCatching { current.stream.close() }

        val uri = current.uri ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        // Tira o `IS_PENDING` para o arquivo aparecer no gerenciador de arquivos.
        runCatching {
            context.contentResolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }

    /* ------------------------------------------------------------ destino */

    private fun open(entry: Entry): Sink? {
        val relative = entry.rel.substringBeforeLast('/', "").trim('/')
        val folder = if (relative.isBlank()) FOLDER else "$FOLDER/$relative"
        val name = entry.rel.substringAfterLast('/').ifBlank { entry.name }
        val mime = mimeOf(name)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/$folder",
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val uri = runCatching {
                context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            }.getOrNull() ?: return legacy(entry, folder, name)

            val stream = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
            if (stream == null) {
                runCatching { context.contentResolver.delete(uri, null, null) }
                return legacy(entry, folder, name)
            }

            return Sink(stream, uri, "${Environment.DIRECTORY_DOWNLOADS}/$folder/$name")
        }

        return legacy(entry, folder, name)
    }

    /** Android 8 e 9: pasta pública com `WRITE_EXTERNAL_STORAGE`. */
    private fun legacy(entry: Entry, folder: String, name: String): Sink? {
        val base = runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        }.getOrNull()

        val root = base ?: context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dir = File(root, folder)

        if (!dir.exists() && !dir.mkdirs()) {
            val fallback = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val inner = File(fallback, folder)
            inner.mkdirs()

            val file = File(inner, name)
            val stream = runCatching { FileOutputStream(file) }.getOrNull() ?: return null
            return Sink(stream, null, file.absolutePath)
        }

        val file = File(dir, name)
        val stream = runCatching { FileOutputStream(file) }.getOrNull() ?: return null
        return Sink(stream, null, file.absolutePath)
    }

    private fun progress(offer: Offer): Int {
        if (offer.total <= 0) return 0
        return ((written * 100) / offer.total).coerceIn(0, 99).toInt()
    }

    private fun mimeOf(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension.isEmpty()) return "application/octet-stream"

        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"
    }

    private fun clean(raw: String): String =
        raw.substringAfterLast('/').replace('\u0000', ' ').trim().take(180)

    /** Caminho relativo sem `..`, sem barra inicial e sem caracteres de controle. */
    private fun cleanPath(raw: String): String =
        raw.split('/')
            .map { it.replace('\u0000', ' ').trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .joinToString("/")
            .take(400)
            .ifBlank { "arquivo" }

    private companion object {
        const val FOLDER = "ModuDock"
    }
}
