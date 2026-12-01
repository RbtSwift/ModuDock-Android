package com.modudock.app.ui.sheets

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.modudock.app.data.TransferItem
import com.modudock.app.ui.components.MdCard
import com.modudock.app.ui.components.MdSheet
import com.modudock.app.ui.components.SheetHeader
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdPink
import com.modudock.app.ui.theme.MdText

/** Envio rápido: texto/link na sessão autenticada e arquivo pelo Módulo 1. */
@Composable
fun QuickSendSheet(
    deviceName: String,
    connected: Boolean,
    transfers: List<TransferItem>,
    onDismiss: () -> Unit,
    onSendText: (String) -> Boolean,
    onSendFiles: (List<Uri>) -> Unit,
) {
    val palette = LocalMdPalette.current

    var tab by rememberSaveable { mutableStateOf("text") }
    var text by rememberSaveable { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            onSendFiles(uris)
            onDismiss()
        }
    }

    MdSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = "Envio Rápido",
            subtitle = "Destino: $deviceName",
            onClose = onDismiss,
        )

        Spacer(Modifier.height(14.dp))

        if (!connected) {
            MdCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE66100)),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "$deviceName está desconectado.",
                        style = MdText.micro,
                        color = if (palette.isDark) Color(0xFFFFBE6F) else Color(0xFFB54B00),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (palette.isDark) Color(0xFF323232) else Color(0xFFEFEFEF))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("text" to "Texto / Link", "file" to "Arquivo Rápido").forEach { (id, label) ->
                val selected = tab == id
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) {
                                if (palette.isDark) Color(0xFF444444) else Color.White
                            } else {
                                Color.Transparent
                            },
                        )
                        .clickable { tab = id }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MdText.pill,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (tab == "text") {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
                placeholder = {
                    Text(
                        "Cole uma URL, comando de terminal ou nota rápida…",
                        style = MdText.caption,
                        color = palette.textMuted,
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MdPink,
                    unfocusedBorderColor = palette.outline,
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface,
                    cursorColor = MdPink,
                ),
            )

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    if (onSendText(text)) {
                        text = ""
                        onDismiss()
                    }
                },
                enabled = connected && text.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MdPink,
                    contentColor = Color.White,
                    disabledContainerColor = MdPink.copy(alpha = 0.4f),
                    disabledContentColor = Color.White.copy(alpha = 0.8f),
                ),
            ) {
                Text("Enviar para $deviceName", style = MdText.pill)
            }
        } else {
            MdCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                padding = 16.dp,
                onClick = { picker.launch(arrayOf("*/*")) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MdPink.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.UploadFile,
                            contentDescription = null,
                            tint = MdPink,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Escolher arquivos", style = MdText.cardTitle, color = palette.textPrimary)
                        Text(
                            "Vai direto para ~/Downloads/ModuDock no PC.",
                            style = MdText.micro,
                            color = palette.textSecondary,
                        )
                    }
                }
            }

            if (transfers.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Transferências",
                    style = MdText.micro,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )

                MdCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                    transfers.take(4).forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (item.done) Icons.Outlined.CheckCircle else Icons.Outlined.UploadFile,
                                contentDescription = null,
                                tint = if (item.done) Color(0xFF26A269) else MdPink,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.name,
                                    style = MdText.micro,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    item.failed ?: if (item.done) "Enviado" else "${item.progress}%",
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
                                        color = MdPink,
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
}
