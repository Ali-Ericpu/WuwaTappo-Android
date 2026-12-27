package com.rainccup.wuwatappo.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 大屏默认双页：左侧固定首页，右侧由底部导航切换。
 * 使用 backStack 中的 [首页, 右侧页面] 生成一个包含两个 NavEntry 的 Scene。
 */
internal class DualPaneSceneStrategy(private val enabled: Boolean) : SceneStrategy<Route> {

    override fun SceneStrategyScope<Route>.calculateScene(
        entries: List<NavEntry<Route>>,
    ): Scene<Route>? {
        if (!enabled || entries.size < 2) return null
        val primary = entries.first()
        val secondary = entries.last()
        val primaryRoute = routeFromContentKey(primary.contentKey) ?: return null
        val secondaryRoute = routeFromContentKey(secondary.contentKey) ?: return null
        if (primaryRoute != Route.Home) return null
        if (secondaryRoute == Route.Home || secondaryRoute !in tabRoutes) return null
        return DualPaneScene(
            key = primary.contentKey,
            primary = primary,
            secondary = secondary,
        )
    }
}

private class DualPaneScene(
    override val key: Any,
    val primary: NavEntry<Route>,
    val secondary: NavEntry<Route>,
) : Scene<Route> {
    override val entries: List<NavEntry<Route>> = listOf(primary, secondary)

    // 双页根状态不响应系统返回；打开首页固定页上的子页面时由单页 fallback 处理返回。
    override val previousEntries: List<NavEntry<Route>> = emptyList()

    override val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                primary.Content()
            }
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.35f))
            )
            Box(Modifier.weight(1f).fillMaxHeight()) {
                secondary.Content()
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DualPaneScene) return false
        return key == other.key &&
            primary.contentKey == other.primary.contentKey &&
            secondary.contentKey == other.secondary.contentKey
    }

    override fun hashCode(): Int {
        var result = key.hashCode()
        result = 31 * result + primary.contentKey.hashCode()
        result = 31 * result + secondary.contentKey.hashCode()
        return result
    }
}
