package com.modudock.app.net

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.net.InetSocketAddress
import java.net.Socket
import org.json.JSONObject

/**
 * Módulo 8, lado do celular: a dock pede `modudock.screen.start` e o app
 * responde com `modudock.screen.offer` — o endereço que o `scrcpy` do PC usa
 * (`serial` = `ip:porta`) — ou com `modudock.screen.state` dizendo o que falta.
 *
 * O espelhamento em si é o PC quem abre; o Android só precisa deixar o ADB
 * por Wi‑Fi escutando ("Depuração sem fio" nas opções do desenvolvedor). Sem
 * isso o app não inventa um endereço: responde `reason: adb_off` para a dock
 * mostrar o que ativar.
 */
object ScreenBridge {
    private const val ADB_PORT = 5555

    /** Oferta pronta, ou null quando o ADB por Wi‑Fi não está escutando. */
    fun offer(context: Context, name: String): JSONObject? {
        val host = NetInfo.localIpv4()
        if (host.isBlank()) return null
        if (!enabled(context)) return null
        if (!listening(host)) return null

        val metrics = context.resources.displayMetrics
        val width = (metrics.widthPixels * 0.5).toInt()
        val height = (metrics.heightPixels * 0.5).toInt()

        return JSONObject()
            .put("t", "modudock.screen.offer")
            .put("serial", "$host:$ADB_PORT")
            .put("host", host)
            .put("port", ADB_PORT)
            .put("name", name.ifBlank { Build.MODEL ?: "Android" })
            .put("width", width)
            .put("height", height)
    }

    /** Estado para a dock quando não há oferta. */
    fun state(context: Context, mirroring: Boolean, reason: String): JSONObject = JSONObject()
        .put("t", "modudock.screen.state")
        .put("mirroring", mirroring)
        .put("reason", reason)
        .put("name", Build.MODEL ?: "Android")

    private fun enabled(context: Context): Boolean = runCatching {
        Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1 ||
            Settings.Global.getInt(context.contentResolver, "adb_enabled", 0) == 1
    }.getOrDefault(false)

    /** Testa se algum adbd está escutando na porta padrão deste IP. */
    private fun listening(host: String): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, ADB_PORT), 700)
            true
        }
    }.getOrDefault(false)
}
