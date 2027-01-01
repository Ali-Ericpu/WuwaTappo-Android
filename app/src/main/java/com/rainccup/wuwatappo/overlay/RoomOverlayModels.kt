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

/** 普通悬浮窗当前的真实几何信息，用于把自身桌宠位置映射到联机全屏悬浮窗。 */
data class OwnOverlayGeometry(
    val screenWidth: Int,
    val screenHeight: Int,
    val windowWidth: Int,
    val windowHeight: Int,
    val positionX: Int,
    val positionY: Int,
    /** 普通悬浮窗父框架在屏幕中的偏移（通常是状态栏 / 系统栏 insets）。 */
    val originX: Int = 0,
    val originY: Int = 0,
    val landscape: Boolean,
) {
    /** 普通悬浮窗中心在整屏中的归一化坐标。 */
    fun normalizedCenter(): Pair<Float, Float>? {
        if (screenWidth <= 0 || screenHeight <= 0) return null
        val x = (originX + positionX + windowWidth / 2f) / screenWidth
        val y = (originY + positionY + windowHeight / 2f) / screenHeight
        return x to y
    }

    /** 把归一化中心坐标换算回普通悬浮窗左上角的像素坐标。 */
    fun windowPositionFor(center: Pair<Float, Float>): Pair<Int, Int> {
        val x = (center.first * screenWidth - originX - windowWidth / 2f).toInt()
        val y = (center.second * screenHeight - originY - windowHeight / 2f).toInt()
        return x to y
    }
}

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
    /** 自己的桌宠位置（归一化中心坐标），跟随普通悬浮窗位置，不单独持久化。 */
    val selfPosition: Pair<Float, Float>? = null,
)
