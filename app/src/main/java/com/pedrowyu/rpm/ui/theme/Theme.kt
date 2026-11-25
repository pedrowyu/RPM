package com.pedrowyu.rpm.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Tema dourado sobre preto, com cara de vidro, puxado das cores da logo. */
object RpmColors {
    val Bg = Color(0xFF080607)          // preto quente
    val BgElev = Color(0xFF100D0F)      // base dos cards de vidro
    val Glass = Color(0x0DFFFFFF)       // véu de vidro (branco ~5%)
    val GlassStrong = Color(0x14FFFFFF)
    val Outline = Color(0x1AFFFFFF)     // borda sutil
    val Text = Color(0xFFF6EFE2)        // branco quente
    val Muted = Color(0xFF9B9384)       // cinza quente

    val Gold = Color(0xFFECC241)
    val GoldBright = Color(0xFFF8DE57)
    val GoldDeep = Color(0xFFC9972A)
    val Wine = Color(0xFF482325)        // vinho dos olhos da caveira
    val Ember = Color(0xFFFF7A1A)

    val Online = Color(0xFF23A55A)
    val Idle = Color(0xFFE8B923)
    val Danger = Color(0xFFF2555A)
    val OnGold = Color(0xFF120D06)      // texto sobre dourado

    // Dourado com brilho, para botões e destaques.
    val Brand: Brush = Brush.linearGradient(listOf(GoldBright, Gold, GoldDeep))

    // Realce de topo do vidro: linha clara que desce para o dourado e some.
    val GlassBorder: Brush = Brush.verticalGradient(
        listOf(Color(0x33FFFFFF), Color(0x14ECC241), Color(0x08FFFFFF))
    )
}

private val scheme = darkColorScheme(
    primary = RpmColors.Gold,
    onPrimary = RpmColors.OnGold,
    secondary = RpmColors.GoldBright,
    onSecondary = RpmColors.OnGold,
    background = RpmColors.Bg,
    onBackground = RpmColors.Text,
    surface = RpmColors.BgElev,
    onSurface = RpmColors.Text,
    surfaceVariant = RpmColors.GlassStrong,
    onSurfaceVariant = RpmColors.Muted,
    outline = RpmColors.Outline,
    error = RpmColors.Danger,
)

private val shapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun RpmTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
}
