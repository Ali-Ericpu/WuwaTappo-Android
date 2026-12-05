package com.rainccup.wuwatappo.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.ImageRepository
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import com.rainccup.wuwatappo.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val me: Me? = null,
    val bagCount: Int = 0,
    val presets: List<Preset> = emptyList(),
    val presetsLoading: Boolean = false,
    val online: Boolean = false,
    val autoClaim: Boolean = false,
    val darkTheme: Boolean = false,
    val busy: Boolean = false,
    val message: UiMessage? = null,
)

class SettingsViewModel(
    private val repository: TappoRepository,
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val socket: ClickSocket,
    private val images: ImageRepository,
) : ViewModel() {

    private val uiState = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.me.collect { me -> uiState.update { it.copy(me = me) } }
        }
        viewModelScope.launch {
            repository.bag.collect { bag -> uiState.update { it.copy(bagCount = bag.size) } }
        }
        viewModelScope.launch {
            repository.presets.collect { presets -> uiState.update { it.copy(presets = presets) } }
        }
        viewModelScope.launch {
            socket.status.collect { status ->
                uiState.update { it.copy(online = status == ClickSocket.Status.Online) }
            }
        }
        viewModelScope.launch {
            settings.autoClaim.collect { enabled -> uiState.update { it.copy(autoClaim = enabled) } }
        }
        viewModelScope.launch {
            settings.darkTheme.collect { enabled -> uiState.update { it.copy(darkTheme = enabled) } }
        }
    }

    fun setAutoClaim(enabled: Boolean) {
        settings.setAutoClaim(enabled)
    }

    fun setDarkTheme(enabled: Boolean) {
        settings.setDarkTheme(enabled)
    }

    fun refresh() {
        if (uiState.value.busy) return
        uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { repository.refreshMe() }
                .onFailure { postMessage(it) }
            runCatching { repository.refreshBag() }
            uiState.update { it.copy(busy = false) }
        }
    }

    fun loadPresets() {
        if (uiState.value.presetsLoading) return
        uiState.update { it.copy(presetsLoading = true) }
        viewModelScope.launch {
            runCatching { repository.refreshPresets() }
                .onFailure { postMessage(it) }
            uiState.update { it.copy(presetsLoading = false) }
        }
    }

    fun clearImageCache() {
        images.clearCache()
        postMessage(R.string.settings_cache_cleared)
    }

    fun leaveRoom() {
        val roomNo = uiState.value.me?.roomNo.orEmpty()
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
        uiState.update { it.copy(message = null) }
    }

    private fun postMessage(resId: Int) {
        uiState.update { it.copy(message = UiMessage.Resource(resId)) }
    }

    private fun postMessage(error: Throwable) {
        uiState.update { it.copy(message = error.toUiMessage()) }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                SettingsViewModel(
                    repository = container.tappoRepository,
                    sessionRepository = container.sessionRepository,
                    settings = container.settings,
                    socket = container.clickSocket,
                    images = container.images,
                )
            }
        }
    }
}
