package com.modudock.app.ui.sheets

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.modudock.app.data.ConnectionState
import com.modudock.app.data.HistoryEntry
import com.modudock.app.data.ModuleId
import com.modudock.app.data.RemoteState
import com.modudock.app.data.Settings
import com.modudock.app.data.SmsThread
import com.modudock.app.data.TransferItem
import com.modudock.app.ui.components.AdwSwitch
import com.modudock.app.ui.components.MdCard
import com.modudock.app.ui.components.MdPill
import com.modudock.app.ui.components.MdSheet
import com.modudock.app.ui.components.SheetHeader
import com.modudock.app.ui.components.accentColor
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdPink
import com.modudock.app.ui.theme.MdText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Painel de cada módulo do Connect. Todos os controles falam com o PC pela
 * sessão autenticada (o mesmo `ws://host:53320/ws` do pareamento), e cada
 * módulo só age enquanto o interruptor dele estiver ligado na aba Módulos.
 */
@Composable
fun ModuleSheet(
    module: ModuleId,
    deviceName: String,
    connection: ConnectionState,
    remote: RemoteState,
    transfers: List<TransferItem>,
    recentTexts: List<HistoryEntry>,
    settings: Settings,
    smsThreads: List<SmsThread>,
    onDismiss: () -> Unit,
    onSendText: (String) -> Boolean,
    onSendFiles: (List<Uri>) -> Unit,
    onAutoAccept: (Boolean) -> Unit,
    onClipboardSync: (Boolean) -> Unit,
    onMedia: (String) -> Boolean,
    onVolume: (Int) -> Boolean,
    onMute: (Boolean) -> Boolean,
    onLocate: () -> Boolean,
    onStopLocate: () -> Boolean,
    onAnswerCall: () -> Boolean,
    onRejectCall: () -> Boolean,
    onRequestStorage: () -> Boolean,
    onStartMirror: () -> Boolean,
    onStopMirror: () -> Boolean,
    onRequestMedia: () -> Boolean,
    onRequestSms: () -> Boolean,
) {
    val palette = LocalMdPalette.current
    val accent = accentColor(module.accent)
    val connected = connection == ConnectionState.CONNECTED

    MdSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = module.title,
            subtitle = module.description,
            onClose = onDismiss,
        )

        Spacer(Modifier.height(14.dp))

        if (!connected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFE66100).copy(alpha = if (palette.isDark) 0.2f else 0.1f))
                    .padding(12.dp),
            ) {
                Text(
                    "Conecte um computador para usar este módulo.",
                    style = MdText.micro,
                    color = if (palette.isDark) Color(0xFFFFBE6F) else Color(0xFFB54B00),
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        when (module) {
            ModuleId.FILES -> FilesSection(
                transfers = transfers,
                connected = connected,
                accent = accent,
                autoAccept = settings.autoAcceptFiles,
                onAutoAccept = onAutoAccept,
                onSendFiles = onSendFiles,
            )

            ModuleId.CLIPBOARD -> ClipboardSection(
                recent = recentTexts,
                connected = connected,
                accent = accent,
                sync = settings.clipboardSync,
                onSync = onClipboardSync,
                onSendText = onSendText,
            )

            ModuleId.NOTIFICATIONS -> NotificationsSection(
                forwarded = remote.notificationCount,
                accent = accent,
                smsThreads = smsThreads,
                connected = connected,
                onRequestSms = onRequestSms,
            )

            ModuleId.MEDIA -> MediaSection(
                remote = remote,
                accent = accent,
                onMedia = onMedia,
                onVolume = onVolume,
                onMute = onMute,
                onRequest = onRequestMedia,
            )

            ModuleId.CALLS -> CallsSection(
                remote = remote,
                accent = accent,
                onLocate = onLocate,
                onStopLocate = onStopLocate,
                onAnswer = onAnswerCall,
                onReject = onRejectCall,
            )

            ModuleId.STORAGE -> StorageSection(
                remote = remote,
                accent = accent,
                onRequest = onRequestStorage,
            )

            ModuleId.MIRROR -> MirrorSection(
                remote = remote,
                accent = accent,
                onStart = onStartMirror,
                onStop = onStopMirror,
            )

            ModuleId.WEBSHARE -> WebShareSection(accent = accent, host = deviceName)
        }
    }
}

