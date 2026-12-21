package com.example.chirp.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalChirpPalette = staticCompositionLocalOf { LightChirpPalette }

object ChirpTheme {
    val palette: ChirpPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalChirpPalette.current
}

private val LightColorScheme = lightColorScheme(
    primary = LightChirpPalette.accent,
    onPrimary = Color.White,
    primaryContainer = LightChirpPalette.alt,
    onPrimaryContainer = LightChirpPalette.text,
    secondary = LightChirpPalette.coral,
    onSecondary = Color.White,
    secondaryContainer = LightChirpPalette.alt,
    onSecondaryContainer = LightChirpPalette.text,
    background = LightChirpPalette.bg,
    onBackground = LightChirpPalette.text,
    surface = LightChirpPalette.card,
    onSurface = LightChirpPalette.text,
    surfaceVariant = LightChirpPalette.alt,
    onSurfaceVariant = LightChirpPalette.muted,
    outline = LightChirpPalette.line,
    error = LightChirpPalette.bad,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkChirpPalette.accent,
    onPrimary = Color.White,
    primaryContainer = DarkChirpPalette.alt,
    onPrimaryContainer = DarkChirpPalette.text,
    secondary = DarkChirpPalette.coral,
    onSecondary = Color.White,
    secondaryContainer = DarkChirpPalette.alt,
    onSecondaryContainer = DarkChirpPalette.text,
    background = DarkChirpPalette.bg,
    onBackground = DarkChirpPalette.text,
    surface = DarkChirpPalette.card,
    onSurface = DarkChirpPalette.text,
    surfaceVariant = DarkChirpPalette.alt,
    onSurfaceVariant = DarkChirpPalette.muted,
    outline = DarkChirpPalette.line,
    error = DarkChirpPalette.bad,
    onError = Color.White
)

@Composable
fun ChirpTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkChirpPalette else LightChirpPalette
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalChirpPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
