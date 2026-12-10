package com.nofluffgym.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

val WearMint = Color(0xFF6EE7B7)
val WearOnMint = Color(0xFF063827)
val WearMintContainer = Color(0xFF134E3A)
val WearOnMintContainer = Color(0xFFA7F3D0)
val WearSky = Color(0xFF93C5FD)
val WearSurface = Color(0xFF161A22)
val WearSurfaceHigh = Color(0xFF232936)
val WearDanger = Color(0xFFEF4444)
val WearDangerContainer = Color(0xFF3F161B)
val WearDangerText = Color(0xFFFCA5A5)
val WearMuted = Color(0xFF94A3B8)

private val WearDarkColors = Colors(
    primary = WearMint,
    primaryVariant = WearMintContainer,
    secondary = WearSky,
    secondaryVariant = WearSurfaceHigh,
    background = Color.Black,
    surface = WearSurface,
    error = WearDanger,
    onPrimary = WearOnMint,
    onSecondary = Color(0xFF0B2545),
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = WearMuted,
    onError = Color.White
)

@Composable
fun NoFluffWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = WearDarkColors,
        content = content
    )
}
