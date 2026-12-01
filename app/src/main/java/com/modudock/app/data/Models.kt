package com.modudock.app.data

import kotlinx.serialization.Serializable

/** Computador pareado, com a chave compartilhada que autentica o hello. */
@Serializable
data class PairedDevice(
    val id: String,
    val name: String,
    val key: String,
    val host: String = "",
    /** Outros IPs do mesmo PC, para tentar quando o principal não responde. */
    val hosts: List<String> = emptyList(),
    val port: Int = Protocol.SERVER_PORT,
    val type: String = "desktop",
    val lastSeen: Long = 0L,
    val batteryLevel: Int? = null,
    val charging: Boolean = false,
)

/** Anúncio UDP de um computador na mesma rede, pareado ou não. */
@Serializable
data class Peer(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = Protocol.SERVER_PORT,
    val type: String = "desktop",
    val batteryLevel: Int? = null,
    val charging: Boolean = false,
    val lastSeen: Long = System.currentTimeMillis(),
)

@Serializable
data class HistoryEntry(
    val id: String,
    val type: String,
    val title: String,
    val deviceName: String,
    val detail: String,
    val time: Long,
)

data class Settings(
    /** "system" acompanha o modo escuro do Android desde a primeira abertura. */
    val theme: String = "system",
    val modules: Map<String, Boolean> = ModuleId.defaults(),
    val deviceId: String = "",
    val deviceName: String = "",
    val activeDeviceId: String? = null,
    val clipboardSync: Boolean = false,
    val batteryReporting: Boolean = true,
    val autoAcceptFiles: Boolean = true,
) {
    fun moduleEnabled(id: ModuleId): Boolean = modules[id.key] == true
}

enum class ConnectionState { OFFLINE, CONNECTING, CONNECTED }

data class TransferItem(
    val id: String,
    val name: String,
    val size: Long,
    val progress: Int = 0,
    val done: Boolean = false,
    val failed: String? = null,
)

data class MediaState(
    val playing: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val app: String = "",
    val position: Long = 0L,
)

/** Conversa de SMS mostrada no painel do Módulo 5. */
data class SmsThread(
    val address: String,
    val name: String = "",
    val preview: String = "",
    val time: Long = 0L,
    val count: Int = 0,
) {
    fun title(): String = name.ifBlank { address }
}

data class StorageInfo(
    val protocol: String = "",
    val host: String = "",
    val port: Int = 0,
    val user: String = "",
    val path: String = "",
    val name: String = "",
)

data class ScreenState(
    val mirroring: Boolean = false,
    val serial: String = "",
    val name: String = "",
)

data class RemoteState(
    val media: MediaState = MediaState(),
    val volume: Int? = null,
    val muted: Boolean? = null,
    val volumeBackend: String = "",
    val storage: StorageInfo? = null,
    /** Servidor WebDAV que este celular está oferecendo ao PC. */
    val localStorage: StorageInfo? = null,
    val screen: ScreenState = ScreenState(),
    val ringing: Boolean = false,
    val notificationCount: Int = 0,
)

sealed interface UiEvent {
    data class Toast(val text: String) : UiEvent
}

/**
 * Catálogo dos oito recursos do Connect. Os identificadores são os mesmos da
 * extensão (`connect-<id>`) e a ordem é a do protótipo.
 */
enum class ModuleId(
    val key: String,
    val title: String,
    val description: String,
    val accent: String,
    val accentTextLight: String,
    val accentTextDark: String,
    val defaultEnabled: Boolean,
) {
    FILES(
        key = "files",
        title = "Transferência de Arquivos",
        description = "Envie arquivos, pastas ou APKs via LAN sem compressão.",
        accent = "#FF6EA0",
        accentTextLight = "#B82358",
        accentTextDark = "#FFA3C2",
        defaultEnabled = true,
    ),
    CLIPBOARD(
        key = "clipboard",
        title = "Clipboard & Texto Rápido",
        description = "Sincronize links, notas e códigos copiados em tempo real.",
        accent = "#6366F1",
        accentTextLight = "#4C3585",
        accentTextDark = "#B8BDF9",
        defaultEnabled = true,
    ),
    NOTIFICATIONS(
        key = "notifications",
        title = "Notificações & SMS",
        description = "Espelhe avisos do sistema e responda mensagens direto do PC.",
        accent = "#E66100",
        accentTextLight = "#B54B00",
        accentTextDark = "#FFBE6F",
        defaultEnabled = true,
    ),
    MEDIA(
        key = "media",
        title = "Controle de Mídia & Volume",
        description = "Controle músicas, vídeos e o mixer de áudio remoto.",
        accent = "#D93870",
        accentTextLight = "#A51D58",
        accentTextDark = "#F9A8D4",
        defaultEnabled = true,
    ),
    WEBSHARE(
        key = "webshare",
        title = "Compartilhamento Web / QR",
        description = "Crie um servidor HTTP local para enviar a qualquer navegador.",
        accent = "#0891B2",
        accentTextLight = "#0E6F78",
        accentTextDark = "#67E8F9",
        defaultEnabled = false,
    ),
    CALLS(
        key = "calls",
        title = "Chamadas & Localizar Celular",
        description = "Toque no volume máximo e pause mídia ao atender ligações.",
        accent = "#26A269",
        accentTextLight = "#1D7A4F",
        accentTextDark = "#8FF0A4",
        defaultEnabled = false,
    ),
    STORAGE(
        key = "storage",
        title = "Armazenamento Remoto",
        description = "Navegue e baixe arquivos da pasta Home via SFTP seguro.",
        accent = "#2E6B9E",
        accentTextLight = "#285577",
        accentTextDark = "#93C5FD",
        defaultEnabled = false,
    ),
    MIRROR(
        key = "mirror",
        title = "Espelhamento de Tela",
        description = "Transmita a área de trabalho GNOME com baixa latência.",
        accent = "#813D9C",
        accentTextLight = "#6A3084",
        accentTextDark = "#C4B5FD",
        defaultEnabled = false,
    ),
    ;

    companion object {
        fun defaults(): Map<String, Boolean> = entries.associate { it.key to it.defaultEnabled }
        fun fromKey(key: String?): ModuleId? = entries.firstOrNull { it.key == key }
    }
}
