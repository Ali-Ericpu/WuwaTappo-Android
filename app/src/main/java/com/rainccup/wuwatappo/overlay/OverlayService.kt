package com.rainccup.wuwatappo.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.rainccup.wuwatappo.MainActivity
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AppForegroundState
import com.rainccup.wuwatappo.core.data.AppearanceRepository
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.LootHistoryRepository
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.core.data.OverlayScaleState
import com.rainccup.wuwatappo.accessibility.ClickAccessibilityService
import com.rainccup.wuwatappo.core.data.FullscreenState
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.designsystem.theme.WuwaTheme
import com.rainccup.wuwatappo.core.network.ClickSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform.getKoin
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

class OverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var composeView: ComposeView
    private lateinit var lifecycleOwner: OverlayLifecycleOwner
    private lateinit var viewModel: OverlayViewModel
    private var viewAdded = false
    private var hostedInAccessibility = false
    private var dragging = false
    private var editMode = false
    private var editJob: Job? = null
    private var scalePersistJob: Job? = null
    private var scaleInitialized = false
    private var touchThrough = false
    private var appIsForeground = false
    private var hiddenForFullscreen = false
    private var lastScreenFrame: ScreenFrame? = null

    private val settings: SettingsRepository by lazy { getKoin().get() }
    private val appForeground: AppForegroundState by lazy { getKoin().get() }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForegroundCompat()
        if (!Settings.canDrawOverlays(this)) {
            closeOverlay()
            return
        }
        windowManager = getSystemService(WindowManager::class.java)
        lifecycleOwner = OverlayLifecycleOwner()
        lifecycleOwner.start()
        viewModel = ViewModelProvider(
            lifecycleOwner,
            viewModelFactory {
                initializer {
                    OverlayViewModel(
                        repository = getKoin().get<TappoRepository>(),
                        sessionRepository = getKoin().get<SessionRepository>(),
                        settings = getKoin().get<SettingsRepository>(),
                        appearanceRepository = getKoin().get<AppearanceRepository>(),
                        catalog = getKoin().get<AssetCatalogRepository>(),
                        names = getKoin().get<NameRepository>(),
                        clickCounter = getKoin().get<ClickCounter>(),
                        lootHistory = getKoin().get<LootHistoryRepository>(),
                        socket = getKoin().get<ClickSocket>(),
                    )
                }
            },
        )[OverlayViewModel::class.java]

        params = WindowManager.LayoutParams(
            dp(WIDTH_DP),
            dp(HEIGHT_DP),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = defaultX()
            y = dp(DEFAULT_Y_DP)
            // 触摸穿透只改变输入属性，不能影响窗口/内容透明度。
            alpha = 1f
            dimAmount = 0f
        }
        lastScreenFrame = screenFrame()

        composeView = ComposeView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val scale = state.overlayScale
                WuwaTheme(darkTheme = state.darkTheme) {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        OverlayScreen(
                            state = state,
                            tapEvents = viewModel.tapEvents,
                            emoteEvents = viewModel.emoteEvents,
                            onTap = viewModel::tap,
                            onDrag = { dx, dy -> dragBy(dx * scale, dy * scale) },
                            onDragEnd = ::onDragEnd,
                            onChest = viewModel::openChest,
                            modifier = Modifier
                                .requiredSize(WIDTH_DP.dp, HEIGHT_DP.dp)
                                .scale(scale),
                        )
                    }
                }
            }
        }
        windowManager.addView(composeView, params)
        viewAdded = true
        ClickAccessibilityService.hostListener = { serviceScope.launch { applyTouchFlags() } }
        Log.i(TAG, "overlay attached at x=${params.x}, y=${params.y}, ${params.width}x${params.height}")
        observeSettings()

        serviceScope.launch {
            viewModel.closeEvents.collect { closeOverlay() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> closeOverlay()
            ACTION_RESET -> resetPosition()
            ACTION_EDIT -> enterEditMode()
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::params.isInitialized) return
        val oldFrame = lastScreenFrame ?: return
        val newFrame = screenFrame()
        if (newFrame.width <= 0 || newFrame.height <= 0) return
        if (newFrame == oldFrame) return
        val oldUsableWidth = (oldFrame.width - oldFrame.left - oldFrame.right).coerceAtLeast(1)
        val oldUsableHeight = (oldFrame.height - oldFrame.top - oldFrame.bottom).coerceAtLeast(1)
        val newUsableWidth = (newFrame.width - newFrame.left - newFrame.right).coerceAtLeast(1)
        val newUsableHeight = (newFrame.height - newFrame.top - newFrame.bottom).coerceAtLeast(1)
        // 相对位置按去掉状态栏/导航栏后的可用区域计算。
        val relativeX = (params.x - oldFrame.left).toFloat() / oldUsableWidth
        // 以悬浮窗底边为锚点，避免旋转后因窗口高度变化产生上下偏移。
        val relativeBottom = (params.y + params.height - oldFrame.top).toFloat() / oldUsableHeight
        params.x = (newFrame.left + relativeX * newUsableWidth).roundToInt()
        params.y = (newFrame.top + relativeBottom * newUsableHeight).roundToInt() - params.height
        lastScreenFrame = newFrame
        updateLayout()
        serviceScope.launch { settings.setOverlayPosition(params.x, params.y) }
        Log.i(
            TAG,
            "overlay moved for rotation: ${params.x},${params.y} " +
                "usable=${newUsableWidth}x$newUsableHeight " +
                "insets=${newFrame.left}/${newFrame.top}/${newFrame.right}/${newFrame.bottom}",
        )
    }

    override fun onDestroy() {
        Log.i(TAG, "overlay destroyed")
        ClickAccessibilityService.hostListener = null
        if (viewAdded) {
            if (hostedInAccessibility) {
                ClickAccessibilityService.instance?.removeOverlay(composeView)
            } else {
                runCatching { windowManager.removeView(composeView) }
            }
            viewAdded = false
        }
        lifecycleOwner.destroy()
        editJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * 不限制在屏幕内，允许用户把悬浮窗拖出屏幕；位置在拖拽结束时持久化。
     */
    private fun dragBy(dx: Float, dy: Float) {
        if (!viewAdded) return
        dragging = true
        params.x += dx.toInt()
        params.y += dy.toInt()
        updateLayout()
    }

    private fun onDragEnd() {
        dragging = false
        val x = params.x
        val y = params.y
        serviceScope.launch { settings.setOverlayPosition(x, y) }
        Log.d(TAG, "overlay position persisted: $x,$y")
    }

    private fun observeSettings() {
        serviceScope.launch {
            settings.overlayScale.distinctUntilChanged().collect { OverlayScaleState.update(it) }
        }
        serviceScope.launch {
            OverlayScaleState.scale.collect { scale ->
                val newWidth = (dp(WIDTH_DP) * scale).roundToInt()
                val newHeight = (dp(HEIGHT_DP) * scale).roundToInt()
                if (scaleInitialized) {
                    // 以窗口中心为锚点，缩放时保持中心位置不变。
                    params.x += (params.width - newWidth) / 2
                    params.y += (params.height - newHeight) / 2
                } else {
                    // 首次读取持久化 scale 时只恢复窗口尺寸，位置交给 overlayPosition。
                    scaleInitialized = true
                }
                params.width = newWidth
                params.height = newHeight
                updateLayout()
                // 无极拖动期间只更新预览，停止约 250ms 后再落位置，避免 DataStore 抖动。
                scalePersistJob?.cancel()
                scalePersistJob = serviceScope.launch {
                    delay(250)
                    settings.setOverlayPosition(params.x, params.y)
                }
            }
        }
        serviceScope.launch {
            settings.overlayPosition.distinctUntilChanged().collect { position ->
                if (dragging) return@collect
                if (position == null) {
                    params.x = defaultX()
                    params.y = dp(DEFAULT_Y_DP)
                } else {
                    params.x = position.first
                    params.y = position.second
                }
                updateLayout()
            }
        }
        serviceScope.launch {
            combine(settings.overlayTouchThrough, appForeground.foreground) { touch, foreground ->
                touch to foreground
            }.collectLatest { [touch, foreground] ->
                touchThrough = touch
                appIsForeground = foreground
                applyTouchFlags()
            }
        }
        serviceScope.launch {
            combine(settings.overlayAutoHideFullscreen, FullscreenState.fullscreen) { enabled, fullscreen ->
                enabled && fullscreen
            }.collectLatest { hidden ->
                hiddenForFullscreen = hidden
                composeView.visibility = if (hidden) View.GONE else View.VISIBLE
                applyTouchFlags()
                Log.i(TAG, "overlay fullscreen auto-hide=$hidden")
            }
        }
    }

    /**
     * 应用内默认让悬浮窗穿透，避免挡住首页按钮；这个短暂的编辑模式允许用户在应用内拖动它。
     */
    private fun enterEditMode() {
        editJob?.cancel()
        editMode = true
        applyTouchFlags()
        Toast.makeText(this, R.string.overlay_edit_hint, Toast.LENGTH_SHORT).show()
        Log.i(TAG, "overlay edit mode enabled")
        editJob = serviceScope.launch {
            delay(EDIT_MODE_MILLIS.milliseconds)
            editMode = false
            applyTouchFlags()
            Log.i(TAG, "overlay edit mode finished")
        }
    }

    private fun applyTouchFlags() {
        val notTouchable = (touchThrough || appIsForeground || hiddenForFullscreen) && !editMode
        // Android 12+ caps alpha of an untrusted SAW containing FLAG_NOT_TOUCHABLE.
        // Accessibility overlay is trusted, so use it while touch-through is active.
        val useAccessibilityHost = notTouchable && ClickAccessibilityService.instance != null
        if (viewAdded && useAccessibilityHost != hostedInAccessibility) {
            reattachWindow(useAccessibilityHost)
        }
        params.flags = if (notTouchable) {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        params.alpha = 1f
        params.dimAmount = 0f
        updateLayout()
        Log.d(TAG, "overlay notTouchable=$notTouchable editMode=$editMode accessibilityHost=$hostedInAccessibility")
    }

    private fun reattachWindow(accessibility: Boolean) {
        val host = ClickAccessibilityService.instance
        if (accessibility && host == null) return
        if (hostedInAccessibility) {
            host?.removeOverlay(composeView)
        } else {
            runCatching { windowManager.removeView(composeView) }
        }
        viewAdded = false
        params.type = if (accessibility) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val added = runCatching {
            if (accessibility) {
                host!!.addOverlay(composeView, params)
            } else {
                windowManager.addView(composeView, params)
            }
        }.isSuccess
        if (added) {
            viewAdded = true
            hostedInAccessibility = accessibility
        } else {
            params.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            runCatching { windowManager.addView(composeView, params) }
                .onSuccess {
                    viewAdded = true
                    hostedInAccessibility = false
                }
            Log.w(TAG, "accessibility host failed, fallback to SAW")
        }
    }

    private fun resetPosition() {
        serviceScope.launch {
            settings.resetOverlayPosition()
            params.x = defaultX()
            params.y = dp(DEFAULT_Y_DP)
            updateLayout()
            Log.i(TAG, "overlay position reset")
        }
    }

    private fun updateLayout() {
        if (!viewAdded) return
        val host = ClickAccessibilityService.instance
        if (hostedInAccessibility && host != null) {
            runCatching { host.updateOverlay(composeView, params) }
        } else {
            runCatching { windowManager.updateViewLayout(composeView, params) }
        }
    }

    private fun defaultX(): Int {
        val frame = screenFrame()
        val widthPx = if (::params.isInitialized) params.width else dp(WIDTH_DP)
        return (frame.width - frame.right - widthPx - dp(12)).coerceAtLeast(0)
    }

    /**
     * 悬浮窗坐标基于整块屏幕；相对位置计算时去掉状态栏/导航栏 insets，
     * 避免横竖屏切换后状态栏高度变化导致位置偏移。
     */
    private fun screenFrame(): ScreenFrame {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars(),
            )
            return ScreenFrame(
                width = bounds.width(),
                height = bounds.height(),
                left = insets.left,
                top = insets.top,
                right = insets.right,
                bottom = insets.bottom,
            )
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY))
            ?.getRealMetrics(metrics)
        val statusBar = resources.getIdentifier("status_bar_height", "dimen", "android")
            .takeIf { it > 0 }
            ?.let { resources.getDimensionPixelSize(it) }
            ?: 0
        val navBar = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            .takeIf { it > 0 }
            ?.let { resources.getDimensionPixelSize(it) }
            ?: 0
        return ScreenFrame(
            width = metrics.widthPixels,
            height = metrics.heightPixels,
            left = 0,
            top = statusBar,
            right = 0,
            bottom = navBar,
        )
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }

    private fun closeOverlay() {
        serviceScope.launch {
            settings.setOverlayEnabled(false)
            stopSelf()
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.overlay_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.overlay_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundCompat() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val resetIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayService::class.java).setAction(ACTION_RESET),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val editIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, OverlayService::class.java).setAction(ACTION_EDIT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.overlay_edit_position), editIntent)
            .addAction(0, getString(R.string.overlay_reset_position), resetIntent)
            .addAction(0, getString(R.string.overlay_close), stopIntent)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        const val CHANNEL_ID = "overlay"
        const val NOTIFICATION_ID = 7
        const val WIDTH_DP = SettingsRepository.DEFAULT_OVERLAY_WIDTH_DP
        const val HEIGHT_DP = SettingsRepository.DEFAULT_OVERLAY_HEIGHT_DP
        const val DEFAULT_Y_DP = 120
        const val TAG = "OverlayService"
        const val ACTION_STOP = "com.rainccup.wuwatappo.action.STOP_OVERLAY"
        const val ACTION_RESET = "com.rainccup.wuwatappo.action.RESET_OVERLAY"
        const val ACTION_EDIT = "com.rainccup.wuwatappo.action.EDIT_OVERLAY"
        const val EDIT_MODE_MILLIS = 15_000L
    }
}

private data class ScreenFrame(
    val width: Int,
    val height: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    fun start() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        registry.currentState = Lifecycle.State.STARTED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
