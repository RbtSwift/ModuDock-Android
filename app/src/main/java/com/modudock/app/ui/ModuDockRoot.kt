package com.modudock.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modudock.app.data.ConnectionState
import com.modudock.app.data.HistoryEntry
import com.modudock.app.data.ModuleId
import com.modudock.app.data.RemoteState
import com.modudock.app.net.NetInfo
import com.modudock.app.data.TransferItem
import com.modudock.app.data.UiEvent
import com.modudock.app.ui.components.ModuDockLogo
import com.modudock.app.ui.components.MdToast
import com.modudock.app.ui.screens.DeviceContent
import com.modudock.app.ui.screens.HistoryFilter
import com.modudock.app.ui.screens.ModulesContent
import com.modudock.app.ui.sheets.DevicePickerSheet
import com.modudock.app.ui.sheets.ModuleSheet
import com.modudock.app.ui.sheets.PairSheet
import com.modudock.app.ui.sheets.QuickSendSheet
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdPink
import com.modudock.app.ui.theme.MdPinkDeep
import com.modudock.app.ui.theme.MdText
import kotlinx.coroutines.delay

@Composable
fun ModuDockRoot(vm: MainViewModel) {
    val palette = LocalMdPalette.current
    val context = LocalContext.current

    val settings by vm.settings.collectAsStateWithLifecycle()
    val paired by vm.paired.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val peers by vm.peers.collectAsStateWithLifecycle()
    val connections by vm.connections.collectAsStateWithLifecycle()
    val remote by vm.remote.collectAsStateWithLifecycle()
    val transfers by vm.transfers.collectAsStateWithLifecycle()
    val smsThreads by vm.smsThreads.collectAsStateWithLifecycle()

    var screen by rememberSaveable { mutableStateOf("device") }
    var subTab by rememberSaveable { mutableStateOf("device") }
    var filterName by rememberSaveable { mutableStateOf(HistoryFilter.ALL.name) }
    var openModuleKey by rememberSaveable { mutableStateOf<String?>(null) }
    var quickOpen by rememberSaveable { mutableStateOf(false) }
    var pairOpen by rememberSaveable { mutableStateOf(false) }
    var devicesOpen by rememberSaveable { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            if (event is UiEvent.Toast) toast = event.text
        }
    }

    LaunchedEffect(toast) {
        val shown = toast ?: return@LaunchedEffect
        delay(2_600)
        if (toast == shown) toast = null
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // SSID exige permissão de localização no Android; o IP local não, e é
    // justamente o que explica um pareamento que não passa.
    val wifiName = remember {
        val ssid = WifiHelper.name(context)
        // O gateway entra junto: é ele que revela um repetidor em modo
        // roteador (mesma faixa, outro DHCP) quando o pareamento não passa.
        val local = NetInfo.localNet(context)?.label().orEmpty()

        when {
            ssid == "Rede local" && local.isNotBlank() -> local
            local.isNotBlank() -> "$ssid · $local"
            else -> ssid
        }
    }
    val active = paired.firstOrNull { it.id == settings.activeDeviceId } ?: paired.firstOrNull()
    val activePeer = peers.firstOrNull { it.id == active?.id }
    val shownDevice = active?.copy(
        host = activePeer?.host?.takeIf { it.isNotBlank() } ?: active.host,
        port = activePeer?.port ?: active.port,
        batteryLevel = activePeer?.batteryLevel ?: active.batteryLevel,
        charging = activePeer?.charging ?: active.charging,
    )

    val connection = active?.let { connections[it.id] } ?: ConnectionState.OFFLINE
    val visibleModules = ModuleId.entries.filter { settings.modules[it.key] == true }
    val subtitles = moduleSubtitles(visibleModules, transfers, remote, history)
    val filter = runCatching { HistoryFilter.valueOf(filterName) }.getOrDefault(HistoryFilter.ALL)

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(264.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(palette.headerTop, palette.headerMid, Color.Transparent),
                    ),
                ),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            AppHeader(onPair = { pairOpen = true })

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // Deslizar na área principal troca de aba: para a esquerda
                    // vai para Módulos, para a direita volta para Dispositivo.
                    .pointerInput(screen) {
                        var travelled = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { travelled = 0f },
                            onDragCancel = { travelled = 0f },
                            onDragEnd = {
                                val threshold = 64.dp.toPx()
                                when {
                                    travelled <= -threshold -> screen = "modules"
                                    travelled >= threshold -> screen = "device"
                                }
                            },
                            onHorizontalDrag = { _, drag -> travelled += drag },
                        )
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 122.dp),
            ) {
                if (screen == "modules") {
                    ModulesContent(
                        enabled = settings.modules,
                        theme = settings.theme,
                        onTheme = { theme ->
                            vm.setTheme(theme)
                            vm.notify("Tema alterado")
                        },
                        onToggle = { id, enabled -> vm.toggleModule(id, enabled) },
                        onReset = {
                            vm.resetModules()
                            vm.notify("Módulos padrão restaurados")
                        },
                    )
                } else {
                    DeviceContent(
                        subTab = subTab,
                        onSubTab = { subTab = it },
                        device = shownDevice,
                        connection = connection,
                        wifiName = wifiName,
                        modules = visibleModules,
                        subtitles = subtitles,
                        history = history,
                        filter = filter,
                        onFilter = { filterName = it.name },
                        onClearHistory = { vm.clearHistory() },
                        onOpenModule = { openModuleKey = it.key },
                        onQuickSend = { quickOpen = true },
                        onOpenDevicePicker = { devicesOpen = true },
                        onCycleDevice = { vm.cycleDevice() },
                        onOpenModules = { screen = "modules" },
                        onPair = { pairOpen = true },
                    )
                }
            }
        }

        BottomBar(
            current = screen,
            onDevice = {
                screen = "device"
                subTab = "device"
            },
            onModules = { screen = "modules" },
            onQuickSend = { quickOpen = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        toast?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 126.dp),
            ) {
                MdToast(message)
            }
        }
    }

    if (quickOpen) {
        QuickSendSheet(
            deviceName = shownDevice?.name ?: "Computador",
            connected = connection == ConnectionState.CONNECTED,
            transfers = transfers,
            onDismiss = { quickOpen = false },
            onSendText = { text -> vm.sendText(text) },
            onSendFiles = { uris -> vm.sendFiles(uris) },
        )
    }

    if (pairOpen) {
        PairSheet(
            peers = peers,
            pairedIds = paired.map { it.id }.toSet(),
            wifiName = wifiName,
            onDismiss = { pairOpen = false },
            onPair = { hosts, port, pin -> vm.pair(hosts, port, pin) },
            onPairQr = { raw -> vm.pairWithQr(raw) },
            onRefresh = { vm.refreshPeers() },
        )
    }

    if (devicesOpen) {
        DevicePickerSheet(
            devices = paired,
            connections = connections,
            activeId = active?.id,
            onSelect = { id ->
                vm.setActive(id)
                devicesOpen = false
            },
            onConnect = { id -> vm.connect(id) },
            onDisconnect = { id -> vm.disconnect(id) },
            onForget = { id -> vm.forget(id) },
            onDismiss = { devicesOpen = false },
        )
    }

    val openModule = ModuleId.fromKey(openModuleKey)
    if (openModule != null) {
        ModuleSheet(
            module = openModule,
            deviceName = shownDevice?.name ?: "Computador",
            connection = connection,
            remote = remote,
            transfers = transfers,
            recentTexts = history.filter { it.type == "clipboard" }.take(4),
            settings = settings,
            smsThreads = smsThreads,
            onDismiss = { openModuleKey = null },
            onSendText = { text -> vm.sendText(text) },
            onSendFiles = { uris -> vm.sendFiles(uris) },
            onAutoAccept = { enabled -> vm.setAutoAcceptFiles(enabled) },
            onClipboardSync = { enabled -> vm.setClipboardSync(enabled) },
            onMedia = { action -> vm.mediaCommand(action) },
            onVolume = { percent -> vm.setVolume(percent) },
            onMute = { muted -> vm.mute(muted) },
            onLocate = { vm.playLocate() },
            onStopLocate = { vm.stopLocate() },
            onAnswerCall = { vm.answerCall() },
            onRejectCall = { vm.rejectCall() },
            onRequestStorage = { vm.requestStorage() },
            onStartMirror = { vm.startMirror() },
            onStopMirror = { vm.stopMirror() },
            onRequestMedia = { vm.requestMedia() },
            onRequestSms = { vm.requestSms() },
        )
    }
}

