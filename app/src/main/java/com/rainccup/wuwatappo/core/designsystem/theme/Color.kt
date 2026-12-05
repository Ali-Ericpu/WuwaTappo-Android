package com.rainccup.wuwatappo.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalDarkTheme = staticCompositionLocalOf { false }

val LightColors = lightColorScheme(
    primary = Color(0xFFA9772E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E2C2),
    onPrimaryContainer = Color(0xFF3B2C12),
    secondary = Color(0xFF6B5F4D),
    onSecondary = Color.White,
    tertiary = Color(0xFF3F6E8C),
    onTertiary = Color.White,
    background = Color(0xFFFAF6EE),
    onBackground = Color(0xFF241E15),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF241E15),
    surfaceVariant = Color(0xFFF0E7D6),
    onSurfaceVariant = Color(0xFF6B5F4D),
    outline = Color(0xFFD8CBB4),
    error = Color(0xFFB3453A),
    onError = Color.White,
)

val DarkColors = darkColorScheme(
    primary = Color(0xFFD9B87A),
    onPrimary = Color(0xFF1A1408),
    primaryContainer = Color(0xFF8A734A),
    onPrimaryContainer = Color(0xFFF2EEE3),
    secondary = Color(0xFF9AA4B5),
    onSecondary = Color(0xFF06121C),
    tertiary = Color(0xFF7FB6E8),
    onTertiary = Color(0xFF06121C),
    background = Color(0xFF07090D),
    onBackground = Color(0xFFF2EEE3),
    surface = Color(0xFF121722),
    onSurface = Color(0xFFF2EEE3),
    surfaceVariant = Color(0xFF1A2130),
    onSurfaceVariant = Color(0xFF9AA4B5),
    outline = Color(0xFF2A3242),
    error = Color(0xFFE07A6E),
    onError = Color(0xFF2A0A08),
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
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = WuwaTypography,
            content = content,
        )
    }
}
