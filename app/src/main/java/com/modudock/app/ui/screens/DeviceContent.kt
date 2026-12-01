package com.modudock.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.modudock.app.data.ConnectionState
import com.modudock.app.data.HistoryEntry
import com.modudock.app.data.ModuleId
import com.modudock.app.data.PairedDevice
import com.modudock.app.ui.components.DeviceIllustration
import com.modudock.app.ui.components.MdCard
import com.modudock.app.ui.components.MdOutlinePill
import com.modudock.app.ui.components.MdPill
import com.modudock.app.ui.components.ModuleCard
import com.modudock.app.ui.components.accentColor
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdGreen
import com.modudock.app.ui.theme.MdGreenLight
import com.modudock.app.ui.theme.MdIndigo
import com.modudock.app.ui.theme.MdPink
import com.modudock.app.ui.theme.MdPinkDeep
import com.modudock.app.ui.theme.MdText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HistoryFilter(val label: String) {
    ALL("Tudo"),
    FILES("Arquivos"),
    TEXTS("Textos"),
}

@Composable
fun DeviceContent(
    subTab: String,
    onSubTab: (String) -> Unit,
    device: PairedDevice?,
    connection: ConnectionState,
    wifiName: String,
    modules: List<ModuleId>,
    subtitles: Map<ModuleId, String>,
    history: List<HistoryEntry>,
    filter: HistoryFilter,
    onFilter: (HistoryFilter) -> Unit,
    onClearHistory: () -> Unit,
    onOpenModule: (ModuleId) -> Unit,
    onQuickSend: () -> Unit,
    onOpenDevicePicker: () -> Unit,
    onCycleDevice: () -> Unit,
    onOpenModules: () -> Unit,
    onPair: () -> Unit,
) {
    val palette = LocalMdPalette.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Bottom) {
                SubTabLabel("Dispositivo", subTab == "device") { onSubTab("device") }
                SubTabLabel("Histórico", subTab == "history") { onSubTab("history") }
            }

            IconButton(onClick = onCycleDevice, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Outlined.SwapHoriz,
                    contentDescription = "Alternar dispositivo rapidamente",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (subTab == "history") {
            HistoryList(
                history = history,
                filter = filter,
                onFilter = onFilter,
                onClear = onClearHistory,
            )
            return@Column
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            HeroCard(
                device = device,
                connection = connection,
                wifiName = wifiName,
                onOpenDevicePicker = onOpenDevicePicker,
                onPair = onPair,
            )

            QuickBar(onQuickSend)

            if (modules.isEmpty()) {
                EmptyModules(onOpenModules)
            } else {
                modules.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { module ->
                            ModuleCard(
                                module = module,
                                subtitle = subtitles[module].orEmpty(),
                                onClick = { onOpenModule(module) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SubTabLabel(text: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalMdPalette.current
    Text(
        text = text,
        style = if (selected) MdText.tabActive else MdText.tabIdle,
        color = if (selected) palette.textPrimary else palette.textSecondary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    )
}

@Composable
private fun HeroCard(
    device: PairedDevice?,
    connection: ConnectionState,
    wifiName: String,
    onOpenDevicePicker: () -> Unit,
    onPair: () -> Unit,
) {
    val palette = LocalMdPalette.current
    val connected = connection == ConnectionState.CONNECTED
    val connecting = connection == ConnectionState.CONNECTING

    MdCard(modifier = Modifier.fillMaxWidth(), padding = 18.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = device?.name ?: "Nenhum computador",
                style = MdText.deviceName,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenDevicePicker)
                    .padding(start = 6.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                connected -> if (palette.isDark) MdGreenLight else MdGreen
                                connecting -> MdPink
                                else -> palette.textMuted
                            },
                        ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        connected -> "Conectado"
                        connecting -> "Conectando"
                        else -> "Desconectado"
                    },
                    style = MdText.micro,
                    color = when {
                        connected -> if (palette.isDark) MdGreenLight else Color(0xFF1D7A4F)
                        connecting -> MdPinkDeep
                        else -> palette.textSecondary
                    },
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(palette.iconSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            DeviceIllustration(
                type = device?.type ?: "desktop",
                connected = connected,
            )
        }

        if (device == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                MdPill("Parear computador", onPair)
            }
            return@MdCard
        }

        HorizontalDivider(color = palette.divider)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (device.charging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryFull,
                    contentDescription = null,
                    tint = if (device.charging) (if (palette.isDark) MdGreenLight else MdGreen) else palette.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = device.batteryLevel?.let { "$it%${if (device.charging) " AC" else ""}" } ?: "—",
                    style = MdText.micro,
                    color = palette.textSecondary,
                )
            }

            Text("·", style = MdText.micro, color = palette.textMuted.copy(alpha = 0.5f))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                Icon(
                    Icons.Outlined.Wifi,
                    contentDescription = null,
                    tint = MdPink,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = wifiName,
                    style = MdText.micro,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text("·", style = MdText.micro, color = palette.textMuted.copy(alpha = 0.5f))

            Text(
                text = device.host.ifBlank { "sem endereço" },
                style = MdText.mono,
                color = palette.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuickBar(onQuickSend: () -> Unit) {
    val palette = LocalMdPalette.current

    MdCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        padding = 14.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MdPink.copy(alpha = if (palette.isDark) 0.2f else 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    androidx.compose.material.icons.Icons.Outlined.Upload,
                    contentDescription = null,
                    tint = MdPinkDeep,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(Modifier.width(12.dp))

            Text(
                "Transferência Direta",
                style = MdText.body,
                color = palette.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )

            MdOutlinePill(
                text = "Enviar Agora",
                onClick = onQuickSend,
                color = MdPink,
                textColor = MdPinkDeep,
            )
        }
    }
}

@Composable
private fun EmptyModules(onOpenModules: () -> Unit) {
    val palette = LocalMdPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Nenhum módulo ativo na tela inicial",
            style = MdText.cardTitle,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            "Ative os módulos desejados na aba Módulos para personalizá-la.",
            style = MdText.caption,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(14.dp))
        MdPill("Gerenciar Módulos", onOpenModules)
    }
}

@Composable
private fun HistoryList(
    history: List<HistoryEntry>,
    filter: HistoryFilter,
    onFilter: (HistoryFilter) -> Unit,
    onClear: () -> Unit,
) {
    val palette = LocalMdPalette.current

    val visible = when (filter) {
        HistoryFilter.ALL -> history
        HistoryFilter.FILES -> history.filter { it.type == "file" || it.type == "download" }
        HistoryFilter.TEXTS -> history.filter { it.type == "clipboard" }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (palette.isDark) palette.surface else Color(0xFFEFEFEF))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HistoryFilter.entries.forEach { option ->
                    val selected = option == filter
                    Text(
                        text = option.label,
                        style = MdText.micro,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (selected) {
                                    if (palette.isDark) Color(0xFF3A3A3A) else Color.White
                                } else {
                                    Color.Transparent
                                },
                            )
                            .clickable { onFilter(option) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            if (history.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onClear)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Limpar", style = MdText.micro, color = palette.textSecondary)
                }
            }
        }

        if (visible.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Outlined.History,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    "Nenhuma atividade registrada",
                    style = MdText.body,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    "Envie arquivos ou sincronize textos para vê-los aqui.",
                    style = MdText.caption,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            return@Column
        }

        MdCard(modifier = Modifier.fillMaxWidth()) {
            visible.forEachIndexed { index, entry ->
                HistoryRow(entry)
                if (index < visible.lastIndex) HorizontalDivider(color = palette.divider)
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry) {
    val palette = LocalMdPalette.current

    val (icon, tint, background) = when (entry.type) {
        "clipboard" -> Triple(
            Icons.Outlined.ContentPaste,
            if (palette.isDark) Color(0xFFB8BDF9) else Color(0xFF613583),
            MdIndigo.copy(alpha = if (palette.isDark) 0.2f else 0.1f),
        )
        "download" -> Triple(
            Icons.Outlined.Download,
            if (palette.isDark) MdGreenLight else MdGreen,
            MdGreen.copy(alpha = if (palette.isDark) 0.2f else 0.1f),
        )
        else -> Triple(
            Icons.Outlined.Upload,
            if (palette.isDark) Color(0xFFFF8BB3) else MdPinkDeep,
            MdPink.copy(alpha = if (palette.isDark) 0.2f else 0.12f),
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(background),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.title,
                style = MdText.item,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${entry.deviceName} · ${entry.detail}",
                style = MdText.micro,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(8.dp))

        Text(
            text = SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(entry.time)),
            style = MdText.mono,
            color = palette.textMuted,
        )
    }
}
