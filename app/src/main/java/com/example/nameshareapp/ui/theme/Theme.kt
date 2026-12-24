package com.example.nameshareapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalNameShareColors = staticCompositionLocalOf { DarkNameShareColors }

object NameShareTheme {
    val colors: NameShareColors
        @Composable
        @ReadOnlyComposable
        get() = LocalNameShareColors.current
}

private val DarkMaterialScheme = darkColorScheme(
    primary = DarkNameShareColors.accent,
    onPrimary = Color.Black,
    secondary = DarkNameShareColors.accent,
    tertiary = DarkNameShareColors.accent,
    background = DarkNameShareColors.bgSystem,
    onBackground = DarkNameShareColors.label,
    surface = DarkNameShareColors.cardSurface,
    onSurface = DarkNameShareColors.label,
    surfaceVariant = DarkNameShareColors.cardElevated,
    onSurfaceVariant = DarkNameShareColors.labelSecondary,
    error = DarkNameShareColors.appleRed,
    outline = DarkNameShareColors.separatorStrong,
    outlineVariant = DarkNameShareColors.separator,
    // Menus and the date picker take these; the defaults are tinted purple
    primaryContainer = DarkNameShareColors.accentFill,
    onPrimaryContainer = Color.White,
    secondaryContainer = DarkNameShareColors.surfaceL3,
    onSecondaryContainer = DarkNameShareColors.label,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = DarkNameShareColors.bgSystem,
    surfaceContainerLow = DarkNameShareColors.groupSurface,
    surfaceContainer = DarkNameShareColors.groupInSheet,
    surfaceContainerHigh = DarkNameShareColors.groupInSheet,
    surfaceContainerHighest = DarkNameShareColors.cardElevated
)

private val LightMaterialScheme = lightColorScheme(
    primary = LightNameShareColors.accentText,
    onPrimary = Color.White,
    secondary = LightNameShareColors.accent,
    tertiary = LightNameShareColors.accent,
    background = LightNameShareColors.bgSystem,
    onBackground = LightNameShareColors.label,
    surface = LightNameShareColors.cardSurface,
    onSurface = LightNameShareColors.label,
    surfaceVariant = LightNameShareColors.cardElevated,
    onSurfaceVariant = LightNameShareColors.labelSecondary,
    error = LightNameShareColors.appleRed,
    outline = LightNameShareColors.separatorStrong,
    outlineVariant = LightNameShareColors.separator,
    // Menus and the date picker take these; the defaults are tinted purple
    primaryContainer = LightNameShareColors.accentFill,
    onPrimaryContainer = Color.White,
    secondaryContainer = LightNameShareColors.surfaceL3,
    onSecondaryContainer = LightNameShareColors.label,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = LightNameShareColors.bgSystem,
    surfaceContainerLow = LightNameShareColors.groupSurface,
    surfaceContainer = LightNameShareColors.groupInSheet,
    surfaceContainerHigh = LightNameShareColors.groupInSheet,
    surfaceContainerHighest = LightNameShareColors.cardElevated
)

@Composable
fun NameShareAppTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkNameShareColors else LightNameShareColors
    val materialScheme = if (darkTheme) DarkMaterialScheme else LightMaterialScheme

    CompositionLocalProvider(LocalNameShareColors provides colors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = Typography,
            content = content
        )
    }
}
