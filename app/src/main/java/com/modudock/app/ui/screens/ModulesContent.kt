package com.modudock.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.modudock.app.data.ModuleId
import com.modudock.app.ui.components.AdwSwitch
import com.modudock.app.ui.components.MdCard
import com.modudock.app.ui.components.moduleIcon
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdPink
import com.modudock.app.ui.theme.MdPinkDeep
import com.modudock.app.ui.theme.MdText

@Composable
fun ModulesContent(
    enabled: Map<String, Boolean>,
    theme: String,
    onTheme: (String) -> Unit,
    onToggle: (ModuleId, Boolean) -> Unit,
    onReset: () -> Unit,
) {
    val palette = LocalMdPalette.current
    val activeCount = ModuleId.entries.count { enabled[it.key] == true }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(modifier = Modifier.padding(top = 4.dp)) {
            Text("Módulos e Sistema", style = MdText.screenTitle, color = palette.textPrimary)
            Text(
                "$activeCount de ${ModuleId.entries.size} módulos ativos na tela inicial",
                style = MdText.caption,
                color = palette.textSecondary,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Aparência")

            MdCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemeOption("system", "Sistema", theme == "system", onTheme, Modifier.weight(1f))
                    ThemeOption("light", "Claro", theme == "light", onTheme, Modifier.weight(1f))
                    ThemeOption("dark", "Escuro", theme == "dark", onTheme, Modifier.weight(1f))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionTitle("Módulos Disponíveis")

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onReset)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = if (palette.isDark) Color(0xFFFF8BB3) else MdPinkDeep,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Redefinir padrão",
                        style = MdText.micro,
                        color = if (palette.isDark) Color(0xFFFF8BB3) else MdPinkDeep,
                    )
                }
            }

            MdCard(modifier = Modifier.fillMaxWidth()) {
                ModuleId.entries.forEachIndexed { index, module ->
                    val isOn = enabled[module.key] == true

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(module, !isOn) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(android.graphics.Color.parseColor(module.accent))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                moduleIcon(module),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp),
                            )
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                module.title,
                                style = MdText.cardTitle,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                module.description,
                                style = MdText.micro,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.width(10.dp))

                        AdwSwitch(checked = isOn, onCheckedChange = { onToggle(module, it) })
                    }

                    if (index < ModuleId.entries.lastIndex) {
                        HorizontalDivider(color = palette.divider, modifier = Modifier.padding(start = 64.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MdText.micro,
        color = LocalMdPalette.current.textSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun ThemeOption(
    id: String,
    label: String,
    selected: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMdPalette.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MdPink else palette.outline),
                    RoundedCornerShape(12.dp),
                )
                .clickable { onSelect(id) },
        ) {
            when (id) {
                "system" -> Row(Modifier.fillMaxSize()) {
                    MiniPreview(light = true, modifier = Modifier.weight(1f))
                    MiniPreview(light = false, modifier = Modifier.weight(1f))
                }
                "light" -> MiniPreview(light = true, modifier = Modifier.fillMaxSize())
                else -> MiniPreview(light = false, modifier = Modifier.fillMaxSize())
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(MdPink),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
        }

        Text(
            text = label,
            style = MdText.micro,
            color = if (selected) {
                if (palette.isDark) Color(0xFFFF8BB3) else MdPinkDeep
            } else {
                palette.textSecondary
            },
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun MiniPreview(light: Boolean, modifier: Modifier = Modifier) {
    val background = if (light) Color(0xFFF5F7FA) else Color(0xFF1E1E1E)
    val card = if (light) Color.White else Color(0xFF2C2C2C)
    val border = if (light) Color(0xFFE2E8F0) else Color(0xFF333333)
    val accent = if (light) MdPink.copy(alpha = 0.25f) else MdPink.copy(alpha = 0.35f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .padding(6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.75f)
                .height(5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(card)
                .border(1.dp, border, RoundedCornerShape(2.dp)),
        )
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(card)
                    .border(1.dp, border, RoundedCornerShape(3.dp)),
            )
            Box(
                Modifier
                    .fillMaxWidth(0.65f)
                    .height(9.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent),
            )
        }
    }
}
