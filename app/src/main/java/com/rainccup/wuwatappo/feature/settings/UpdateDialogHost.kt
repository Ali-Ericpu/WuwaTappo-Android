package com.rainccup.wuwatappo.feature.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.BuildConfig
import com.rainccup.wuwatappo.core.system.needsNotificationPermission

/** 应用级更新弹窗宿主，设置页和启动检查共用同一个更新状态。 */
@Composable
fun UpdateDialogHost(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val updateNotificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.downloadUpdate()
    }
    if (!state.update.visible) return
    val release = state.update.release ?: return
    UpdateDialog(
        release = release,
        currentVersion = BuildConfig.VERSION_NAME,
        downloading = state.update.downloading,
        progress = state.update.progress,
        downloaded = state.update.downloaded,
        onDismiss = viewModel::dismissUpdate,
        onMinimize = viewModel::minimizeUpdate,
        onCancelDownload = viewModel::cancelUpdateDownload,
        onDownload = {
            if (needsNotificationPermission(context)) {
                updateNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.downloadUpdate()
            }
        },
        onInstall = viewModel::installUpdate,
        onIgnore = viewModel::ignoreUpdate,
    )
}