/* --------------------------------------------------------------- módulo 1 */

@Composable
private fun FilesSection(
    transfers: List<TransferItem>,
    connected: Boolean,
    accent: Color,
    autoAccept: Boolean,
    onAutoAccept: (Boolean) -> Unit,
    onSendFiles: (List<Uri>) -> Unit,
) {
    val palette = LocalMdPalette.current

    val files = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> if (uris.isNotEmpty()) onSendFiles(uris) }

    val folder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) onSendFiles(listOf(uri)) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MdCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recebimento rápido", style = MdText.cardTitle, color = palette.textPrimary)
                    Text(
                        "Aceita sozinho o que vem de um PC pareado.",
                        style = MdText.micro,
                        color = palette.textSecondary,
                    )
                }
                AdwSwitch(checked = autoAccept, onCheckedChange = onAutoAccept)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { files.launch(arrayOf("*/*")) },
                enabled = connected,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.White,
                    disabledContainerColor = accent.copy(alpha = 0.4f),
                ),
            ) {
                Text("Arquivos", style = MdText.pill)
            }

            Button(
                onClick = { folder.launch(null) },
                enabled = connected,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.copy(alpha = 0.15f),
                    contentColor = accent,
                    disabledContainerColor = accent.copy(alpha = 0.08f),
                ),
            ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pasta", style = MdText.pill)
            }
        }

        Note("Vários arquivos, pastas inteiras e APKs viajam sem compressão. Os recebidos vão para Downloads/ModuDock, com as pastas preservadas.")

        if (transfers.isNotEmpty()) {
            SectionTitle("Nesta sessão")
            MdCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                transfers.take(8).forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.name,
                                style = MdText.item,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                item.failed ?: if (item.done) "Concluído" else "${item.progress}%",
                                style = MdText.micro,
                                color = if (item.failed != null) Color(0xFFF66151) else palette.textSecondary,
                            )
                            if (!item.done && item.failed == null) {
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = item.progress / 100f,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = accent,
                                    trackColor = palette.divider,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

/* --------------------------------------------------------------- módulo 2 */

@Composable
private fun ClipboardSection(
    recent: List<HistoryEntry>,
    connected: Boolean,
    accent: Color,
    sync: Boolean,
    onSync: (Boolean) -> Unit,
    onSendText: (String) -> Boolean,
) {
    val palette = LocalMdPalette.current
    var text by rememberSaveable { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MdCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sincronização automática", style = MdText.cardTitle, color = palette.textPrimary)
                    Text(
                        "Espelha a área de transferência nos dois sentidos, sem eco.",
                        style = MdText.micro,
                        color = palette.textSecondary,
                    )
                }
                AdwSwitch(checked = sync, onCheckedChange = onSync)
            }
        }

        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 5,
            placeholder = {
                Text("Cole aqui o texto ou link para o PC…", style = MdText.caption, color = palette.textMuted)
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = palette.outline,
                focusedContainerColor = palette.surface,
                unfocusedContainerColor = palette.surface,
                cursorColor = accent,
            ),
        )

        Button(
            onClick = { if (onSendText(text)) text = "" },
            enabled = connected && text.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = Color.White,
                disabledContainerColor = accent.copy(alpha = 0.4f),
            ),
        ) {
            Text("Enviar para o PC", style = MdText.pill)
        }

        if (recent.isNotEmpty()) {
            SectionTitle("Textos recentes")
            MdCard(modifier = Modifier.fillMaxWidth()) {
                recent.take(4).forEach { entry ->
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            entry.title,
                            style = MdText.micro,
                            color = palette.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(entry.detail, style = MdText.micro, color = palette.textSecondary)
                    }
                }
            }
        }
    }
}

