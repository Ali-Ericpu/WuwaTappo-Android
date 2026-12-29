package com.rainccup.wuwatappo.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.asText
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Snackbar
import top.yukonga.miuix.kmp.basic.SnackbarDefaults
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.layout.DialogDefaults
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 弹窗打开/关闭通知；宿主据此隐藏底部导航，避免模态层级被导航栏遮挡。 */
val LocalTappoDialogOpened = staticCompositionLocalOf { {} }
val LocalTappoDialogClosed = staticCompositionLocalOf { {} }

/** 主操作按钮：沿用 Miuix Button 的尺寸、圆角、squircle 点击态与使用主题色的禁用态。 */
@Composable
fun TappoPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier,
        colors = ButtonDefaults.buttonColorsPrimary(
            color = colors.primary,
            contentColor = colors.onPrimary,
            disabledColor = colors.disabledPrimaryButton,
            disabledContentColor = colors.disabledOnPrimaryButton,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(
                size = 20.dp,
                strokeWidth = 2.dp,
                colors = ProgressIndicatorDefaults.progressIndicatorColors(
                    foregroundColor = colors.onPrimary,
                    backgroundColor = Color.Transparent,
                ),
            )
        } else {
            Text(
                text = text,
                color = if (enabled) colors.onPrimary else colors.disabledOnPrimaryButton,
                style = MiuixTheme.textStyles.button,
            )
        }
    }
}

/** 次级操作：使用次要容器色，与主按钮共享同一套 Miuix 尺寸。 */
@Composable
fun TappoSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MiuixTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            disabledColor = colors.surfaceContainer,
            disabledContentColor = colors.disabledOnSurface,
        ),
    ) {
        Text(
            text = text,
            color = if (enabled) colors.onSecondaryContainer else colors.disabledOnSurface,
            style = MiuixTheme.textStyles.button,
        )
    }
}

/** 轻量文字操作，用于卡片内的辅助动作。 */
@Composable
fun TappoTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MiuixTheme.colorScheme
    top.yukonga.miuix.kmp.basic.TextButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColorsPrimary(
            color = Color.Transparent,
            disabledColor = Color.Transparent,
            textColor = colors.primary,
            disabledTextColor = colors.disabledOnPrimary,
        ),
    )
}

/** 筛选胶囊；选中态使用 primaryContainer，未选中态落在卡片容器色上。 */
@Composable
fun TappoFilterChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 50.dp,
        minWidth = 0.dp,
        minHeight = 34.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(
            color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariantActions,
            disabledColor = colors.surfaceContainer,
            disabledContentColor = colors.disabledOnSurface,
        ),
    ) {
        Text(
            text = text,
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariantActions,
            style = MiuixTheme.textStyles.footnote1.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
        )
    }
}

/** 静态小标签；非交互表面使用 squircleBackground，不额外叠加边框。 */
@Composable
fun TappoValueTag(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
) {
    Box(
        modifier.squircleBackground(
            color = color.copy(alpha = 0.14f),
            cornerRadius = 50.dp,
        ).padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = color,
            style = MiuixTheme.textStyles.footnote2,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 首次获得的物品标识。 */
@Composable
fun TappoNewItemTag(modifier: Modifier = Modifier) {
    Box(
        modifier
            .squircleBackground(MiuixTheme.colorScheme.primary, 50.dp)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = stringResource(R.string.item_new),
            color = MiuixTheme.colorScheme.onPrimary,
            style = MiuixTheme.textStyles.footnote2,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun TappoStatBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MiuixTheme.colorScheme.onSurface,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = accent,
            style = MiuixTheme.textStyles.title2,
            maxLines = 1,
        )
        Text(
            text = label,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote2,
            maxLines = 1,
        )
    }
}

@Composable
fun TappoEmptyState(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun TappoLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            size = 26.dp,
            strokeWidth = 2.dp,
            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = MiuixTheme.colorScheme.primary,
                backgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
            ),
        )
    }
}

/** 全应用共享的根 SnackbarHostState，由 WuwaNavHost 在根部提供。 */
val LocalTappoSnackbarHostState = staticCompositionLocalOf<SnackbarHostState?> { null }

/**
 * 页面只负责上报消息：通过根组件唯一的 SnackbarHost 展示，展示结束后再回调消费，
 * 避免每个页面各自维护一份宿主和底部偏移。
 */
@Composable
fun TappoMessageEffect(
    message: UiMessage?,
    onConsumed: () -> Unit,
) {
    val hostState = LocalTappoSnackbarHostState.current ?: return
    val currentOnConsumed by rememberUpdatedState(onConsumed)
    val text = message?.asText()?.takeIf { it.isNotBlank() }
    LaunchedEffect(hostState, text) {
        if (text != null) {
            hostState.showSnackbar(text, duration = SnackbarDuration.Short)
            currentOnConsumed()
        }
    }
}

/**
 * 根组件唯一的 Snackbar 宿主：自动排队、可左右滑动关闭，颜色由主题解析。
 * 位置与底部留白统一由 WuwaNavHost 处理。
 */
@Composable
fun TappoMessageHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    SnackbarHost(
        state = hostState,
        modifier = modifier,
        content = { data ->
            // Miuix 默认 Snackbar 使用反色底（亮色主题下接近黑色）；这里改用随主题变化的
            // 最高层容器色，保持与卡片、按钮一致的观感。
            Snackbar(
                data = data,
                colors = SnackbarDefaults.snackbarColors(
                    containerColor = colors.surfaceContainerHighest,
                    contentColor = colors.onSurfaceContainerHighest,
                    actionContainerColor = colors.primary,
                    actionContentColor = colors.onPrimary,
                    dismissActionContentColor = colors.onSurfaceVariantSummary,
                ),
            )
        },
    )
}

/**
 * 玻璃弹窗封装。标题与摘要交给 GlassDialog 宿主排版，正文由调用方在限定高度内滚动，
 * 操作区固定在底部。调用方仍可通过 modifier 限制面板最大高度，并通过 maxWidth、
 * outsideMargin、insideMargin 调整面板尺寸与留白；未指定时沿用 GlassDialog 的默认比例。
 */
@Composable
fun TappoDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    summary: String? = null,
    contentModifier: Modifier = Modifier,
    maxWidth: Dp = DialogDefaults.MaxWidth,
    outsideMargin: DpSize = DialogDefaults.outsideMargin,
    insideMargin: DpSize = DialogDefaults.insideMargin,
    content: @Composable ColumnScope.() -> Unit,
) {
    val onOpened = LocalTappoDialogOpened.current
    val onClosed = LocalTappoDialogClosed.current
    DisposableEffect(Unit) {
        onOpened()
        onDispose { onClosed() }
    }
    GlassDialog(
        onDismissRequest = onDismissRequest,
        show = true,
        backdrop = LocalTappoWindowBackdrop.current ?: LocalTappoBackdrop.current,
        modifier = modifier,
        title = title,
        summary = summary,
        maxWidth = maxWidth,
        outsideMargin = outsideMargin,
        insideMargin = insideMargin,
        renderInRootScaffold = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(contentModifier),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** 弹窗底部主次操作：取消在左、确认在右。 */
@Composable
fun TappoDialogActions(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}
