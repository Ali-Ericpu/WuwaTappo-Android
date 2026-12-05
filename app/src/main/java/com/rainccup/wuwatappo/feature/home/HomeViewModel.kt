package com.rainccup.wuwatappo.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.SessionStore
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.Appearance
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.ChestResult
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import com.rainccup.wuwatappo.di.AppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

data class HomeUiState(
    val me: Me? = null,
    val bag: List<BagItem> = emptyList(),
    val presets: List<Preset> = emptyList(),
    val clicks: Long = 0,
    val consume: Long = 0,
    val autoClaim: Boolean = false,
    val online: Boolean = false,
    val appearance: Appearance? = null,
    val reward: ChestResult? = null,
    val busy: Boolean = false,
    val now: Long = System.currentTimeMillis(),
    val message: UiMessage? = null,
) {
    val availableClicks: Long get() = (clicks - consume).coerceAtLeast(0)
}

class HomeViewModel(
    private val repository: TappoRepository,
    private val settings: SettingsRepository,
    private val store: SessionStore,
    private val socket: ClickSocket,
) : ViewModel() {

    private val uiState = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = uiState.asStateFlow()

    private var lastReportedClicks = 0L
    private var lastReportAt = 0L
    private var lastOpenAt = 0L
    private var lastOpenFailureAt = 0L
    private var ticker: Job? = null
    private var pendingSync: Appearance? = null
    private var syncInFlight = false

    init {
        viewModelScope.launch {
            repository.me.collect { me ->
                if (me == null) return@collect
                uiState.update { current ->
                    current.copy(
                        me = me,
                        clicks = maxOf(current.clicks, me.totalClickCount),
                        consume = maxOf(current.consume, me.totalClickConsume),
                    )
                }
                val local = uiState.value.appearance ?: store.loadAppearance(me.id)
                if (uiState.value.appearance == null && local != null) {
                    uiState.update { it.copy(appearance = local) }
                }
                val pending = pendingSync
                when {
                    pending != null -> pushAppearance(pending)
                    local != null && (
                        local.characterId != (me.characterId ?: 0) ||
                            local.accessoryId != (me.accessoryId ?: 0)
                        ) -> pushAppearance(local)
                }
            }
        }
        viewModelScope.launch {
            repository.bag.collect { bag -> uiState.update { it.copy(bag = bag) } }
        }
        viewModelScope.launch {
            repository.presets.collect { presets -> uiState.update { it.copy(presets = presets) } }
        }
        viewModelScope.launch {
            settings.autoClaim.collect { enabled -> uiState.update { it.copy(autoClaim = enabled) } }
        }
        viewModelScope.launch {
            socket.status.collect { status ->
                uiState.update { it.copy(online = status == ClickSocket.Status.Online) }
            }
        }
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(1_000.milliseconds)
                val now = System.currentTimeMillis()
                uiState.update { it.copy(now = now) }

                val current = uiState.value
                if (current.clicks > lastReportedClicks && now - lastReportAt >= 1_200) {
                    lastReportAt = now
                    lastReportedClicks = current.clicks
                    socket.report(current.clicks)
                }

                if (current.autoClaim && !current.busy && current.reward == null &&
                    now - lastOpenFailureAt > 30_000
                ) {
                    val place = nextChest(current.me, now, current.availableClicks)
                    if (place != null) openChest(place)
                }
            }
        }
    }

    fun tap() {
        uiState.update { it.copy(clicks = it.clicks + 1) }
    }

    fun openChest(place: String) {
        val current = uiState.value
        if (current.busy) return
        val chestAt = if (place == PLACE_LEFT) current.me?.leftChest ?: 0 else current.me?.rightChest ?: 0
        if (chestAt > current.now) {
            postMessage(R.string.toast_chest_cooling)
            return
        }
        if (current.availableClicks < CHEST_COST) {
            postMessage(R.string.toast_not_enough_clicks)
            return
        }
        uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { repository.openChest(place, current.clicks) }
                .onSuccess { result ->
                    lastOpenAt = System.currentTimeMillis()
                    val me = uiState.value.me
                    val fallback = lastOpenAt + 30 * 60 * 1000
                    val updated = me?.copy(
                        leftChest = when {
                            result.leftNextTime > 0 -> result.leftNextTime
                            place == PLACE_LEFT -> fallback
                            else -> me.leftChest
                        },
                        rightChest = when {
                            result.rightNextTime > 0 -> result.rightNextTime
                            place == PLACE_RIGHT -> fallback
                            else -> me.rightChest
                        },
                        totalClickConsume = me.totalClickConsume + result.clickConsume,
                    )
                    uiState.update {
                        it.copy(
                            busy = false,
                            me = updated,
                            consume = it.consume + result.clickConsume,
                            reward = result,
                        )
                    }
                    socket.report(uiState.value.clicks)
                    refreshUser()
                    runCatching { repository.refreshBag() }
                }
                .onFailure { error ->
                    lastOpenFailureAt = System.currentTimeMillis()
                    uiState.update { it.copy(busy = false) }
                    postMessage(error)
                }
        }
    }

    fun dismissReward() {
        uiState.update { it.copy(reward = null) }
    }

    fun toggleAutoClaim(enabled: Boolean) {
        settings.setAutoClaim(enabled)
        postMessage(if (enabled) R.string.toast_auto_on else R.string.toast_auto_off)
    }

    fun applyAppearance(
        characterId: Long?,
        characterName: String?,
        accessoryId: Long?,
        accessoryName: String?,
    ) {
        val me = uiState.value.me ?: return
        val resolvedCharacterId = characterId ?: me.characterId ?: return
        val resolvedAccessoryId = accessoryId ?: me.accessoryId
        if (resolvedAccessoryId == null) return
        val appearance = Appearance(
            characterId = resolvedCharacterId,
            characterName = characterName ?: me.characterName.orEmpty(),
            accessoryId = resolvedAccessoryId,
            accessoryName = accessoryName ?: me.accessoryName.orEmpty(),
            emoteIds = uiState.value.appearance?.emoteIds ?: emptyList(),
        )
        store.saveAppearance(me.id, appearance)
        uiState.update { it.copy(appearance = appearance) }
        pushAppearance(appearance)
    }

    fun applyPreset(preset: Preset) {
        val me = uiState.value.me ?: return
        val appearance = Appearance(
            characterId = preset.characterAssetId,
            characterName = preset.characterName,
            accessoryId = preset.accessoryAssetId,
            accessoryName = preset.accessoryName,
            emoteIds = preset.emoteIds,
        )
        store.saveAppearance(me.id, appearance)
        uiState.update { it.copy(appearance = appearance) }
        pushAppearance(appearance)
    }

    fun resetAppearance() {
        val me = uiState.value.me ?: return
        store.saveAppearance(me.id, null)
        uiState.update { it.copy(appearance = null) }
        postMessage(R.string.wardrobe_reset_done)
    }

    fun refresh() {
        uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { repository.refreshMe() }
                .onFailure { postMessage(it) }
            runCatching { repository.refreshBag() }
            pendingSync?.let { pushAppearance(it) }
            uiState.update { it.copy(busy = false) }
        }
    }

    fun loadPresets() {
        if (uiState.value.presets.isNotEmpty()) return
        viewModelScope.launch {
            runCatching { repository.refreshPresets() }.onFailure { postMessage(it) }
        }
    }

    fun clearMessage() {
        uiState.update { it.copy(message = null) }
    }

    override fun onCleared() {
        ticker?.cancel()
        super.onCleared()
    }

    private fun pushAppearance(appearance: Appearance) {
        if (syncInFlight) {
            pendingSync = appearance
            return
        }
        syncInFlight = true
        if (pendingSync == null) {
            uiState.update { it.copy(message = UiMessage.Resource(R.string.wardrobe_syncing)) }
        }
        viewModelScope.launch {
            runCatching {
                repository.updateAppearance(
                    characterId = appearance.characterId,
                    accessoryId = appearance.accessoryId,
                    emoteIds = appearance.emoteIds,
                )
            }.onSuccess {
                pendingSync = null
                uiState.update { it.copy(message = UiMessage.Resource(R.string.wardrobe_synced)) }
            }.onFailure { error ->
                pendingSync = appearance
                val message = if (error is ApiException) {
                    UiMessage.Resource(R.string.wardrobe_sync_failed)
                } else {
                    error.toUiMessage()
                }
                uiState.update { it.copy(message = message) }
            }
            syncInFlight = false
        }
    }

    private suspend fun refreshUser() {
        runCatching { repository.refreshMe() }.onSuccess { me ->
            val current = uiState.value
            val keepCooldown = System.currentTimeMillis() - lastOpenAt < 15_000
            val merged = if (keepCooldown && current.me != null) {
                me.copy(
                    leftChest = maxOf(me.leftChest, current.me.leftChest),
                    rightChest = maxOf(me.rightChest, current.me.rightChest),
                )
            } else {
                me
            }
            uiState.update { it.copy(me = merged, clicks = maxOf(it.clicks, me.totalClickCount)) }
        }
    }

    private fun postMessage(error: Throwable) {
        uiState.update { it.copy(message = error.toUiMessage()) }
    }

    private fun postMessage(resId: Int) {
        uiState.update { it.copy(message = UiMessage.Resource(resId)) }
    }

    private fun nextChest(me: Me?, now: Long, available: Long): String? {
        if (me == null || available < CHEST_COST) return null
        return when {
            me.leftChest <= now -> PLACE_LEFT
            me.rightChest <= now -> PLACE_RIGHT
            else -> null
        }
    }

    companion object {
        private const val CHEST_COST = 1_000L
        private const val PLACE_LEFT = "left"
        private const val PLACE_RIGHT = "right"

        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                HomeViewModel(
                    repository = container.tappoRepository,
                    settings = container.settings,
                    store = container.sessionStore,
                    socket = container.clickSocket,
                )
            }
        }
    }
}