/* --------------------------------------------------------------- módulo 3 */

@Composable
private fun NotificationsSection(
    forwarded: Int,
    accent: Color,
    smsThreads: List<SmsThread>,
    connected: Boolean,
    onRequestSms: () -> Boolean,
) {
    val palette = LocalMdPalette.current
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }

    val smsPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { tick++ }

    val smsGranted = remember(tick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MdCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = accent)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Avisos do Android no GNOME", style = MdText.cardTitle, color = palette.textPrimary)
                    Text(
                        "$forwarded encaminhadas nesta sessão",
                        style = MdText.micro,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        Button(
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
        ) {
            Text("Abrir acesso a notificações", style = MdText.pill)
        }

        Note("Com o acesso concedido, cada aviso vira uma notificação no PC com Responder (Resposta Rápida) e Dispensar — dispensar aqui também sincroniza.")

        SectionTitle("SMS")
        MdCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Message, contentDescription = null, tint = accent)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Conversas no PC", style = MdText.cardTitle, color = palette.textPrimary)
                    Text(
                        if (smsGranted) "${smsThreads.size} conversas carregadas" else "Permissão de SMS pendente",
                        style = MdText.micro,
                        color = palette.textSecondary,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MdPill(
                    text = if (smsGranted) "Atualizar" else "Permitir SMS",
                    onClick = {
                        if (smsGranted) {
                            onRequestSms()
                        } else {
                            smsPermission.launch(
                                arrayOf(
                                    Manifest.permission.READ_SMS,
                                    Manifest.permission.SEND_SMS,
                                    Manifest.permission.RECEIVE_SMS,
                                ),
                            )
                        }
                    },
                    color = accent,
                    modifier = Modifier.weight(1f),
                )

                if (smsGranted && connected) {
                    MdPill(
                        text = "Ler conversas",
                        onClick = { onRequestSms() },
                        color = accent.copy(alpha = 0.15f),
                        textColor = accent,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        smsThreads.take(6).forEach { thread ->
            MdCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                Text(
                    thread.title(),
                    style = MdText.item,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    thread.preview,
                    style = MdText.micro,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${thread.count} mensagens · ${time(thread.time)}",
                    style = MdText.micro,
                    color = palette.textMuted,
                )
            }
        }
    }
}

/* --------------------------------------------------------------- módulo 4 */

