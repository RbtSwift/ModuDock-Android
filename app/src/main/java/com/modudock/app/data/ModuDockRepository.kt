package com.modudock.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.modudock.app.net.CallWatcher
import com.modudock.app.net.DiscoveryEngine
import com.modudock.app.net.FileReceiver
import com.modudock.app.net.FileSender
import com.modudock.app.net.LinkClient
import com.modudock.app.net.NotificationForwarder
import com.modudock.app.net.PairResult
import com.modudock.app.net.PhoneRinger
import com.modudock.app.net.ScreenBridge
import com.modudock.app.net.SmsBridge
import com.modudock.app.net.StorageServer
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
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Estado compartilhado do app: a descoberta UDP, as sessões WebSocket com os
 * computadores pareados e a persistência local vivem aqui. O serviço em
 * primeiro plano só mantém o processo vivo e alimenta a bateria.
 *
 * Os oito módulos do Connect falam a mesma sessão autenticada (`ws://…/ws`,
 * `modudock.*`) que o desktop implementa em `modules/phone*.js`: arquivos,
 * clipboard, notificações/SMS, mídia/volume, chamadas/toque, armazenamento
 * remoto e espelhamento. Cada um só entrega ou aceita pacotes enquanto o
 * interruptor correspondente estiver ligado na aba Módulos.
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

    private val _sms = MutableStateFlow<List<SmsThread>>(emptyList())
    val smsThreads: StateFlow<List<SmsThread>> = _sms.asStateFlow()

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
    private var fileReceiver: FileReceiver? = null
    private var callWatcher: CallWatcher? = null
    private var smsBridge: SmsBridge? = null
    private var storageServer: StorageServer? = null
    private var locateJob: Job? = null
    private var started = false

    @Volatile
    private var settingsCache = Settings()

    @Volatile
    private var lastClipboard = ""

    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        val text = readClipboard() ?: return@OnPrimaryClipChangedListener
        if (text.isBlank() || text == lastClipboard) return@OnPrimaryClipChangedListener
        if (!settingsCache.clipboardSync) return@OnPrimaryClipChangedListener
        if (!settingsCache.moduleEnabled(ModuleId.CLIPBOARD)) return@OnPrimaryClipChangedListener

        val id = connectedId() ?: return@OnPrimaryClipChangedListener
        lastClipboard = text

        val sent = sendTo(
            id,
            JSONObject()
                .put("t", Protocol.Msg.CLIPBOARD_SYNC)
                .put("text", text.take(Protocol.MAX_TEXT))
                .put("origin", "phone"),
        )

        if (sent) addClipboardHistory(id, text, "Sincronizado do celular")
    }

    /* ------------------------------------------------------------ ciclo */

    fun start() {
        if (started) return
        started = true

        scope.launch {
            settingsCache = store.settings.first()
            identity = store.ensureIdentity()
            ensureFileTransfer()
            applyModules()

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
            launch { settingsLoop() }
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
        detachClipboard()
        callWatcher?.stop()
        smsBridge?.unregister()
        storageServer?.stop()
        _connections.value = emptyMap()
        _peers.value = emptyList()
    }

    private suspend fun settingsLoop() {
        store.settings.collect { updated ->
            val previous = settingsCache
            settingsCache = updated

            if (previous.modules != updated.modules ||
                previous.clipboardSync != updated.clipboardSync
            ) {
                applyModules()
            }
        }
    }

    /** Liga e desliga cada módulo conforme os interruptores da aba Módulos. */
    private fun applyModules() {
        val settings = settingsCache

        if (settings.moduleEnabled(ModuleId.CLIPBOARD) && settings.clipboardSync) {
            attachClipboard()
        } else {
            detachClipboard()
        }

        if (settings.moduleEnabled(ModuleId.CALLS)) {
            ensureCallWatcher().start()
        } else {
            callWatcher?.stop()
        }

        if (settings.moduleEnabled(ModuleId.NOTIFICATIONS)) {
            ensureSms().register()
        } else {
            smsBridge?.unregister()
        }

        if (!settings.moduleEnabled(ModuleId.STORAGE)) {
            storageServer?.stop()
            _remote.update { it.copy(localStorage = null) }
        }
    }

    private fun ensureFileTransfer() {
        if (fileSender != null && fileReceiver != null) return

        fileSender = FileSender(
            context = appContext,
            selfName = { identity.name },
            send = { packet -> connectedId()?.let { sendTo(it, packet) } ?: false },
            sendBytes = { bytes -> connectedId()?.let { sendBytesTo(it, bytes) } ?: false },
            onItem = { item -> upsertTransfer(item) },
            onFinished = { message ->
                toast(message)
                if (message.contains(" enviado") || message.contains("arquivos enviados")) {
                    addHistory("file", message.substringBefore(" enviado").substringBefore(" arquivos"), "Enviado pelo celular")
                }
            },
        )

        fileReceiver = FileReceiver(
            context = appContext,
            send = { packet -> connectedId()?.let { sendTo(it, packet) } ?: false },
            autoAccept = { settingsCache.autoAcceptFiles },
            onItem = { item -> upsertTransfer(item) },
            onHistory = { name, detail -> addHistory("download", name, detail) },
            onToast = { message -> toast(message) },
        )
    }

    private fun ensureCallWatcher(): CallWatcher {
        val existing = callWatcher
        if (existing != null) return existing

        val watcher = CallWatcher(
            context = appContext,
            onPacket = { packet -> sendToAll(packet) },
            onHistory = { title, detail -> addHistory("call", title, detail) },
        )

        callWatcher = watcher
        return watcher
    }

    private fun ensureSms(): SmsBridge {
        val existing = smsBridge
        if (existing != null) return existing

        val bridge = SmsBridge(
            context = appContext,
            send = { packet -> sendToAll(packet) },
            onHistory = { title, detail -> addHistory("sms", title, detail) },
            onToast = { message -> toast(message) },
        )

        smsBridge = bridge
        return bridge
    }

    private fun ensureStorage(): StorageServer {
        val existing = storageServer
        if (existing != null) return existing

        val server = StorageServer(
            context = appContext,
            deviceName = { identity.name },
            onInfo = { packet ->
                sendToAll(packet)
                _remote.update {
                    it.copy(
                        localStorage = StorageInfo(
                            protocol = packet.optString("protocol"),
                            host = packet.optString("host"),
                            port = packet.optInt("port"),
                            user = packet.optString("user"),
                            path = packet.optString("path"),
                            name = packet.optString("name"),
                        ),
                    )
                }
            },
            onToast = { message -> toast(message) },
        )

        storageServer = server
        return server
    }

    private fun attachClipboard() {
        runCatching {
            clipboard.removePrimaryClipChangedListener(clipboardListener)
            clipboard.addPrimaryClipChangedListener(clipboardListener)
        }
    }

    private fun detachClipboard() {
        runCatching { clipboard.removePrimaryClipChangedListener(clipboardListener) }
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
                error = com.modudock.app.net.NetInfo.unreachableHint(candidates, port, appContext),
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
                    announceSession(device.id)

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
                    // Quadros binários do PC são os pedaços do Módulo 1.
                    if (settingsCache.moduleEnabled(ModuleId.FILES)) fileReceiver?.onBinary(bytes)
                }

                override fun onClosed(reason: String) {
                    links.remove(device.id)
                    val wasConnected = connected.remove(device.id)
                    _connections.update { it + (device.id to ConnectionState.OFFLINE) }

                    if (wasConnected) {
                        storageServer?.stop()
                        toast("Conexão com ${names[device.id] ?: device.name} encerrada")
                    } else {
                        // Sem welcome, o endereço não serve: a próxima tentativa
                        // usa outro IP do mesmo PC (cabo/Wi‑Fi).
                        failedHosts
                            .getOrPut(device.id) { Collections.synchronizedSet(mutableSetOf()) }
                            .add(device.host)
                    }
                }
            },
        )

        links[device.id] = link
    }

    /**
     * O que o celular anuncia assim que a sessão abre: o que cada módulo
     * precisa saber antes de o usuário tocar em qualquer coisa.
     */
    private fun announceSession(deviceId: String) {
        val settings = settingsCache

        if (settings.moduleEnabled(ModuleId.MEDIA)) {
            sendTo(deviceId, JSONObject().put("t", Protocol.Msg.MEDIA_REQUEST))
            sendTo(deviceId, JSONObject().put("t", Protocol.Msg.VOLUME_REQUEST))
        }

        if (settings.moduleEnabled(ModuleId.NOTIFICATIONS)) {
            val items = NotificationForwarder.instance?.list()
            if (items != null) {
                sendTo(
                    deviceId,
                    JSONObject().put("t", Protocol.Msg.NOTIFICATION_LIST).put("items", items),
                )
            }
        }

        if (settings.moduleEnabled(ModuleId.STORAGE)) {
            ensureStorage().start()
        }

        if (settings.moduleEnabled(ModuleId.MIRROR)) {
            sendTo(deviceId, ScreenBridge.state(appContext, mirroring = false, reason = "idle"))
        }

        sendTo(
            deviceId,
            JSONObject().put("t", Protocol.Msg.RING_STATE).put("ringing", _remote.value.ringing),
        )

        if (settings.moduleEnabled(ModuleId.CALLS)) ensureCallWatcher().start()
        if (settings.moduleEnabled(ModuleId.NOTIFICATIONS)) ensureSms().register()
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
        val settings = settingsCache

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

            /* ---------------------------------------------------- módulo 2 */
            Protocol.Msg.CLIPBOARD_SET, Protocol.Msg.CLIPBOARD_SYNC -> {
                if (!settings.moduleEnabled(ModuleId.CLIPBOARD)) return

                val text = packet.optString("text").take(Protocol.MAX_TEXT)
                val origin = packet.optString("origin")
                if (text.isNotBlank() && origin != "phone") {
                    lastClipboard = text
                    copyToClipboard(text)
                    addClipboardHistory(deviceId, text, "Recebido do PC")
                }
            }

            Protocol.Msg.CLIPBOARD_OPEN -> {
                if (!settings.moduleEnabled(ModuleId.CLIPBOARD)) return
                val url = packet.optString("url").trim()
                if (url.startsWith("http")) openUrl(url)
            }

            /* ---------------------------------------------------- módulo 1 */
            Protocol.Msg.FILE_OFFER -> if (settings.moduleEnabled(ModuleId.FILES)) {
                fileReceiver?.onPacket(packet)
            } else {
                sendTo(
                    deviceId,
                    JSONObject()
                        .put("t", Protocol.Msg.FILE_REJECT)
                        .put("id", packet.optString("id"))
                        .put("reason", "modulo-desligado"),
                )
            }

            Protocol.Msg.FILE_BEGIN,
            Protocol.Msg.FILE_END,
            Protocol.Msg.FILE_DONE,
            Protocol.Msg.FILE_CANCEL,
            -> if (settings.moduleEnabled(ModuleId.FILES)) fileReceiver?.onPacket(packet)

            Protocol.Msg.FILE_ACCEPT,
            Protocol.Msg.FILE_REJECT,
            Protocol.Msg.FILE_PROGRESS,
            -> fileSender?.onPacket(packet)

            /* ---------------------------------------------------- módulo 3 */
            Protocol.Msg.MEDIA_STATE -> if (settings.moduleEnabled(ModuleId.MEDIA)) {
                _remote.update {
                    it.copy(
                        media = MediaState(
                            playing = packet.optBoolean("playing"),
                            title = packet.optString("title"),
                            artist = packet.optString("artist"),
                            album = packet.optString("album"),
                            app = packet.optString("app"),
                            position = packet.optLong("position", 0L),
                        ),
                    )
                }
            }

            Protocol.Msg.VOLUME_STATE -> if (settings.moduleEnabled(ModuleId.MEDIA)) {
                _remote.update {
                    it.copy(
                        volume = if (packet.has("percent")) packet.optInt("percent") else it.volume,
                        muted = if (packet.has("muted")) packet.optBoolean("muted") else it.muted,
                        volumeBackend = packet.optString("backend", it.volumeBackend),
                    )
                }
            }

            /* ---------------------------------------------------- módulo 4 */
            Protocol.Msg.NOTIFICATION_REPLY -> if (settings.moduleEnabled(ModuleId.NOTIFICATIONS)) {
                val ok = NotificationForwarder.instance
                    ?.reply(packet.optString("id"), packet.optString("text")) == true
                toast(if (ok) "Resposta enviada" else "Não foi possível responder")
            }

            Protocol.Msg.NOTIFICATION_DISMISSED -> if (settings.moduleEnabled(ModuleId.NOTIFICATIONS)) {
                NotificationForwarder.instance?.dismiss(packet.optString("id"))
            }

            Protocol.Msg.NOTIFICATION_LIST -> Unit

            Protocol.Msg.SMS_REQUEST -> if (settings.moduleEnabled(ModuleId.NOTIFICATIONS)) {
                ensureSms().sendThreads()
            }

            Protocol.Msg.SMS_SEND -> if (settings.moduleEnabled(ModuleId.NOTIFICATIONS)) {
                ensureSms().send(packet.optString("to"), packet.optString("text"))
            }

            Protocol.Msg.SMS_THREADS -> {
                val items = packet.optJSONArray("items")
                val list = buildList {
                    if (items != null) {
                        for (index in 0 until items.length()) {
                            val item = items.optJSONObject(index) ?: continue
                            add(
                                SmsThread(
                                    address = item.optString("address"),
                                    name = item.optString("name"),
                                    preview = item.optString("preview"),
                                    time = item.optLong("time"),
                                    count = item.optInt("count"),
                                ),
                            )
                        }
                    }
                }
                _sms.value = list
            }

            Protocol.Msg.SMS_SENT, Protocol.Msg.SMS_RECEIVED -> Unit

            /* ---------------------------------------------------- módulo 5 */
            Protocol.Msg.CALL_MUTE -> if (settings.moduleEnabled(ModuleId.CALLS)) ensureCallWatcher().mute()
            Protocol.Msg.CALL_REJECT -> if (settings.moduleEnabled(ModuleId.CALLS)) ensureCallWatcher().reject()
            Protocol.Msg.CALL_ANSWER -> if (settings.moduleEnabled(ModuleId.CALLS)) ensureCallWatcher().answer()

            Protocol.Msg.RING_START -> if (settings.moduleEnabled(ModuleId.CALLS)) {
                startLocate(packet.optInt("seconds", 30))
            }

            Protocol.Msg.RING_STOP -> stopLocate()

            Protocol.Msg.RING_STATE -> _remote.update {
                it.copy(ringing = packet.optBoolean("ringing"))
            }

            /* ---------------------------------------------------- módulo 6 */
            Protocol.Msg.STORAGE_REQUEST -> if (settings.moduleEnabled(ModuleId.STORAGE)) {
                ensureStorage().start()
            } else {
                toast("Ative o módulo Armazenamento Remoto.")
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

            /* ---------------------------------------------------- módulo 7 */
            Protocol.Msg.SCREEN_START, Protocol.Msg.SCREEN_OFFER -> {
                if (!settings.moduleEnabled(ModuleId.MIRROR)) {
                    toast("Ative o módulo Espelhamento de Tela.")
                    return
                }

                val offer = ScreenBridge.offer(appContext, identity.name)
                val serial = offer?.optString("serial").orEmpty()

                if (offer != null) {
                    sendTo(deviceId, offer)
                } else {
                    sendTo(deviceId, ScreenBridge.state(appContext, mirroring = false, reason = "adb_off"))
                    toast("Ative a Depuração sem fio na porta 5555 para espelhar.")
                }

                _remote.update {
                    it.copy(screen = ScreenState(mirroring = serial.isNotBlank(), serial = serial, name = identity.name))
                }
            }

            Protocol.Msg.SCREEN_STOP -> {
                _remote.update { it.copy(screen = ScreenState(mirroring = false)) }
                sendTo(deviceId, ScreenBridge.state(appContext, mirroring = false, reason = "stopped"))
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
                if (!settingsCache.moduleEnabled(ModuleId.CLIPBOARD)) return

                val text = data.optString("text").take(Protocol.MAX_TEXT)
                if (text.isNotBlank()) {
                    lastClipboard = text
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

    /* ------------------------------------------------------------ texto */

    private fun readClipboard(): String? {
        val clip = runCatching { clipboard.primaryClip }.getOrNull() ?: return null
        if (clip.itemCount == 0) return null

        return runCatching {
            clip.getItemAt(0).coerceToText(appContext).toString()
        }.getOrNull()
    }

    private fun copyToClipboard(text: String) {
        mainHandler.post {
            runCatching {
                clipboard.setPrimaryClip(ClipData.newPlainText("ModuDock", text))
            }
        }
    }

    private fun addClipboardHistory(deviceId: String, text: String, detail: String) {
        addHistory(
            type = "clipboard",
            title = text.replace(Regex("\\s+"), " ").take(96),
            detail = detail,
            deviceId = deviceId,
        )
    }

    private fun addHistory(type: String, title: String, detail: String, deviceId: String? = null) {
        scope.launch {
            store.addHistory(
                HistoryEntry(
                    id = UUID.randomUUID().toString(),
                    type = type,
                    title = title.take(96),
                    deviceName = deviceId?.let { names[it] } ?: activeDeviceName(),
                    detail = detail,
                    time = System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun activeDeviceName(): String =
        connectedId()?.let { names[it] } ?: "Computador"

    private fun openUrl(url: String) {
        runCatching {
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /* --------------------------------------------------------- envio */

    fun sendText(text: String): Boolean {
        if (!settingsCache.moduleEnabled(ModuleId.CLIPBOARD)) {
            toast("Ative o módulo Clipboard para enviar texto.")
            return false
        }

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

        lastClipboard = clean
        addClipboardHistory(id, clean, "Enviado pelo celular")
        toast("Texto enviado")
        return true
    }

    /** Envia arquivos (um ou vários) e pastas inteiras do Módulo 1. */
    fun sendFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return

        if (!settingsCache.moduleEnabled(ModuleId.FILES)) {
            toast("Ative o módulo de arquivos para enviar.")
            return
        }

        if (connectedId() == null) {
            toast("Conecte um computador primeiro.")
            return
        }

        ensureFileTransfer()
        fileSender?.send(uris)
    }

    fun sendFile(uri: Uri) = sendFiles(listOf(uri))

    fun sendCommand(type: String, build: JSONObject.() -> Unit = {}): Boolean {
        val id = connectedId() ?: run {
            toast("Conecte um computador primeiro.")
            return false
        }

        val packet = JSONObject().put("t", type).apply(build)
        return sendTo(id, packet)
    }

    fun requestMedia(): Boolean = sendCommand(Protocol.Msg.MEDIA_REQUEST)

    fun mediaCommand(action: String): Boolean =
        sendCommand(Protocol.Msg.MEDIA_COMMAND) { put("action", action) }

    fun setVolume(percent: Int): Boolean =
        sendCommand(Protocol.Msg.VOLUME_SET) { put("percent", percent.coerceIn(0, 100)) }

    fun mute(muted: Boolean): Boolean =
        sendCommand(Protocol.Msg.VOLUME_MUTE) { put("muted", muted) }

    /* ------------------------------------------------ notificações/SMS */

    /** Módulo 5: encaminha uma notificação do Android para a dock. */
    fun forwardNotification(
        id: String,
        packageName: String,
        appName: String,
        title: String,
        text: String,
        ongoing: Boolean,
        time: Long = System.currentTimeMillis(),
    ) {
        if (!settingsCache.moduleEnabled(ModuleId.NOTIFICATIONS)) return

        val target = connectedId() ?: return
        if (title.isBlank() && text.isBlank()) return

        val packet = JSONObject()
            .put("t", Protocol.Msg.NOTIFICATION_POST)
            .put("id", id)
            .put("app", appName.take(48))
            .put("title", title.take(160))
            .put("text", text.take(512))
            .put("time", time)
            .put("package", packageName)
            .put("ongoing", ongoing)

        if (sendTo(target, packet)) {
            _remote.update { it.copy(notificationCount = it.notificationCount + 1) }
        }
    }

    fun notificationDismissed(id: String) {
        if (!settingsCache.moduleEnabled(ModuleId.NOTIFICATIONS)) return
        sendToAll(JSONObject().put("t", Protocol.Msg.NOTIFICATION_DISMISS).put("id", id))
    }

    fun requestSms(): Boolean {
        if (!settingsCache.moduleEnabled(ModuleId.NOTIFICATIONS)) {
            toast("Ative o módulo Notificações e SMS.")
            return false
        }
        return sendCommand(Protocol.Msg.SMS_REQUEST)
    }

    fun sendSms(to: String, text: String): Boolean {
        if (!settingsCache.moduleEnabled(ModuleId.NOTIFICATIONS)) {
            toast("Ative o módulo Notificações e SMS.")
            return false
        }
        return ensureSms().send(to, text)
    }

    /* ------------------------------------------------- chamadas/toque */

    fun answerCall(): Boolean = ensureCallWatcher().answer()

    fun rejectCall(): Boolean = ensureCallWatcher().reject()

    fun muteCall(): Boolean = ensureCallWatcher().mute()

    /** Módulo 6: toca o aparelho no volume máximo por 30 s. */
    fun playLocate() {
        startLocate(30)
        toast("Tocando no volume máximo por 30 s")
    }

    private fun startLocate(seconds: Int) {
        val duration = seconds.coerceIn(5, 120)

        PhoneRinger.start(appContext, duration)
        _remote.update { it.copy(ringing = true) }
        sendToAll(JSONObject().put("t", Protocol.Msg.RING_STATE).put("ringing", true))

        locateJob?.cancel()
        locateJob = scope.launch {
            delay(duration * 1_000L + 500L)
            _remote.update { it.copy(ringing = false) }
            sendToAll(JSONObject().put("t", Protocol.Msg.RING_STATE).put("ringing", false))
        }
    }

    fun stopLocate() {
        locateJob?.cancel()
        locateJob = null

        PhoneRinger.stop(appContext)
        _remote.update { it.copy(ringing = false) }
        sendToAll(JSONObject().put("t", Protocol.Msg.RING_STATE).put("ringing", false))
    }

    fun refresh() {
        discovery?.refresh()
    }

    fun ringPhone(seconds: Int = 30): Boolean =
        sendCommand(Protocol.Msg.RING_START) { put("seconds", seconds.coerceIn(5, 120)) }

    fun stopRinging(): Boolean = sendCommand(Protocol.Msg.RING_STOP)

    /* ---------------------------------------------- armazenamento/tela */

    fun requestStorage(): Boolean {
        if (!settingsCache.moduleEnabled(ModuleId.STORAGE)) {
            toast("Ative o módulo Armazenamento Remoto.")
            return false
        }

        ensureStorage().start()
        return true
    }

    fun stopStorage() {
        storageServer?.stop()
        _remote.update { it.copy(localStorage = null) }
    }

    fun startMirror(): Boolean {
        if (!settingsCache.moduleEnabled(ModuleId.MIRROR)) {
            toast("Ative o módulo Espelhamento de Tela.")
            return false
        }

        return sendCommand(Protocol.Msg.SCREEN_START)
    }

    fun stopMirror(): Boolean {
        storageMirrorReset()
        return sendCommand(Protocol.Msg.SCREEN_STOP)
    }

    private fun storageMirrorReset() {
        _remote.update { it.copy(screen = ScreenState(mirroring = false)) }
    }

    /* --------------------------------------------------------- bateria */

    fun sendBytesTo(id: String, bytes: ByteArray): Boolean =
        links[id]?.sendBytes(bytes) ?: false

    private fun sendTo(id: String, packet: JSONObject): Boolean =
        links[id]?.send(packet) ?: false

    private fun sendToAll(packet: JSONObject): Boolean {
        var sent = false
        links.forEach { (id, link) ->
            if (!connected.contains(id)) return@forEach
            runCatching { if (link.send(packet)) sent = true }
        }
        return sent
    }

    private fun connectedId(): String? =
        _connections.value.entries.firstOrNull { it.value == ConnectionState.CONNECTED }?.key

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

    suspend fun setAutoAcceptFiles(enabled: Boolean) = store.setAutoAcceptFiles(enabled)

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
            (listOf(item) + without).take(30)
        }
    }

    private fun toast(text: String) {
        _events.tryEmit(UiEvent.Toast(text))
    }

    fun nameOf(id: String?): String = id?.let { names[it] } ?: "Computador"
}
