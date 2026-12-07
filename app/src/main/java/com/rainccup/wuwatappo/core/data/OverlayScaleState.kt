package com.rainccup.wuwatappo.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 缩放滑块的实时预览值。
 *
 * 拖动过程中只更新这里，不写 DataStore；松手后才持久化。
 * 悬浮窗服务和 OverlayViewModel 都订阅它。
 */
object OverlayScaleState {
    private val mutable = MutableStateFlow(1f)
    val scale: StateFlow<Float> = mutable.asStateFlow()

    fun update(value: Float) {
        mutable.value = value.coerceIn(
            SettingsRepository.MIN_OVERLAY_SCALE,
            SettingsRepository.MAX_OVERLAY_SCALE,
        )
    }
}