@Composable
private fun MediaSection(
    remote: RemoteState,
    accent: Color,
    onMedia: (String) -> Boolean,
    onVolume: (Int) -> Boolean,
    onMute: (Boolean) -> Boolean,
    onRequest: () -> Boolean,
) {
    val palette = LocalMdPalette.current
    val media = remote.media
    var volume by remember(remote.volume) { mutableFloatStateOf((remote.volume ?: 60).toFloat()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(accent, Color(0xFF813D9C))))
                .padding(16.dp),
        ) {
            Column {
                Text(
                    media.title.ifBlank { "Nada tocando no PC" },
                    style = MdText.deviceName,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    media.artist.ifBlank { media.app.ifBlank { "Use o player no computador" } },
                    style = MdText.micro,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onMedia("previous") }) {
                Icon(Icons.Outlined.SkipPrevious, contentDescription = "Anterior", tint = palette.textPrimary)
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable { onMedia("play-pause") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (media.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = "Reproduzir ou pausar",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }

            IconButton(onClick = { onMedia("next") }) {
                Icon(Icons.Outlined.SkipNext, contentDescription = "Próxima", tint = palette.textPrimary)
            }
        }

        MdCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (remote.muted == true) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                    contentDescription = "Mudo",
                    tint = palette.textSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onMute(remote.muted != true) },
                )
                Slider(
                    value = volume,
                    onValueChange = { volume = it },
                    onValueChangeFinished = { onVolume(volume.toInt()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = palette.divider,
                    ),
                )
                Text(
                    "${volume.toInt()}%",
                    style = MdText.micro,
                    color = palette.textSecondary,
                    modifier = Modifier.width(38.dp),
                    textAlign = TextAlign.End,
                )
            }
        }

        MdPill(
            text = "Pedir estado do PC",
            onClick = { onRequest() },
            color = accent.copy(alpha = 0.15f),
            textColor = accent,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/* --------------------------------------------------------------- módulo 5 */

@Composable
private fun CallsSection(
    remote: RemoteState,
    accent: Color,
    onLocate: () -> Boolean,
    onStopLocate: () -> Boolean,
    onAnswer: () -> Boolean,
    onReject: () -> Boolean,
) {
    val palette = LocalMdPalette.current
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }

    val callPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { tick++ }

    val callGranted = remember(tick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MdCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.PhoneInTalk, contentDescription = null, tint = accent)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Localizar Celular", style = MdText.cardTitle, color = palette.textPrimary)
                    Text(
                        "Toca no volume máximo, mesmo no silencioso.",
                        style = MdText.micro,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        Button(
            onClick = { if (remote.ringing) onStopLocate() else onLocate() },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (remote.ringing) Color(0xFFC01C28) else accent,
                contentColor = Color.White,
            ),
        ) {
            Text(if (remote.ringing) "Parar o toque" else "Tocar agora (30 s)", style = MdText.pill)
        }

        if (!callGranted) {
            MdPill(
                text = "Permitir acesso a chamadas",
                onClick = {
                    callPermission.launch(
                        arrayOf(
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.ANSWER_PHONE_CALLS,
                            Manifest.permission.READ_CONTACTS,
                        ),
                    )
                },
                color = accent,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(2.dp))
        SectionTitle("Chamadas")

        MdCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
            Text(
                "As chamadas que chegam no celular viram um aviso na dock. Quem atende, recusa e silencia é o Android — os botões abaixo mandam a ação pela sessão.",
                style = MdText.micro,
                color = palette.textSecondary,
            )

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onAnswer() },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF26A269),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Atender", style = MdText.pill)
                }

                Button(
                    onClick = { onReject() },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFC01C28).copy(alpha = 0.14f),
                        contentColor = Color(0xFFC01C28),
                    ),
                ) {
                    Icon(Icons.Outlined.CallEnd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Recusar", style = MdText.pill)
                }
            }

        }

        Note("O PC também dispara este toque pelo módulo Chamadas: o aparelho atende ao modudock.ring.start e para no ring.stop.")
    }
}

/* --------------------------------------------------------------- módulo 6 */

