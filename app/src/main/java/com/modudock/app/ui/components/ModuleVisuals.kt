package com.modudock.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.modudock.app.data.ModuleId
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdText

fun moduleIcon(id: ModuleId): ImageVector = when (id) {
    ModuleId.FILES -> Icons.Outlined.FolderOpen
    ModuleId.CLIPBOARD -> Icons.Outlined.ContentPaste
    ModuleId.NOTIFICATIONS -> Icons.Outlined.NotificationsNone
    ModuleId.MEDIA -> Icons.Outlined.MusicNote
    ModuleId.WEBSHARE -> Icons.Outlined.QrCode2
    ModuleId.CALLS -> Icons.Outlined.PhoneInTalk
    ModuleId.STORAGE -> Icons.Outlined.Storage
    ModuleId.MIRROR -> Icons.Outlined.Monitor
}

/** Card tintado da grade modular (2 colunas, 106 dp). */
@Composable
fun ModuleCard(
    module: ModuleId,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMdPalette.current
    val accent = accentColor(module.accent)
    val textColor = accentColor(if (palette.isDark) module.accentTextDark else module.accentTextLight)
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .height(106.dp)
            .clip(shape)
            .background(accent.copy(alpha = if (palette.isDark) 0.15f else 0.08f))
            .border(1.dp, accent.copy(alpha = if (palette.isDark) 0.25f else 0.22f), shape)
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = moduleIcon(module),
            contentDescription = null,
            tint = textColor.copy(alpha = if (palette.isDark) 0.22f else 0.2f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 10.dp, y = 8.dp)
                .size(64.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
        ) {
            Text(
                text = module.title,
                style = MdText.cardTitle,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MdText.micro,
                color = palette.textSecondary.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
