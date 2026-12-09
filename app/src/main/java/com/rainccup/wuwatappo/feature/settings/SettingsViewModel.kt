package com.rainccup.wuwatappo.feature.settings

import android.content.Context
import android.content.Intent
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
    val message: UiMessage? = null,
)

class SettingsViewModel(
    private val repository: TappoRepository,
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val socket: ClickSocket,
    private val imageLoader: ImageLoader,
    private val context: Context,
    private val randomizer: AppearanceRandomizer,
    private val rootInput: RootInputListener,
) : ViewModel() {

    val state: StateFlow<SettingsUiState>
        field = MutableStateFlow(SettingsUiState())

    init {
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
        viewModelScope.launch { settings.setAutoClaim(enabled) }
    }

    fun setAutoReplenishClicks(enabled: Boolean) {
        viewModelScope.launch { settings.setAutoReplenishClicks(enabled) }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { settings.setDarkTheme(enabled) }
    }

    fun refresh() {
        if (state.value.busy) return
        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { repository.refreshMe() }
                .onFailure { postMessage(it) }
            runCatching { repository.refreshBag() }
            state.update { it.copy(busy = false) }
        }
    }

    fun setRandomCharacter(enabled: Boolean) {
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
        viewModelScope.launch {
            settings.setRandomAccessory(enabled)
            if (enabled) randomizer.randomizeNow()
        }
    }

    fun setRandomScope(scope: String) {
        viewModelScope.launch {
            settings.setRandomScope(scope)
            if (scope == SettingsRepository.SCOPE_PRESETS && state.value.randomCharacter) {
                settings.setRandomAccessory(false)
            }
        }
    }

    fun setChestVisibility(visibility: ChestVisibility) {
        viewModelScope.launch { settings.setChestVisibility(visibility) }
    }

    fun setShowClickCount(enabled: Boolean) {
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
        viewModelScope.launch { settings.setOverlayScale(state.value.overlayScale) }
    }

    fun setOverlayOpacity(opacity: Float) {
        viewModelScope.launch { settings.setOverlayOpacity(opacity) }
    }

    fun setOverlayTouchThrough(enabled: Boolean) {
        viewModelScope.launch { settings.setOverlayTouchThrough(enabled) }
    }

    fun setOverlayAutoHideFullscreen(enabled: Boolean) {
        viewModelScope.launch { settings.setOverlayAutoHideFullscreen(enabled) }
    }

    fun setOverlayNotification(enabled: Boolean) {
        viewModelScope.launch { settings.setOverlayNotification(enabled) }
    }

    fun setEmoteChance(chance: Float) {
        viewModelScope.launch { settings.setEmoteChance(chance) }
    }

    fun resetOverlayPosition() {
        viewModelScope.launch { settings.resetOverlayPosition() }
    }

    /**
     * 应用前台时悬浮窗默认触摸穿透；进入 15 秒编辑模式后可在应用内拖动。
     */
    fun enterOverlayEditMode() {
        if (!Settings.canDrawOverlays(context)) return
        ContextCompat.startForegroundService(
            context,
            Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_EDIT),
        )
    }

    fun setScreenClickListen(enabled: Boolean) {
        viewModelScope.launch { settings.setScreenClickListen(enabled) }
    }

    fun setRootInput(enabled: Boolean) {
        // 不直接关闭无障碍开关：无障碍还负责全屏检测；Root 运行时只由 ClickCounter 忽略点击计数。
        viewModelScope.launch { settings.setRootInput(enabled) }
    }

    fun startOverlay() {
        if (!Settings.canDrawOverlays(context)) return
        ContextCompat.startForegroundService(context, Intent(context, OverlayService::class.java))
        viewModelScope.launch { settings.setOverlayEnabled(true) }
    }

    fun stopOverlay() {
        context.stopService(Intent(context, OverlayService::class.java))
        viewModelScope.launch { settings.setOverlayEnabled(false) }
    }

    fun clearImageCache() {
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
        val roomNo = state.value.me?.roomNo.orEmpty()
        if (roomNo.isNotBlank()) socket.forceLeave(roomNo)
        socket.leaveRoom()
        viewModelScope.launch {
            runCatching { repository.refreshMe() }
        }
    }

    fun logout() {
        socket.stop()
        sessionRepository.logout()
        repository.clear()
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
