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
import android.hardware.input.InputManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
import com.rainccup.wuwatappo.accessibility.ClickAccessibilityService
import com.rainccup.wuwatappo.core.data.AppForegroundState
import com.rainccup.wuwatappo.core.data.AppearanceRepository
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.BackgroundRewardStore
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.FullscreenState
import com.rainccup.wuwatappo.core.data.LootHistoryRepository
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.core.data.OverlayScaleState
import com.rainccup.wuwatappo.core.data.RoomOverlayEditState
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.designsystem.theme.WuwaTheme
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.network.ClickSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform.getKoin
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * 悬浮窗前台服务。
 *
 * 窗口始终按最大缩放尺寸创建，缩放只作用于 Compose 内容，避免 WindowManager
 * resize 造成位置跳动。应用在前台、触摸穿透或全屏自动隐藏时，窗口会被切到无障碍
 * 宿主（TYPE_ACCESSIBILITY_OVERLAY），因为 Android 12+ 会限制普通悬浮窗的透明度。
 *
 * 服务生命周期、窗口重挂载和通知开关都会写入诊断日志，方便用户反馈「悬浮窗消失/
 * 无法点击」这类问题。
 */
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
    private var touchThrough = false
    private var appIsForeground = false
    private var hiddenForFullscreen = false
    private var notificationVisible = true
    private var showNotification = true
    private var lastScreenFrame: ScreenFrame? = null
    private lateinit var roomParams: WindowManager.LayoutParams
    private lateinit var roomView: ComposeView
    private var roomViewAdded = false
    private var roomHostedInAccessibility = false
    private var ownOverlayEnabled = false
    private var roomOverlayActive = false

    @Volatile
    private var portraitPosition: Pair<Int, Int>? = null

    @Volatile
    private var landscapePosition: Pair<Int, Int>? = null

    private val settings: SettingsRepository by lazy { getKoin().get() }
    private val appForeground: AppForegroundState by lazy { getKoin().get() }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForegroundCompat()
        if (!Settings.canDrawOverlays(this)) {
            AppLog.w(TAG, "overlay permission missing, closing service")
            Telemetry.event("overlay.permission_missing")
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
                        backgroundRewards = getKoin().get<BackgroundRewardStore>(),
                        appForeground = getKoin().get<AppForegroundState>(),
                    )
                }
            },
        )[OverlayViewModel::class.java]

        // 窗口始终按最大缩放尺寸创建，缩放只改变 Compose 内容，
        // 从而彻底避免 WindowManager resize 造成的跳动和卡顿。
        params = WindowManager.LayoutParams(
            (dp(WIDTH_DP) * SettingsRepository.MAX_OVERLAY_SCALE).roundToInt(),
            (dp(HEIGHT_DP) * SettingsRepository.MAX_OVERLAY_SCALE).roundToInt(),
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
        pushOwnOverlayGeometry()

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
                            onDismissReward = viewModel::dismissReward,
                            modifier = Modifier
                                .requiredSize(WIDTH_DP.dp, HEIGHT_DP.dp)
                                .scale(scale),
                        )
                    }
                }
            }
        }
        // 联机玩家全屏悬浮窗：默认整窗触摸穿透，只有编辑模式才可交互。
        roomParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            alpha = 1f
            dimAmount = 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
        roomView = ComposeView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent {
                val roomState by viewModel.roomOverlayState.collectAsStateWithLifecycle()
                WuwaTheme(darkTheme = roomState.darkTheme) {
                    RoomOverlayScreen(
                        state = roomState,
                        onMove = viewModel::moveRoomOverlayMember,
                        onCommit = viewModel::commitRoomOverlayPositions,
                        onExitEdit = { RoomOverlayEditState.update(false) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        ClickAccessibilityService.hostListener = {
            serviceScope.launch { onAccessibilityHostChanged() }
        }
        observeSettings()

        serviceScope.launch {
            viewModel.closeEvents.collect { closeOverlay() }
        }
        // 只关心窗口显隐/编辑模式变化，拖动位置更新不需要重建窗口。
        serviceScope.launch {
            viewModel.roomOverlayState
                .map { it.active to it.editing }
                .distinctUntilChanged()
                .collect { syncRoomOverlayWindow(viewModel.roomOverlayState.value) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 服务已在运行时再次 startForegroundService()，系统仍要求本次启动调用
        // startForeground()；即使用户隐藏了通知，也必须先满足该要求再隐藏。
        startForegroundCompat()
        if (!showNotification) applyNotificationVisibility(false)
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
        val toLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        val saved = if (toLandscape) landscapePosition else portraitPosition
        if (saved != null) {
            // 保存的是用户实际拖动后的 view 坐标，恢复时不再做负坐标钳制，
            // 否则会与 Compose 内容位置产生偏移。边界只用于首次换算的 fallback。
            params.x = saved.first
            params.y = saved.second
            AppLog.i(TAG, "overlay restored saved position: ${params.x},${params.y} landscape=$toLandscape")
        } else {
            val oldUsableWidth = (oldFrame.width - oldFrame.left - oldFrame.right).coerceAtLeast(1)
            val oldUsableHeight = (oldFrame.height - oldFrame.top - oldFrame.bottom).coerceAtLeast(1)
            val newUsableWidth = (newFrame.width - newFrame.left - newFrame.right).coerceAtLeast(1)
            val newUsableHeight = (newFrame.height - newFrame.top - newFrame.bottom).coerceAtLeast(1)
            // 相对位置按去掉状态栏/导航栏后的可用区域计算。
            val relativeX = (params.x - oldFrame.left).toFloat() / oldUsableWidth
            // 以悬浮窗底边为锚点，保留用户原本放置的相对底部位置。
            val relativeBottom = (params.y + params.height - oldFrame.top).toFloat() / oldUsableHeight
            val targetX = (newFrame.left + relativeX * newUsableWidth).roundToInt()
            val targetY = (newFrame.top + relativeBottom * newUsableHeight).roundToInt() - params.height
            // 窗口按最大缩放尺寸创建，横屏可用高度可能小于窗口高度；
            // 限制在系统栏以内，避免整体跑到屏幕外。
            val clamped = clampPosition(targetX, targetY, newFrame)
            params.x = clamped.first
            params.y = clamped.second
            // 竖屏/横屏各存一份，旋转后下次直接回到该方向的位置。
            if (toLandscape) {
                landscapePosition = params.x to params.y
                serviceScope.launch { settings.setOverlayLandscapePosition(params.x, params.y) }
            } else {
                portraitPosition = params.x to params.y
                serviceScope.launch { settings.setOverlayPosition(params.x, params.y) }
            }
        }
        lastScreenFrame = newFrame
        updateLayout()
        pushOwnOverlayGeometry(landscape = toLandscape)
        AppLog.i(
            TAG,
            "overlay moved for rotation: ${params.x},${params.y} landscape=$toLandscape",
        )
    }

    override fun onDestroy() {
        Telemetry.event("overlay.destroyed")
        AppLog.i(TAG, "overlay destroyed")
        ClickAccessibilityService.hostListener = null
        if (viewAdded) {
            if (hostedInAccessibility) {
                ClickAccessibilityService.instance?.removeOverlay(composeView)
            } else {
                runCatching { windowManager.removeView(composeView) }
            }
            viewAdded = false
        }
        if (roomViewAdded) {
            if (roomHostedInAccessibility) {
                ClickAccessibilityService.instance?.removeOverlay(roomView)
            } else {
                runCatching { windowManager.removeView(roomView) }
            }
            roomViewAdded = false
        }
        RoomOverlayEditState.update(false)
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
        val landscape = isLandscape()
        if (landscape) {
            landscapePosition = x to y
        } else {
            portraitPosition = x to y
        }
        serviceScope.launch {
            if (landscape) {
                settings.setOverlayLandscapePosition(x, y)
            } else {
                settings.setOverlayPosition(x, y)
            }
        }
        AppLog.d(TAG, "overlay position persisted: $x,$y landscape=$landscape")
        pushOwnOverlayGeometry(landscape = landscape)
    }

    private fun pushOwnOverlayGeometry(landscape: Boolean = isLandscape()) {
        if (!::viewModel.isInitialized || !::params.isInitialized) return
        val frame = screenFrame()
        viewModel.updateOwnOverlayGeometry(
            OwnOverlayGeometry(
                screenWidth = frame.width,
                screenHeight = frame.height,
                windowWidth = params.width,
                windowHeight = params.height,
                positionX = params.x,
                positionY = params.y,
                originX = frame.left,
                originY = frame.top,
                landscape = landscape,
            )
        )
    }

    private fun observeSettings() {
        serviceScope.launch {
            settings.overlayScale.distinctUntilChanged().collect { OverlayScaleState.update(it) }
        }
        serviceScope.launch {
            settings.overlayPosition.distinctUntilChanged().collect { position ->
                portraitPosition = position
                if (dragging || isLandscape()) return@collect
                if (position == null) {
                    applyPosition(defaultX(), dp(DEFAULT_Y_DP))
                } else {
                    applyPosition(position.first, position.second)
                }
            }
        }
        serviceScope.launch {
            settings.overlayLandscapePosition.distinctUntilChanged().collect { position ->
                landscapePosition = position
                if (dragging || !isLandscape()) return@collect
                position?.let { applyPosition(it.first, it.second) }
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
            settings.overlayEnabled.distinctUntilChanged().collect { enabled ->
                ownOverlayEnabled = enabled
                if (enabled && !viewAdded) addMainWindow()
                applyTouchFlags()
            }
        }
        serviceScope.launch {
            combine(settings.overlayAutoHideFullscreen, FullscreenState.fullscreen) { enabled, fullscreen ->
                enabled && fullscreen
            }.collectLatest { hidden ->
                hiddenForFullscreen = hidden
                if (hidden && RoomOverlayEditState.editing.value) {
                    RoomOverlayEditState.update(false)
                }
                applyTouchFlags()
                syncRoomOverlayWindow(viewModel.roomOverlayState.value)
                Telemetry.event("overlay.fullscreen_hidden", "hidden" to hidden)
                AppLog.i(TAG, "overlay fullscreen auto-hide=$hidden")
            }
        }
        serviceScope.launch {
            settings.overlayNotification.distinctUntilChanged().collect { show ->
                applyNotificationVisibility(show)
            }
        }
    }

    /**
     * 应用内默认让悬浮窗穿透，避免挡住首页按钮；这个短暂的编辑模式允许用户在应用内拖动它。
     */
    private fun enterEditMode() {
        if (roomOverlayActive) {
            Telemetry.event("overlay.room_edit_mode", "enabled" to true)
            RoomOverlayEditState.update(true)
            return
        }
        editJob?.cancel()
        editMode = true
        applyTouchFlags()
        Toast.makeText(this, R.string.overlay_edit_hint, Toast.LENGTH_SHORT).show()
        Telemetry.event("overlay.edit_mode", "enabled" to true)
        AppLog.i(TAG, "overlay edit mode enabled")
        editJob = serviceScope.launch {
            delay(EDIT_MODE_MILLIS.milliseconds)
            editMode = false
            applyTouchFlags()
            Telemetry.event("overlay.edit_mode", "enabled" to false)
            AppLog.i(TAG, "overlay edit mode finished")
        }
    }

    private fun applyTouchFlags() {
        // 全屏联机桌宠可见时不单独渲染自己的桌宠悬浮窗；主悬浮窗开关关闭时同样隐藏。
        val visible = ownOverlayEnabled && !hiddenForFullscreen && !roomOverlayActive
        if (::composeView.isInitialized) {
            composeView.visibility = if (visible) View.VISIBLE else View.GONE
        }
        val notTouchable = !visible || ((touchThrough || appIsForeground) && !editMode)
        // Android 12+ caps alpha of an untrusted SAW containing FLAG_NOT_TOUCHABLE.
        // 使用无障碍宿主时可避免该限制；固定在无障碍可用时使用，而不是随
        // 前台/后台切换反复 remove/addView，否则会闪一下。
        val useAccessibilityHost = ClickAccessibilityService.instance != null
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
        AppLog.d(TAG, "overlay visible=$visible notTouchable=$notTouchable editMode=$editMode accessibilityHost=$hostedInAccessibility")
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
            AppLog.w(TAG, "accessibility host failed, fallback to SAW")
            Telemetry.event("overlay.host_fallback")
        }
    }

    private fun resetPosition() {
        serviceScope.launch {
            settings.resetOverlayPosition()
            portraitPosition = null
            landscapePosition = null
            params.x = defaultX()
            params.y = dp(DEFAULT_Y_DP)
            updateLayout()
            pushOwnOverlayGeometry()
            AppLog.i(TAG, "overlay position reset")
        }
    }

    /** 把位置限制在系统栏以内的可交互区域。 */
    private fun clampPosition(x: Int, y: Int, frame: ScreenFrame = screenFrame()): Pair<Int, Int> {
        val minX = frame.left
        val maxX = (frame.width - frame.right - params.width).coerceAtLeast(minX)
        val minY = frame.top
        val maxY = (frame.height - frame.bottom - params.height).coerceAtLeast(minY)
        return x.coerceIn(minX, maxX) to y.coerceIn(minY, maxY)
    }

    private fun applyPosition(x: Int, y: Int) {
        if (!::params.isInitialized) return
        // 普通拖动和恢复保存位置都允许拖出屏幕；只有无保存位置时的旋转换算才 clamp。
        params.x = x
        params.y = y
        updateLayout()
        pushOwnOverlayGeometry()
    }

    private fun isLandscape(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun updateLayout() {
        if (!viewAdded) return
        val host = ClickAccessibilityService.instance
        if (hostedInAccessibility && host != null) {
            runCatching { host.updateOverlay(composeView, params) }
        } else {
            runCatching { windowManager.updateViewLayout(composeView, params) }
        }
    }

    private fun addMainWindow() {
        val accessibilityHost = ClickAccessibilityService.instance
        val addedToAccessibility = accessibilityHost != null && runCatching {
            params.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            accessibilityHost.addOverlay(composeView, params)
        }.isSuccess
        if (addedToAccessibility) {
            viewAdded = true
            hostedInAccessibility = true
        } else {
            params.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            runCatching { windowManager.addView(composeView, params) }
                .onSuccess {
                    viewAdded = true
                    hostedInAccessibility = false
                }
                .onFailure {
                    AppLog.w(TAG, "failed to attach overlay", it)
                    Telemetry.event("overlay.attach_failed")
                }
        }
        if (viewAdded) {
            AppLog.i(TAG, "overlay attached at x=${params.x}, y=${params.y}, ${params.width}x${params.height}")
            Telemetry.event(
                "overlay.attached",
                "x" to params.x,
                "y" to params.y,
                "width" to params.width,
                "height" to params.height,
            )
        }
    }

    private fun onAccessibilityHostChanged() {
        applyTouchFlags()
        syncRoomOverlayWindow(viewModel.roomOverlayState.value)
    }

    /**
     * 同步全屏联机桌宠窗口：功能开启且身处房间时挂载；自己桌宠的窗口在此时隐藏。
     * 编辑状态只更新窗口触摸标志，无超时，由用户显式退出。
     */
    private fun syncRoomOverlayWindow(state: RoomOverlayUiState) {
        roomOverlayActive = state.active
        applyTouchFlags()
        if (!state.active) {
            removeRoomWindow()
            return
        }
        val useAccessibilityHost = ClickAccessibilityService.instance != null
        if (roomViewAdded && useAccessibilityHost != roomHostedInAccessibility) {
            removeRoomWindow()
        }
        if (!roomViewAdded) {
            addRoomWindow(useAccessibilityHost)
            if (!roomViewAdded) return
        }
        applyRoomWindowState(state)
    }

    private fun addRoomWindow(accessibility: Boolean) {
        val host = ClickAccessibilityService.instance
        val useAccessibility = accessibility && host != null
        roomParams.type = if (useAccessibility) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val added = runCatching {
            if (useAccessibility) host.addOverlay(roomView, roomParams)
            else windowManager.addView(roomView, roomParams)
        }.isSuccess
        if (added) {
            roomViewAdded = true
            roomHostedInAccessibility = useAccessibility
        } else {
            roomParams.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            val fallback = runCatching { windowManager.addView(roomView, roomParams) }.isSuccess
            roomViewAdded = fallback
            roomHostedInAccessibility = false
            AppLog.w(TAG, "room overlay attach failed, fallback=$fallback")
            Telemetry.event("overlay.room_attach", "ok" to fallback)
        }
    }

    private fun removeRoomWindow() {
        if (!roomViewAdded) return
        if (roomHostedInAccessibility) {
            ClickAccessibilityService.instance?.removeOverlay(roomView)
        } else {
            runCatching { windowManager.removeView(roomView) }
        }
        roomViewAdded = false
    }

    private fun applyRoomWindowState(state: RoomOverlayUiState) {
        val hidden = hiddenForFullscreen
        roomView.visibility = if (hidden) View.GONE else View.VISIBLE
        val editing = state.editing && !hidden
        val notTouchable = !editing
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        roomParams.flags = if (notTouchable) {
            baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            baseFlags
        }
        // Android 12+ 非可信 SAW 在不可触摸时须把窗口不透明度压到系统上限内才能穿透；
        // 无障碍宿主不受该限制。
        roomParams.alpha = when {
            roomHostedInAccessibility -> 1f
            !notTouchable -> 1f
            else -> maxObscuringOpacity()
        }
        updateRoomLayout()
        AppLog.d(
            TAG,
            "room overlay editing=$editing hidden=$hidden touchThrough=$notTouchable accessibilityHost=$roomHostedInAccessibility",
        )
    }

    private fun maxObscuringOpacity(): Float {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 1f
        return runCatching {
            getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
        }.getOrElse { 0.8f }
    }

    private fun updateRoomLayout() {
        if (!roomViewAdded) return
        val host = ClickAccessibilityService.instance
        if (roomHostedInAccessibility && host != null) {
            runCatching { host.updateOverlay(roomView, roomParams) }
        } else {
            runCatching { windowManager.updateViewLayout(roomView, roomParams) }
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
        val bars = if (::composeView.isInitialized) {
            runCatching {
                ViewCompat.getRootWindowInsets(composeView)
                    ?.getInsets(WindowInsetsCompat.Type.systemBars())
            }.getOrNull()
        } else {
            null
        }
        return ScreenFrame(
            width = metrics.widthPixels,
            height = metrics.heightPixels,
            left = bars?.left ?: 0,
            top = bars?.top ?: 0,
            right = bars?.right ?: 0,
            bottom = bars?.bottom ?: 0,
        )
    }

    private fun closeOverlay() {
        Telemetry.event("overlay.close", "drag" to dragging)
        RoomOverlayEditState.update(false)
        serviceScope.launch {
            settings.setOverlayEnabled(false)
            settings.setRoomOverlayEnabled(false)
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

    private fun applyNotificationVisibility(show: Boolean) {
        showNotification = show
        if (show == notificationVisible) return
        if (show) {
            Telemetry.event("overlay.notification", "visible" to true)
            startForegroundCompat()
        } else {
            notificationVisible = false
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            Telemetry.event("overlay.notification", "visible" to false)
            AppLog.i(TAG, "overlay notification removed")
        }
    }

    private fun startForegroundCompat() {
        notificationVisible = true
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
    private val savedStateController = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle
        field = LifecycleRegistry(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    fun start() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycle.currentState = Lifecycle.State.STARTED
    }

    fun destroy() {
        lifecycle.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
