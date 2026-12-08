package com.rainccup.wuwatappo.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

val LocalDarkTheme = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme().copy(
    primary = Color(0xFFA9772E),
    onPrimary = Color.White,
    primaryVariant = Color(0xFF6B5F4D),
    onPrimaryVariant = Color.White,
    primaryContainer = Color(0xFFF3E2C2),
    onPrimaryContainer = Color(0xFF3B2C12),
    secondary = Color(0xFF6B5F4D),
    onSecondary = Color.White,
    secondaryVariant = Color(0xFF8A734A),
    onSecondaryVariant = Color(0xFF1A1408),
    secondaryContainer = Color(0xFFF0E7D6),
    onSecondaryContainer = Color(0xFF241E15),
    secondaryContainerVariant = Color(0xFFE6DAC4),
    onSecondaryContainerVariant = Color(0xFF6B5F4D),
    tertiaryContainer = Color(0xFF3F6E8C),
    onTertiaryContainer = Color.White,
    tertiaryContainerVariant = Color(0xFFD6E6F2),
    background = Color(0xFFFAF6EE),
    onBackground = Color(0xFF241E15),
    onBackgroundVariant = Color(0xFF6B5F4D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF241E15),
    surfaceVariant = Color(0xFFF0E7D6),
    onSurfaceSecondary = Color(0xFF6B5F4D),
    onSurfaceVariantSummary = Color(0xFF6B5F4D),
    onSurfaceVariantActions = Color(0xFF6B5F4D),
    disabledOnSurface = Color(0xFFA79C8A),
    surfaceContainer = Color(0xFFF5EEE2),
    onSurfaceContainer = Color(0xFF241E15),
    onSurfaceContainerVariant = Color(0xFF6B5F4D),
    surfaceContainerHigh = Color(0xFFFBF6EC),
    onSurfaceContainerHigh = Color(0xFF241E15),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    onSurfaceContainerHighest = Color(0xFF241E15),
    outline = Color(0xFFD8CBB4),
    dividerLine = Color(0xFFE4D9C6),
    windowDimming = Color.Black.copy(alpha = 0.32f),
    sliderKeyPoint = Color(0xFFD8CBB4),
    sliderKeyPointForeground = Color(0xFFA9772E),
    sliderBackground = Color(0xFFE6DAC4),
    disabledPrimary = Color(0xFFD8CBB4),
    disabledOnPrimary = Color(0xFF8C8273),
    disabledPrimaryButton = Color(0xFFE8DFCE),
    disabledOnPrimaryButton = Color(0xFF9A9080),
    disabledPrimarySlider = Color(0xFFD8CBB4),
    error = Color(0xFFB3453A),
    onError = Color.White,
    errorContainer = Color(0xFFF8DAD5),
    onErrorContainer = Color(0xFF3B0D08),
)

private val DarkColors = darkColorScheme().copy(
    primary = Color(0xFFD9B87A),
    onPrimary = Color(0xFF1A1408),
    primaryVariant = Color(0xFF9AA4B5),
    onPrimaryVariant = Color(0xFF06121C),
    primaryContainer = Color(0xFF8A734A),
    onPrimaryContainer = Color(0xFFF2EEE3),
    secondary = Color(0xFF9AA4B5),
    onSecondary = Color(0xFF06121C),
    secondaryVariant = Color(0xFF7FB6E8),
    onSecondaryVariant = Color(0xFF06121C),
    secondaryContainer = Color(0xFF1A2130),
    onSecondaryContainer = Color(0xFFF2EEE3),
    secondaryContainerVariant = Color(0xFF222B3C),
    onSecondaryContainerVariant = Color(0xFF9AA4B5),
    tertiaryContainer = Color(0xFF7FB6E8),
    onTertiaryContainer = Color(0xFF06121C),
    tertiaryContainerVariant = Color(0xFF1C3448),
    background = Color(0xFF07090D),
    onBackground = Color(0xFFF2EEE3),
    onBackgroundVariant = Color(0xFF9AA4B5),
    surface = Color(0xFF121722),
    onSurface = Color(0xFFF2EEE3),
    surfaceVariant = Color(0xFF1A2130),
    onSurfaceSecondary = Color(0xFF9AA4B5),
    onSurfaceVariantSummary = Color(0xFF9AA4B5),
    onSurfaceVariantActions = Color(0xFF9AA4B5),
    disabledOnSurface = Color(0xFF5B6472),
    surfaceContainer = Color(0xFF121722),
    onSurfaceContainer = Color(0xFFF2EEE3),
    onSurfaceContainerVariant = Color(0xFF9AA4B5),
    surfaceContainerHigh = Color(0xFF1A2130),
    onSurfaceContainerHigh = Color(0xFFF2EEE3),
    surfaceContainerHighest = Color(0xFF232C3D),
    onSurfaceContainerHighest = Color(0xFFF2EEE3),
    outline = Color(0xFF2A3242),
    dividerLine = Color(0xFF232B39),
    windowDimming = Color.Black.copy(alpha = 0.38f),
    sliderKeyPoint = Color(0xFF2A3242),
    sliderKeyPointForeground = Color(0xFFD9B87A),
    sliderBackground = Color(0xFF222B3C),
    disabledPrimary = Color(0xFF3A4352),
    disabledOnPrimary = Color(0xFF77808F),
    disabledPrimaryButton = Color(0xFF2A3242),
    disabledOnPrimaryButton = Color(0xFF77808F),
    disabledPrimarySlider = Color(0xFF3A4352),
    error = Color(0xFFE07A6E),
    onError = Color(0xFF2A0A08),
    errorContainer = Color(0xFF5A1F1A),
    onErrorContainer = Color(0xFFFFDAD4),
)

