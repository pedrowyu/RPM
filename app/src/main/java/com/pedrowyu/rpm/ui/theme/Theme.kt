package com.pedrowyu.rpm.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object RpmColors {
    val Bg = Color(0xFF0B0C10)
    val Surface = Color(0xFF14161D)
    val SurfaceHigh = Color(0xFF1C1F29)
    val Outline = Color(0xFF2A2E3B)
    val Text = Color(0xFFF2F3F7)
    val Muted = Color(0xFF9AA0B2)
    val Violet = Color(0xFF8B5CF6)
    val Blue = Color(0xFF3B82F6)
    val Cyan = Color(0xFF22D3EE)
    val Online = Color(0xFF23A55A)
    val Idle = Color(0xFFF0B232)
    val Danger = Color(0xFFF23F43)

    val Brand: Brush = Brush.linearGradient(listOf(Violet, Blue, Cyan))
}

private val scheme = darkColorScheme(
    primary = RpmColors.Violet,
    onPrimary = Color.White,
    secondary = RpmColors.Cyan,
    onSecondary = Color.Black,
    background = RpmColors.Bg,
    onBackground = RpmColors.Text,
    surface = RpmColors.Surface,
    onSurface = RpmColors.Text,
    surfaceVariant = RpmColors.SurfaceHigh,
    onSurfaceVariant = RpmColors.Muted,
    outline = RpmColors.Outline,
    error = RpmColors.Danger,
)

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun RpmTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
}
