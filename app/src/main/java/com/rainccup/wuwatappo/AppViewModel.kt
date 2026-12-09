package com.rainccup.wuwatappo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.network.ClickSocket
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AppViewModel(
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val tappo: TappoRepository,
    private val catalog: AssetCatalogRepository,
    private val names: NameRepository,
    private val clickCounter: ClickCounter,
    private val socket: ClickSocket,
) : ViewModel() {

    val session = sessionRepository.session
    val ready = sessionRepository.ready
    val darkTheme: Flow<Boolean> = settings.darkTheme

    init {
        viewModelScope.launch {
            session.collectLatest { current ->
                if (current == null) {
                    socket.stop()
                    clickCounter.reset()
                    tappo.clear()
                } else {
                    bootstrap()
                }
            }
        }
        // 进入房间后，角色点击（手动/无障碍/Root）全部同步给房间，不再依赖单独互动按钮。
        viewModelScope.launch {
            clickCounter.tapEvents.collect {
                if (tappo.me.value?.roomNo?.isNotBlank() == true) socket.broadcastTap()
            }
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { settings.setDarkTheme(enabled) }
    }

    fun logout() {
        socket.stop()
        sessionRepository.logout()
        tappo.clear()
    }

    private suspend fun bootstrap() {
        val me = runCatching { tappo.refreshMe() }.getOrNull() ?: return
        socket.start(me.id)
        val config = runCatching { tappo.refreshConfig() }.getOrNull()
        if (config != null) {
            runCatching { catalog.ensure(config.assetsHost, config.assetsJsonTs) }
            runCatching { names.ensure(config.assetsHost, config.assetsJsonTs) }
        }
        runCatching { tappo.refreshBag() }
    }
}
