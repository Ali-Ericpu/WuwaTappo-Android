package com.rainccup.wuwatappo.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 记录 MainActivity 是否在前台。
 *
 * 悬浮窗在应用前台时自动变成不可触摸，避免遮挡首页刷新、底部导航等 UI；
 * 回到桌面/其他应用后恢复触摸交互。
 */
class AppForegroundState {
    private val resumedCount = MutableStateFlow(0)

    val foreground: StateFlow<Boolean>
        field = MutableStateFlow(false)

    fun onResumed() {
        val count = resumedCount.value + 1
        resumedCount.value = count
        foreground.value = true
    }

    fun onPaused() {
        val count = (resumedCount.value - 1).coerceAtLeast(0)
        resumedCount.value = count
        foreground.value = count > 0
    }
}