private val lightRarity = mapOf(
    "common" to Color(0xFF6F6A5E),
    "uncommon" to Color(0xFF3E8A5B),
    "rare" to Color(0xFF2F6FA8),
    "epic" to Color(0xFF8552B8),
    "legendary" to Color(0xFFB0721F),
    "mythic" to Color(0xFFB0721F),
)

private val darkRarity = mapOf(
    "common" to Color(0xFF9AA3B2),
    "uncommon" to Color(0xFF6FBF8B),
    "rare" to Color(0xFF5B9BE0),
    "epic" to Color(0xFFB07FE0),
    "legendary" to Color(0xFFE0A85B),
    "mythic" to Color(0xFFE0A85B),
)

@Composable
fun rarityColor(rarity: String): Color {
    val palette = if (LocalDarkTheme.current) darkRarity else lightRarity
    return palette[rarity.lowercase()] ?: palette.getValue("common")
}

private val lightRarityBackground = mapOf(
    "common" to Color(0xFFD2E6BE),
    "uncommon" to Color(0xFFBAC9E6),
    "rare" to Color(0xFFE6B1DD),
    "epic" to Color(0xFFF6C49A),
)

private val darkRarityBackground = mapOf(
    "common" to Color(0xFF1D2A1B),
    "uncommon" to Color(0xFF1B2433),
    "rare" to Color(0xFF2D1C2B),
    "epic" to Color(0xFF33251A),
)

@Composable
fun rarityTint(rarity: String): Color {
    val palette = if (LocalDarkTheme.current) darkRarityBackground else lightRarityBackground
    return when (rarity.lowercase()) {
        "legendary", "mythic" -> palette.getValue("epic")
        else -> palette[rarity.lowercase()] ?: palette.getValue("common")
    }
}

@Composable
fun rarityCardBase(): Color =
    if (LocalDarkTheme.current) Color(0xFF121722) else Color(0xFFFDF1DD)

/**
 * Desktop-style rarity backdrop: a tinted top fading into the item card base.
 */
@Composable
fun rarityBackground(
    rarity: String,
    base: Color = rarityCardBase(),
): Brush = Brush.verticalGradient(listOf(rarityTint(rarity), base))

@Composable
fun successColor(): Color =
    if (LocalDarkTheme.current) Color(0xFF6FBF8B) else Color(0xFF3E8A5B)

@Composable
fun rarityLabelRes(rarity: String): Int = when (rarity.lowercase()) {
    "uncommon" -> com.rainccup.wuwatappo.R.string.rarity_uncommon
    "rare" -> com.rainccup.wuwatappo.R.string.rarity_rare
    "epic" -> com.rainccup.wuwatappo.R.string.rarity_epic
    "legendary" -> com.rainccup.wuwatappo.R.string.rarity_legendary
    "mythic" -> com.rainccup.wuwatappo.R.string.rarity_mythic
    else -> com.rainccup.wuwatappo.R.string.rarity_common
}

@Composable
fun WuwaTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkColors else LightColors
    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalContentColor provides colors.onBackground,
    ) {
        MiuixTheme(
            colors = colors,
            content = content,
        )
    }
}
