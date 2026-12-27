package com.rainccup.wuwatappo.overlay

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
/** 全屏联机桌宠悬浮窗中展示的一名玩家。 */
data class RoomOverlayMember(
    val userId: Long,
    val nickname: String,
    val characterId: Long?,
    val accessoryId: Long?,
    val isSelf: Boolean,
    /** 每个成员独立的点击脉冲状态：只在对应桌宠的 Compose 作用域内读取，避免整屏重组。 */
    val tapPulse: MutableIntState = mutableIntStateOf(0),
)

/** 全屏联机桌宠悬浮窗的 UI 状态。 */
data class RoomOverlayUiState(
    val enabled: Boolean = false,
    /** 当前是否应显示全屏窗口（已开启功能、已登录且身处房间）。 */
    val active: Boolean = false,
    val editing: Boolean = false,
    val darkTheme: Boolean = false,
    /** 复用设置页的悬浮窗缩放（0.5~1.5）。 */
    val overlayScale: Float = 1f,
    /** 复用设置页的悬浮窗透明度（0.2~1）。 */
    val opacity: Float = 1f,
    val showNicknames: Boolean = true,
    val members: List<RoomOverlayMember> = emptyList(),
    /** userId -> 归一化中心坐标；持久化在 [com.rainccup.wuwatappo.core.data.SettingsRepository]。 */
    val positions: Map<Long, Pair<Float, Float>> = emptyMap(),
)
