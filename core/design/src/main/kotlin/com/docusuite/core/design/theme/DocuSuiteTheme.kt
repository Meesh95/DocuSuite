package com.docusuite.core.design.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.docusuite.domain.model.ThemeMode

object DocuColors {
    val PrimaryLight = Color(0xFFD96410)
    val OnPrimaryLight = Color(0xFFFFFFFF)
    val PrimaryContainerLight = Color(0xFFFFEDD5)
    val OnPrimaryContainerLight = Color(0xFF7C2D12)

    val SecondaryLight = Color(0xFF0F766E)
    val OnSecondaryLight = Color(0xFFFFFFFF)
    val SecondaryContainerLight = Color(0xFFCCFBF1)
    val OnSecondaryContainerLight = Color(0xFF042F2E)

    val TertiaryLight = Color(0xFF475569)
    val BackgroundLight = Color(0xFFF8FAFC)
    val SurfaceLight = Color(0xFFFFFFFF)
    val SurfaceVariantLight = Color(0xFFF1F5F9)
    val OnSurfaceLight = Color(0xFF0F172A)
    val OnSurfaceVariantLight = Color(0xFF475569)
    val OutlineLight = Color(0xFFCBD5E1)
    val ErrorLight = Color(0xFFDC2626)
    val SuccessLight = Color(0xFF15803D)
    val WarningLight = Color(0xFFB45309)

    val PrimaryDark = Color(0xFFFB923C)
    val OnPrimaryDark = Color(0xFF431407)
    val PrimaryContainerDark = Color(0xFF7C2D12)
    val OnPrimaryContainerDark = Color(0xFFFFEDD5)

    val SecondaryDark = Color(0xFF5EEAD4)
    val OnSecondaryDark = Color(0xFF042F2E)
    val SecondaryContainerDark = Color(0xFF115E59)
    val OnSecondaryContainerDark = Color(0xFFCCFBF1)

    val BackgroundDark = Color(0xFF0B1120)
    val SurfaceDark = Color(0xFF111827)
    val SurfaceVariantDark = Color(0xFF1E293B)
    val OnSurfaceDark = Color(0xFFF1F5F9)
    val OnSurfaceVariantDark = Color(0xFF94A3B8)
    val OutlineDark = Color(0xFF334155)
    val ErrorDark = Color(0xFFF87171)
}

object DocuSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val minTouchTarget = 48.dp
}

private val LightColors = lightColorScheme(
    primary = DocuColors.PrimaryLight,
    onPrimary = DocuColors.OnPrimaryLight,
    primaryContainer = DocuColors.PrimaryContainerLight,
    onPrimaryContainer = DocuColors.OnPrimaryContainerLight,
    secondary = DocuColors.SecondaryLight,
    onSecondary = DocuColors.OnSecondaryLight,
    secondaryContainer = DocuColors.SecondaryContainerLight,
    onSecondaryContainer = DocuColors.OnSecondaryContainerLight,
    tertiary = DocuColors.TertiaryLight,
    background = DocuColors.BackgroundLight,
    onBackground = DocuColors.OnSurfaceLight,
    surface = DocuColors.SurfaceLight,
    onSurface = DocuColors.OnSurfaceLight,
    surfaceVariant = DocuColors.SurfaceVariantLight,
    onSurfaceVariant = DocuColors.OnSurfaceVariantLight,
    outline = DocuColors.OutlineLight,
    error = DocuColors.ErrorLight
)

private val DarkColors = darkColorScheme(
    primary = DocuColors.PrimaryDark,
    onPrimary = DocuColors.OnPrimaryDark,
    primaryContainer = DocuColors.PrimaryContainerDark,
    onPrimaryContainer = DocuColors.OnPrimaryContainerDark,
    secondary = DocuColors.SecondaryDark,
    onSecondary = DocuColors.OnSecondaryDark,
    secondaryContainer = DocuColors.SecondaryContainerDark,
    onSecondaryContainer = DocuColors.OnSecondaryContainerDark,
    background = DocuColors.BackgroundDark,
    onBackground = DocuColors.OnSurfaceDark,
    surface = DocuColors.SurfaceDark,
    onSurface = DocuColors.OnSurfaceDark,
    surfaceVariant = DocuColors.SurfaceVariantDark,
    onSurfaceVariant = DocuColors.OnSurfaceVariantDark,
    outline = DocuColors.OutlineDark,
    error = DocuColors.ErrorDark
)

val DocuTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val DocuShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun DocuSuiteTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = DocuTypography,
        shapes = DocuShapes,
        content = content
    )
}
