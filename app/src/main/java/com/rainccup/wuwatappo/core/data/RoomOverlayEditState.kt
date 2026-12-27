package com.rainccup.wuwatappo.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 联机玩家全屏悬浮窗的编辑模式状态。
 *
 * 不持久化；编辑模式没有超时，由房间页按钮或全屏悬浮窗上的“退出编辑模式”按钮关闭。
 */
object RoomOverlayEditState {
    private val mutable = MutableStateFlow(false)
    val editing: StateFlow<Boolean> = mutable.asStateFlow()

    fun update(value: Boolean) {
        mutable.value = value
    }
}
