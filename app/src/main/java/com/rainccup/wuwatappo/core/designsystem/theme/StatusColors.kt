package com.rainccup.wuwatappo.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
    val palette = if (LocalAppDarkMode.current) darkRarity else lightRarity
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
    val palette = if (LocalAppDarkMode.current) darkRarityBackground else lightRarityBackground
    return when (rarity.lowercase()) {
        "legendary", "mythic" -> palette.getValue("epic")
        else -> palette[rarity.lowercase()] ?: palette.getValue("common")
    }
}

/** 藏品卡沿用 Miuix 的卡片容器色，稀有度只负责图片区域的柔和高光。 */
@Composable
fun rarityCardBase(): Color = MiuixTheme.colorScheme.surfaceContainer

/** 稀有度渐变仅用于藏品图片底板，卡片本身保持统一的 Miuix 表面。 */
@Composable
fun rarityBackground(
    rarity: String,
    base: Color = rarityCardBase(),
): Brush = Brush.verticalGradient(listOf(rarityTint(rarity), base))

@Composable
fun successColor(): Color =
    if (LocalAppDarkMode.current) Color(0xFF6FBF8B) else Color(0xFF3E8A5B)

@Composable
fun rarityLabelRes(rarity: String): Int = when (rarity.lowercase()) {
    "uncommon" -> com.rainccup.wuwatappo.R.string.rarity_uncommon
    "rare" -> com.rainccup.wuwatappo.R.string.rarity_rare
    "epic" -> com.rainccup.wuwatappo.R.string.rarity_epic
    else -> com.rainccup.wuwatappo.R.string.rarity_common
}
