package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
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

    /** 已消耗的点击总数，与 [clicks] 一起供首页和悬浮窗共享。 */
    val consumed: StateFlow<Long>
        field = MutableStateFlow(0L)

    private val tapEventFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 32)
    val tapEvents: SharedFlow<Unit> = tapEventFlow.asSharedFlow()

    private var lastReported = 0L
    private var lastReportAt = 0L
    private var lastReportLogAt = 0L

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
                    // 点击上报约 1.2 秒一次，只在调试构建或每 30 秒记录一条，避免刷屏。
                    if (now - lastReportLogAt > 30_000) {
                        lastReportLogAt = now
                        AppLog.d(TAG, "reported clicks=$current")
                    }
                }
            }
        }
        scope.launch {
            socket.status.collect { status ->
                if (status == ClickSocket.Status.Online && clicks.value > lastReported) {
                    lastReported = clicks.value
                    lastReportAt = System.currentTimeMillis()
                    socket.report(lastReported)
                    Telemetry.event("clicks.resync", "total" to lastReported)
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
        Telemetry.event("clicks.replenished", "amount" to amount, "total" to clicks.value)
    }

    /**
     * 怪盗模式：把房间内其他玩家的点击累加到本机总数。
     *
     * 不触发 [tapEvents]，因此不会把“偷来”的点击再广播回房间，也不会播放点击动画；
     * 只让 [clicks] 增长，随下一次 Socket 上报同步到服务端。
     */
    fun steal(amount: Long = 1) {
        if (amount <= 0) return
        clicks.update { it + amount }
    }

    fun setManualTapsEnabled(enabled: Boolean) {
        manualTapsEnabled = enabled
        Telemetry.event("clicks.manual_taps", "enabled" to enabled)
    }

    /** 开箱成功时立即扣除消耗，避免首页与悬浮窗各自维护导致不同步。 */
    fun spend(amount: Long) {
        if (amount <= 0) return
        consumed.update { it + amount }
        Telemetry.event(
            "clicks.consumed",
            "amount" to amount,
            "total" to consumed.value,
        )
    }

    fun syncFromServer(total: Long, totalConsumed: Long) {
        clicks.update { maxOf(it, total) }
        consumed.update { maxOf(it, totalConsumed) }
    }

    private companion object {
        const val TAG = "ClickCounter"
    }

    fun reset() {
        clicks.value = 0
        consumed.value = 0
        lastReported = 0
        lastReportAt = 0
        Telemetry.event("clicks.reset")
    }
}