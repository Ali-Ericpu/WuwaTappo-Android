package com.rainccup.wuwatappo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.core.designsystem.theme.WuwaTheme
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.update.UpdateNotifications
import com.rainccup.wuwatappo.navigation.WuwaNavHost
import com.rainccup.wuwatappo.overlay.OverlayService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform.getKoin
import org.koin.compose.viewmodel.koinViewModel
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 单 Activity 宿主：负责 edge-to-edge、主题切换、导航容器与悬浮窗的启动时机。
 *
 * 悬浮窗只在用户之前开启过、且系统已授予「显示在其他应用上层」时自动恢复；
 * Android 13+ 还会先请求通知权限，被拒绝时仍然启动前台服务，只是不显示常驻通知。
 */
class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        Telemetry.event("permission.notification", "granted" to granted)
        startOverlayServiceIfAllowed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val initialTab = if (intent.action == UpdateNotifications.ACTION_OPEN_UPDATE) {
            "settings"
        } else if (BuildConfig.DEBUG) {
            intent.getStringExtra(EXTRA_TAB)
        } else {
            null
        }
        Telemetry.event("activity.create", "tab" to (initialTab ?: "default"))
        AppLog.i(TAG, "MainActivity created, initialTab=${initialTab ?: "default"}")

        lifecycleScope.launch {
            val settingsRepository = getKoin().get<SettingsRepository>()
            val overlayEnabled = settingsRepository.overlayEnabled.first()
            val roomOverlayEnabled = settingsRepository.roomOverlayEnabled.first()
            if ((overlayEnabled || roomOverlayEnabled) && Settings.canDrawOverlays(this@MainActivity)) {
                if (needsNotificationPermission()) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    startOverlayServiceIfAllowed()
                }
            }
        }
        setContent {
            val appViewModel: AppViewModel = koinViewModel()
            val darkTheme by appViewModel.darkTheme.collectAsStateWithLifecycle(initialValue = false)
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }
            WuwaTheme(darkTheme = darkTheme) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MiuixTheme.colorScheme.background),
                ) {
                    WuwaNavHost(appViewModel = appViewModel, initialTab = initialTab)
                }
            }
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED

    private fun startOverlayServiceIfAllowed() {
        if (!Settings.canDrawOverlays(this)) {
            AppLog.w(TAG, "overlay auto-start skipped: permission missing")
            return
        }
        AppLog.i(TAG, "starting overlay service")
        Telemetry.event("overlay.auto_start")
        ContextCompat.startForegroundService(
            this,
            Intent(this, OverlayService::class.java),
        )
    }

    private companion object {
        const val EXTRA_TAB = "dsh_tab"
        const val TAG = "MainActivity"
    }
}