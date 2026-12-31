package com.rainccup.wuwatappo.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.feature.home.CharacterStage
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private val PET_WIDTH = SettingsRepository.DEFAULT_OVERLAY_WIDTH_DP.dp
private val PET_HEIGHT = SettingsRepository.DEFAULT_OVERLAY_HEIGHT_DP.dp

/**
 * 全屏联机桌宠悬浮窗：平时整窗触摸穿透，只展示房间内在线玩家（含自己）的桌宠。
 *
 * 只有进入编辑模式后窗口才可触摸：可逐个拖动桌宠，位置以归一化中心坐标保存；
 * 顶部常驻“退出编辑模式”按钮，明确结束编辑后恢复触摸穿透。
 */
@Composable
fun RoomOverlayScreen(
    state: RoomOverlayUiState,
    onMove: (userId: Long, x: Float, y: Float) -> Unit,
    onCommit: () -> Unit,
    onExitEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val latestPositions by rememberUpdatedState(state.positions)
    val latestSelfPosition by rememberUpdatedState(state.selfPosition)
    val scale = state.overlayScale.coerceIn(0.3f, 1.5f)
    val petWidth = PET_WIDTH * scale
    val petHeight = PET_HEIGHT * scale
    val contentOpacity = state.opacity.coerceIn(0.2f, 1f)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val containerWidth = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerHeight = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val density = LocalDensity.current
        val petWidthPx = with(density) { petWidth.toPx() }
        val petHeightPx = with(density) { petHeight.toPx() }
        val minCenterX = if (containerWidth > petWidthPx) petWidthPx / 2f / containerWidth else 0.5f
        val maxCenterX = 1f - minCenterX
        val minCenterY = if (containerHeight > petHeightPx) petHeightPx / 2f / containerHeight else 0.5f
        val maxCenterY = 1f - minCenterY
        if (state.editing) {
            // 编辑时给下方应用加一层遮罩，提示当前整屏被编辑模式占用。
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
            )
        }
        // 所有桌宠共用一个透明度层，避免每只桌宠各自建立图层。
        Box(
            Modifier
                .fillMaxSize()
                .alpha(contentOpacity),
        ) {
        state.members.forEachIndexed { index, member ->
            key(member.userId) {
            val otherIndex = if (member.isSelf) 0 else {
                state.members.take(index).count { !it.isSelf }
            }
            val otherCount = state.members.count { !it.isSelf }.coerceAtLeast(1)
            val position = if (member.isSelf) {
                state.selfPosition ?: defaultRoomOverlayPosition(0, state.members.size)
            } else {
                state.positions[member.userId]
                    ?: defaultRoomOverlayPosition(otherIndex, otherCount)
            }
            val left = (position.first * containerWidth - petWidthPx / 2f)
                .coerceIn(0f, (containerWidth - petWidthPx).coerceAtLeast(0f))
            val top = (position.second * containerHeight - petHeightPx / 2f)
                .coerceIn(0f, (containerHeight - petHeightPx).coerceAtLeast(0f))
            Box(
                Modifier
                    .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
                    .size(petWidth, petHeight)
                    .then(
                        if (state.editing) {
                            Modifier.pointerInput(member.userId, containerWidth, containerHeight) {
                                detectDragGestures(
                                    onDragEnd = onCommit,
                                    onDragCancel = onCommit,
                                ) { change, dragAmount ->
                                    change.consume()
                                    val current = if (member.isSelf) {
                                        latestSelfPosition
                                    } else {
                                        latestPositions[member.userId]
                                    } ?: return@detectDragGestures
                                    val nextX = (current.first + dragAmount.x / containerWidth)
                                        .coerceIn(minCenterX, maxCenterX)
                                    val nextY = (current.second + dragAmount.y / containerHeight)
                                        .coerceIn(minCenterY, maxCenterY)
                                    onMove(member.userId, nextX, nextY)
                                }
                            }
                        } else {
                            Modifier
                        }
                    ),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(4.dp * scale)
                        .padding(bottom = 8.dp * scale),
                    contentAlignment = Alignment.Center,
                ) {
                    val characterId = member.characterId
                    if (characterId != null && characterId > 0) {
                        RoomOverlayCharacter(
                            characterId = characterId,
                            accessoryId = member.accessoryId,
                            tapPulse = member.tapPulse,
                        )
                    } else {
                        Box(
                            Modifier
                                .size(72.dp * scale)
                                .clip(CircleShape)
                                .background(colors.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                member.nickname.take(1),
                                color = colors.primary,
                                fontSize = (32 * scale).sp,
                            )
                        }
                    }
                }
                if (state.showNicknames) {
                    Text(
                        member.nickname.ifBlank { stringResource(R.string.room_player) },
                        color = colors.onSurface,
                        fontSize = (11 * scale).sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 2.dp * scale)
                            .clip(RoundedCornerShape(50))
                            .background(colors.surface.copy(alpha = 0.9f))
                            .padding(horizontal = (8 * scale).dp, vertical = (2 * scale).dp),
                    )
                }
            }
            }
        }
        }
        if (state.editing) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface.copy(alpha = 0.95f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        stringResource(R.string.room_overlay_edit_hud_hint),
                        color = colors.onSurfaceVariantSummary,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                TappoPrimaryButton(
                    text = stringResource(R.string.room_overlay_edit_exit),
                    onClick = onExitEdit,
                )
            }
        }
    }
}

/**
 * 在独立的组合作用域内读取点击脉冲：一次点击只会重组对应桌宠，不会牵动其他玩家或整屏。
 */
@Composable
private fun RoomOverlayCharacter(
    characterId: Long,
    accessoryId: Long?,
    tapPulse: MutableIntState,
) {
    val pulse = tapPulse.intValue
    CharacterStage(
        modifier = Modifier.fillMaxSize(),
        characterId = characterId,
        characterName = null,
        accessoryId = accessoryId,
        accessoryName = null,
        tapPulse = pulse,
    )
}

/** [com.rainccup.wuwatappo.overlay.OverlayViewModel] 尚未分配位置时的兜底默认排布。 */
private fun defaultRoomOverlayPosition(index: Int, count: Int): Pair<Float, Float> {
    val columns = minOf(4, maxOf(1, count))
    val column = index % columns
    val row = index / columns
    val x = (column + 0.5f) / columns
    val y = (0.72f + row * 0.16f).coerceAtMost(0.92f)
    return x to y
}
