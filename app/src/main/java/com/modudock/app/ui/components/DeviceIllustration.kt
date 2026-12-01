package com.modudock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.modudock.app.ui.theme.LocalMdPalette
import com.modudock.app.ui.theme.MdGreenLight
import com.modudock.app.ui.theme.MdPink

/**
 * Ilustração vetorial do computador selecionado — a mesma composição do
 * protótipo (monitor com o desktop GNOME, notebook Fedora ou tablet).
 */
@Composable
fun DeviceIllustration(
    type: String,
    connected: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMdPalette.current

    Canvas(
        modifier = modifier
            .size(width = 204.dp, height = 128.dp)
            .graphicsLayer { alpha = if (connected) 1f else 0.5f },
    ) {
        // O desenho usa uma grade de 240 x 150, escalada para o canvas.
        val factor = size.width / 240f
        scale(factor, pivot = Offset.Zero) {
            when (type) {
                "laptop" -> drawLaptop(palette.isDark)
                "tablet" -> drawTablet(palette.isDark)
                else -> drawDesktop(palette.isDark)
            }
        }
    }
}

private fun DrawScope.drawDesktop(dark: Boolean) {
    val body = if (dark) Color(0xFF141414) else Color(0xFF1E242B)
    val stand = if (dark) Color(0xFF3D3D3D) else Color(0xFF94A3B8)
    val base = if (dark) Color(0xFF474747) else Color(0xFFCBD5E1)
    val window = if (dark) Color(0xFF2B2B2B).copy(alpha = 0.95f) else Color.White.copy(alpha = 0.95f)
    val titleBar = if (dark) Color(0xFF363636) else Color(0xFFF1F5F9)
    val line = if (dark) Color(0xFF525252) else Color(0xFFCBD5E1)
    val lineSoft = if (dark) Color(0xFF444444) else Color(0xFFE2E8F0)

    roundRect(base, 88f, 135f, 64f, 7f, 3.5f)
    roundRect(stand, 111f, 117f, 18f, 19f, 2f)
    roundRect(body, 32f, 10f, 176f, 110f, 12f)
    roundRect(
        brush = Brush.linearGradient(
            listOf(MdPink, Color(0xFFC84675), Color(0xFF5C1F38)),
            start = Offset(38f, 16f),
            end = Offset(202f, 114f),
        ),
        x = 38f, y = 16f, w = 164f, h = 98f, r = 8f,
    )

    // Barra do GNOME
    roundRect(Color(0xFF0F172A).copy(alpha = 0.65f), 38f, 16f, 164f, 11f, 3f)
    roundRect(Color.White.copy(alpha = 0.9f), 44f, 20f, 12f, 3f, 1.5f)
    roundRect(Color.White.copy(alpha = 0.85f), 110f, 20f, 20f, 3f, 1.5f)
    circle(MdGreenLight, 192f, 21.5f, 1.8f)

    // Janela Adwaita
    roundRect(window, 56f, 35f, 128f, 60f, 7f)
    roundRect(titleBar, 56f, 35f, 128f, 12f, 7f)
    circle(Color(0xFF94A3B8), 175f, 41f, 2.2f)

    roundRect(MdPink.copy(alpha = 0.18f), 66f, 54f, 38f, 32f, 5f)
    val triangle = Path().apply {
        moveTo(85f, 61f)
        lineTo(92f, 77f)
        lineTo(78f, 77f)
        close()
    }
    drawPath(triangle, MdPink)

    roundRect(line, 112f, 56f, 60f, 5f, 2.5f)
    roundRect(lineSoft, 112f, 66f, 46f, 4f, 2f)
    roundRect(MdPink, 112f, 76f, 32f, 8f, 4f)

    // Dock
    roundRect(Color(0xFF0F172A).copy(alpha = 0.55f), 86f, 101f, 68f, 9f, 4.5f)
    val dots = listOf(MdPink, MdGreenLight, Color(0xFFFFBE6F), Color(0xFFF66151), Color(0xFFDC8ADD), Color.White)
    dots.forEachIndexed { index, color ->
        circle(color.copy(alpha = if (index == dots.lastIndex) 0.8f else 1f), 96f + index * 10f, 105.5f, 2.5f)
    }
}

