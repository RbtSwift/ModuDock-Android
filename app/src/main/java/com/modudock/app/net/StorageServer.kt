package com.modudock.app.net

import android.content.Context
import android.os.Build
import android.os.Environment
import android.util.Base64
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.UUID
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * Módulo 7, lado do celular: um servidor WebDAV local autenticado expõe o
 * armazenamento ao gerenciador de arquivos do Fedora pelo GVfs
 * (`dav://host:porta`), sem nuvem e sem FUSE.
 *
 * Com "Acesso a todos os arquivos" concedido, a raiz é o armazenamento
 * interno (`/sdcard`); sem ele, a pasta pública do app — o app nunca finge
 * expor o que o Android não deixa ler.
 */
class StorageServer(
    private val context: Context,
    private val deviceName: () -> String,
    private val onInfo: (JSONObject) -> Unit,
    private val onToast: (String) -> Unit,
) {
    private var server: ServerSocket? = null
    private var worker: Thread? = null

    @Volatile
    private var running = false

    private var user = ""
    private var password = ""
    private var port = 0

    val active: Boolean get() = running

    fun start() {
        if (running) return

        val opened = runCatching { ServerSocket(0) }.getOrNull()
        if (opened == null) {
            onToast("Não consegui abrir a porta do armazenamento.")
            return
        }

        server = opened
        port = opened.localPort
        user = "modudock"
        password = UUID.randomUUID().toString().replace("-", "").take(12)
        running = true

        worker = thread(name = "modudock-storage", isDaemon = true) {
            while (running) {
                val client = runCatching { opened.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { handle(client) }
            }
        }

        val host = NetInfo.localIpv4()

        onInfo(
            JSONObject()
                .put("t", "modudock.storage.info")
                .put("protocol", "webdav")
                .put("host", host)
                .put("port", port)
                .put("user", user)
                .put("password", password)
                .put("path", "/")
                .put("name", deviceName().ifBlank { "Android" })
                .put("root", root().name.ifBlank { "armazenamento" }),
        )

        onToast("Armazenamento disponível em dav://$host:$port")
    }

    fun stop() {
        running = false
        runCatching { server?.close() }
        server = null
        worker = null
        user = ""
        password = ""
        port = 0
    }

    /* ------------------------------------------------------------- HTTP */

    private fun handle(client: Socket) {
        client.use { socket ->
            socket.soTimeout = 20_000

            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())

            val head = readHead(input) ?: return
            val lines = head.split("\r\n")
            if (lines.isEmpty()) return

            val request = lines.first().split(' ')
            if (request.size < 2) {
                reply(output, 400, "Bad Request")
                return
            }

            val method = request[0].uppercase()
            val target = request[1].substringBefore('?')

            val headers = lines.drop(1).mapNotNull { line ->
                val index = line.indexOf(':')
                if (index <= 0) null
                else line.substring(0, index).trim().lowercase() to line.substring(index + 1).trim()
            }.toMap()

            if (!authorized(headers["authorization"].orEmpty())) {
                reply(
                    output,
                    401,
                    "Unauthorized",
                    extra = "WWW-Authenticate: Basic realm=\"ModuDock\"\r\n",
                )
                return
            }

            val file = resolve(target)
            if (file == null) {
                reply(output, 404, "Not Found")
                return
            }

            when (method) {
                "OPTIONS" -> reply(
                    output,
                    200,
                    "OK",
                    extra = "DAV: 1, 2\r\nAllow: OPTIONS, GET, HEAD, PROPFIND\r\n",
                )

                "GET", "HEAD" -> get(output, file, method == "HEAD")

                "PROPFIND" -> propfind(output, file, headers["depth"].orEmpty())

                else -> reply(output, 405, "Method Not Allowed", extra = "Allow: OPTIONS, GET, HEAD, PROPFIND\r\n")
            }
        }
    }

    private fun get(output: BufferedOutputStream, file: File, head: Boolean) {
        if (file.isDirectory) {
            reply(output, 403, "Forbidden")
            return
        }
        if (!file.exists() || !file.canRead()) {
            reply(output, 404, "Not Found")
            return
        }

        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${mimeOf(file.name)}\r\n")
            append("Content-Length: ${file.length()}\r\n")
            append("Last-Modified: ${javaDate(file.lastModified())}\r\n")
            append("Connection: close\r\n\r\n")
        }

        output.write(header.toByteArray())
        if (!head) {
            runCatching { file.inputStream().use { it.copyTo(output) } }
        }
        output.flush()
    }

    private fun propfind(output: BufferedOutputStream, file: File, depth: String) {
        val root = root()
        val entries = mutableListOf(file)
        if (depth.trim() != "0" && file.isDirectory) {
            file.listFiles()?.sortedBy { it.name.lowercase() }?.let { entries += it }
        }

        val body = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
            append("<D:multistatus xmlns:D=\"DAV:\">\n")

            entries.take(500).forEach { entry ->
                val relative = entry.relativeTo(root).invariantSeparatorsPath
                val href = "/" + relative.split('/').joinToString("/") { encode(it) }
                val isDir = entry.isDirectory

                append("  <D:response>\n")
                append("    <D:href>${escape(if (isDir && !href.endsWith("/")) "$href/" else href)}</D:href>\n")
                append("    <D:propstat>\n")
                append("      <D:prop>\n")
                append("        <D:displayname>${escape(entry.name)}</D:displayname>\n")
                append("        <D:iscollection>${if (isDir) 1 else 0}</D:iscollection>\n")
                append("        <D:getcontentlength>${if (isDir) 0L else entry.length()}</D:getcontentlength>\n")
                append("        <D:getlastmodified>${javaDate(entry.lastModified())}</D:getlastmodified>\n")
                append("        <D:resourcetype>${if (isDir) "<D:collection/>" else ""}</D:resourcetype>\n")
                append("      </D:prop>\n")
                append("      <D:status>HTTP/1.1 200 OK</D:status>\n")
                append("    </D:propstat>\n")
                append("  </D:response>\n")
            }

            append("</D:multistatus>\n")
        }

        val bytes = body.toByteArray()

        output.write(
            buildString {
                append("HTTP/1.1 207 Multi-Status\r\n")
                append("Content-Type: application/xml; charset=utf-8\r\n")
                append("Content-Length: ${bytes.size}\r\n")
                append("DAV: 1, 2\r\n")
                append("Connection: close\r\n\r\n")
            }.toByteArray(),
        )
        output.write(bytes)
        output.flush()
    }

    /* ---------------------------------------------------------- auxiliares */

    private fun readHead(input: InputStream): String? {
        val builder = StringBuilder()
        var last = 0

        while (builder.length < 8192) {
            val read = input.read()
            if (read < 0) break

            builder.append(read.toChar())
            if (read == '\n'.code) {
                if (last == '\n'.code) break
                last = read
            } else if (read != '\r'.code) {
                last = read
            }
        }

        return builder.toString().ifBlank { null }
    }

    private fun authorized(header: String): Boolean {
        if (header.isBlank()) return false
        val token = header.removePrefix("Basic ").removePrefix("basic ").trim()

        val decoded = runCatching {
            String(Base64.decode(token, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrNull() ?: return false

        return decoded == "$user:$password"
    }

    /** Resolve o caminho pedido dentro da raiz, sem sair dela com `..`. */
    private fun resolve(target: String): File? {
        val root = root()

        val decoded = runCatching { URLDecoder.decode(target, "UTF-8") }.getOrDefault(target)
        val clean = decoded.split('/').filter { it.isNotBlank() && it != "." && it != ".." }

        val file = File(root, clean.joinToString(File.separator))

        return runCatching {
            val canonicalRoot = root.canonicalPath
            val canonical = file.canonicalPath
            if (canonical == canonicalRoot || canonical.startsWith(canonicalRoot + File.separator)) file else null
        }.getOrNull()
    }

    private fun root(): File {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            return Environment.getExternalStorageDirectory()
        }

        return context.getExternalFilesDir(null) ?: context.filesDir
    }

    private fun reply(
        output: BufferedOutputStream,
        code: Int,
        text: String,
        extra: String = "",
        body: String = "",
    ) {
        val bytes = body.toByteArray()

        runCatching {
            output.write(
                buildString {
                    append("HTTP/1.1 $code $text\r\n")
                    append("Content-Type: text/plain; charset=utf-8\r\n")
                    append("Content-Length: ${bytes.size}\r\n")
                    append(extra)
                    append("Connection: close\r\n\r\n")
                }.toByteArray(),
            )
            output.write(bytes)
            output.flush()
        }
    }

    private fun mimeOf(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension.isEmpty()) return "application/octet-stream"

        return android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun javaDate(millis: Long): String =
        java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("GMT") }
            .format(java.util.Date(millis))
}
