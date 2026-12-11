package com.rainccup.wuwatappo.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AppearanceRandomizer
import com.rainccup.wuwatappo.core.data.ChestVisibility
import com.rainccup.wuwatappo.core.data.OverlayScaleState
import com.rainccup.wuwatappo.core.data.RootInputListener
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.DiagnosticsCollector
import com.rainccup.wuwatappo.core.diagnostics.FeedbackHandoff
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.overlay.OverlayService
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.net.toUri

data class SettingsUiState(
    val me: Me? = null,
    val bagCount: Int = 0,
    val presets: List<Preset> = emptyList(),
    val presetsLoading: Boolean = false,
    val online: Boolean = false,
    val autoClaim: Boolean = false,
    val autoReplenishClicks: Boolean = false,
    val darkTheme: Boolean = false,
    val overlayEnabled: Boolean = false,
    val overlayScale: Float = 1f,
    val overlayOpacity: Float = 1f,
    val overlayTouchThrough: Boolean = false,
    val overlayAutoHideFullscreen: Boolean = false,
    val overlayNotification: Boolean = true,
    val emoteChance: Float = 0.30f,
    val screenClickListen: Boolean = false,
    val rootInputEnabled: Boolean = false,
    val rootInputStatus: RootInputListener.Status = RootInputListener.Status.Idle,
    val randomCharacter: Boolean = false,
    val randomAccessory: Boolean = false,
    val randomScope: String = "bag",
    val chestVisibility: ChestVisibility = ChestVisibility.READY,
    val showClickCount: Boolean = true,
    val busy: Boolean = false,
    val diagnosticsBusy: Boolean = false,
    val logCount: Int = 0,
    val message: UiMessage? = null,
)

/**
 * 设置页 ViewModel。
 *
 * 除了开关持久化，还负责「反馈与诊断」：收集设备/账号/功能状态和最近日志，支持
 * 复制、系统分享、导出为 txt，以及带着问题描述一键打开 GitHub Issues。报告生成
 * 在 IO/DataStore 读取阶段可能耗时，因此用 [SettingsUiState.diagnosticsBusy] 防重入。
 */
