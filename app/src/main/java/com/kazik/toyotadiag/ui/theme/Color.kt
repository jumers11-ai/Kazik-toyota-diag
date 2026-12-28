package com.kazik.toyotadiag.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand
val ToyotaRed = Color(0xFFEB0A1E)
val ToyotaRedDark = Color(0xFFB00815)
val ToyotaRedBright = Color(0xFFFF2A3C)

// Backgrounds — layered for depth (base → surface → elevated → border)
val JetBlack = Color(0xFF07080A)
val SurfaceDark = Color(0xFF121418)
val SurfaceElevated = Color(0xFF1C1F25)
val SurfaceHigh = Color(0xFF262A31)
val CardBorder = Color(0xFF2C313A)

// Accents
val AccentCyan = Color(0xFF17E0C4)
val AccentBlue = Color(0xFF3B9BFF)
val AccentAmber = Color(0xFFFFB020)
val AccentViolet = Color(0xFF9B7BFF)

// Text
val TextPrimary = Color(0xFFF4F6F8)
val TextSecondary = Color(0xFF99A2AD)
val TextTertiary = Color(0xFF636B76)

// Status
val StatusOk = Color(0xFF2BD576)
val StatusWarn = Color(0xFFFFB020)
val StatusError = Color(0xFFFF4D5E)

// Gradients
val HeroGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF1A0608), ToyotaRedDark, Color(0xFF1A0608)),
)
val RedGradient = Brush.horizontalGradient(colors = listOf(ToyotaRed, ToyotaRedBright))
val SurfaceGradient = Brush.verticalGradient(colors = listOf(SurfaceElevated, SurfaceDark))
