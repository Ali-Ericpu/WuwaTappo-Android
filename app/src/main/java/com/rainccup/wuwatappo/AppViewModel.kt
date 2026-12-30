package com.rainccup.wuwatappo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.BackgroundRewardStore
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.LogFormat
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 应用级 ViewModel：把「会话」作为唯一事实来源，负责在登录/退出时启动或停止 Socket，
 * 并在启动后拉取用户信息、活动配置、素材目录和背包。
 *
 * 这里只做编排，不保存页面级 UI 状态；首页/房间等页面各自持有自己的 ViewModel。
 */
class AppViewModel(
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val tappo: TappoRepository,
    private val catalog: AssetCatalogRepository,
    private val names: NameRepository,
    private val clickCounter: ClickCounter,
    private val socket: ClickSocket,
    private val backgroundRewards: BackgroundRewardStore,
) : ViewModel() {

    val session = sessionRepository.session
    val ready = sessionRepository.ready
    val deviceSleeping = sessionRepository.deviceSleeping
    val deviceActivating = sessionRepository.deviceActivating
    private val _activationError = MutableStateFlow<UiMessage?>(null)
    val activationError: StateFlow<UiMessage?> = _activationError
    /** 从旧版本首次升级到多设备登录版本时显示一次兼容性提示。 */
    private val _updateCompatibilityVisible = MutableStateFlow(false)
    val updateCompatibilityVisible: StateFlow<Boolean> = _updateCompatibilityVisible
    val darkTheme: Flow<Boolean> = settings.darkTheme
    val splitPaneFraction: Flow<Float> = settings.splitPaneFraction

    fun setSplitPaneFraction(fraction: Float) {
        viewModelScope.launch { settings.setSplitPaneFraction(fraction) }
    }

    init {
        viewModelScope.launch {
            var lastBootstrappedToken: String? = null
            session.collectLatest { current ->
                if (current == null) {
                    Telemetry.event("session.cleared")
                    socket.stop()
                    clickCounter.reset()
                    backgroundRewards.clear()
                    tappo.clear()
                    _activationError.value = null
                    _updateCompatibilityVisible.value = false
                    lastBootstrappedToken = null
                } else {
                    Telemetry.event(
                        "session.active",
                        "player" to LogFormat.maskId(current.player.playerId.toString()),
                    )
                    _activationError.value = null
                    // session 的 expireTime 等字段更新不应重复执行整套 bootstrap；只在 token 变化时初始化。
                    if (current.token != lastBootstrappedToken && !sessionRepository.deviceSleeping.value) {
                        lastBootstrappedToken = current.token
                        bootstrap()
                    }
                }
            }
        }
        // 旧版本升级到 1.0.7 后，如果本机已有登录会话，提示重新登录完成设备登记。
        viewModelScope.launch {
            val previous = runCatching {
                settings.consumePreviousVersionCode(BuildConfig.VERSION_CODE)
            }
            sessionRepository.ready.first { it }
            if (previous.isSuccess && shouldShowUpdateCompatibilityNotice(
                    previousVersionCode = previous.getOrNull(),
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    hasSession = sessionRepository.session.value != null,
                )
            ) {
                _updateCompatibilityVisible.value = true
                Telemetry.event(
                    "update.compatibility_notice",
                    "from" to (previous.getOrNull() ?: 0),
                    "to" to BuildConfig.VERSION_CODE,
                )
            }
        }
        // 设备休眠（12002）时暂停 Socket；激活成功后自动重新拉取资料并恢复连接。
        viewModelScope.launch {
            var wasSleeping = sessionRepository.deviceSleeping.value
            sessionRepository.deviceSleeping.collect { sleeping ->
                if (sleeping && session.value != null) socket.pauseForDeviceSleep()
                if (wasSleeping && !sleeping && session.value != null) {
                    socket.resumeAfterDeviceSleep()
                    launch { bootstrap() }
                }
                wasSleeping = sleeping
            }
        }
        // 进入房间后，角色点击（手动/无障碍/Root）全部同步给房间，不再依赖单独互动按钮。
        viewModelScope.launch {
            clickCounter.tapEvents.collect {
                if (!socket.joinedRoom.value.isNullOrBlank()) socket.broadcastTap()
            }
        }
    }

    /**
     * 会话恢复后的初始化顺序：先拿 me 才能建立 Socket，再拉活动配置和素材；
     * 素材失败不阻塞首页，图片会退回内置目录。
     */
    private suspend fun bootstrap() {
        if (sessionRepository.deviceSleeping.value) return
        val me = runCatching { tappo.refreshMe() }.getOrElse { error ->
            Telemetry.failure("app.bootstrap.me", error)
            return
        }
        runCatching { sessionRepository.migrateLegacyDeviceIfNeeded(me.activeDeviceId) }
            .onFailure { Telemetry.failure("app.bootstrap.migrate_device", it) }
        socket.start(me.id)
        val config = runCatching { tappo.refreshConfig() }.getOrElse { error ->
            Telemetry.failure("app.bootstrap.config", error)
            null
        }
        if (config != null) {
            runCatching { catalog.ensure(config.assetsHost, config.assetsJsonTs) }
                .onFailure { Telemetry.failure("app.bootstrap.catalog", it) }
            runCatching { names.ensure(config.assetsHost, config.assetsJsonTs) }
                .onFailure { Telemetry.failure("app.bootstrap.names", it) }
        }
        runCatching { tappo.refreshBag() }
            .onFailure { Telemetry.failure("app.bootstrap.bag", it) }
        AppLog.i(TAG, "bootstrap finished for player=${me.id}")
    }

    /** 激活休眠设备；成功后会通过 deviceSleeping 流自动恢复连接与资料刷新。 */
    fun activateDevice() {
        if (sessionRepository.deviceActivating.value) return
        _activationError.value = null
        viewModelScope.launch {
            runCatching { sessionRepository.activateCurrentDevice() }
                .onFailure { error ->
                    if (error !is CancellationException) _activationError.value = error.toUiMessage()
                }
        }
    }

    fun clearActivationError() {
        _activationError.value = null
    }

    fun dismissUpdateCompatibility() {
        _updateCompatibilityVisible.value = false
    }

    /** 兼容性提示里的重新登录：清理本地会话后回到登录页，重新登录会登记本机设备。 */
    fun reloginForUpdateCompatibility() {
        _updateCompatibilityVisible.value = false
        Telemetry.event("update.compatibility_relogin")
        viewModelScope.launch { sessionRepository.logout() }
    }

    /** 休眠弹窗里的退出登录：本地清理登录态，便于重新登录时走设备上限移除流程。 */
    fun logoutFromDeviceSleep() {
        viewModelScope.launch {
            _activationError.value = null
            sessionRepository.logout()
        }
    }

    private companion object {
        const val TAG = "AppViewModel"
    }
}

/** 1.0.7 起支持多设备登录；旧版本首次升级且仍有会话时提示重新登录。 */
internal const val MULTI_DEVICE_VERSION_CODE = 10700

internal fun shouldShowUpdateCompatibilityNotice(
    previousVersionCode: Int?,
    currentVersionCode: Int,
    hasSession: Boolean,
): Boolean {
    if (!hasSession || currentVersionCode < MULTI_DEVICE_VERSION_CODE) return false
    return previousVersionCode == null || previousVersionCode < MULTI_DEVICE_VERSION_CODE
}