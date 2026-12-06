package com.rainccup.wuwatappo.accessibility

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform.getKoin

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

    override fun onServiceConnected() {
        super.onServiceConnected()
        val settings = getKoin().get<SettingsRepository>()
        scope.launch {
            settings.screenClickListen.distinctUntilChanged().collectLatest { enabled ->
                counting = enabled
                Log.i(TAG, "screen click listener enabled=$enabled")
            }
        }
        Log.i(TAG, "accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!counting || event?.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return
        val sourcePackage = event.packageName?.toString().orEmpty()
        if (sourcePackage == packageName) return
        getKoin().get<ClickCounter>().tap()
        val now = System.currentTimeMillis()
        if (now - lastLogAt > 5_000) {
            lastLogAt = now
            Log.d(TAG, "external click counted from $sourcePackage")
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "accessibility service interrupted")
    }

    override fun onDestroy() {
        scope.cancel()
        Log.i(TAG, "accessibility service destroyed")
        super.onDestroy()
    }

    private companion object {
        const val TAG = "ClickAccessibility"
    }
}
