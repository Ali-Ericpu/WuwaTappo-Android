package com.rainccup.wuwatappo.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.SharedFlow
import kotlin.random.Random
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.data.ChestVisibility
import com.rainccup.wuwatappo.core.designsystem.component.ChestArt
import com.rainccup.wuwatappo.core.designsystem.component.TappoNewItemTag
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.model.ChestResult
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.feature.home.CharacterStage
import com.rainccup.wuwatappo.feature.home.formatDuration
import com.rainccup.wuwatappo.feature.home.formatNumber
import org.koin.compose.koinInject

/**
 * 悬浮窗内容：角色立绘、点击计数、宝箱按钮和开箱奖励。
 *
 * 所有尺寸按 [OverlayUiState.overlayScale] 缩放，窗口本身保持最大尺寸；
 * 点击/拖动通过回调交给 OverlayService 和 OverlayViewModel。
 */
@Composable
fun OverlayScreen(
    state: OverlayUiState,
    tapEvents: SharedFlow<Unit>,
    emoteEvents: SharedFlow<Long>,
    onTap: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onChest: (String) -> Unit,
    onDismissReward: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tapPulse by remember { mutableIntStateOf(0) }
    var emotes by remember { mutableStateOf<List<EmoteBurst>>(emptyList()) }
    var nextEmoteSeed by remember { mutableLongStateOf(0L) }
    var lastReward by remember { mutableStateOf<ChestResult?>(null) }
    LaunchedEffect(state.reward) {
        if (state.reward != null) lastReward = state.reward
    }

    LaunchedEffect(tapEvents) {
        tapEvents.collect { tapPulse += 1 }
    }
    LaunchedEffect(emoteEvents) {
        emoteEvents.collect { emoteId ->
            nextEmoteSeed += 1
            emotes = emotes + EmoteBurst(emoteId, nextEmoteSeed)
        }
    }
    val colors = MiuixTheme.colorScheme
    val sleepingFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    val sleepingLayer = remember(state.sleeping, sleepingFilter) {
        if (state.sleeping) Modifier.graphicsLayer { colorFilter = sleepingFilter } else Modifier
    }
    val leftReady = (state.me?.leftChest ?: 0) <= state.now
    val rightReady = (state.me?.rightChest ?: 0) <= state.now
    val showLeftChest = state.chestVisibility == ChestVisibility.ALWAYS ||
        (state.chestVisibility == ChestVisibility.READY && leftReady)
    val showRightChest = state.chestVisibility == ChestVisibility.ALWAYS ||
        (state.chestVisibility == ChestVisibility.READY && rightReady)

    Box(
        modifier
            .wrapContentSize()
            .alpha(state.opacity.coerceIn(0.2f, 1f))
            .then(sleepingLayer)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                ) { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = 8.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { onTap() }
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                CharacterStage(
                    characterId = state.characterId,
                    characterName = state.characterName,
                    accessoryId = state.accessoryId,
                    accessoryName = state.accessoryName,
                    modifier = Modifier.fillMaxSize(),
                    tapPulse = tapPulse,
                    blinkOverride = state.blinking,
                    sleeping = state.sleeping,
                )
            }

            if (!state.sleeping) {
                Column(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 26.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showLeftChest) {
                        ChestBubble(
                            unlockAt = state.me?.leftChest ?: 0,
                            now = state.now,
                            ready = leftReady,
                            onClick = { onChest("left") },
                        )
                    }
                    if (showRightChest) {
                        ChestBubble(
                            unlockAt = state.me?.rightChest ?: 0,
                            now = state.now,
                            ready = rightReady,
                            onClick = { onChest("right") },
                        )
                    }
                }
            }

            emotes.forEach { burst ->
                key(burst.seed) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 34.dp),
                    ) {
                        FloatingEmote(
                            emoteId = burst.emoteId,
                            seed = burst.seed,
                            onFinished = { emotes = emotes - burst },
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = state.reward != null && state.showChestReward && !state.sleeping,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 32.dp),
                enter = fadeIn(tween(180)) +
                    slideInVertically(
                        animationSpec = tween(220),
                        initialOffsetY = { it },
                    ) +
                    scaleIn(
                        animationSpec = tween(320),
                        initialScale = 0.75f,
                        transformOrigin = TransformOrigin(0.5f, 1f),
                    ),
                exit = fadeOut(tween(180)) + scaleOut(
                    animationSpec = tween(180),
                    targetScale = 0.85f,
                ),
            ) {
                val reward = state.reward ?: lastReward
                reward?.let {
                    OverlayRewardCard(
                        reward = it,
                        onDismiss = onDismissReward,
                    )
                }
            }
            if (state.showClickCount) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surface)
                        .border(1.dp, colors.outline, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .align(Alignment.BottomCenter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("✦", color = colors.primary, fontSize = 12.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        formatNumber(state.availableClicks),
                        color = colors.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private data class EmoteBurst(val emoteId: Long, val seed: Long)

@Composable
private fun OverlayRewardCard(
    reward: ChestResult,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolver = koinInject<AssetResolver>()
    val colors = MiuixTheme.colorScheme
    Box(
        modifier
            .size(88.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(rarityBackground(reward.rarity))
            .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
            .clickable(onClick = onDismiss),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            RemoteImage(
                url = resolver.rewardImageUrl(reward.assetId, reward.assetName),
                fallbackUrl = resolver.fallbackForName(reward.assetName),
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(9.dp),
                showBackground = false,
                fallbackText = resolver.rewardName(reward.assetType, reward.assetName),
            )
            if (reward.isNew) {
                TappoNewItemTag(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingEmote(
    emoteId: Long,
    seed: Long,
    onFinished: () -> Unit,
) {
    val resolver = koinInject<AssetResolver>()
    val anim = remember { Animatable(0f) }
    val random = remember(seed) { Random(seed) }
    // 最小悬浮窗宽度 160dp，72dp 表情左右最多偏移 40dp，保证不越界。
    val dx = remember(seed) { random.nextInt(-40, 41).toFloat() }
    val rise = remember(seed) { random.nextInt(90, 150).toFloat() }
    val start = remember(seed) { random.nextInt(-55, -20).toFloat() }
    LaunchedEffect(Unit) {
        anim.animateTo(1f, tween(durationMillis = 1_250, easing = LinearEasing))
        onFinished()
    }
    RemoteImage(
        url = resolver.emoteAtlasImageUrl(emoteId) ?: resolver.rewardImageUrl(emoteId, null),
        modifier = Modifier
            .size(64.dp)
            .offset {
                IntOffset(
                    x = dx.dp.roundToPx(),
                    y = (start - anim.value * rise).dp.roundToPx(),
                )
            }
            .alpha((1f - anim.value * 0.85f).coerceIn(0f, 1f)),
        showPlaceholder = false,
        showBackground = false,
    )
}

@Composable
private fun ChestBubble(
    unlockAt: Long,
    now: Long,
    ready: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(colors.surface)
            .border(1.dp, if (ready) colors.primary else colors.outline, RoundedCornerShape(15.dp))
            .clickable(enabled = ready, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (ready) {
            ChestArt(Modifier.size(28.dp), accent = colors.primary)
            Text(
                "✦",
                color = colors.primary,
                fontSize = 8.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 3.dp),
            )
        } else {
            Text(
                formatDuration(unlockAt - now),
                color = colors.onSurfaceVariantSummary,
                fontSize = 9.sp,
            )
        }
    }
}
