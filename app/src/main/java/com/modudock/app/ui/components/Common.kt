package com.modudock.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.modudock.app.R
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdPink
import com.modudock.app.ui.theme.MdText

/** Switch do Adwaita, com o rosa do ModuDock no estado ligado. */
@Composable
fun AdwSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMdPalette.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = MdPink,
            checkedBorderColor = Color.Transparent,
            checkedIconColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = palette.switchOff,
            uncheckedBorderColor = Color.Transparent,
            uncheckedIconColor = Color.Transparent,
        ),
    )
}

/** Card padrão (superfície + borda de 1 dp), como os `AdwPreferencesGroup`. */
@Composable
fun MdCard(
    modifier: Modifier = Modifier,
    color: Color = LocalMdPalette.current.surface,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    padding: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalMdPalette.current
    Column(
        modifier = modifier
            .clip(shape)
            .background(color)
            .border(BorderStroke(1.dp, palette.outline), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun ModuDockLogo(size: Dp = 32.dp) {
    androidx.compose.foundation.Image(
        painter = painterResource(R.drawable.ic_modudock_logo),
        contentDescription = "ModuDock",
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f)),
    )
}

/** Pílula cheia (ação principal). */
@Composable
fun MdPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MdPink,
    textColor: Color = Color.White,
    style: TextStyle = MdText.pill,
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(if (enabled) color else color.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = style, color = textColor, maxLines = 1)
    }
}

/** Pílula com contorno (ação secundária, como "Enviar Agora"). */
@Composable
fun MdOutlinePill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MdPink,
    textColor: Color = LocalMdPalette.current.textPrimary,
    style: TextStyle = MdText.pill,
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .border(BorderStroke(1.dp, color), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = style, color = textColor, maxLines = 1)
    }
}

fun accentColor(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

/** Cabeçalho dos bottom sheets: título, subtítulo e o X de fechar. */
@Composable
fun SheetHeader(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalMdPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MdText.sheetTitle, color = palette.textPrimary)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MdText.caption,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailing != null) {
            trailing()
            Spacer(Modifier.width(6.dp))
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(palette.surfaceVariant),
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Fechar",
                tint = palette.textPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Quantos pixels de puxada para baixo fecham a folha. */
private const val DISMISS_PULL_PX = 90f

/** Bottom sheet arrastável, com o visual do protótipo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MdSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalMdPalette.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()

    // Arrastar para baixo em qualquer ponto da folha fecha na hora: o gesto
    // só conta quando o conteúdo já está no topo (senão é rolagem normal).
    val pulled = remember { mutableFloatStateOf(0f) }
    val pullToDismiss = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            when {
                available.y > 0f && consumed.y == 0f -> {
                    pulled.floatValue += available.y
                    if (pulled.floatValue >= DISMISS_PULL_PX) {
                        pulled.floatValue = 0f
                        onDismiss()
                    }
                }

                available.y < 0f -> pulled.floatValue = 0f
            }

            return Offset.Zero
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = palette.sheet,
        contentColor = palette.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.45f),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(if (palette.isDark) Color(0xFF4B4B4B) else Color(0xFFCBD5E1)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(pullToDismiss)
                .verticalScroll(scroll)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            content = content,
        )
    }
}

/** Linha de status/título em miniatura dentro dos sheets. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MdText.micro,
        color = LocalMdPalette.current.textSecondary,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

/** Ícone redondo com fundo tonal, usado nas listas. */
@Composable
fun RoundIcon(
    painter: Painter? = null,
    icon: (@Composable () -> Unit)? = null,
    background: Color,
    tint: Color,
    size: Dp = 36.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) icon() else if (painter != null) {
            Icon(painter, contentDescription = null, tint = tint, modifier = Modifier.size(size / 2.4f))
        }
    }
}

@Composable
fun MdToast(text: String) {
    val palette = LocalMdPalette.current
    Surface(
        color = palette.toastBackground,
        shape = CircleShape,
        shadowElevation = 8.dp,
    ) {
        Text(
            text = text,
            style = MdText.micro,
            color = palette.toastText,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}
