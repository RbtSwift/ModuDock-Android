package com.modudock.app.ui.sheets

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.modudock.app.data.Peer
import com.modudock.app.data.Protocol
import com.modudock.app.net.PairResult
import com.modudock.app.ui.components.MdCard
import com.modudock.app.ui.components.MdPill
import com.modudock.app.ui.components.MdSheet
import com.modudock.app.ui.components.SheetHeader
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdPink
import com.modudock.app.ui.theme.MdText
import kotlinx.coroutines.launch

/**
 * Pareamento: ler o QR que o PC mostra (`modudock://pair?host=…&port=…&pin=…`),
 * digitar o PIN de 6 dígitos ou escolher um computador descoberto na rede.
 */
@Composable
fun PairSheet(
    peers: List<Peer>,
    pairedIds: Set<String>,
    wifiName: String,
    onDismiss: () -> Unit,
    onPair: suspend (hosts: List<String>, port: Int, pin: String) -> PairResult,
    onPairQr: suspend (String) -> PairResult,
    onRefresh: () -> Unit,
) {
    val palette = LocalMdPalette.current
    val scope = rememberCoroutineScope()

    var pin by rememberSaveable { mutableStateOf("") }
    var host by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (contents.isNullOrBlank()) return@rememberLauncherForActivityResult

        scope.launch {
            busy = true
            error = null
            val outcome = onPairQr(contents)
            busy = false
            if (outcome.device != null) onDismiss() else error = outcome.error
        }
    }

    fun openScanner() {
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Aponte para o QR Code do ModuDock no PC")
            setBeepEnabled(false)
            setOrientationLocked(true)
            setBarcodeImageEnabled(false)
        }
        scanner.launch(options)
    }

    fun pairWith(peer: Peer) {
        selectedId = peer.id
        host = peer.host

        if (pin.length != Protocol.PIN_LENGTH) {
            error = "Digite o PIN de 6 dígitos que aparece no PC."
            return
        }

        scope.launch {
            busy = true
            error = null
            val outcome = onPair(listOf(peer.host), peer.port, pin)
            busy = false
            if (outcome.device != null) {
                onDismiss()
            } else {
                error = outcome.error
            }
        }
    }

    // PIN sem descoberta: digita o IP que o PC mostra e o app testa.
    fun pairWithHost() {
        val clean = host.trim()
        if (clean.isEmpty()) {
            error = "Digite o IP que aparece no PC (ex.: 192.168.1.9)."
            return
        }
        if (pin.length != Protocol.PIN_LENGTH) {
            error = "Digite o PIN de 6 dígitos que aparece no PC."
            return
        }

        scope.launch {
            busy = true
            error = null
            val outcome = onPair(listOf(clean), Protocol.SERVER_PORT, pin)
            busy = false
            if (outcome.device != null) {
                onDismiss()
            } else {
                error = outcome.error
            }
        }
    }

    MdSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = "Parear Novo Dispositivo",
            subtitle = "Rede local: $wifiName",
            onClose = onDismiss,
        )

        Spacer(Modifier.height(16.dp))

        MdCard(modifier = Modifier.fillMaxWidth(), padding = 18.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MdPink.copy(alpha = 0.1f))
                        .border(1.dp, MdPink.copy(alpha = 0.3f), RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.QrCodeScanner,
                        contentDescription = null,
                        tint = MdPink,
                        modifier = Modifier.size(38.dp),
                    )
                }

                Text(
                    "Escaneie o QR Code do ModuDock no PC",
                    style = MdText.cardTitle,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    "Abre Preferências → Connect no computador e mostra o código na tela.",
                    style = MdText.micro,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(14.dp))
                MdPill(
                    text = if (busy) "Pareando…" else "Escanear QR Code",
                    onClick = { openScanner() },
                    enabled = !busy,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Text(
            "Ou digite o PIN de 6 dígitos",
            style = MdText.micro,
            color = palette.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        )

        OutlinedTextField(
            value = pin,
            onValueChange = { raw ->
                pin = Protocol.normalizePin(raw)
                error = null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            textStyle = MdText.monoPin,
            placeholder = {
                Text("000000", style = MdText.monoPin, color = palette.textMuted.copy(alpha = 0.5f))
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MdPink,
                unfocusedBorderColor = palette.outline,
                focusedContainerColor = palette.surface,
                unfocusedContainerColor = palette.surface,
                cursorColor = MdPink,
            ),
        )

        if (error != null) {
            Text(
                error.orEmpty(),
                style = MdText.micro,
                color = Color(0xFFF66151),
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = host,
            onValueChange = { raw ->
                host = raw.trim()
                error = null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            textStyle = MdText.mono,
            label = { Text("IP do computador", style = MdText.micro) },
            placeholder = {
                Text(
                    "192.168.1.9",
                    style = MdText.mono,
                    color = palette.textMuted.copy(alpha = 0.5f),
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MdPink,
                unfocusedBorderColor = palette.outline,
                focusedContainerColor = palette.surface,
                unfocusedContainerColor = palette.surface,
                cursorColor = MdPink,
            ),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Use quando o PC não aparecer na lista",
                style = MdText.micro,
                color = palette.textSecondary,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            )
            MdPill(
                text = "Parear com este IP",
                onClick = { pairWithHost() },
                enabled = !busy && host.isNotBlank() && pin.length == Protocol.PIN_LENGTH,
            )
        }

        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Encontrados na rede local",
                style = MdText.micro,
                color = palette.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.surfaceVariant)
                    .clickable(onClick = onRefresh)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "Procurar",
                    style = MdText.micro,
                    color = palette.textSecondary,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (peers.isEmpty()) {
            MdCard(modifier = Modifier.fillMaxWidth(), padding = 18.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Outlined.QrCode2,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        "Nenhum computador encontrado ainda",
                        style = MdText.cardTitle,
                        color = palette.textPrimary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        "Deixe o Connect aberto no PC, na mesma rede, e toque em Procurar — ou digite o IP acima.",
                        style = MdText.micro,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        } else {
            MdCard(modifier = Modifier.fillMaxWidth()) {
                peers.forEachIndexed { index, peer ->
                    val already = peer.id in pairedIds
                    val selected = peer.id == selectedId

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (selected) MdPink.copy(alpha = 0.06f) else Color.Transparent,
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                peer.name,
                                style = MdText.item,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${peer.host}:${peer.port}",
                                style = MdText.mono,
                                color = palette.textSecondary,
                                maxLines = 1,
                            )
                        }

                        if (already) {
                            Text(
                                "Pareado",
                                style = MdText.micro,
                                color = if (palette.isDark) Color(0xFF8FF0A4) else Color(0xFF1D7A4F),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF26A269).copy(alpha = 0.15f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        } else {
                            MdPill(
                                text = "Parear",
                                onClick = { pairWith(peer) },
                                enabled = !busy,
                            )
                        }
                    }

                    if (index < peers.lastIndex) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(palette.divider),
                        )
                    }
                }
            }
        }

        if (busy) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = MdPink,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text("Falando com o computador…", style = MdText.micro, color = palette.textSecondary)
            }
        }
    }
}
