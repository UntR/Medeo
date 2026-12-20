package com.untr.medeo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

private val DarkColorScheme = darkColorScheme(
    primary = TokyoNightPrimary,
    onPrimary = TokyoNightBackground,
    primaryContainer = TokyoNightPrimaryContainer,
    onPrimaryContainer = TokyoNightPrimary,
    secondary = TokyoNightSecondary,
    onSecondary = TokyoNightBackground,
    secondaryContainer = TokyoNightSecondaryContainer,
    onSecondaryContainer = ColorCompat.onTokyoSecondaryContainer,
    tertiary = TokyoNightTertiary,
    onTertiary = TokyoNightBackground,
    tertiaryContainer = ColorCompat.tokyoTertiaryContainer,
    onTertiaryContainer = ColorCompat.onTokyoTertiaryContainer,
    background = TokyoNightBackground,
    onBackground = TokyoNightText,
    surface = TokyoNightSurface,
    onSurface = TokyoNightText,
    surfaceVariant = TokyoNightSurfaceVariant,
    surfaceTint = TokyoNightPrimary,
    surfaceContainerLow = TokyoNightSurface,
    surfaceContainer = TokyoNightSurface,
    surfaceContainerHigh = TokyoNightSurfaceVariant,
    surfaceContainerHighest = TokyoNightSurfaceVariant,
    onSurfaceVariant = TokyoNightTextMuted,
    outline = TokyoNightOutline,
    outlineVariant = ColorCompat.tokyoOutlineVariant,
    error = TokyoNightTertiary,
    errorContainer = ColorCompat.tokyoErrorContainer,
    onErrorContainer = ColorCompat.onTokyoTertiaryContainer
)

private val LightColorScheme = lightColorScheme(
    primary = MedeoDayPrimary,
    onPrimary = MedeoDaySurface,
    primaryContainer = MedeoDayPrimarySoft,
    onPrimaryContainer = MedeoDayPrimaryDark,
    secondary = MedeoDaySecondary,
    onSecondary = MedeoDaySurface,
    secondaryContainer = MedeoDaySecondarySoft,
    onSecondaryContainer = ColorCompat.daySecondaryDark,
    tertiary = MedeoDayTertiary,
    onTertiary = MedeoDaySurface,
    tertiaryContainer = MedeoDayTertiarySoft,
    onTertiaryContainer = ColorCompat.dayTertiaryDark,
    background = MedeoDayBackground,
    onBackground = MedeoDayText,
    surface = MedeoDaySurface,
    onSurface = MedeoDayText,
    surfaceVariant = MedeoDaySurfaceVariant,
    surfaceTint = MedeoDayPrimary,
    surfaceContainerLow = MedeoDaySurface,
    surfaceContainer = MedeoDaySurface,
    surfaceContainerHigh = MedeoDaySurfaceVariant,
    surfaceContainerHighest = MedeoDaySurfaceVariant,
    onSurfaceVariant = MedeoDayTextMuted,
    outline = MedeoDayOutline,
    outlineVariant = MedeoDayOutline,
    error = ColorCompat.error,
    errorContainer = MedeoDayTertiarySoft,
    onErrorContainer = ColorCompat.dayTertiaryDark
)

private object ColorCompat {
    val daySecondaryDark = androidx.compose.ui.graphics.Color(0xFF252B72)
    val dayTertiaryDark = androidx.compose.ui.graphics.Color(0xFF5D1717)
    val onTokyoSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFE1EEFF)
    val tokyoTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF4A2636)
    val onTokyoTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFFFDCE5)
    val tokyoOutlineVariant = androidx.compose.ui.graphics.Color(0xFF2F3549)
    val tokyoErrorContainer = androidx.compose.ui.graphics.Color(0xFF4A2636)
    val error = androidx.compose.ui.graphics.Color(0xFFBA1A1A)
}

@Composable
fun MedeoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val controller = remember(darkTheme) {
        ThemeController(if (darkTheme) ColorSchemeMode.Dark else ColorSchemeMode.Light)
    }
    MaterialTheme(colorScheme = colorScheme, typography = Typography) {
        MiuixTheme(controller) {
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onBackground,
                MiuixContentColor provides colorScheme.onBackground,
                content = content
            )
        }
    }
}
