package com.modudock.app.net

import com.modudock.app.data.BatterySnapshot
import com.modudock.app.data.Identity
import com.modudock.app.data.PairedDevice
import com.modudock.app.data.Protocol
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Resultado do `POST /api/pair`. */
data class PairResult(val device: PairedDevice?, val error: String?, val alreadyPaired: Boolean = false)

/**
 * Pareamento HTTP com o PC:
 *   GET  /api/info   identidade (diagnóstico)
 *   POST /api/pair   {pin, name, type, id, port, battery} → chave compartilhada
 */
object PairingApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun info(host: String, port: Int): JSONObject? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("http://$host:$port/api/info")
            .get()
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                JSONObject(response.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    suspend fun pair(
        host: String,
        port: Int,
        pin: String,
        identity: Identity,
        battery: BatterySnapshot,
    ): PairResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("pin", pin)
            .put("name", identity.name)
            .put("type", "mobile")
            .put("id", identity.id)
            .put("port", Protocol.SERVER_PORT)
            .put("battery", Protocol.battery(battery.level, battery.charging))

        val request = Request.Builder()
            .url("http://$host:$port/api/pair")
            .post(body.toString().toRequestBody(jsonType))
            .build()

        val parsed = runCatching {
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                Triple(response.code, json, raw)
            }
        }.getOrElse { error ->
            return@withContext PairResult(
                device = null,
                error = "Não foi possível falar com $host:$port (${error.message ?: "sem resposta"}).",
            )
        }

        val (code, json, raw) = parsed
        if (code !in 200..299 || json == null || !json.optBoolean("ok", false)) {
            val reason = json?.optString("error").orEmpty().ifBlank {
                when (code) {
                    401 -> "Código de pareamento incorreto ou expirado."
                    404 -> "Este computador não está com o pareamento aberto."
                    else -> "O PC recusou o pareamento (HTTP $code)."
                }
            }
            return@withContext PairResult(null, reason.ifBlank { raw.take(120) })
        }

        val key = json.optString("key")
        if (key.isBlank()) return@withContext PairResult(null, "O PC não devolveu a chave do pareamento.")

        val deviceId = json.optString("deviceId").ifBlank { identity.id }
        val deviceName = json.optString("deviceName").ifBlank {
            json.optString("host").ifBlank { "Computador" }
        }
        val serverPort = json.optInt("port", port).takeIf { it in 1..65535 } ?: port

        PairResult(
            device = PairedDevice(
                id = deviceId,
                name = deviceName,
                key = key,
                host = json.optString("host").ifBlank { host },
                port = serverPort,
                type = "desktop",
                lastSeen = System.currentTimeMillis(),
                // O protocolo ainda não publica a bateria do PC: fica nula
                // até chegar um modudock.battery dele.
                batteryLevel = null,
                charging = false,
            ),
            error = null,
        )
    }
}
