package com.nfcrts.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Paleta sobria solicitada: texto blanco sobre tonos de gris oscuro,
 * con botón verde ("Siguiente") y botones grises para funciones extra.
 */
object NfcrtsColors {
    val TopBar = Color(0xFF121212)
    val Background = Color(0xFF181818)
    val Surface = Color(0xFF222222)
    val SurfaceElevated = Color(0xFF2D2D2D)
    val CellBackground = Color(0xFF1B1B1B)
    val OverlayBackground = Color(0xEE1F1F1F)
    val BorderMuted = Color(0xFF474747)
    val BorderActive = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFBDBDBD)
    val TextMuted = Color(0xFF7A7A7A)
    val GreenButton = Color(0xFF2E7D32)
    val GrayButton = Color(0xFF424242)
    val HotAlertRed = Color(0xFFE53935)
}

private val NfcrtsDarkColorScheme = darkColorScheme(
    primary = NfcrtsColors.TextPrimary,
    onPrimary = NfcrtsColors.Background,
    secondary = NfcrtsColors.GrayButton,
    onSecondary = NfcrtsColors.TextPrimary,
    background = NfcrtsColors.Background,
    onBackground = NfcrtsColors.TextPrimary,
    surface = NfcrtsColors.Surface,
    onSurface = NfcrtsColors.TextPrimary,
    surfaceVariant = NfcrtsColors.SurfaceElevated,
    onSurfaceVariant = NfcrtsColors.TextSecondary,
    outline = NfcrtsColors.BorderMuted
)

@Composable
fun NfcrtsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NfcrtsDarkColorScheme,
        content = content
    )
}
