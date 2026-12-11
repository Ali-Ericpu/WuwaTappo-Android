package com.rainccup.wuwatappo.core.data

import android.os.SystemClock
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * 可选的 Root 全屏触摸监听。
 *
 * 通过 `su -c getevent -lt` 读取 /dev/input 原始事件，统计 BTN_TOUCH DOWN
 * 或首个 ABS_MT_TRACKING_ID，实现比无障碍 TYPE_VIEW_CLICKED 更完整的点击计数。
 * 该模式运行时会让 ClickCounter 忽略手动/无障碍点击，避免同一次触摸被计两次。
 *
 * 这是实验功能：需要 root/KernelSU/Magisk 授权，失败时自动回到普通计数。
 */
class RootInputListener(
    private val settings: SettingsRepository,
    private val counter: ClickCounter,
) {
    enum class Status { Idle, Starting, Running, Error }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val statusState = MutableStateFlow(Status.Idle)
    val status: StateFlow<Status> = statusState

    private var job: Job? = null
    private var process: Process? = null
    private var gestureDown = false
    private var lastCountAt = 0L

    init {
        scope.launch {
            settings.rootInput.distinctUntilChanged().collectLatest { enabled ->
                if (enabled) start() else stop()
            }
        }
        // Root 启动失败时由监听器自身回写开关，避免用户离开设置页后开关仍停留在开启状态。
        scope.launch {
            statusState.filter { it == Status.Error }.collect {
                settings.setRootInput(false)
            }
        }
    }

    private fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            statusState.value = Status.Starting
            Telemetry.event("root.start")
            AppLog.i(TAG, "starting root getevent listener")
            try {
                killStaleListeners()
                val process = createProcess()
                this@RootInputListener.process = process
                val reader = BufferedReader(InputStreamReader(process.inputStream))
                var sawOutput = false
                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (!sawOutput) {
                        if (line.contains("permission denied", ignoreCase = true) ||
                            line.contains("not found", ignoreCase = true)
                        ) {
                            throw IllegalStateException(line)
                        }
                        sawOutput = true
                        statusState.value = Status.Running
                        counter.setManualTapsEnabled(false)
                        Telemetry.event("root.running")
                        AppLog.i(TAG, "root getevent listener running")
                    }
                    if (shouldCount(line)) {
                        // 高频原始触摸不逐条落盘，避免把反馈日志占满。
                        counter.rootTap()
                    }
                }
                if (process.waitFor(500, TimeUnit.MILLISECONDS)) {
                    AppLog.w(TAG, "root getevent exited with ${process.exitValue()}")
                }
            } catch (error: Exception) {
                Telemetry.failure("root.listener", error)
                AppLog.e(TAG, "root getevent failed", error)
            } finally {
                cleanup(if (isActive) Status.Error else Status.Idle)
            }
        }
    }

    /**
     * 应用被 force-stop 时 root 子进程可能被 init 收养而继续存在；启动新监听前清掉旧实例，
     * 避免多个 getevent 同时计数。
     */
    private fun killStaleListeners() {
        val suPaths = listOf("/debug_ramdisk/su", "/product/bin/su", "/system/bin/su", "su")
        for (su in suPaths) {
            try {
                val killer = ProcessBuilder(su, "-c", "pkill -x getevent")
                    .redirectErrorStream(true)
                    .start()
                if (killer.waitFor(1, TimeUnit.SECONDS)) {
                    if (killer.exitValue() == 0) {
                        AppLog.i(TAG, "stale getevent listeners cleared")
                    }
                    return
                }
                killer.destroy()
            } catch (_: Exception) {
                // Try the next su location.
            }
        }
    }

    private fun createProcess(): Process {
        // Magisk 31 把 su 放在 /debug_ramdisk；不同 ROM 也可能只在 PATH 或 /product/bin。
        val commands = listOf(
            listOf("/debug_ramdisk/su", "-c", "exec /system/bin/getevent -lt"),
            listOf("/product/bin/su", "-c", "exec /system/bin/getevent -lt"),
            listOf("/system/bin/su", "-c", "exec /system/bin/getevent -lt"),
            listOf("su", "-c", "exec /system/bin/getevent -lt"),
            listOf("/debug_ramdisk/magisk", "su", "-c", "exec /system/bin/getevent -lt"),
            listOf("/product/bin/magisk", "su", "-c", "exec /system/bin/getevent -lt"),
        )
        var lastError: Exception? = null
        for (command in commands) {
            try {
                return ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start()
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw lastError ?: IllegalStateException("su/getevent unavailable")
    }

    private fun stop() {
        job?.cancel()
        job = null
        killProcess()
        cleanup(Status.Idle)
        Telemetry.event("root.stopped")
        AppLog.i(TAG, "root getevent listener stopped")
    }

    private fun killProcess() {
        val current = process ?: return
        current.destroy()
        process = null
        // su 可能保留 getevent 子进程，单独按进程名清掉。
        killStaleListeners()
    }

    private fun cleanup(status: Status) {
        killProcess()
        gestureDown = false
        lastCountAt = 0L
        counter.setManualTapsEnabled(true)
        statusState.value = status
    }

    /**
     * 解析 getevent 文本：只对一次手势的第一次按下计数，抬起后允许下一次计数。
     */
    internal fun shouldCount(line: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        val lower = line.lowercase()
        if ("btn_touch" in lower) {
            val down = lower.contains("down") || lower.contains("00000001")
            if (down) {
                if (gestureDown) return false
                gestureDown = true
                if (now - lastCountAt < DUPLICATE_WINDOW_MILLIS) return false
                lastCountAt = now
                return true
            }
            gestureDown = false
            return false
        }
        if ("abs_mt_tracking_id" in lower) {
            val value = lower.substringAfterLast(' ').trim()
            if (value == "ffffffff" || value == "-1") {
                gestureDown = false
                return false
            }
            if (!gestureDown) {
                gestureDown = true
                if (now - lastCountAt < DUPLICATE_WINDOW_MILLIS) return false
                lastCountAt = now
                return true
            }
        }
        return false
    }

    private companion object {
        const val TAG = "RootInput"
        const val DUPLICATE_WINDOW_MILLIS = 200L
    }
}