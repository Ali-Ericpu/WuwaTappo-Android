package com.rainccup.wuwatappo.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 大屏默认双页：左侧固定首页，右侧由底部导航切换。
 * 横屏时中间显示可横向拖动的分隔拉杆，左右至少各占屏幕宽度的 1/3。
 */
internal class DualPaneSceneStrategy(
    private val enabled: Boolean,
    private val splitFraction: MutableState<Float>,
) : SceneStrategy<Route> {

    override fun SceneStrategyScope<Route>.calculateScene(
        entries: List<NavEntry<Route>>,
    ): Scene<Route>? {
        if (!enabled || entries.size < 2) return null
        val primary = entries.first()
        val secondary = entries.last()
        val primaryRoute = routeFromContentKey(primary.contentKey) ?: return null
        val secondaryRoute = routeFromContentKey(secondary.contentKey) ?: return null
        if (primaryRoute != Route.Home) return null
        if (secondaryRoute == Route.Home) return null
        // 右侧页面为 tab 时直接双页；右侧打开合成页时保留左侧首页，只替换右侧页面。
        val synthesis = secondaryRoute == Route.Synthesis && entries.size >= 3
        if (!synthesis && secondaryRoute !in tabRoutes) return null
        if (synthesis) {
            val underlying = routeFromContentKey(entries[entries.lastIndex - 1].contentKey)
                ?: return null
            if (underlying == Route.Home || underlying !in tabRoutes) return null
        }
        return DualPaneScene(
            key = primary.contentKey,
            primary = primary,
            secondary = secondary,
            splitFraction = splitFraction,
            previousEntries = if (synthesis) entries.dropLast(1) else emptyList(),
        )
    }
}

private class DualPaneScene(
    override val key: Any,
    val primary: NavEntry<Route>,
    val secondary: NavEntry<Route>,
    private val splitFraction: MutableState<Float>,
    override val previousEntries: List<NavEntry<Route>>,
) : Scene<Route> {
    override val entries: List<NavEntry<Route>> = listOf(primary, secondary)

    override val content: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            if (landscape) {
                val handleWidth = 28.dp
                val density = LocalDensity.current
                val widthPx = constraints.maxWidth.toFloat()
                val handlePx = with(density) { handleWidth.toPx() }
                val availablePx = (widthPx - handlePx).coerceAtLeast(1f)
                // 先扣除拉杆宽度，再保证左右两页都至少有整屏宽度的 1/3。
                val minFraction = ((widthPx / 3f) / availablePx).coerceAtMost(0.5f)
                val maxFraction = 1f - minFraction
                val fraction = splitFraction.value.coerceIn(minFraction, maxFraction)
                Row(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) {
                    Box(Modifier.weight(fraction).fillMaxHeight()) {
                        primary.Content()
                    }
                    Box(
                        Modifier
                            .width(handleWidth)
                            .fillMaxHeight()
                            .pointerInput(widthPx, minFraction, maxFraction) {
                                detectHorizontalDragGestures { change, dragAmount ->
                                    change.consume()
                                    val current = splitFraction.value
                                        .coerceIn(minFraction, maxFraction)
                                    splitFraction.value = (current + dragAmount / availablePx)
                                        .coerceIn(minFraction, maxFraction)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .width(4.dp)
                                .height(44.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MiuixTheme.colorScheme.outline.copy(alpha = 0.8f))
                        )
                    }
                    Box(
                        Modifier
                            .weight(1f - fraction)
                            .fillMaxHeight()
                            .clipToBounds()
                    ) {
                        SecondaryPane(secondary, Modifier.fillMaxSize())
                    }
                }
            } else {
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
                    Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                        SecondaryPane(secondary, Modifier.fillMaxSize())
                    }
                }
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

@Composable
private fun SecondaryPane(entry: NavEntry<Route>, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = entry,
        contentKey = { it.contentKey },
        transitionSpec = {
            pageTransition(
                initialRoute = routeFromContentKey(initialState.contentKey),
                targetRoute = routeFromContentKey(targetState.contentKey),
            )
        },
        modifier = modifier,
    ) { current ->
        current.Content()
    }
}
