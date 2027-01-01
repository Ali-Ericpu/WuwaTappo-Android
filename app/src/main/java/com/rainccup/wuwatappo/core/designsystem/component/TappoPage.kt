package com.rainccup.wuwatappo.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rainccup.wuwatappo.R
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

/** 底部导航占据的高度；页面列表据此透传底部留白，而不是写死 104.dp。 */
val LocalTappoBottomInset = staticCompositionLocalOf { 0.dp }

/** 当前页面用于玻璃顶栏、分段控件和弹窗采样的背景层。 */
val LocalTappoBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * 窗口级采样层：覆盖背景、双页内容与底栏，但排除根 Scaffold 的弹层。
 * 供全屏 GlassDialog 与玻璃下拉使用，避免横屏时只采到触发弹层的单个页面。
 */
val LocalTappoWindowBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/** 列表自身承接的页面滚动行为；顶栏随列表滚动收起，而不是由外层容器代劳。 */
val LocalTappoScrollBehavior = staticCompositionLocalOf<ScrollBehavior?> { null }

@Composable
fun rememberTappoBackdrop(): LayerBackdrop = rememberLayerBackdrop(
    backgroundColor = MiuixTheme.colorScheme.surface,
)

/**
 * 应用统一的页面背景：只使用主题色绘制，并把整页内容记录为外层毛玻璃底栏的采样源。
 */
@Composable
fun TappoBackground(
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null,
    content: @Composable () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier
            .fillMaxSize()
            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
            .background(colors.background),
    ) {
        // 光晕作为 backdrop 的子绘制层，背景节点自身只保留底色，避免玻璃采样层缓存错位。
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.12f)
            val radius = size.width * 0.85f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.primary.copy(alpha = 0.10f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
        content()
    }
}

/**
 * Miuix 标准页面骨架：Scaffold + 可折叠玻璃顶栏 + 页面级采样层。
 * 页面内容直接接收 Scaffold 的 innerPadding，并在列表的 contentPadding 中消费，
 * 这样滚动内容才能从顶栏下方穿过并触发玻璃材质过渡。
 */
@Composable
fun TappoPage(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    backdrop: LayerBackdrop = rememberTappoBackdrop(),
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TappoTopAppBar(
                title = title,
                subtitle = subtitle,
                onBack = onBack,
                actions = actions,
                scrollBehavior = scrollBehavior,
                backdrop = backdrop,
            )
        },
        bottomBar = bottomBar,
    ) { innerPadding ->
        CompositionLocalProvider(
            LocalTappoBackdrop provides backdrop,
            LocalTappoScrollBehavior provides scrollBehavior,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop),
            ) {
                content(innerPadding)
            }
        }
    }
}

/**
 * 给页面级懒加载列表接入 Miuix 的垂直越界回弹和顶栏 nested scroll，
 * 同时调用方必须设置 overscrollEffect = null，避免 Compose 默认越界层干扰 backdrop 录制。
 */
@Composable
fun Modifier.tappoPageScroll(): Modifier {
    val scrollBehavior = LocalTappoScrollBehavior.current ?: return this
    val onOverscroll = remember(scrollBehavior) {
        { offset: Float -> scrollBehavior.state.overscrollOffset = offset }
    }
    return this
        .nestedScroll(scrollBehavior.nestedScrollConnection)
        .overScrollVertical(onOffsetChanged = onOverscroll)
}

@Composable
fun TappoTopAppBar(
    title: String,
    subtitle: String,
    scrollBehavior: ScrollBehavior,
    backdrop: Backdrop?,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val surface = MiuixTheme.colorScheme.surface
    val bandBrush = remember(surface) { GlassTopAppBarDefaults.bandBrush(surface) }

    val expandable = LocalWindowInfo.current.containerDpSize.width.value < 600
    GlassTopAppBar(
        title = title,
        largeTitle = title,
        subtitle = subtitle,
        expandable = expandable,
        backdrop = backdrop,
        progressiveBlur = backdrop != null,
        scrollBehavior = scrollBehavior,
        bandBrush = bandBrush,
        navigationIcon = {
            if (onBack != null) {
                GlassIconButton(onClick = onBack) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                        contentDescription = stringResource(R.string.common_back),
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        },
        actions = actions,
    )
}

/** 顶栏操作统一为 28.dp 图标 + 玻璃圆形按钮，对应 Mishka 的 TopBarIconButton。 */
@Composable
fun TappoTopBarIconButton(
    onClick: () -> Unit,
    painter: Painter,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    GlassIconButton(
        onClick = { if (enabled && !loading) onClick() },
        modifier = modifier,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                size = 22.dp,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                painter = painter,
                contentDescription = contentDescription,
                tint = if (enabled) {
                    MiuixTheme.colorScheme.onSurface
                } else {
                    MiuixTheme.colorScheme.disabledOnSurface
                },
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** 带文字说明的顶栏操作按钮：图标 + 标签的紧凑胶囊按钮。 */
@Composable
fun TappoTopBarTextButton(
    onClick: () -> Unit,
    painter: Painter,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    val contentColor = if (enabled && !loading) colors.onSurface else colors.disabledOnSurface
    Button(
        onClick = { if (enabled && !loading) onClick() },
        enabled = enabled && !loading,
        modifier = modifier,
        cornerRadius = 50.dp,
        colors = ButtonDefaults.buttonColors(
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            disabledColor = colors.surfaceContainer,
            disabledContentColor = colors.disabledOnSurface,
        ),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                size = 18.dp,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = text,
                color = contentColor,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/**
 * 把 Scaffold 内边距、列表横向留白与底部导航保留区合成列表的 contentPadding。
 * 主 Tab 页面透传外层底栏高度；带自有 bottomBar 的页面可关闭外层底栏叠加。
 */
@Composable
fun tappoPageContentPadding(
    innerPadding: PaddingValues,
    horizontal: Dp = 12.dp,
    top: Dp = 12.dp,
    bottom: Dp = 24.dp,
    includeHostBarInset: Boolean = true,
): PaddingValues {
    val direction = LocalLayoutDirection.current
    val barInset = if (includeHostBarInset) LocalTappoBottomInset.current else 0.dp
    // Scaffold 的 innerPadding 是带可变 holder 的稳定对象；这里返回读取实时值的包装，
    // 不在 remember 中提前固化内边距，否则可折叠顶栏展开后列表会被顶栏覆盖。
    return remember(innerPadding, direction, barInset, horizontal, top, bottom) {
        object : PaddingValues {
            override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
                maxOf(innerPadding.calculateLeftPadding(layoutDirection), horizontal)

            override fun calculateTopPadding(): Dp = innerPadding.calculateTopPadding() + top

            override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
                maxOf(innerPadding.calculateRightPadding(layoutDirection), horizontal)

            override fun calculateBottomPadding(): Dp =
                maxOf(innerPadding.calculateBottomPadding(), barInset) + bottom
        }
    }
}
