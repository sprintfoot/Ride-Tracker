package com.ridehead.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RideheadColors = darkColorScheme(
    primary = Lime,
    secondary = ElectricBlue,
    error = Danger,
    background = BgDark,
    surface = PanelDark,
    onPrimary = Color(0xFF0A0D0F),
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    outline = LineDark
)

@Composable
fun RideheadTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RideheadColors,
        typography = RideheadTypography,
        content = content
    )
}
