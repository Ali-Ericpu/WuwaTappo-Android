package com.rainccup.wuwatappo.navigation

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import com.rainccup.wuwatappo.R
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class TabItem(
    val route: Route,
    @param:DrawableRes val icon: Int,
    val label: Int,
)

private val tabs = listOf(
    TabItem(Route.Home, R.drawable.ic_home, R.string.nav_home),
    TabItem(Route.Bag, R.drawable.ic_bag, R.string.nav_bag),
    TabItem(Route.Atlas, R.drawable.ic_atlas, R.string.nav_atlas),
    TabItem(Route.Room, R.drawable.ic_room, R.string.nav_room),
    TabItem(Route.Settings, R.drawable.ic_settings, R.string.nav_settings),
)

@Composable
fun WuwaBottomBar(
    current: Route,
    backdrop: Backdrop?,
    onSelect: (Route) -> Unit,
    hideHomeTab: Boolean = false,
) {
    val visibleTabs = if (hideHomeTab) tabs.filter { it.route != Route.Home } else tabs
    val items = visibleTabs.map { tab ->
        GlassNavigationItem(
            icon = ImageVector.vectorResource(tab.icon),
            label = stringResource(tab.label),
            contentDescription = stringResource(tab.label),
        )
    }
    val selectedIndex = visibleTabs.indexOfFirst { it.route == current }.coerceAtLeast(0)

    GlassNavigationBar(
        items = items,
        selectedIndex = selectedIndex,
        onSelect = { index ->
            visibleTabs.getOrNull(index)?.let { onSelect(it.route) }
        },
        backdrop = backdrop,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        selectedColor = MiuixTheme.colorScheme.onBackground,
        unselectedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        indicatorColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.18f),
        indicatorPressedColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.28f),
    )
}