private fun DrawScope.drawLaptop(dark: Boolean) {
    val lid = if (dark) Color(0xFF121212) else Color(0xFF1E1E1E)
    val deck = if (dark) Color(0xFF242424) else Color(0xFF33363B)
    val trackpad = if (dark) Color(0xFF333333) else Color(0xFF4B5058)
    val window = if (dark) Color(0xFF2B2B2B).copy(alpha = 0.95f) else Color.White.copy(alpha = 0.9f)

    roundRect(lid, 44f, 16f, 152f, 96f, 10f)
    roundRect(
        brush = Brush.linearGradient(
            listOf(Color(0xFF3C6EB4), Color(0xFF294172)),
            start = Offset(50f, 22f),
            end = Offset(190f, 106f),
        ),
        x = 50f, y = 22f, w = 140f, h = 84f, r = 6f,
    )

    roundRect(Color(0xFF0F172A).copy(alpha = 0.55f), 50f, 22f, 140f, 9f, 2f)
    roundRect(Color.White.copy(alpha = 0.85f), 111f, 25f, 18f, 3f, 1.5f)
    roundRect(window, 64f, 39f, 52f, 52f, 7f)
    roundRect(window.copy(alpha = 0.88f), 124f, 39f, 52f, 24f, 6f)
    roundRect(window.copy(alpha = 0.88f), 124f, 67f, 52f, 24f, 6f)
    circle(Color(0xFF51A2DA).copy(alpha = 0.25f), 90f, 60f, 10f)

    val base = Path().apply {
        moveTo(22f, 114f)
        lineTo(218f, 114f)
        lineTo(226f, 127f)
        quadraticBezierTo(227f, 132f, 222.5f, 132f)
        lineTo(17.5f, 132f)
        quadraticBezierTo(13f, 132f, 14f, 127f)
        close()
    }
    drawPath(base, deck)
    circle(Color(0xFFE01B24), 120f, 119f, 2.2f)
    roundRect(trackpad, 98f, 123f, 44f, 6f, 2f)
}

private fun DrawScope.drawTablet(dark: Boolean) {
    val frame = if (dark) Color(0xFF141414) else Color(0xFF252A30)

    roundRect(frame, 42f, 16f, 156f, 116f, 16f)
    roundRect(
        brush = Brush.linearGradient(
            listOf(MdPink, Color(0xFFA63462)),
            start = Offset(49f, 23f),
            end = Offset(191f, 125f),
        ),
        x = 49f, y = 23f, w = 142f, h = 102f, r = 11f,
    )
    circle(Color(0xFF64748B), 120f, 19.5f, 1.5f)

    roundRect(Color.White.copy(alpha = 0.92f), 60f, 36f, 56f, 44f, 8f)
    roundRect(Color.White.copy(alpha = 0.82f), 124f, 36f, 56f, 44f, 8f)
    roundRect(Color.White.copy(alpha = 0.78f), 60f, 88f, 120f, 24f, 7f)
    circle(Color(0xFF26A269).copy(alpha = 0.25f), 75f, 52f, 7f)
    circle(MdPink.copy(alpha = 0.3f), 139f, 52f, 7f)
    roundRect(Color.White.copy(alpha = 0.65f), 96f, 119f, 48f, 2.5f, 1.25f)
}

private fun DrawScope.roundRect(
    color: Color,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    radius: Float,
) {
    drawRoundRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(radius, radius),
    )
}

private fun DrawScope.roundRect(
    brush: Brush,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    r: Float,
) {
    drawRoundRect(
        brush = brush,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(r, r),
    )
}

private fun DrawScope.circle(color: Color, x: Float, y: Float, radius: Float) {
    drawCircle(color = color, radius = radius, center = Offset(x, y))
}
