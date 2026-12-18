package com.mijia.acmonitor.desktop.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mijia.acmonitor.desktop.platform.ThemeMode
import com.mijia.acmonitor.desktop.platform.WindowsSessionStore

@Immutable
data class Fluent2Colors(
    val isDark: Boolean,
    val canvasBackground: Color,
    val sidebarSurface: Color,
    val cardSurface: Color,
    val subtleSurface: Color,
    val elevatedSurface: Color,
    val strokeDefault: Color,
    val strokeSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val brandPrimary: Color,
    val brandTint: Color,
    val onBrand: Color,
    val successText: Color,
    val successBackground: Color,
    val warningText: Color,
    val warningBackground: Color,
    val dangerText: Color,
    val dangerBackground: Color,
    val neutralBadgeText: Color,
    val neutralBadgeBackground: Color,
)

val Fluent2LightColors = Fluent2Colors(
    isDark = false,
    canvasBackground = Color(0xFFF5F5F5),
    sidebarSurface = Color(0xFFFAFAFA),
    cardSurface = Color(0xFFFFFFFF),
    subtleSurface = Color(0xFFFAFAFA),
    elevatedSurface = Color(0xFFFFFFFF),
    strokeDefault = Color(0xFFE0E0E0),
    strokeSubtle = Color(0xFFEDEDED),
    textPrimary = Color(0xFF242424),
    textSecondary = Color(0xFF616161),
    textTertiary = Color(0xFF8A8A8A),
    brandPrimary = Color(0xFF0F6CBD),
    brandTint = Color(0xFFEBF3FC),
    onBrand = Color(0xFFFFFFFF),
    successText = Color(0xFF107C10),
    successBackground = Color(0x1F107C10),
    warningText = Color(0xFFC57000),
    warningBackground = Color(0x1FC57000),
    dangerText = Color(0xFFC50F1F),
    dangerBackground = Color(0x1FC50F1F),
    neutralBadgeText = Color(0xFF424242),
    neutralBadgeBackground = Color(0xFFEDEDED),
)

val Fluent2DarkColors = Fluent2Colors(
    isDark = true,
    canvasBackground = Color(0xFF141414),
    sidebarSurface = Color(0xFF1C1C1C),
    cardSurface = Color(0xFF242424),
    subtleSurface = Color(0xFF2E2E2E),
    elevatedSurface = Color(0xFF2C2C2C),
    strokeDefault = Color(0xFF383838),
    strokeSubtle = Color(0xFF303030),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFADADAD),
    textTertiary = Color(0xFF787878),
    brandPrimary = Color(0xFF479EF5),
    brandTint = Color(0xFF132B45),
    onBrand = Color(0xFF0A1929),
    successText = Color(0xFF54B054),
    successBackground = Color(0x2954B054),
    warningText = Color(0xFFF7B543),
    warningBackground = Color(0x29F7B543),
    dangerText = Color(0xFFEE5C67),
    dangerBackground = Color(0x29EE5C67),
    neutralBadgeText = Color(0xFFD6D6D6),
    neutralBadgeBackground = Color(0xFF333333),
)

@Immutable
data class Fluent2Shapes(
    val card: RoundedCornerShape = RoundedCornerShape(12.dp),
    val control: RoundedCornerShape = RoundedCornerShape(8.dp),
    val pill: RoundedCornerShape = RoundedCornerShape(50),
)

@Immutable
data class Fluent2Typography(
    val titleLarge: TextStyle = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    val titleMedium: TextStyle = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    val sectionHeader: TextStyle = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    val bodyStrong: TextStyle = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    val body: TextStyle = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    val caption: TextStyle = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
    ),
    val displayNumeric: TextStyle = TextStyle(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
    ),
    val metricLarge: TextStyle = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    val metricMedium: TextStyle = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    val monoBadge: TextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
    val timestamp: TextStyle = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
)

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
    val systemDark = remember { WindowsSessionStore.detectWindowsDarkTheme() }
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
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