class SettingsViewModel(
    private val repository: TappoRepository,
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val socket: ClickSocket,
    private val imageLoader: ImageLoader,
    private val context: Context,
    private val randomizer: AppearanceRandomizer,
    private val rootInput: RootInputListener,
    private val diagnostics: DiagnosticsCollector,
) : ViewModel() {

    val state: StateFlow<SettingsUiState>
        field = MutableStateFlow(SettingsUiState())

    init {
        state.update { it.copy(logCount = AppLog.count()) }
        viewModelScope.launch {
            repository.me.collect { me -> state.update { it.copy(me = me) } }
        }
        viewModelScope.launch {
            repository.bag.collect { bag -> state.update { it.copy(bagCount = bag.size) } }
        }
        viewModelScope.launch {
            repository.presets.collect { presets -> state.update { it.copy(presets = presets) } }
        }
        viewModelScope.launch {
            socket.status.collect { status ->
                state.update { it.copy(online = status == ClickSocket.Status.Online) }
            }
        }
        viewModelScope.launch {
            settings.autoClaim.collect { enabled -> state.update { it.copy(autoClaim = enabled) } }
        }
        viewModelScope.launch {
            settings.autoReplenishClicks.collect { enabled ->
                state.update { it.copy(autoReplenishClicks = enabled) }
            }
        }
        viewModelScope.launch {
            settings.darkTheme.collect { enabled -> state.update { it.copy(darkTheme = enabled) } }
        }
        viewModelScope.launch {
            settings.overlayEnabled.collect { enabled -> state.update { it.copy(overlayEnabled = enabled) } }
        }
        viewModelScope.launch {
            settings.overlayScale.distinctUntilChanged().collect { scale ->
                OverlayScaleState.update(scale)
                state.update { it.copy(overlayScale = scale) }
            }
        }
        viewModelScope.launch {
            settings.overlayOpacity.collect { opacity -> state.update { it.copy(overlayOpacity = opacity) } }
        }
        viewModelScope.launch {
            settings.overlayTouchThrough.collect { enabled ->
                state.update { it.copy(overlayTouchThrough = enabled) }
            }
        }
        viewModelScope.launch {
            settings.overlayAutoHideFullscreen.collect { enabled ->
                state.update { it.copy(overlayAutoHideFullscreen = enabled) }
            }
        }
        viewModelScope.launch {
            settings.overlayNotification.collect { enabled ->
                state.update { it.copy(overlayNotification = enabled) }
            }
        }
        viewModelScope.launch {
            settings.emoteChance.collect { chance -> state.update { it.copy(emoteChance = chance) } }
        }
        viewModelScope.launch {
            settings.screenClickListen.collect { enabled ->
                state.update { it.copy(screenClickListen = enabled) }
            }
        }
        viewModelScope.launch {
            settings.rootInput.collect { enabled ->
                state.update { it.copy(rootInputEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            rootInput.status.collect { status ->
                state.update { it.copy(rootInputStatus = status) }
                if (status == RootInputListener.Status.Error) {
                    postMessage(R.string.settings_root_failed_disabled)
                }
            }
        }
        viewModelScope.launch {
            settings.randomCharacter.collect { enabled ->
                state.update { it.copy(randomCharacter = enabled) }
                if (enabled && state.value.randomScope == SettingsRepository.SCOPE_PRESETS) {
                    settings.setRandomAccessory(false)
                }
            }
        }
        viewModelScope.launch {
            settings.randomAccessory.collect { enabled -> state.update { it.copy(randomAccessory = enabled) } }
        }
        viewModelScope.launch {
            settings.randomScope.collect { scope ->
                state.update { it.copy(randomScope = scope) }
                if (scope == SettingsRepository.SCOPE_PRESETS && state.value.randomCharacter) {
                    settings.setRandomAccessory(false)
                }
            }
        }
        viewModelScope.launch {
            settings.chestVisibility.collect { visibility ->
                state.update { it.copy(chestVisibility = visibility) }
            }
        }
        viewModelScope.launch {
            settings.showClickCount.collect { enabled -> state.update { it.copy(showClickCount = enabled) } }
        }
    }

    fun setAutoClaim(enabled: Boolean) {
        Telemetry.event("settings.auto_claim", "enabled" to enabled)
        viewModelScope.launch { settings.setAutoClaim(enabled) }
    }

    fun setAutoReplenishClicks(enabled: Boolean) {
        Telemetry.event("settings.auto_replenish", "enabled" to enabled)
        viewModelScope.launch { settings.setAutoReplenishClicks(enabled) }
    }

    fun setDarkTheme(enabled: Boolean) {
        Telemetry.event("settings.dark_theme", "enabled" to enabled)
        viewModelScope.launch { settings.setDarkTheme(enabled) }
    }

    fun refresh() {
        if (state.value.busy) return
        Telemetry.event("settings.refresh")
        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { repository.refreshMe() }
                .onFailure {
                    Telemetry.failure("settings.refresh", it)
                    postMessage(it)
                }
            runCatching { repository.refreshBag() }
            state.update { it.copy(busy = false) }
        }
    }

    fun setRandomCharacter(enabled: Boolean) {
        Telemetry.event("settings.random_character", "enabled" to enabled)
        viewModelScope.launch {
            settings.setRandomCharacter(enabled)
            if (enabled && state.value.randomScope == SettingsRepository.SCOPE_PRESETS) {
                settings.setRandomAccessory(false)
            }
            if (enabled) randomizer.randomizeNow()
        }
    }

    fun setRandomAccessory(enabled: Boolean) {
        if (enabled && state.value.randomCharacter && state.value.randomScope == SettingsRepository.SCOPE_PRESETS) {
            return
        }
        Telemetry.event("settings.random_accessory", "enabled" to enabled)
        viewModelScope.launch {
            settings.setRandomAccessory(enabled)
            if (enabled) randomizer.randomizeNow()
        }
    }

    fun setRandomScope(scope: String) {
        Telemetry.event("settings.random_scope", "scope" to scope)
        viewModelScope.launch {
            settings.setRandomScope(scope)
            if (scope == SettingsRepository.SCOPE_PRESETS && state.value.randomCharacter) {
                settings.setRandomAccessory(false)
            }
        }
    }

    fun setChestVisibility(visibility: ChestVisibility) {
        Telemetry.event("settings.chest_visibility", "value" to visibility.name)
        viewModelScope.launch { settings.setChestVisibility(visibility) }
    }

    fun setShowClickCount(enabled: Boolean) {
        Telemetry.event("settings.show_click_count", "enabled" to enabled)
        viewModelScope.launch { settings.setShowClickCount(enabled) }
    }

    fun previewOverlayScale(scale: Float) {
        val value = scale.coerceIn(
            SettingsRepository.MIN_OVERLAY_SCALE,
            SettingsRepository.MAX_OVERLAY_SCALE,
        )
        OverlayScaleState.update(value)
        state.update { it.copy(overlayScale = value) }
    }

    fun commitOverlayScale() {
        Telemetry.event("settings.overlay_scale", "value" to state.value.overlayScale)
        viewModelScope.launch { settings.setOverlayScale(state.value.overlayScale) }
    }

    fun setOverlayOpacity(opacity: Float) {
        viewModelScope.launch { settings.setOverlayOpacity(opacity) }
    }

    fun setOverlayTouchThrough(enabled: Boolean) {
        Telemetry.event("settings.overlay_touch_through", "enabled" to enabled)
        viewModelScope.launch { settings.setOverlayTouchThrough(enabled) }
    }

    fun setOverlayAutoHideFullscreen(enabled: Boolean) {
        Telemetry.event("settings.overlay_auto_hide", "enabled" to enabled)
        viewModelScope.launch { settings.setOverlayAutoHideFullscreen(enabled) }
    }

    fun setOverlayNotification(enabled: Boolean) {
        Telemetry.event("settings.overlay_notification", "enabled" to enabled)
        viewModelScope.launch { settings.setOverlayNotification(enabled) }
    }

    fun setEmoteChance(chance: Float) {
        viewModelScope.launch { settings.setEmoteChance(chance) }
    }

    fun resetOverlayPosition() {
        Telemetry.event("settings.overlay_reset_position")
        viewModelScope.launch { settings.resetOverlayPosition() }
    }

    /**
     * 应用前台时悬浮窗默认触摸穿透；进入 15 秒编辑模式后可在应用内拖动。
     */
    fun enterOverlayEditMode() {
        if (!Settings.canDrawOverlays(context)) return
        Telemetry.event("settings.overlay_edit_mode")
        ContextCompat.startForegroundService(
            context,
            Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_EDIT),
        )
    }

    fun setScreenClickListen(enabled: Boolean) {
        Telemetry.event("settings.screen_click", "enabled" to enabled)
        viewModelScope.launch { settings.setScreenClickListen(enabled) }
    }

    fun setRootInput(enabled: Boolean) {
        // 不直接关闭无障碍开关：无障碍还负责全屏检测；Root 运行时只由 ClickCounter 忽略点击计数。
        Telemetry.event("settings.root_input", "enabled" to enabled)
        viewModelScope.launch { settings.setRootInput(enabled) }
    }

    fun startOverlay() {
        if (!Settings.canDrawOverlays(context)) {
            Telemetry.event("settings.overlay.start_denied")
            return
        }
        Telemetry.event("settings.overlay.start")
        ContextCompat.startForegroundService(context, Intent(context, OverlayService::class.java))
        viewModelScope.launch { settings.setOverlayEnabled(true) }
    }

    fun stopOverlay() {
        Telemetry.event("settings.overlay.stop")
        context.stopService(Intent(context, OverlayService::class.java))
        viewModelScope.launch { settings.setOverlayEnabled(false) }
    }

    fun clearImageCache() {
        Telemetry.event("settings.cache_clear")
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                imageLoader.memoryCache?.clear()
                imageLoader.diskCache?.clear()
            }
            postMessage(R.string.settings_cache_cleared)
        }
    }

    fun openGithub() {
        val intent = Intent(Intent.ACTION_VIEW, GITHUB_URL.toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun leaveRoom() {
        Telemetry.event("settings.room_leave")
        val roomNo = state.value.me?.roomNo.orEmpty()
        if (roomNo.isNotBlank()) socket.forceLeave(roomNo)
        socket.leaveRoom()
        viewModelScope.launch {
            runCatching { repository.refreshMe() }
        }
    }

    fun logout() {
        Telemetry.event("settings.logout")
        socket.stop()
        sessionRepository.logout()
        repository.clear()
    }

    /**
     * 把诊断报告复制到剪贴板。Android 13+ 会显示系统级复制提示，因此不再弹 Toast。
     */
    fun copyDiagnostics() {
        withDiagnostics { report ->
            val copied = FeedbackHandoff.copy(context, report)
            Telemetry.event("feedback.copied", "success" to copied, "logs" to AppLog.count())
            postMessage(
                if (copied) R.string.settings_diagnostics_copied
                else R.string.settings_diagnostics_copy_failed
            )
        }
    }

    /** 通过系统分享面板发送诊断文本（邮件、IM、笔记等都可以接收）。 */
    fun shareDiagnostics() {
        withDiagnostics { report ->
            val opened = FeedbackHandoff.share(
                context,
                context.getString(R.string.feedback_title),
                report,
            )
            if (!opened) postMessage(R.string.settings_diagnostics_share_failed)
            Telemetry.event("feedback.share", "opened" to opened, "logs" to AppLog.count())
        }
    }

    /** 日志查看器里的「复制日志」，只复制当前快照，不重新生成完整报告。 */
    fun copyLogText(text: String) {
        if (text.isBlank()) return
        val copied = FeedbackHandoff.copy(context, text)
        Telemetry.event("feedback.logs_copied", "copied" to copied, "chars" to text.length)
        postMessage(
            if (copied) R.string.settings_diagnostics_copied
            else R.string.settings_diagnostics_copy_failed
        )
    }

    /** 日志查看器里的「分享日志」。 */
    fun shareLogText(text: String) {
        if (text.isBlank()) return
        val opened = FeedbackHandoff.share(
            context,
            context.getString(R.string.feedback_title),
            text,
        )
        Telemetry.event("feedback.logs_shared", "opened" to opened, "chars" to text.length)
        if (!opened) postMessage(R.string.settings_diagnostics_share_failed)
    }

    /**
     * 问题反馈：把用户描述和诊断报告拼在一起复制，再打开 GitHub Issues。
     * 即使浏览器打开失败，内容也已经复制，用户可以手动粘贴到任何渠道。
     */
    fun openFeedback(note: String) {
        val description = note.trim()
        if (description.isBlank()) {
            postMessage(R.string.feedback_empty)
            return
        }
        withDiagnostics { report ->
            val content = FeedbackHandoff.compose(description, report)
            val copied = FeedbackHandoff.copy(context, content)
            val opened = FeedbackHandoff.openIssues(context)
            Telemetry.event(
                "feedback.submitted",
                "copied" to copied,
                "opened" to opened,
                "noteLength" to description.length,
                "logs" to AppLog.count(),
            )
            postMessage(
                when {
                    copied && opened -> R.string.feedback_copied
                    copied -> R.string.feedback_no_browser
                    else -> R.string.settings_diagnostics_copy_failed
                }
            )
        }
    }

    /** 设置页「查看运行日志」直接读取内存快照；调用发生在主线程，数据量受上限保护。 */
    fun logSnapshot(): String = AppLog.snapshot(500)

    /** 导出文件名，由 DiagnosticsCollector 统一带时间戳。 */
    fun newExportFileName(): String = diagnostics.suggestedFileName()

    /**
     * 把诊断报告和完整日志写入用户通过 SAF 选择的位置。
     * 使用 ContentResolver 而不是申请存储权限，兼容 Android 10+ 分区存储。
     */
    fun exportDiagnostics(uri: Uri) {
        viewModelScope.launch {
            state.update { it.copy(diagnosticsBusy = true) }
            val content = runCatching {
                val report = diagnostics.buildReport(logLimit = 100)
                "$report\n\n==== 完整运行日志 ====\n${AppLog.exportText()}"
            }.getOrElse { error ->
                Telemetry.failure("feedback.export.build", error)
                ""
            }
            val written = if (content.isBlank()) {
                false
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            output.write(content.toByteArray(Charsets.UTF_8))
                        } != null
                    }.getOrDefault(false)
                }
            }
            state.update { it.copy(diagnosticsBusy = false) }
            Telemetry.event("feedback.export", "success" to written, "chars" to content.length)
            postMessage(
                if (written) R.string.settings_diagnostics_exported
                else R.string.settings_diagnostics_export_failed
            )
        }
    }

    /** 隐私入口：用户可随时删除本机运行日志和上次崩溃记录。 */
    fun clearDiagnostics() {
        AppLog.clear()
        state.update { it.copy(logCount = AppLog.count()) }
        Telemetry.event("feedback.logs_cleared")
        postMessage(R.string.settings_diagnostics_clear_done)
    }

    /** 设置页日志条数在每次进入页面/生成报告后刷新。 */
    fun refreshLogCount() {
        state.update { it.copy(logCount = AppLog.count()) }
    }

    private fun withDiagnostics(onReady: (String) -> Unit) {
        if (state.value.diagnosticsBusy) return
        state.update { it.copy(diagnosticsBusy = true) }
        viewModelScope.launch {
            val report = runCatching { diagnostics.buildReport() }.getOrElse { error ->
                Telemetry.failure("feedback.diagnostics", error)
                ""
            }
            state.update { it.copy(diagnosticsBusy = false, logCount = AppLog.count()) }
            if (report.isBlank()) {
                postMessage(R.string.settings_diagnostics_failed)
            } else {
                onReady(report)
            }
        }
    }

    fun clearMessage() {
        state.update { it.copy(message = null) }
    }

    private fun postMessage(resId: Int) {
        state.update { it.copy(message = UiMessage.Resource(resId)) }
    }

    private fun postMessage(error: Throwable) {
        state.update { it.copy(message = error.toUiMessage()) }
    }
}

private const val GITHUB_URL = "https://github.com/Ali-Ericpu/WuwaTappo-Android"