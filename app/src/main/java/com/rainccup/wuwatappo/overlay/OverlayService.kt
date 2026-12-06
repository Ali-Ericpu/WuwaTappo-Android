package com.rainccup.wuwatappo.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.widget.Toast
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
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
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform.getKoin

class OverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var composeView: ComposeView
    private lateinit var lifecycleOwner: OverlayLifecycleOwner
    private lateinit var viewModel: OverlayViewModel
    private var viewAdded = false
    private var dragging = false
    private var editMode = false
    private var editJob: Job? = null
    private var touchThrough = false
    private var appIsForeground = false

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
        }

        composeView = ComposeView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent {
                val state by viewModel.state.collectAsStateWithLifecycle()
                WuwaTheme(darkTheme = state.darkTheme) {
                    OverlayScreen(
                        state = state,
                        tapEvents = viewModel.tapEvents,
                        emoteEvents = viewModel.emoteEvents,
                        onTap = viewModel::tap,
                        onDrag = ::dragBy,
                        onDragEnd = ::onDragEnd,
                        onChest = viewModel::openChest,
                    )
                }
            }
        }
        windowManager.addView(composeView, params)
        viewAdded = true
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

    override fun onDestroy() {
        Log.i(TAG, "overlay destroyed")
        if (viewAdded) {
            runCatching { windowManager.removeView(composeView) }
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
            settings.overlaySize.collect { (widthDp, heightDp) ->
                params.width = dp(widthDp.coerceIn(SettingsRepository.MIN_OVERLAY_WIDTH_DP, SettingsRepository.MAX_OVERLAY_WIDTH_DP))
                params.height = dp(heightDp.coerceIn(SettingsRepository.MIN_OVERLAY_HEIGHT_DP, SettingsRepository.MAX_OVERLAY_HEIGHT_DP))
                updateLayout()
            }
        }
        serviceScope.launch {
            settings.overlayPosition.collect { position ->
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
            }.collectLatest { (touch, foreground) ->
                touchThrough = touch
                appIsForeground = foreground
                applyTouchFlags()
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
            delay(EDIT_MODE_MILLIS)
            editMode = false
            applyTouchFlags()
            Log.i(TAG, "overlay edit mode finished")
        }
    }

    private fun applyTouchFlags() {
        val notTouchable = (touchThrough || appIsForeground) && !editMode
        params.flags = if (notTouchable) {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        updateLayout()
        Log.d(TAG, "overlay notTouchable=$notTouchable editMode=$editMode")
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
        runCatching { windowManager.updateViewLayout(composeView, params) }
    }

    private fun defaultX(): Int {
        val metrics = resources.displayMetrics
        val widthPx = if (::params.isInitialized) params.width else dp(WIDTH_DP)
        return (metrics.widthPixels - widthPx - dp(12)).coerceAtLeast(0)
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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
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
