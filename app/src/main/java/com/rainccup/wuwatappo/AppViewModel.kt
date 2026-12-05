package com.rainccup.wuwatappo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.di.AppContainer
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AppViewModel(private val container: AppContainer) : ViewModel() {

    val session = container.sessionRepository.session
    val darkTheme: StateFlow<Boolean> = container.settings.darkTheme

    init {
        viewModelScope.launch {
            session.collectLatest { current ->
                if (current == null) {
                    container.clickSocket.stop()
                    container.tappoRepository.clear()
                } else {
                    bootstrap()
                }
            }
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        container.settings.setDarkTheme(enabled)
    }

    fun logout() {
        container.clickSocket.stop()
        container.sessionRepository.logout()
        container.tappoRepository.clear()
    }

    private suspend fun bootstrap() {
        val me = runCatching { container.tappoRepository.refreshMe() }.getOrNull() ?: return
        container.clickSocket.start(me.id)
        val config = runCatching { container.tappoRepository.refreshConfig() }.getOrNull()
        if (config != null) {
            runCatching { container.catalog.ensure(config.assetsHost, config.assetsJsonTs) }
            runCatching { container.names.ensure(config.assetsHost, config.assetsJsonTs) }
        }
        runCatching { container.tappoRepository.refreshBag() }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { AppViewModel(container) }
        }
    }
}
