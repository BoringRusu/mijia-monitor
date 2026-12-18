package com.mijia.acmonitor.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class Fluent2Colors(
    val isDark: Boolean,
    val canvasBackground: Color,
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
    cardSurface = Color(0xFF242424),
    subtleSurface = Color(0xFF2E2E2E),
    elevatedSurface = Color(0xFF292929),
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
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    val sectionHeader: TextStyle = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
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
        fontSize = 36.sp,
        lineHeight = 42.sp,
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
        fontSize = 16.sp,
        lineHeight = 22.sp,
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
