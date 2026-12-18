package com.mijia.acmonitor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.mijia.acmonitor.data.crypto.ThemeMode

val LocalFluent2Colors = staticCompositionLocalOf { Fluent2LightColors }
val LocalFluent2Typography = staticCompositionLocalOf { Fluent2Typography() }
val LocalFluent2Shapes = staticCompositionLocalOf { Fluent2Shapes() }

object Fluent2Theme {
    val colors: Fluent2Colors
        @Composable
        @ReadOnlyComposable
        get() = LocalFluent2Colors.current

    val typography: Fluent2Typography
        @Composable
        @ReadOnlyComposable
        get() = LocalFluent2Typography.current

    val shapes: Fluent2Shapes
        @Composable
        @ReadOnlyComposable
        get() = LocalFluent2Shapes.current
}

@Composable
fun Fluent2Theme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val fluentColors = if (darkTheme) Fluent2DarkColors else Fluent2LightColors
    val fluentTypography = Fluent2Typography()
    val fluentShapes = Fluent2Shapes()

    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = fluentColors.brandPrimary,
            onPrimary = fluentColors.onBrand,
            primaryContainer = fluentColors.brandTint,
            onPrimaryContainer = fluentColors.brandPrimary,
            background = fluentColors.canvasBackground,
            onBackground = fluentColors.textPrimary,
            surface = fluentColors.cardSurface,
            onSurface = fluentColors.textPrimary,
            surfaceVariant = fluentColors.subtleSurface,
            onSurfaceVariant = fluentColors.textSecondary,
            outline = fluentColors.strokeDefault,
            error = fluentColors.dangerText,
        )
    } else {
        lightColorScheme(
            primary = fluentColors.brandPrimary,
            onPrimary = fluentColors.onBrand,
            primaryContainer = fluentColors.brandTint,
            onPrimaryContainer = fluentColors.brandPrimary,
            background = fluentColors.canvasBackground,
            onBackground = fluentColors.textPrimary,
            surface = fluentColors.cardSurface,
            onSurface = fluentColors.textPrimary,
            surfaceVariant = fluentColors.subtleSurface,
            onSurfaceVariant = fluentColors.textSecondary,
            outline = fluentColors.strokeDefault,
            error = fluentColors.dangerText,
        )
    }

    CompositionLocalProvider(
        LocalFluent2Colors provides fluentColors,
        LocalFluent2Typography provides fluentTypography,
        LocalFluent2Shapes provides fluentShapes,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content,
        )
    }
}