@Composable
private fun StorageSection(
    remote: RemoteState,
    accent: Color,
    onRequest: () -> Boolean,
) {
    val palette = LocalMdPalette.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MdCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Storage, contentDescription = null, tint = accent)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Servidor no celular", style = MdText.cardTitle, color = palette.textPrimary)
                    Text(
                        "WebDAV autenticado na rede local, sem nuvem.",
                        style = MdText.micro,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        Button(
            onClick = { onRequest() },
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
        ) {
            Text("Subir servidor e avisar o PC", style = MdText.pill)
        }

        val local = remote.localStorage
        if (local != null) {
            MdCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
                InfoRow("Endereço", "dav://${local.host}:${local.port}")
                InfoRow("Usuário", local.user)
                InfoRow("Raiz", local.path.ifBlank { "/" })
                Spacer(Modifier.height(8.dp))
                Text(
                    "No Fedora, o GVfs monta pelo Nautilus; o PC recebe o endereço e a senha automaticamente.",
                    style = MdText.micro,
                    color = palette.textSecondary,
                )
            }
        } else {
            Note("O servidor sobe sob demanda e a raiz é o armazenamento interno quando o acesso a todos os arquivos está concedido.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val context = LocalContext.current
            MdPill(
                text = "Conceder acesso a todos os arquivos",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${context.packageName}"),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                color = accent.copy(alpha = 0.15f),
                textColor = accent,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/* --------------------------------------------------------------- módulo 7 */

@Composable
private fun MirrorSection(
    remote: RemoteState,
    accent: Color,
    onStart: () -> Boolean,
    onStop: () -> Boolean,
) {
    val palette = LocalMdPalette.current
    val context = LocalContext.current
    var quality by rememberSaveable { mutableStateOf("1080p") }
    var scope by rememberSaveable { mutableStateOf("full") }
    val mirroring = remote.screen.mirroring

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MdCard(modifier = Modifier.weight(1f), padding = 12.dp) {
                SectionTitle("Qualidade")
                Spacer(Modifier.height(6.dp))
                Choice("1080p 60fps", quality == "1080p", accent) { quality = "1080p" }
                Spacer(Modifier.height(6.dp))
                Choice("720p Economia", quality == "720p", accent) { quality = "720p" }
            }

            MdCard(modifier = Modifier.weight(1f), padding = 12.dp) {
                SectionTitle("Área de Captura")
                Spacer(Modifier.height(6.dp))
                Choice("Tela Inteira", scope == "full", accent) { scope = "full" }
                Spacer(Modifier.height(6.dp))
                Choice("Uma Janela", scope == "window", accent) { scope = "window" }
            }
        }

        if (mirroring) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF261620))
                    .padding(12.dp),
            ) {
                Column {
                    Text(
                        "Espelhando ${remote.screen.name.ifBlank { "a tela do Android" }}",
                        style = MdText.micro,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(MdPink, Color(0xFF5C1F38)))),
                    )
                }
            }
        }

        Button(
            onClick = { if (mirroring) onStop() else onStart() },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (mirroring) Color(0xFFC01C28) else accent,
                contentColor = Color.White,
            ),
        ) {
            Text(if (mirroring) "Encerrar Transmissão" else "Iniciar Transmissão", style = MdText.pill)
        }

        MdPill(
            text = "Abrir opções do desenvolvedor",
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            color = accent.copy(alpha = 0.15f),
            textColor = accent,
            modifier = Modifier.fillMaxWidth(),
        )

        Note("O app oferece o endereço ADB (ip:5555) e o PC abre a tela pelo scrcpy. Sem a Depuração sem fio ligada, a dock recebe o motivo em vez de um endereço falso.")
    }
}

@Composable
private fun WebShareSection(accent: Color, host: String) {
    val palette = LocalMdPalette.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MdCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
            Text("Servidor temporário no PC", style = MdText.cardTitle, color = palette.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                "Quem estiver na mesma rede abre o link e baixa os arquivos sem instalar nada. O link e o QR nascem no popover do Celular no PC.",
                style = MdText.micro,
                color = palette.textSecondary,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.1f))
                .padding(14.dp),
        ) {
            Column {
                SectionTitle("Como usar")
                Spacer(Modifier.height(6.dp))
                Text(
                    "1. No PC, ative este módulo em Preferências → Connect.\n2. Abra o popover do Celular e copie o link.\n3. Baixe ou envie arquivos pelo navegador.",
                    style = MdText.micro,
                    color = palette.textPrimary,
                )
            }
        }

        Note("Computador conectado: $host")
    }
}

/* ------------------------------------------------------------- auxiliares */

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MdText.micro,
        color = LocalMdPalette.current.textSecondary,
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MdText.micro,
        color = LocalMdPalette.current.textMuted,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = LocalMdPalette.current
    if (value.isBlank()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MdText.micro, color = palette.textSecondary)
        Text(
            value,
            style = MdText.micro,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val palette = LocalMdPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent else palette.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            style = MdText.micro,
            color = if (selected) Color.White else palette.textSecondary,
            maxLines = 1,
        )
    }
}

private fun time(millis: Long): String {
    if (millis <= 0) return "—"
    return SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(millis))
}
