package com.rainccup.wuwatappo.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 当前前台应用是否处于全屏。
 *
 * 只有启用无障碍服务时才能读取其他应用的窗口边界；未启用时保持 false。
 */
object FullscreenState {
    private val mutable = MutableStateFlow(false)
    val fullscreen: StateFlow<Boolean> = mutable.asStateFlow()

    fun update(value: Boolean) {
        mutable.value = value
    }
}
