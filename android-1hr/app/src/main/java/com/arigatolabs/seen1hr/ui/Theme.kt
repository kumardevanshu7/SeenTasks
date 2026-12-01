package com.arigatolabs.seen1hr.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SeenColors {
    val Canvas = Color(0xFFFAF9F5)
    val SurfaceSoft = Color(0xFFF5F0E8)
    val SurfaceCard = Color(0xFFEFE9DE)
    val SurfaceStrong = Color(0xFFE8E0D2)
    val SurfaceDark = Color(0xFF181715)
    val Primary = Color(0xFFCC785C)
    val PrimaryActive = Color(0xFFA9583E)
    val Ink = Color(0xFF141413)
    val Body = Color(0xFF3D3D3A)
    val Muted = Color(0xFF6C6A64)
    val Hairline = Color(0xFFE6DFD8)
    val Success = Color(0xFF5DB872)
    val SuccessBg = Color(0xFFEFFAF2)
    val SuccessText = Color(0xFF166534)
    val Error = Color(0xFFC64545)
    val ErrorBg = Color(0xFFFDF2F2)
    val Amber = Color(0xFFE8A55A)
}

private val LightScheme = lightColorScheme(
    primary = SeenColors.Primary,
    onPrimary = Color.White,
    primaryContainer = SeenColors.SurfaceCard,
    onPrimaryContainer = SeenColors.Ink,
    secondary = SeenColors.SurfaceDark,
    onSecondary = SeenColors.Canvas,
    background = SeenColors.Canvas,
    onBackground = SeenColors.Ink,
    surface = SeenColors.SurfaceSoft,
    onSurface = SeenColors.Ink,
    surfaceVariant = SeenColors.SurfaceCard,
    onSurfaceVariant = SeenColors.Muted,
    outline = SeenColors.Hairline,
    error = SeenColors.Error,
)

@Composable
fun Seen1HrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightScheme,
        content = content,
    )
}
