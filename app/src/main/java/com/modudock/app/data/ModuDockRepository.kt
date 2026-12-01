package com.modudock.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.modudock.app.net.DiscoveryEngine
import com.modudock.app.net.FileSender
import com.modudock.app.net.LinkClient
import com.modudock.app.net.PairResult
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Estado compartilhado do app: a descoberta UDP, as sessões WebSocket com os
 * computadores pareados e a persistência local vivem aqui. O serviço em
 * primeiro plano só mantém o processo vivo e alimenta a bateria.
 */
class ModuDockRepository(context: Context) {
    private val appContext = context.applicationContext
    private val store = Store(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    private val _connections = MutableStateFlow<Map<String, ConnectionState>>(emptyMap())
    val connections: StateFlow<Map<String, ConnectionState>> = _connections.asStateFlow()

    private val _battery = MutableStateFlow(BatterySnapshot(null, false))
    val battery: StateFlow<BatterySnapshot> = _battery.asStateFlow()

    private val _remote = MutableStateFlow(RemoteState())
    val remote: StateFlow<RemoteState> = _remote.asStateFlow()

    private val _transfers = MutableStateFlow<List<TransferItem>>(emptyList())
    val transfers: StateFlow<List<TransferItem>> = _transfers.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    val settings: Flow<Settings> = store.settings
    val paired: Flow<List<PairedDevice>> = store.paired
    val history: Flow<List<HistoryEntry>> = store.history

    private val links = ConcurrentHashMap<String, LinkClient>()
    private val names = ConcurrentHashMap<String, String>()
    private val manualOffline = Collections.synchronizedSet(mutableSetOf<String>())
    private val lastAttempt = ConcurrentHashMap<String, Long>()
    private val connected = Collections.synchronizedSet(mutableSetOf<String>())

    /** IPs que já falharam para cada PC, para tentar o próximo endereço. */
    private val failedHosts = ConcurrentHashMap<String, MutableSet<String>>()

    private var identity = Identity("", "")
    private var discovery: DiscoveryEngine? = null
    private var fileSender: FileSender? = null
    private var locateJob: Job? = null
    private var started = false

    /* ------------------------------------------------------------ ciclo */

    fun start() {
        if (started) return
        started = true

        scope.launch {
            identity = store.ensureIdentity()
            ensureSender()

            val engine = DiscoveryEngine(
                context = appContext,
                selfId = identity.id,
                selfName = identity.name,
                battery = { _battery.value },
                listener = object : DiscoveryEngine.Listener {
                    override fun onPeers(peers: List<Peer>) {
                        _peers.value = peers
                    }

                    override fun onError(message: String) = toast(message)
                },
            )

            discovery = engine
            engine.start()
            engine.refresh()

            if (!started) return@launch
            launch { reconcileLoop() }
            launch { batteryLoop() }
            launch { refreshLoop() }
        }
    }

    fun stop() {
        started = false
        discovery?.stop()
        discovery = null
        links.values.forEach { runCatching { it.close() } }
        links.clear()
        connected.clear()
        _connections.value = emptyMap()
        _peers.value = emptyList()
    }

    private fun ensureSender() {
        if (fileSender != null) return
        fileSender = FileSender(
            context = appContext,
            selfName = { identity.name },
            send = { packet -> connectedId()?.let { sendTo(it, packet) } ?: false },
            sendBytes = { bytes -> connectedId()?.let { sendBytesTo(it, bytes) } ?: false },
            onItem = { item -> upsertTransfer(item) },
            onFinished = { message ->
                toast(message)
                connectedId()?.let { id ->
                    scope.launch {
                        store.addHistory(
                            HistoryEntry(
                                id = UUID.randomUUID().toString(),
                                type = "file",
                                title = message.substringBefore(" enviado"),
                                deviceName = names[id] ?: "Computador",
                                detail = "Enviado pelo celular",
                                time = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            },
        )
    }

    /* -------------------------------------------------------- pareamento */

    /**
     * Pareia testando todos os endereços do PC: o QR/descoberta lista cabo e
     * Wi‑Fi, e só um deles é alcançável quando o roteador isola as redes.
     */
    suspend fun pair(hosts: List<String>, port: Int, pin: String): PairResult {
        if (identity.id.isBlank()) identity = store.ensureIdentity()

        val candidates = cleanHosts(hosts)
        if (candidates.isEmpty()) {
            return PairResult(null, "Informe o IP do computador ou escaneie o QR Code.")
        }

        // GET /api/info antes do POST: confirma qual endereço responde e que
        // é mesmo um ModuDock.
        val (reachable, info) = com.modudock.app.net.PairingApi.probe(candidates, port)
            ?: return PairResult(
                device = null,
                error = buildString {
                    append("Nenhum ModuDock respondeu em ${candidates.joinToString(", ")}:$port.")
                    val local = com.modudock.app.net.NetInfo.localIpv4()
                    if (local.isNotBlank()) append(" Este celular está em $local.")
                    append(
                        " Confira se o PC está com o Connect aberto e se o wi-fi" +
                            " está na mesma faixa do PC (roteador que isola wi-fi do cabo" +
                            " bloqueia o pareamento).",
                    )
                },
            )

        if (info.optString("t") != "modudock.info") {
            return PairResult(null, "O serviço em $reachable:$port não é o ModuDock.")
        }

        val result = com.modudock.app.net.PairingApi.pair(
            host = reachable,
            port = port,
            pin = Protocol.normalizePin(pin),
            identity = identity,
            battery = _battery.value,
            hosts = candidates,
        )

        result.device?.let { device ->
            names[device.id] = device.name
            manualOffline.remove(device.id)
            lastAttempt.remove(device.id)
            failedHosts.remove(device.id)
            store.addPaired(device)
            connect(device)
        }

        return result
    }

    suspend fun pair(host: String, port: Int, pin: String): PairResult =
        pair(listOf(host), port, pin)

    suspend fun pairWithQr(raw: String): PairResult {
        val target = Protocol.parsePairingUri(raw)
            ?: return PairResult(null, "Esse QR Code não é do ModuDock.")

        return pair(target.hosts.ifEmpty { listOf(target.host) }, target.port, target.pin)
    }

    /** Aceita `192.168.1.9`, `192.168.1.9:53320` e o que vier colado num link. */
    private fun cleanHosts(raw: List<String>): List<String> {
        val seen = linkedSetOf<String>()

        for (entry in raw.flatMap { it.split(',', ';', ' ', '\n') }) {
            var host = entry.trim()
            if (host.isEmpty()) continue

            host = host.substringAfter("://", host)
            host = host.substringBefore('/')
            host = host.removePrefix("[").removeSuffix("]")
            if (host.count { it == ':' } == 1) host = host.substringBefore(':')
            if (host.isBlank() || host.length > 253) continue

            seen += host
        }

        return seen.toList()
    }

    /* -------------------------------------------------------- conexão */

    fun connectDevice(id: String) {
        manualOffline.remove(id)
        lastAttempt.remove(id)
        scope.launch {
            val device = store.paired.first().firstOrNull { it.id == id } ?: return@launch
            val peer = _peers.value.firstOrNull { it.id == id }
            connect(device.copy(host = peer?.host ?: device.host, port = peer?.port ?: device.port))
        }
    }

    fun disconnectDevice(id: String) {
        manualOffline.add(id)
        links.remove(id)?.close()
        connected.remove(id)
        _connections.update { it + (id to ConnectionState.OFFLINE) }
    }

    fun forgetDevice(id: String) {
        disconnectDevice(id)
        manualOffline.remove(id)
        names.remove(id)
        scope.launch { store.removePaired(id) }
        toast("Computador esquecido")
    }

    private fun connect(device: PairedDevice) {
        if (!started || links.containsKey(device.id) || device.host.isBlank()) return

        names[device.id] = device.name
        _connections.update { it + (device.id to ConnectionState.CONNECTING) }

        val link = LinkClient(
            device = device,
            selfId = identity.id,
            selfName = identity.name,
            battery = _battery.value,
            listener = object : LinkClient.Listener {
                override fun onWelcome(packet: JSONObject) {
                    val name = packet.optString("name").ifBlank { device.name }
                    val port = packet.optInt("port", device.port)
                    val announced = packet.optJSONArray("hosts")?.let { array ->
                        (0 until array.length()).mapNotNull { index -> array.optString(index) }
                    }.orEmpty()
                    val hosts = (listOf(device.host) + announced + device.hosts)
                        .filter { it.isNotBlank() }
                        .distinct()

                    names[device.id] = name
                    connected.add(device.id)
                    manualOffline.remove(device.id)
                    failedHosts.remove(device.id)
                    _connections.update { it + (device.id to ConnectionState.CONNECTED) }

                    sendTo(device.id, Protocol.batteryPacket(_battery.value))

                    scope.launch {
                        val current = store.paired.first().firstOrNull { it.id == device.id }
                        if (current != null) {
                            store.updatePaired(
                                current.copy(
                                    name = name,
                                    // O host que abriu a sessão é o que funciona;
                                    // o `host` do welcome é só o preferido do PC.
                                    host = device.host,
                                    hosts = hosts,
                                    port = port,
                                    lastSeen = System.currentTimeMillis(),
                                ),
                            )
                        }
                        toast("Conectado a $name")
                    }
                }

                override fun onPacket(packet: JSONObject) = handlePacket(device.id, packet)

                override fun onBinary(bytes: ByteArray) {
                    // Quadros binários vindos do PC pertencem ao módulo de arquivos.
                }

                override fun onClosed(reason: String) {
                    links.remove(device.id)
                    val wasConnected = connected.remove(device.id)
                    _connections.update { it + (device.id to ConnectionState.OFFLINE) }

                    // Sem welcome, o endereço não serve: a próxima tentativa
                    // usa outro IP do mesmo PC (cabo/Wi‑Fi).
                    if (!wasConnected) {
                        failedHosts
                            .getOrPut(device.id) { Collections.synchronizedSet(mutableSetOf()) }
                            .add(device.host)
                    }

                    if (wasConnected) toast("Conexão com ${names[device.id] ?: device.name} encerrada")
                }
            },
        )

        links[device.id] = link
    }

    private suspend fun reconcileLoop() {
        while (started && scope.isActive) {
            runCatching {
                val devices = store.paired.first()
                val peers = _peers.value
                val now = System.currentTimeMillis()

                for (device in devices) {
                    if (!started) break
                    if (links.containsKey(device.id) || manualOffline.contains(device.id)) continue

                    val peer = peers.firstOrNull { it.id == device.id }
                    val candidates = (listOfNotNull(peer?.host) + device.hosts + device.host)
                        .filter { it.isNotBlank() }
                        .distinct()
                    if (candidates.isEmpty()) continue

                    // Pula os IPs que já falharam; se todos falharam, recomeça.
                    val failed = failedHosts[device.id]
                    if (failed != null && candidates.all { it in failed }) failed.clear()
                    val host = candidates.firstOrNull { failed == null || it !in failed } ?: candidates.first()

                    val interval = if (peer != null) 8_000L else 45_000L
                    val last = lastAttempt[device.id] ?: 0L
                    if (now - last < interval) continue

                    lastAttempt[device.id] = now
                    connect(device.copy(host = host, port = peer?.port ?: device.port))
                }
            }

            delay(4_000)
        }
    }

    private suspend fun batteryLoop() {
        while (started) {
            delay(30_000)
            if (!started) break
            val snapshot = _battery.value
            links.values.forEach { runCatching { it.send(Protocol.batteryPacket(snapshot)) } }
        }
    }

    private suspend fun refreshLoop() {
        while (started) {
            delay(15_000)
            if (!started) break
            runCatching { discovery?.refresh() }
        }
    }

    /* --------------------------------------------------------- pacotes */

    private fun handlePacket(deviceId: String, packet: JSONObject) {
        when (packet.optString("t")) {
            Protocol.Msg.PING -> sendTo(
                deviceId,
                JSONObject().put("t", Protocol.Msg.PONG).put("at", System.currentTimeMillis()),
            )

            Protocol.Msg.BATTERY -> {
                val level = if (packet.has("level")) packet.optInt("level") else null
                rememberBattery(deviceId, level, packet.optBoolean("charging"))
            }

            Protocol.Msg.EVENT -> handleEvent(deviceId, packet.optJSONObject("event"))

            Protocol.Msg.CLIPBOARD_SET, Protocol.Msg.CLIPBOARD_SYNC -> {
                val text = packet.optString("text").take(Protocol.MAX_TEXT)
                val origin = packet.optString("origin")
                if (text.isNotBlank() && origin != "phone") {
                    copyToClipboard(text)
                    addClipboardHistory(deviceId, text, "Recebido do PC")
                }
            }

            Protocol.Msg.MEDIA_STATE -> _remote.update {
                it.copy(
                    media = MediaState(
                        playing = packet.optBoolean("playing"),
                        title = packet.optString("title"),
                        artist = packet.optString("artist"),
                        album = packet.optString("album"),
                        app = packet.optString("app"),
                    ),
                )
            }

            Protocol.Msg.VOLUME_STATE -> _remote.update {
                it.copy(
                    volume = if (packet.has("percent")) packet.optInt("percent") else it.volume,
                    muted = if (packet.has("muted")) packet.optBoolean("muted") else it.muted,
                    volumeBackend = packet.optString("backend", it.volumeBackend),
                )
            }

            Protocol.Msg.STORAGE_INFO -> _remote.update {
                it.copy(
                    storage = StorageInfo(
                        protocol = packet.optString("protocol"),
                        host = packet.optString("host"),
                        port = packet.optInt("port"),
                        user = packet.optString("user"),
                        path = packet.optString("path"),
                        name = packet.optString("name"),
                    ),
                )
            }

            Protocol.Msg.STORAGE_STATE -> Unit

            Protocol.Msg.SCREEN_OFFER -> _remote.update {
                it.copy(
                    screen = ScreenState(
                        mirroring = it.screen.mirroring,
                        serial = packet.optString("serial"),
                        name = packet.optString("name"),
                    ),
                )
            }

            Protocol.Msg.SCREEN_STATE -> _remote.update {
                it.copy(
                    screen = ScreenState(
                        mirroring = packet.optBoolean("mirroring"),
                        serial = packet.optString("serial", it.screen.serial),
                        name = packet.optString("name", it.screen.name),
                    ),
                )
            }

            Protocol.Msg.RING_START -> startLocate(packet.optInt("seconds", 30))

            Protocol.Msg.RING_STOP -> stopLocate()

            Protocol.Msg.RING_STATE -> _remote.update {
                it.copy(ringing = packet.optBoolean("ringing"))
            }

            Protocol.Msg.FILE_ACCEPT,
            Protocol.Msg.FILE_REJECT,
            Protocol.Msg.FILE_CANCEL,
            Protocol.Msg.FILE_PROGRESS,
            -> fileSender?.onPacket(packet)
        }
    }

    private fun handleEvent(deviceId: String, event: JSONObject?) {
        if (event == null) return
        val data = event.optJSONObject("data") ?: JSONObject()

        when (event.optString("type")) {
            Protocol.Event.DEVICE_BATTERY -> {
                val battery = data.optJSONObject("battery")
                if (battery != null) {
                    rememberBattery(
                        deviceId,
                        if (battery.has("level")) battery.optInt("level") else null,
                        battery.optBoolean("charging"),
                    )
                }
            }

            Protocol.Event.CLIPBOARD_RECEIVED -> {
                val text = data.optString("text").take(Protocol.MAX_TEXT)
                if (text.isNotBlank()) {
                    copyToClipboard(text)
                    addClipboardHistory(deviceId, text, "Sincronizado do PC")
                }
            }
        }
    }

    private fun rememberBattery(deviceId: String, level: Int?, charging: Boolean) {
        scope.launch {
            val current = store.paired.first().firstOrNull { it.id == deviceId } ?: return@launch
            store.updatePaired(
                current.copy(
                    batteryLevel = level,
                    charging = charging,
                    lastSeen = System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun copyToClipboard(text: String) {
        mainHandler.post {
            runCatching {
                clipboard.setPrimaryClip(ClipData.newPlainText("ModuDock", text))
            }
        }
    }

    private fun addClipboardHistory(deviceId: String, text: String, detail: String) {
        scope.launch {
            store.addHistory(
                HistoryEntry(
                    id = UUID.randomUUID().toString(),
                    type = "clipboard",
                    title = text.replace(Regex("\\s+"), " ").take(96),
                    deviceName = names[deviceId] ?: "Computador",
                    detail = detail,
                    time = System.currentTimeMillis(),
                ),
            )
        }
    }

    /* --------------------------------------------------------- envio */

    fun sendText(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false

        val id = connectedId() ?: run {
            toast("Conecte um computador primeiro.")
            return false
        }

        val packet = JSONObject()
            .put("t", Protocol.Msg.CLIPBOARD_SET)
            .put("text", clean.take(Protocol.MAX_TEXT))
            .put("origin", "phone")

        if (!sendTo(id, packet)) {
            toast("A sessão com o PC caiu.")
            return false
        }

        addClipboardHistory(id, clean, "Enviado pelo celular")
        toast("Texto enviado")
        return true
    }

    fun sendCommand(type: String, build: JSONObject.() -> Unit = {}): Boolean {
        val id = connectedId() ?: run {
            toast("Conecte um computador primeiro.")
            return false
        }

        val packet = JSONObject().put("t", type).apply(build)
        return sendTo(id, packet)
    }

    fun sendFile(uri: Uri) {
        if (connectedId() == null) {
            toast("Conecte um computador primeiro.")
            return
        }
        fileSender?.send(uri)
    }

    /** Módulo 6: toca o aparelho no volume máximo por 30 s. */
    fun playLocate() {
        startLocate(30)
        toast("Tocando no volume máximo por 30 s")
    }

    private fun startLocate(seconds: Int) {
        val duration = seconds.coerceIn(5, 120)
        com.modudock.app.net.PhoneRinger.start(appContext, duration)
        _remote.update { it.copy(ringing = true) }

        locateJob?.cancel()
        locateJob = scope.launch {
            delay(duration * 1_000L + 500L)
            _remote.update { it.copy(ringing = false) }
        }
    }

    fun stopLocate() {
        locateJob?.cancel()
        locateJob = null
        com.modudock.app.net.PhoneRinger.stop(appContext)
        _remote.update { it.copy(ringing = false) }
    }

    fun refresh() {
        discovery?.refresh()
    }

    fun ringPhone(seconds: Int = 30): Boolean =
        sendCommand(Protocol.Msg.RING_START) { put("seconds", seconds.coerceIn(5, 120)) }

    fun stopRinging(): Boolean = sendCommand(Protocol.Msg.RING_STOP)

    fun requestStorage(): Boolean = sendCommand(Protocol.Msg.STORAGE_REQUEST)

    fun startMirror(): Boolean = sendCommand(Protocol.Msg.SCREEN_START)

    fun stopMirror(): Boolean = sendCommand(Protocol.Msg.SCREEN_STOP)

    fun requestMedia(): Boolean = sendCommand(Protocol.Msg.MEDIA_REQUEST)

    fun mediaCommand(action: String): Boolean =
        sendCommand(Protocol.Msg.MEDIA_COMMAND) { put("action", action) }

    fun setVolume(percent: Int): Boolean =
        sendCommand(Protocol.Msg.VOLUME_SET) { put("percent", percent.coerceIn(0, 100)) }

    fun mute(muted: Boolean): Boolean =
        sendCommand(Protocol.Msg.VOLUME_MUTE) { put("muted", muted) }

    /** Módulo 4: encaminha uma notificação do Android para o PC. */
    fun forwardNotification(
        packageName: String,
        appName: String,
        title: String,
        text: String,
        ongoing: Boolean,
    ) {
        val id = connectedId() ?: return
        if (title.isBlank() && text.isBlank()) return

        val packet = JSONObject()
            .put("t", Protocol.Msg.NOTIFICATION_POST)
            .put("id", UUID.randomUUID().toString())
            .put("app", appName.take(48))
            .put("title", title.take(160))
            .put("text", text.take(512))
            .put("time", System.currentTimeMillis())
            .put("package", packageName)
            .put("ongoing", ongoing)

        if (sendTo(id, packet)) {
            _remote.update { it.copy(notificationCount = it.notificationCount + 1) }
        }
    }

    fun sendBytesTo(id: String, bytes: ByteArray): Boolean =
        links[id]?.sendBytes(bytes) ?: false

    private fun sendTo(id: String, packet: JSONObject): Boolean =
        links[id]?.send(packet) ?: false

    private fun connectedId(): String? =
        _connections.value.entries.firstOrNull { it.value == ConnectionState.CONNECTED }?.key

    /* -------------------------------------------------------- bateria */

    fun updateBattery(level: Int?, charging: Boolean) {
        val snapshot = BatterySnapshot(level, charging)
        if (snapshot == _battery.value) return
        _battery.value = snapshot
        if (!started) return
        links.values.forEach { runCatching { it.send(Protocol.batteryPacket(snapshot)) } }
    }

    /* ------------------------------------------------------ preferências */

    suspend fun setTheme(theme: String) = store.setTheme(theme)

    suspend fun setModule(id: ModuleId, enabled: Boolean) = store.setModule(id.key, enabled)

    suspend fun resetModules() = store.resetModules()

    suspend fun setActiveDevice(id: String) = store.setActiveDevice(id)

    suspend fun setClipboardSync(enabled: Boolean) = store.setClipboardSync(enabled)

    suspend fun setBatteryReporting(enabled: Boolean) = store.setBatteryReporting(enabled)

    suspend fun setDeviceName(name: String) = store.setDeviceName(name)

    suspend fun clearHistory() = store.clearHistory()

    suspend fun cycleActiveDevice() {
        val devices = store.paired.first()
        if (devices.size < 2) {
            toast("Pareie outro computador para alternar.")
            return
        }
        val current = store.settings.first().activeDeviceId
        val index = devices.indexOfFirst { it.id == current }.coerceAtLeast(0)
        store.setActiveDevice(devices[(index + 1) % devices.size].id)
    }

    fun notify(text: String) = toast(text)

    /* -------------------------------------------------------- auxiliares */

    private fun upsertTransfer(item: TransferItem) {
        _transfers.update { list ->
            val without = list.filterNot { it.id == item.id }
            (listOf(item) + without).take(20)
        }
    }

    private fun toast(text: String) {
        _events.tryEmit(UiEvent.Toast(text))
    }

    fun nameOf(id: String?): String = id?.let { names[it] } ?: "Computador"
}
