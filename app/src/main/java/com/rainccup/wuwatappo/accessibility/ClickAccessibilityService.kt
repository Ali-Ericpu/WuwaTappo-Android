package com.rainccup.wuwatappo.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.FullscreenState
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform.getKoin
import kotlin.time.Duration.Companion.milliseconds

/**
 * 可选的全局点击监听。
 *
 * Android 没有公开的全局原始触摸 API，这里通过无障碍服务接收
 * TYPE_VIEW_CLICKED 事件，统计其他应用里可点击控件的点击。
 * 游戏内的原始触摸通常不会产生该事件；开启前需在系统无障碍设置中授权。
 */
class ClickAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var counting = false

    private var lastLogAt = 0L

    private val overlayWindowManager: WindowManager by lazy {
        getSystemService(WINDOW_SERVICE) as WindowManager
    }

    fun addOverlay(view: View, params: WindowManager.LayoutParams) {
        overlayWindowManager.addView(view, params)
    }

    fun updateOverlay(view: View, params: WindowManager.LayoutParams) {
        overlayWindowManager.updateViewLayout(view, params)
    }

    fun removeOverlay(view: View) {
        runCatching { overlayWindowManager.removeView(view) }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        hostListener?.invoke()
        val settings = getKoin().get<SettingsRepository>()
        scope.launch {
            settings.screenClickListen.distinctUntilChanged().collectLatest { enabled ->
                counting = enabled
                Telemetry.event("accessibility.click_listen", "enabled" to enabled)
                AppLog.i(TAG, "screen click listener enabled=$enabled")
            }
        }
        scope.launch {
            delay(500.milliseconds)
            updateFullscreen()
        }
        Telemetry.event("accessibility.connected")
        AppLog.i(TAG, "accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            type == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            updateFullscreen()
        }
        if (!counting || type != AccessibilityEvent.TYPE_VIEW_CLICKED) return
        val sourcePackage = event.packageName?.toString().orEmpty()
        if (sourcePackage == packageName) return
        getKoin().get<ClickCounter>().tap()
        val now = System.currentTimeMillis()
        if (now - lastLogAt > 5_000) {
            lastLogAt = now
            AppLog.d(TAG, "external click counted from $sourcePackage")
        }
    }

    /**
     * 通过当前激活应用窗口是否铺满屏幕、且没有状态栏/导航栏窗口来判断全屏。
     * 无障碍读取窗口内容的能力由 accessibility_service_config.xml 开启。
     */
    private fun updateFullscreen() {
        val allWindows = runCatching { windows }.getOrNull()
        if (allWindows.isNullOrEmpty()) {
            FullscreenState.update(false)
            return
        }
        val active = allWindows.firstOrNull {
            it.isActive && it.type == AccessibilityWindowInfo.TYPE_APPLICATION
        }
        val activePackage = runCatching {
            active?.root?.packageName?.toString()
        }.getOrNull()
        if (active == null || activePackage == packageName) {
            FullscreenState.update(false)
            return
        }
        val bounds = Rect()
        active.getBoundsInScreen(bounds)
        val metrics = resources.displayMetrics
        val coversScreen = bounds.width() >= metrics.widthPixels * 0.98f &&
            bounds.height() >= metrics.heightPixels * 0.98f
        val barLimit = (metrics.heightPixels * 0.2f).toInt()
        val hasSystemBars = allWindows.any { window ->
            if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) return@any false
            val bar = Rect()
            window.getBoundsInScreen(bar)
            bar.height() in 1..barLimit &&
                (bar.top <= 0 || bar.bottom >= metrics.heightPixels)
        }
        val fullscreen = coversScreen && !hasSystemBars
        if (FullscreenState.fullscreen.value != fullscreen) {
            Telemetry.event("accessibility.fullscreen", "fullscreen" to fullscreen)
            AppLog.i(
                TAG,
                "fullscreen=$fullscreen package=$activePackage bounds=$bounds",
            )
        }
        FullscreenState.update(fullscreen)
    }

    override fun onInterrupt() {
        AppLog.d(TAG, "accessibility service interrupted")
    }

    override fun onDestroy() {
        FullscreenState.update(false)
        if (instance === this) instance = null
        hostListener?.invoke()
        scope.cancel()
        Telemetry.event("accessibility.destroyed")
        AppLog.i(TAG, "accessibility service destroyed")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ClickAccessibility"

        @Volatile
        var instance: ClickAccessibilityService? = null
            private set

        @Volatile
        var hostListener: (() -> Unit)? = null
    }
}