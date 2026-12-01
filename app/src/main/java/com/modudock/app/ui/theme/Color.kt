package com.modudock.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/* Cores de destaque do ModuDock (as mesmas do protótipo). */
val MdPink = Color(0xFFFF6EA0)
val MdPinkDeep = Color(0xFFD93870)
val MdPinkSoft = Color(0xFFFFF0F5)
val MdIndigo = Color(0xFF6366F1)
val MdCrimson = Color(0xFFC01C28)
val MdGreen = Color(0xFF26A269)
val MdGreenLight = Color(0xFF57E389)
val MdOrange = Color(0xFFE66100)
val MdTeal = Color(0xFF0891B2)
val MdBlue = Color(0xFF2E6B9E)
val MdPurple = Color(0xFF813D9C)

/** Paleta estendida — o Material 3 sozinho não cobre as nuances do protótipo. */
data class MdPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val sheet: Color,
    val navBar: Color,
    val outline: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val iconSurface: Color,
    val switchOff: Color,
    val toastBackground: Color,
    val toastText: Color,
    val headerTop: Color,
    val headerMid: Color,
)

val LightPalette = MdPalette(
    isDark = false,
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF4F6F9),
    sheet = Color(0xFFFAFAFA),
    navBar = Color(0xFFFFFFFF),
    outline = Color(0xFFE2E8F0),
    divider = Color(0xFFF1F5F9),
    textPrimary = Color(0xFF1E1E1E),
    textSecondary = Color(0xFF64748B),
    textMuted = Color(0xFF94A3B8),
    iconSurface = Color(0xFFF1F5F9),
    switchOff = Color(0xFFD5D8DC),
    toastBackground = Color(0xEB1E1E1E),
    toastText = Color(0xFFFFFFFF),
    headerTop = Color(0xFFFCECF2),
    headerMid = Color(0x99FFF6F9),
)

val DarkPalette = MdPalette(
    isDark = true,
    background = Color(0xFF1E1E1E),
    surface = Color(0xFF2A2A2A),
    surfaceVariant = Color(0xFF303030),
    sheet = Color(0xFF262626),
    navBar = Color(0xFF252525),
    outline = Color(0xFF3A3A3A),
    divider = Color(0xFF363636),
    textPrimary = Color(0xFFF3F4F6),
    textSecondary = Color(0xFF9CA3AF),
    textMuted = Color(0xFF6B7280),
    iconSurface = Color(0xFF383838),
    switchOff = Color(0xFF484848),
    toastBackground = Color(0xF2F3F4F6),
    toastText = Color(0xFF1E1E1E),
    headerTop = Color(0x8C36222B),
    headerMid = Color(0x331E1E1E),
)

val LocalMdPalette = staticCompositionLocalOf { LightPalette }
