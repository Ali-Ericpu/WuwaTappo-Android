package com.rainccup.wuwatappo.feature.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import com.rainccup.wuwatappo.BuildConfig
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AppearanceRandomizer
import com.rainccup.wuwatappo.core.data.ChestVisibility
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.OverlayScaleState
import com.rainccup.wuwatappo.core.data.RootInputListener
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.DiagnosticsCollector
import com.rainccup.wuwatappo.core.diagnostics.FeedbackHandoff
import com.rainccup.wuwatappo.core.diagnostics.LogFormat
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.LoginDevices
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import com.rainccup.wuwatappo.core.update.InstallResult
import com.rainccup.wuwatappo.core.update.UpdateChecker
import com.rainccup.wuwatappo.core.update.UpdateDownloadManager
import com.rainccup.wuwatappo.core.update.UpdateDownloadState
import com.rainccup.wuwatappo.core.update.UpdateRelease
import com.rainccup.wuwatappo.overlay.OverlayService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** 设置页「登录设备」弹窗状态。 */
data class DeviceListUiState(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val data: LoginDevices = LoginDevices(),
    val removingId: String? = null,
    val error: UiMessage? = null,
)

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
    val overlayShowChestReward: Boolean = true,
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
    val update: UpdateUiState = UpdateUiState(),
    val redeemBusy: Boolean = false,
    val redeemSuccess: Boolean = false,
    val redeemResult: UiMessage? = null,
    val message: UiMessage? = null,
    val deviceList: DeviceListUiState = DeviceListUiState(),
    val currentDeviceId: String = "",
    val deviceSleeping: Boolean = false,
    val deviceActivating: Boolean = false,
    val loggingOut: Boolean = false,
)