@Composable
private fun AppHeader(onPair: () -> Unit) {
    val palette = LocalMdPalette.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModuDockLogo(size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Text("ModuDock", style = MdText.appTitle, color = palette.textPrimary)

        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(palette.surface.copy(alpha = 0.85f))
                .border(1.dp, palette.outline, CircleShape)
                .clickable(onClick = onPair),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.QrCode2,
                contentDescription = "Parear novo dispositivo",
                tint = palette.textPrimary,
                modifier = Modifier.size(19.dp),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(MdPink),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}

@Composable
private fun BottomBar(
    current: String,
    onDevice: () -> Unit,
    onModules: () -> Unit,
    onQuickSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMdPalette.current

    Box(modifier = modifier.fillMaxWidth()) {
        Column {
            Spacer(Modifier.height(26.dp))

            Surface(
                color = palette.navBar,
                shadowElevation = 16.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(62.dp)
                        .padding(horizontal = 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NavItem(
                        label = "Dispositivo",
                        icon = Icons.Outlined.Devices,
                        selected = current == "device",
                        onClick = onDevice,
                    )

                    Spacer(Modifier.width(76.dp))

                    NavItem(
                        label = "Módulos",
                        icon = Icons.Outlined.GridView,
                        selected = current == "modules",
                        onClick = onModules,
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = onQuickSend,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(56.dp),
            containerColor = MdPink,
            contentColor = Color.White,
            shape = CircleShape,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
        ) {
            Icon(
                Icons.Rounded.Send,
                contentDescription = "Envio Rápido",
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalMdPalette.current

    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (selected) MdPink else palette.textSecondary,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = MdText.micro,
            color = if (selected) (if (palette.isDark) Color(0xFFFF8BB3) else MdPinkDeep) else palette.textSecondary,
            maxLines = 1,
        )
    }
}

private fun moduleSubtitles(
    modules: List<ModuleId>,
    transfers: List<TransferItem>,
    remote: RemoteState,
    history: List<HistoryEntry>,
): Map<ModuleId, String> = modules.associateWith { module ->
    when (module) {
        ModuleId.FILES -> transfers.firstOrNull { !it.done && it.failed == null }
            ?.let { "Enviando ${it.name}" }
            ?: "Pronto para enviar"

        ModuleId.CLIPBOARD -> history.firstOrNull { it.type == "clipboard" }
            ?.title
            ?.take(26)
            ?: "Toque para enviar texto"

        ModuleId.NOTIFICATIONS -> if (remote.notificationCount > 0) {
            "${remote.notificationCount} encaminhadas"
        } else {
            "Espelhamento no PC"
        }

        ModuleId.MEDIA -> remote.media.title.ifBlank { "Nada tocando no PC" }

        ModuleId.WEBSHARE -> "Servidor local do PC"

        ModuleId.CALLS -> if (remote.ringing) "Tocando no máximo!" else "Toque remoto ativo"

        ModuleId.STORAGE -> remote.storage?.protocol?.uppercase().orEmpty().ifBlank { "SFTP / Pasta Home" }

        ModuleId.MIRROR -> if (remote.screen.mirroring) "Transmitindo agora" else "Baixa latência (60fps)"
    }
}

private object WifiHelper {
    @Suppress("DEPRECATION")
    fun name(context: Context): String {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return "Rede local"

        val ssid = runCatching { wifi.connectionInfo?.ssid }.getOrNull()
            ?.trim('"')
            .orEmpty()

        return if (ssid.isBlank() || ssid == "<unknown ssid>") "Rede local" else ssid
    }
}
