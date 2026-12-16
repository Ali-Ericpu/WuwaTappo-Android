package com.rainccup.wuwatappo.core.update

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val release: UpdateRelease, val progress: Int) : UpdateDownloadState
    data class Completed(val release: UpdateRelease, val file: File) : UpdateDownloadState
    data class Failed(val release: UpdateRelease, val message: String) : UpdateDownloadState
}

/**
 * 应用级下载协调器：不绑定 ViewModel，最小化或 Activity 重建后下载仍由前台服务保活。
 * 进度/完成状态通过 StateFlow 给设置页，同时更新系统通知。
 */
class UpdateDownloadManager(
    context: Context,
    private val checker: UpdateChecker,
) {
    private val context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var generation = 0L
    private val _state = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state: StateFlow<UpdateDownloadState> = _state

    fun start(release: UpdateRelease) {
        val current = _state.value
        if (current is UpdateDownloadState.Downloading && current.release.version == release.version) return
        job?.cancel()
        val token = ++generation
        _state.value = UpdateDownloadState.Downloading(release, 0)
        ContextCompat.startForegroundService(context, UpdateDownloadService.intent(context, release.version))
        job = scope.launch {
            try {
                val file = checker.download(release) { percent ->
                    if (token == generation) {
                        _state.value = UpdateDownloadState.Downloading(release, percent)
                        UpdateNotifications.progress(context, release.version, percent)
                    }
                }
                if (token != generation) return@launch
                _state.value = UpdateDownloadState.Completed(release, file)
                UpdateNotifications.complete(context, release.version)
                Telemetry.event("update.downloaded", "version" to release.version)
                AppLog.i(TAG, "update downloaded in background: ${file.name}")
                context.stopService(Intent(context, UpdateDownloadService::class.java))
            } catch (cancelled: CancellationException) {
                if (token == generation) {
                    UpdateNotifications.cancelProgress(context)
                    context.stopService(Intent(context, UpdateDownloadService::class.java))
                    _state.value = UpdateDownloadState.Idle
                }
                throw cancelled
            } catch (error: Throwable) {
                if (token == generation) {
                    _state.value = UpdateDownloadState.Failed(release, error.message.orEmpty())
                    UpdateNotifications.failed(context, release.version)
                    Telemetry.failure("update.download", error)
                    context.stopService(Intent(context, UpdateDownloadService::class.java))
                }
            }
        }
    }

    fun cancel() {
        generation++
        job?.cancel()
        job = null
        if (_state.value is UpdateDownloadState.Downloading) {
            _state.value = UpdateDownloadState.Idle
        }
        UpdateNotifications.cancelProgress(context)
        context.stopService(Intent(context, UpdateDownloadService::class.java))
    }

    fun resetIfFinished() {
        if (_state.value !is UpdateDownloadState.Downloading) {
            _state.value = UpdateDownloadState.Idle
        }
    }

    private companion object {
        const val TAG = "Update"
    }
}