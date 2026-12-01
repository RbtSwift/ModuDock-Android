package com.modudock.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.modudock.app.data.ConnectionState
import com.modudock.app.data.PairedDevice
import com.modudock.app.ui.components.MdCard
import com.modudock.app.ui.components.MdPill
import com.modudock.app.ui.components.MdSheet
import com.modudock.app.ui.components.SheetHeader
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdPink
import com.modudock.app.ui.theme.MdText

@Composable
fun DevicePickerSheet(
    devices: List<PairedDevice>,
    connections: Map<String, ConnectionState>,
    activeId: String?,
    onSelect: (String) -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: (String) -> Unit,
    onForget: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalMdPalette.current

    MdSheet(onDismiss = onDismiss) {
        SheetHeader(title = "Dispositivos Pareados", onClose = onDismiss)

        Spacer(Modifier.height(14.dp))

        if (devices.isEmpty()) {
            MdCard(modifier = Modifier.fillMaxWidth(), padding = 28.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Outlined.Computer,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        "Nenhum computador pareado",
                        style = MdText.cardTitle,
                        color = palette.textPrimary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        "Use o botão de QR no topo para parear o ModuDock do PC.",
                        style = MdText.micro,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            return@MdSheet
        }

        MdCard(modifier = Modifier.fillMaxWidth()) {
            devices.forEachIndexed { index, device ->
                val state = connections[device.id] ?: ConnectionState.OFFLINE
                val connected = state == ConnectionState.CONNECTED
                val selected = device.id == activeId

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(device.id) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (selected) MdPink else palette.iconSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Computer,
                            contentDescription = null,
                            tint = if (selected) androidx.compose.ui.graphics.Color.White else palette.textSecondary,
                            modifier = Modifier.size(17.dp),
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            device.name,
                            style = MdText.item,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            when (state) {
                                ConnectionState.CONNECTED -> "Online · ${device.host}"
                                ConnectionState.CONNECTING -> "Conectando…"
                                ConnectionState.OFFLINE -> if (device.host.isBlank()) "Desconectado" else device.host
                            },
                            style = MdText.micro,
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                    }

                    MdPill(
                        text = if (connected) "Desconectar" else "Conectar",
                        onClick = { if (connected) onDisconnect(device.id) else onConnect(device.id) },
                        color = if (connected) androidx.compose.ui.graphics.Color(0xFF26A269) else MdPink,
                    )

                    IconButton(onClick = { onForget(device.id) }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Esquecer ${device.name}",
                            tint = palette.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (index < devices.lastIndex) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.divider),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            "Esquecer apaga a chave compartilhada neste celular.",
            style = MdText.micro,
            color = palette.textMuted,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}
