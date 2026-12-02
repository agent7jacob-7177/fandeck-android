package com.code7.fandeck.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Neutral sports palette: pitch green, floodlight white and a warm amber accent. */
private val LightColorScheme =
    lightColorScheme(
        primary = Color(0xFF0B6B4B),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFB5F2D3),
        onPrimaryContainer = Color(0xFF002114),
        secondary = Color(0xFF4A6358),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFCCE8DA),
        onSecondaryContainer = Color(0xFF062016),
        tertiary = Color(0xFF8A5100),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDCBA),
        onTertiaryContainer = Color(0xFF2D1600),
        background = Color(0xFFF6FAF6),
        onBackground = Color(0xFF181D1A),
        surface = Color(0xFFF6FAF6),
        onSurface = Color(0xFF181D1A),
        surfaceVariant = Color(0xFFDCE5DD),
        onSurfaceVariant = Color(0xFF404943),
        outline = Color(0xFF707972),
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = Color(0xFF7ADAB1),
        onPrimary = Color(0xFF003826),
        primaryContainer = Color(0xFF005138),
        onPrimaryContainer = Color(0xFFB5F2D3),
        secondary = Color(0xFFB1CCBE),
        onSecondary = Color(0xFF1C352B),
        secondaryContainer = Color(0xFF334B41),
        onSecondaryContainer = Color(0xFFCCE8DA),
        tertiary = Color(0xFFFFB86A),
        onTertiary = Color(0xFF4A2800),
        tertiaryContainer = Color(0xFF693C00),
        onTertiaryContainer = Color(0xFFFFDCBA),
        background = Color(0xFF101411),
        onBackground = Color(0xFFE0E4DF),
        surface = Color(0xFF101411),
        onSurface = Color(0xFFE0E4DF),
        surfaceVariant = Color(0xFF404943),
        onSurfaceVariant = Color(0xFFC0C9C1),
        outline = Color(0xFF8A938B),
    )

@Composable
fun FanDeckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content,
    )
}
