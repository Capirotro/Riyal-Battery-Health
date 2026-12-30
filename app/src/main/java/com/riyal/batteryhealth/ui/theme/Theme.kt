package com.riyal.batteryhealth.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.riyal.batteryhealth.data.ThemeMode

/**
 * Restrained Apple Music / iOS Liquid Glass + Minimalist Pixel color tokens.
 * No loud neon gradients or garish orange blobs.
 */
object RiyalColors {
    // Primary system accents (Apple/Pixel inspired)
    val Orange = Color(0xFF0A84FF)       // Primary interactive accent (iOS Blue)
    val OrangeDeep = Color(0xFF0066CC)
    val OrangeGlow = Color(0xFF409CFF)
    val Emerald = Color(0xFF30D158)      // Optimal / Battery Green
    val EmeraldBright = Color(0xFF30D158)
    val Cyan = Color(0xFF64D2FF)
    val Amber = Color(0xFFFF9F0A)        // Thermal / Caution
    val Coral = Color(0xFFFF453A)        // Critical / Reset
    val Violet = Color(0xFFBF5AF2)

    val GlassBorderDark = Color(0x22FFFFFF)
    val GlassBorderLight = Color(0x14000000)
    val NavDark = Color(0xD91A1A1E)
    val NavAmoled = Color(0xE60C0C0E)
    val NavLight = Color(0xE0F9F9FB)
    val DividerDark = Color(0x14FFFFFF)
    val DividerLight = Color(0x12000000)
}

private val LiquidDarkScheme = darkColorScheme(
    primary = Color(0xFF0A84FF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0x2B0A84FF),
    onPrimaryContainer = Color(0xFFB5DAFF),
    secondary = Color(0xFF30D158),
    onSecondary = Color(0xFF00210B),
    secondaryContainer = Color(0x2430D158),
    onSecondaryContainer = Color(0xFF9DF0B0),
    tertiary = Color(0xFFFF9F0A),
    onTertiary = Color(0xFF281600),
    background = Color(0xFF0E0E11),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF16161A),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF242429),
    onSurfaceVariant = Color(0xFF8E8E93),
    surfaceContainerLowest = Color(0xFF0A0A0D),
    surfaceContainerLow = Color(0xFF141418),
    surfaceContainer = Color(0xE01C1C20),
    surfaceContainerHigh = Color(0xFF26262B),
    surfaceContainerHighest = Color(0xFF313137),
    outline = Color(0x28FFFFFF),
    outlineVariant = Color(0x14FFFFFF),
    error = Color(0xFFFF453A),
    onError = Color(0xFFFFFFFF)
)

private val AmoledScheme = LiquidDarkScheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0B0B0D),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF08080A),
    surfaceContainer = Color(0xFF111114),
    surfaceContainerHigh = Color(0xFF1C1C20),
    surfaceContainerHighest = Color(0xFF27272C),
    outline = Color(0x24FFFFFF),
    outlineVariant = Color(0x16FFFFFF)
)

private val CrispLightScheme = lightColorScheme(
    primary = Color(0xFF007AFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5F1FF),
    onPrimaryContainer = Color(0xFF004088),
    secondary = Color(0xFF248A3D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3F7E8),
    onSecondaryContainer = Color(0xFF0E471C),
    tertiary = Color(0xFFC97A00),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = Color(0xFF6C6C70),
    surfaceContainerLowest = Color(0xFFF2F2F7),
    surfaceContainerLow = Color(0xFFFAFAFC),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF2F2F7),
    surfaceContainerHighest = Color(0xFFE5E5EA),
    outline = Color(0xFFC6C6C8),
    outlineVariant = Color(0x16000000),
    error = Color(0xFFD70015),
    onError = Color(0xFFFFFFFF)
)

private val RiyalTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.7).sp,
        lineHeight = 34.sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        lineHeight = 30.sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp,
        lineHeight = 18.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun RiyalBatteryTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isSystemDark = isSystemInDarkTheme()
    val scheme = when (themeMode) {
        ThemeMode.SUNSET -> LiquidDarkScheme
        ThemeMode.AMOLED -> AmoledScheme
        ThemeMode.LIGHT -> CrispLightScheme
        ThemeMode.SYSTEM -> if (isSystemDark) LiquidDarkScheme else CrispLightScheme
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = RiyalTypography,
        content = content
    )
}
