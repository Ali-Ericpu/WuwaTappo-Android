package com.rainccup.wuwatappo.core.data

import android.util.Log
import com.rainccup.wuwatappo.core.network.ClickSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Duration.Companion.milliseconds

/**
 * 应用与悬浮窗共享的点击计数。
 *
 * 所有点击先进入这里，再由唯一的协程负责通过 Socket 上报总数，
 * 避免首页、悬浮窗各报一份导致服务端数字来回覆盖。
 */
class ClickCounter(private val socket: ClickSocket) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val clicks: StateFlow<Long>
        field = MutableStateFlow(0L)

    private val tapEventFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 32)
    val tapEvents: SharedFlow<Unit> = tapEventFlow.asSharedFlow()

    private var lastReported = 0L
    private var lastReportAt = 0L

    @Volatile
    private var manualTapsEnabled = true

    init {
        scope.launch {
            while (isActive) {
                delay(1_000.milliseconds)
                val now = System.currentTimeMillis()
                val current = clicks.value
                if (socket.status.value == ClickSocket.Status.Online &&
                    current > lastReported &&
                    now - lastReportAt >= 1_200
                ) {
                    lastReportAt = now
                    lastReported = current
                    socket.report(current)
                    Log.d(TAG, "reported clicks=$current")
                }
            }
        }
        scope.launch {
            socket.status.collect { status ->
                if (status == ClickSocket.Status.Online && clicks.value > lastReported) {
                    lastReported = clicks.value
                    lastReportAt = System.currentTimeMillis()
                    socket.report(lastReported)
                    Log.i(TAG, "socket online, resync clicks=$lastReported")
                }
            }
        }
    }

    /**
     * App/无障碍服务产生的点击。Root getevent 模式运行时由原始触摸统一计数，
     * 这里会忽略，避免一次物理点击被计两次。
     */
    fun tap() {
        if (manualTapsEnabled) {
            clicks.update { it + 1 }
            tapEventFlow.tryEmit(Unit)
        }
    }

    /** Root 输入监听计数入口，不受 manualTapsEnabled 限制。 */
    fun rootTap() {
        clicks.update { it + 1 }
        tapEventFlow.tryEmit(Unit)
    }

    /** 开箱时自动补充点击，不属于真实敲击，不触发点击动画。 */
    fun add(amount: Long) {
        if (amount <= 0) return
        clicks.update { it + amount }
        Log.i(TAG, "clicks replenished by $amount, total=${clicks.value}")
    }

    fun setManualTapsEnabled(enabled: Boolean) {
        manualTapsEnabled = enabled
        Log.i(TAG, "manual taps enabled=$enabled")
    }

    fun syncFromServer(total: Long) {
        clicks.update { maxOf(it, total) }
    }

    private companion object {
        const val TAG = "ClickCounter"
    }

    fun reset() {
        clicks.value = 0
        lastReported = 0
        lastReportAt = 0
        Log.i(TAG, "click counter reset")
    }
}
