package com.kazik.toyotadiag.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColors = darkColorScheme(
    primary = ToyotaRed,
    onPrimary = TextPrimary,
    primaryContainer = ToyotaRedDark,
    secondary = AccentCyan,
    onSecondary = JetBlack,
    tertiary = AccentAmber,
    background = JetBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = StatusError,
)

@Composable
fun KazikToyotaDiagTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        val window = (view.context as? android.app.Activity)?.window
        window?.let {
            WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = false
            it.statusBarColor = JetBlack.toArgb()
            it.navigationBarColor = JetBlack.toArgb()
        }
    }
    MaterialTheme(
        colorScheme = DarkColors,
        typography = ToyotaTypography,
        content = content
    )
}
