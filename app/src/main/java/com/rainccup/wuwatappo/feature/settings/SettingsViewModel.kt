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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val me: Me? = null,
    val bagCount: Int = 0,
    val presets: List<Preset> = emptyList(),
    val presetsLoading: Boolean = false,
    val online: Boolean = false,
    val autoClaim: Boolean = false,
    val darkTheme: Boolean = false,
    val overlayEnabled: Boolean = false,
    val randomCharacter: Boolean = false,
    val randomAccessory: Boolean = false,
    val randomScope: String = "bag",
    val alwaysShowChest: Boolean = false,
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
            settings.darkTheme.collect { enabled -> state.update { it.copy(darkTheme = enabled) } }
        }
        viewModelScope.launch {
            settings.overlayEnabled.collect { enabled -> state.update { it.copy(overlayEnabled = enabled) } }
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
            settings.alwaysShowChest.collect { enabled -> state.update { it.copy(alwaysShowChest = enabled) } }
        }
        viewModelScope.launch {
            settings.showClickCount.collect { enabled -> state.update { it.copy(showClickCount = enabled) } }
        }
    }

    fun setAutoClaim(enabled: Boolean) {
        viewModelScope.launch { settings.setAutoClaim(enabled) }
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

    fun loadPresets() {
        if (state.value.presetsLoading) return
        state.update { it.copy(presetsLoading = true) }
        viewModelScope.launch {
            runCatching { repository.refreshPresets() }
                .onFailure { postMessage(it) }
            state.update { it.copy(presetsLoading = false) }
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

    fun setAlwaysShowChest(enabled: Boolean) {
        viewModelScope.launch { settings.setAlwaysShowChest(enabled) }
    }

    fun setShowClickCount(enabled: Boolean) {
        viewModelScope.launch { settings.setShowClickCount(enabled) }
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
