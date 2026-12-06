package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.network.ClickSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Duration.Companion.milliseconds

/**
 * 应用与悬浮窗共享的点击计数，避免两边各自维护导致数字不同步。
 */
class ClickCounter(private val socket: ClickSocket) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val clicks: StateFlow<Long>
        field = MutableStateFlow(0L)

    private var lastReported = 0L
    private var lastReportAt = 0L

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
                }
            }
        }
        scope.launch {
            socket.status.collect { status ->
                if (status == ClickSocket.Status.Online && clicks.value > lastReported) {
                    lastReported = clicks.value
                    lastReportAt = System.currentTimeMillis()
                    socket.report(lastReported)
                }
            }
        }
    }

    fun tap() {
        clicks.update { it + 1 }
    }

    fun syncFromServer(total: Long) {
        clicks.update { maxOf(it, total) }
    }

    fun reset() {
        clicks.value = 0
        lastReported = 0
        lastReportAt = 0
    }
}
