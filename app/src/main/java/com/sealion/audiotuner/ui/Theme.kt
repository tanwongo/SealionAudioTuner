package com.sealion.audiotuner.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SealionColors {
    val BgDeep = Color(0xFF070C14)
    val SurfaceDark = Color(0xFF101927)
    val CardDark = Color(0xFF162234)
    val CardBorder = Color(0xFF23354F)
    val CyanPrimary = Color(0xFF00D1FF)
    val CyanSoft = Color(0xFF12364A)
    val EmeraldLossless = Color(0xFF34D399)
    val AmberAccent = Color(0xFFFFB020)
    val AmberSoft = Color(0xFF3B2B10)
    val RoseAlert = Color(0xFFF43F5E)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val SealionDarkScheme = darkColorScheme(
    primary = SealionColors.CyanPrimary,
    onPrimary = Color(0xFF03141E),
    secondary = SealionColors.EmeraldLossless,
    tertiary = SealionColors.AmberAccent,
    background = SealionColors.BgDeep,
    surface = SealionColors.SurfaceDark,
    surfaceVariant = SealionColors.CardDark,
    onBackground = SealionColors.TextPrimary,
    onSurface = SealionColors.TextPrimary,
    onSurfaceVariant = SealionColors.TextSecondary,
    outline = SealionColors.CardBorder
)

@Composable
fun SealionTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SealionDarkScheme,
        content = content
    )
}