data class UpdateUiState(
    val checking: Boolean = false,
    val release: UpdateRelease? = null,
    val downloading: Boolean = false,
    val progress: Int = 0,
    val downloaded: Boolean = false,
    val visible: Boolean = false,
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
    private val context: Application,
    private val randomizer: AppearanceRandomizer,
    private val rootInput: RootInputListener,
    private val diagnostics: DiagnosticsCollector,
    private val updateChecker: UpdateChecker,
    private val downloadManager: UpdateDownloadManager,
    private val clickCounter: ClickCounter,
) : ViewModel() {

    val state: StateFlow<SettingsUiState>
        field = MutableStateFlow(SettingsUiState())

    private var updateJob: Job? = null
    private var downloadedApk: File? = null
    private var startupUpdateChecked = false

    init {
        state.update {
            it.copy(
                logCount = AppLog.count(),
                currentDeviceId = sessionRepository.currentDeviceId,
            )
        }
        viewModelScope.launch {
            sessionRepository.deviceSleeping.collect { sleeping ->
                state.update { it.copy(deviceSleeping = sleeping) }
            }
        }
        viewModelScope.launch {
            sessionRepository.deviceActivating.collect { busy ->
                state.update { it.copy(deviceActivating = busy) }
            }
        }
        viewModelScope.launch {
            downloadManager.state.collect { download ->
                when (download) {
                    UpdateDownloadState.Idle -> Unit
                    is UpdateDownloadState.Downloading -> {
                        state.update { current ->
                            current.copy(
                                update = UpdateUiState(
                                    release = download.release,
                                    downloading = true,
                                    progress = download.progress,
                                    visible = current.update.visible,
                                )
                            )
                        }
                    }
                    is UpdateDownloadState.Completed -> {
                        downloadedApk = download.file
                        state.update {
                            it.copy(
                                update = UpdateUiState(
                                    release = download.release,
                                    progress = 100,
                                    downloaded = true,
                                    visible = true,
                                )
                            )
                        }
                    }
                    is UpdateDownloadState.Failed -> {
                        state.update { current ->
                            current.copy(
                                update = UpdateUiState(
                                    release = download.release,
                                    visible = current.update.visible,
                                )
                            )
                        }
                        postMessage(R.string.update_download_failed)
                    }
                }
            }
        }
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
            settings.overlayShowChestReward.collect { enabled ->
                state.update { it.copy(overlayShowChestReward = enabled) }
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
        viewModelScope.launch {
            if (startupUpdateChecked) return@launch
            startupUpdateChecked = true
            checkUpdateInternal(announce = false, respectIgnoredVersion = true)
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

    fun setOverlayShowChestReward(enabled: Boolean) {
        Telemetry.event("settings.overlay_show_chest_reward", "enabled" to enabled)
        viewModelScope.launch { settings.setOverlayShowChestReward(enabled) }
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
        viewModelScope.launch {
            settings.setOverlayEnabled(false)
            // 房间页的联机玩家悬浮窗可能仍在独立运行，只有它也关闭时才停止服务。
            if (!settings.roomOverlayEnabled.first()) {
                context.stopService(Intent(context, OverlayService::class.java))
            }
        }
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

    fun redeemCode(code: String) {
        val trimmed = code.trim()
        if (trimmed.isBlank()) {
            state.update {
                it.copy(
                    redeemResult = UiMessage.Resource(R.string.redeem_empty),
                    redeemSuccess = false,
                )
            }
            return
        }
        if (state.value.redeemBusy) return
        Telemetry.event("redeem.request")
        state.update {
            it.copy(redeemBusy = true, redeemResult = null, redeemSuccess = false)
        }
        viewModelScope.launch {
            runCatching { repository.useRedeem(trimmed) }
                .onSuccess { success ->
                    state.update {
                        it.copy(
                            redeemBusy = false,
                            redeemSuccess = success,
                            redeemResult = UiMessage.Resource(
                                if (success) R.string.redeem_success else R.string.redeem_invalid
                            ),
                        )
                    }
                    if (success) {
                        runCatching { repository.refreshMe() }
                        runCatching { repository.refreshBag() }
                    }
                }
                .onFailure { error ->
                    val message = if ((error as? ApiException)?.code == 60004) {
                        UiMessage.Resource(R.string.redeem_invalid)
                    } else {
                        error.toUiMessage()
                    }
                    state.update {
                        it.copy(
                            redeemBusy = false,
                            redeemSuccess = false,
                            redeemResult = message,
                        )
                    }
                    Telemetry.failure("redeem", error)
                }
        }
    }

    fun resetRedeem() {
        state.update {
            it.copy(redeemBusy = false, redeemSuccess = false, redeemResult = null)
        }
    }

    fun openGithub() {
        val intent = Intent(Intent.ACTION_VIEW, GITHUB_URL.toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openQqGroup() {
        val groupIntent = Intent(Intent.ACTION_VIEW, QQ_GROUP_JOIN_URL.toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = runCatching { context.startActivity(groupIntent) }.isSuccess
        Telemetry.event("feedback.qq_group", "opened" to opened, "mode" to "qq_join")
        if (opened) return
        // QQ 未安装或系统无法处理加群 scheme 时，退回官方邀请页面。
        val webIntent = Intent(Intent.ACTION_VIEW, QQ_GROUP_INVITE_URL.toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val webOpened = runCatching { context.startActivity(webIntent) }.isSuccess
        Telemetry.event("feedback.qq_group", "opened" to webOpened, "mode" to "web")
        if (!webOpened) {
            FeedbackHandoff.copy(context, QQ_GROUP_INVITE_URL)
            postMessage(R.string.settings_qq_group_invite_failed)
        }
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

    fun openLoginDevices() {
        state.update {
            it.copy(deviceList = it.deviceList.copy(visible = true, error = null))
        }
        refreshLoginDevices()
    }

    fun dismissLoginDevices() {
        if (state.value.deviceList.removingId != null) return
        state.update { it.copy(deviceList = it.deviceList.copy(visible = false)) }
    }

    fun refreshLoginDevices() {
        if (state.value.deviceList.loading) return
        state.update {
            it.copy(deviceList = it.deviceList.copy(loading = true, error = null))
        }
        viewModelScope.launch {
            runCatching { sessionRepository.fetchLoginDevices() }
                .onSuccess { data ->
                    state.update {
                        it.copy(
                            deviceList = it.deviceList.copy(
                                loading = false,
                                loaded = true,
                                data = data,
                                error = null,
                            )
                        )
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    state.update {
                        it.copy(
                            deviceList = it.deviceList.copy(
                                loading = false,
                                error = error.toUiMessage(),
                            )
                        )
                    }
                }
        }
    }

    fun removeLoginDevice(deviceId: String) {
        if (state.value.deviceList.removingId != null) return
        state.update {
            it.copy(deviceList = it.deviceList.copy(removingId = deviceId, error = null))
        }
        viewModelScope.launch {
            runCatching { sessionRepository.removeLoginDevice(deviceId) }
                .onSuccess {
                    Telemetry.event("settings.device_removed", "device" to LogFormat.maskId(deviceId))
                    state.update { current ->
                        val data = current.deviceList.data
                        current.copy(
                            deviceList = current.deviceList.copy(
                                removingId = null,
                                data = data.copy(
                                    devices = data.devices.filterNot { it.deviceId == deviceId },
                                    count = (data.count - 1).coerceAtLeast(0),
                                ),
                                error = null,
                            ),
                            message = UiMessage.Resource(R.string.login_devices_removed),
                        )
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    state.update {
                        it.copy(
                            deviceList = it.deviceList.copy(
                                removingId = null,
                                error = error.toUiMessage(),
                            )
                        )
                    }
                }
        }
    }

    fun activateDevice() {
        if (sessionRepository.deviceActivating.value) return
        viewModelScope.launch {
            runCatching { sessionRepository.activateCurrentDevice() }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    postMessage(error)
                }
        }
    }

    fun logout() {
        if (state.value.loggingOut) return
        Telemetry.event("settings.logout")
        state.update { it.copy(loggingOut = true) }
        viewModelScope.launch {
            // 通知服务端释放设备名额；离线时最多等待几秒，随后照常清理本地会话。
            runCatching {
                withTimeoutOrNull(LOGOUT_REMOTE_TIMEOUT_MILLIS) {
                    // 多设备同时在线时服务端点击总数可能已被其他设备推进，
                    // 退出前刷新一次，避免 logout 因点击同步失败而保留设备名额。
                    val latestTotal = runCatching { repository.refreshMe().totalClickCount }
                        .getOrNull()
                    val clickNum = maxOf(
                        clickCounter.clicks.value,
                        latestTotal ?: state.value.me?.totalClickCount ?: 0L,
                    )
                    sessionRepository.logoutOnServer(clickNum)
                }
            }.onFailure { Telemetry.failure("settings.logout_remote", it) }
            socket.stop()
            sessionRepository.logout()
            repository.clear()
            state.update { it.copy(loggingOut = false) }
        }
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
            val written = content.isNotBlank() && withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(content.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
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

    fun checkUpdate() {
        checkUpdateInternal(announce = true, respectIgnoredVersion = false)
    }

    private fun checkUpdateInternal(announce: Boolean, respectIgnoredVersion: Boolean) {
        if (state.value.update.checking) return
        val download = downloadManager.state.value
        if (download is UpdateDownloadState.Downloading) {
            state.update {
                it.copy(
                    update = UpdateUiState(
                        release = download.release,
                        downloading = true,
                        progress = download.progress,
                        visible = true,
                    )
                )
            }
            return
        }
        updateJob?.cancel()
        downloadedApk = null
        state.update { it.copy(update = UpdateUiState(checking = true)) }
        updateJob = viewModelScope.launch {
            val ignoredVersion = if (respectIgnoredVersion) {
                runCatching { settings.ignoredUpdateVersion.first() }.getOrDefault("")
            } else {
                ""
            }
            runCatching { updateChecker.checkForUpdate(BuildConfig.VERSION_NAME) }
                .onSuccess { release ->
                    if (release != null && respectIgnoredVersion && release.version == ignoredVersion) {
                        state.update { it.copy(update = UpdateUiState()) }
                        return@onSuccess
                    }
                    val cached = release?.let { updateChecker.cachedApk(it) }
                    downloadedApk = cached
                    state.update {
                        it.copy(
                            update = UpdateUiState(
                                release = release,
                                progress = if (cached != null) 100 else 0,
                                downloaded = cached != null,
                                visible = release != null,
                            )
                        )
                    }
                    if (announce && release == null) postMessage(R.string.update_latest)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Telemetry.failure("update.check", error)
                    state.update { it.copy(update = UpdateUiState()) }
                    if (announce) postMessage(R.string.update_check_failed)
                }
        }
    }

    fun downloadUpdate() {
        val release = state.value.update.release ?: return
        if (state.value.update.downloading) return
        val cached = updateChecker.cachedApk(release)
        if (cached != null) {
            downloadedApk = cached
            state.update {
                it.copy(update = it.update.copy(progress = 100, downloaded = true, downloading = false))
            }
            return
        }
        downloadedApk = null
        state.update {
            it.copy(
                update = it.update.copy(
                    downloading = true,
                    progress = 0,
                    downloaded = false,
                    visible = true,
                )
            )
        }
        downloadManager.start(release)
    }

    fun installUpdate() {
        val apk = downloadedApk ?: return
        viewModelScope.launch {
            runCatching { updateChecker.install(apk) }
                .onSuccess { result ->
                    if (result == InstallResult.NeedPermission) {
                        postMessage(R.string.update_permission_needed)
                    } else {
                        postMessage(R.string.update_install_started)
                        Telemetry.event("update.install_started")
                    }
                }
                .onFailure { error ->
                    Telemetry.failure("update.install", error)
                    postMessage(R.string.update_install_failed)
                }
        }
    }

    fun minimizeUpdate() {
        state.update { it.copy(update = it.update.copy(visible = false)) }
        postMessage(R.string.update_background_started)
    }

    fun cancelUpdateDownload() {
        updateJob?.cancel()
        updateJob = null
        downloadManager.cancel()
        downloadManager.resetIfFinished()
        downloadedApk = null
        state.update { it.copy(update = UpdateUiState()) }
    }

    fun dismissUpdate() {
        updateJob?.cancel()
        updateJob = null
        downloadManager.resetIfFinished()
        downloadedApk = null
        state.update { it.copy(update = UpdateUiState()) }
    }

    /** 忽略当前新版本：本次不再提示，后续启动也不自动提示该版本。 */
    fun ignoreUpdate() {
        val release = state.value.update.release ?: return
        if (state.value.update.downloading) return
        updateJob?.cancel()
        updateJob = null
        downloadManager.resetIfFinished()
        downloadedApk = null
        state.update { it.copy(update = UpdateUiState()) }
        viewModelScope.launch {
            settings.setIgnoredUpdateVersion(release.version)
            Telemetry.event("update.ignored", "version" to release.version)
        }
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

private const val LOGOUT_REMOTE_TIMEOUT_MILLIS = 4_000L
private const val GITHUB_URL = "https://github.com/Ali-Ericpu/WuwaTappo-Android"
private const val QQ_GROUP_INVITE_URL = "https://qm.qq.com/q/MGg53C4HUA"
private const val QQ_GROUP_JOIN_KEY = "SmrJ3I2OaLmrTwH5GUwbK3MUfWIxcMbg"
private const val QQ_GROUP_JOIN_URL =
    "mqqopensdkapi://bizAgent/qm/qr?url=http%3A%2F%2Fqm.qq.com%2Fcgi-bin%2Fqm%2Fqr%3Ffrom%3Dapp%26p%3Dandroid%26jump_from%3Dwebapi%26k%3D$QQ_GROUP_JOIN_KEY"