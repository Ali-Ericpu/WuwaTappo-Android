package com.rainccup.wuwatappo.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AppForegroundState
import com.rainccup.wuwatappo.core.data.AppearanceRepository
import com.rainccup.wuwatappo.core.data.BackgroundRewardStore
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.LootHistoryRepository
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.Appearance
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.ChestResult
import com.rainccup.wuwatappo.core.model.LootRecord
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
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
    val autoReplenishClicks: Boolean = false,
    val online: Boolean = false,
    val appearance: Appearance? = null,
    val reward: ChestResult? = null,
    val backgroundRewards: List<ChestResult> = emptyList(),
    val busy: Boolean = false,
    val message: UiMessage? = null,
) {
    val availableClicks: Long get() = (clicks - consume).coerceAtLeast(0)
}

/**
 * 首页 ViewModel。
 *
 * 负责点击计数展示、宝箱倒计时/自动开箱、换装同步和造型预设。自动开箱使用一个
 * 1 秒 ticker，但真正的开箱请求有 [HomeUiState.busy] 与 30 秒失败退避保护，
 * 不会因为网络慢而并发开箱。形象的权威副本在本机 DataStore，服务端同步失败会
 * 保留 pending 状态，下次刷新或启动时补推。
 */
class HomeViewModel(
    private val repository: TappoRepository,
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val appearanceRepository: AppearanceRepository,
    private val clickCounter: ClickCounter,
    private val lootHistory: LootHistoryRepository,
    private val socket: ClickSocket,
    private val backgroundRewards: BackgroundRewardStore,
    private val appForeground: AppForegroundState,
) : ViewModel() {

    val state: StateFlow<HomeUiState>
        field = MutableStateFlow(HomeUiState())

    val tapEvents = clickCounter.tapEvents

    private var lastOpenAt = 0L
    private var lastOpenFailureAt = 0L
    private var ticker: Job? = null
    private var appearanceJob: Job? = null
    private var appearanceUserId: Long? = null
    private var pendingSync: Appearance? = null
    private var syncInFlight = false

    init {
        viewModelScope.launch {
            clickCounter.clicks.collect { clicks -> state.update { it.copy(clicks = maxOf(it.clicks, clicks)) } }
        }
        viewModelScope.launch {
            clickCounter.consumed.collect { consumed ->
                state.update { it.copy(consume = maxOf(it.consume, consumed)) }
            }
        }
        viewModelScope.launch {
            // 休眠时 /user/me 不可用，外观需按已持久化的服务端用户 ID 直接从本地缓存加载。
            sessionRepository.ready.first { it }
            sessionRepository.session.collect { session ->
                if (session == null) {
                    appearanceJob?.cancel()
                    appearanceJob = null
                    appearanceUserId = null
                    state.update { it.copy(appearance = null) }
                } else {
                    sessionRepository.meId.value?.let { observeAppearance(it) }
                }
            }
        }
        viewModelScope.launch {
            sessionRepository.ready.first { it }
            sessionRepository.meId.collect { userId ->
                if (userId != null) observeAppearance(userId)
            }
        }
        viewModelScope.launch {
            repository.me.collect { me ->
                if (me == null) {
                    // 休眠冷启动时保留本地缓存外观，仅清空需要服务端 /user/me 的字段。
                    state.update { it.copy(me = null, reward = null) }
                    return@collect
                }
                clickCounter.syncFromServer(me.totalClickCount, me.totalClickConsume)
                state.update { current ->
                    current.copy(
                        me = me,
                        clicks = maxOf(current.clicks, me.totalClickCount),
                        consume = maxOf(current.consume, me.totalClickConsume),
                    )
                }
                if (appearanceUserId != me.id) observeAppearance(me.id)
                val local = runCatching { appearanceRepository.appearance(me.id).first() }.getOrNull()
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
            repository.bag.collect { bag -> state.update { it.copy(bag = bag) } }
        }
        viewModelScope.launch {
            backgroundRewards.rewards.collect { rewards ->
                state.update { it.copy(backgroundRewards = rewards) }
            }
        }
        viewModelScope.launch {
            repository.presets.collect { presets -> state.update { it.copy(presets = presets) } }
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
            socket.status.collect { status ->
                state.update { it.copy(online = status == ClickSocket.Status.Online) }
            }
        }
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(1_000.milliseconds)

                // 设备休眠时服务端不会接受交互；避免继续轮询开箱。
                if (sessionRepository.deviceSleeping.value) continue
                val current = state.value
                if (!current.autoClaim || current.busy) continue
                val now = System.currentTimeMillis()
                if (now - lastOpenFailureAt <= 30_000) continue
                val availableForCheck =
                    if (current.autoReplenishClicks) CHEST_COST else current.availableClicks
                val place = nextChest(current.me, now, availableForCheck)
                if (place != null) {
                    Telemetry.event("chest.auto_trigger", "place" to place)
                    openChest(place)
                }
            }
        }
    }

    fun tap() {
        if (sessionRepository.deviceSleeping.value) return
        clickCounter.tap()
        state.update { it.copy(clicks = maxOf(it.clicks, clickCounter.clicks.value)) }
    }

    fun openChest(place: String) {
        if (sessionRepository.deviceSleeping.value) return
        val current = state.value
        if (current.busy) return
        Telemetry.event("chest.request", "place" to place)
        val bagBefore = repository.bag.value
        val chestAt = if (place == PLACE_LEFT) current.me?.leftChest ?: 0 else current.me?.rightChest ?: 0
        if (chestAt > System.currentTimeMillis()) {
            postMessage(R.string.toast_chest_cooling)
            return
        }

        var clickNum = maxOf(current.clicks, clickCounter.clicks.value)
        if (clickNum - current.consume < CHEST_COST) {
            if (!current.autoReplenishClicks) {
                postMessage(R.string.toast_not_enough_clicks)
                return
            }
            clickCounter.add(CHEST_COST)
            clickNum = maxOf(clickNum, clickCounter.clicks.value)
            state.update { it.copy(clicks = maxOf(it.clicks, clickNum)) }
        }

        if (clickNum - current.consume < CHEST_COST) {
            postMessage(R.string.toast_not_enough_clicks)
            return
        }

        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { repository.openChest(place, clickNum) }
                .onSuccess { result ->
                    if (result == null) {
                        state.update { it.copy(busy = false) }
                        return@onSuccess
                    }
                    lastOpenAt = System.currentTimeMillis()
                    val isNew = bagBefore.none { it.assetId == result.assetId }
                    val reward = result.copy(isNew = isNew)
                    viewModelScope.launch {
                        lootHistory.add(
                            LootRecord(
                                assetId = result.assetId,
                                assetName = result.assetName,
                                assetType = result.assetType,
                                rarity = result.rarity,
                                createdAt = lastOpenAt,
                                isNew = isNew,
                            )
                        )
                    }
                    val me = state.value.me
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
                    clickCounter.spend(result.clickConsume.toLong())
                    val showNow = appForeground.foreground.value
                    if (!showNow) backgroundRewards.add(reward)
                    state.update {
                        it.copy(
                            busy = false,
                            me = updated,
                            reward = if (showNow) reward else it.reward,
                        )
                    }
                    refreshUser()
                    runCatching { repository.refreshBag() }
                }
                .onFailure { error ->
                    lastOpenFailureAt = System.currentTimeMillis()
                    state.update { it.copy(busy = false) }
                    postMessage(error)
                }
        }
    }

    fun dismissReward() {
        state.update { it.copy(reward = null) }
    }

    /** 休眠状态下的首页快捷入口；成功后由 deviceSleeping 流恢复换装按钮与资料同步。 */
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

    fun dismissBackgroundRewards() {
        backgroundRewards.clear()
    }

    fun toggleAutoClaim(enabled: Boolean) {
        Telemetry.event("settings.auto_claim", "enabled" to enabled)
        viewModelScope.launch { settings.setAutoClaim(enabled) }
        postMessage(if (enabled) R.string.toast_auto_on else R.string.toast_auto_off)
    }

    fun applyAppearance(
        characterId: Long?,
        characterName: String?,
        accessoryId: Long?,
        accessoryName: String?,
        emoteIds: List<Long> = emptyList(),
    ) {
        val me = state.value.me ?: return
        val resolvedCharacterId = characterId ?: me.characterId ?: return
        val resolvedAccessoryId = accessoryId ?: me.accessoryId
        if (resolvedAccessoryId == null) return
        val appearance = Appearance(
            characterId = resolvedCharacterId,
            characterName = characterName ?: me.characterName.orEmpty(),
            accessoryId = resolvedAccessoryId,
            accessoryName = accessoryName ?: me.accessoryName.orEmpty(),
            emoteIds = emoteIds.take(5),
        )
        Telemetry.event(
            "appearance.applied",
            "character" to resolvedCharacterId,
            "accessory" to resolvedAccessoryId,
            "emotes" to appearance.emoteIds.size,
        )
        viewModelScope.launch { appearanceRepository.save(me.id, appearance) }
        state.update { it.copy(appearance = appearance) }
        pushAppearance(appearance)
    }

    fun applyPreset(preset: Preset) {
        val me = state.value.me ?: return
        val appearance = Appearance(
            characterId = preset.characterAssetId,
            characterName = preset.characterName,
            accessoryId = preset.accessoryAssetId,
            accessoryName = preset.accessoryName,
            emoteIds = preset.emoteIds,
        )
        Telemetry.event(
            "preset.applied",
            "slot" to preset.presetId,
            "character" to preset.characterAssetId,
        )
        viewModelScope.launch { appearanceRepository.save(me.id, appearance) }
        state.update { it.copy(appearance = appearance) }
        pushAppearance(appearance)
    }

    fun createPreset(
        characterId: Long,
        accessoryId: Long,
        emoteIds: List<Long>,
    ) {
        if (characterId <= 0) return
        viewModelScope.launch {
            runCatching { repository.createPreset(characterId, accessoryId, emoteIds) }
                .onSuccess {
                    runCatching { repository.refreshPresets() }
                    postMessage(R.string.wardrobe_preset_created)
                }
                .onFailure { error ->
                    Telemetry.failure("preset.create", error)
                    postMessage(error)
                }
        }
    }

    fun replacePreset(
        presetId: Long,
        characterId: Long,
        accessoryId: Long,
        emoteIds: List<Long>,
    ) {
        if (characterId <= 0) return
        viewModelScope.launch {
            runCatching { repository.replacePreset(presetId, characterId, accessoryId, emoteIds) }
                .onSuccess {
                    Telemetry.event("preset.replaced", "slot" to presetId)
                    runCatching { repository.refreshPresets() }
                    postMessage(R.string.wardrobe_preset_replaced)
                }
                .onFailure {
                    Telemetry.failure("preset.replace", it)
                    postMessage(it)
                }
        }
    }

    fun resetAppearance() {
        val me = state.value.me ?: return
        Telemetry.event("appearance.reset")
        viewModelScope.launch { appearanceRepository.save(me.id, null) }
        state.update { it.copy(appearance = null) }
        postMessage(R.string.wardrobe_reset_done)
    }

    fun refresh() {
        if (state.value.busy) return
        Telemetry.event("home.refresh")
        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            var failed = false
            runCatching { repository.refreshMe() }
                .onFailure {
                    failed = true
                    Telemetry.failure("home.refresh.me", it)
                    postMessage(it)
                }
            runCatching { repository.refreshBag() }
            pendingSync?.let { pushAppearance(it) }
            state.update { it.copy(busy = false) }
            if (!failed) postMessage(R.string.home_refreshed)
        }
    }

    fun loadPresets() {
        if (state.value.presets.isNotEmpty()) return
        viewModelScope.launch {
            runCatching { repository.refreshPresets() }.onFailure {
                Telemetry.failure("home.presets", it)
                postMessage(it)
            }
        }
    }

    fun clearMessage() {
        state.update { it.copy(message = null) }
    }

    override fun onCleared() {
        ticker?.cancel()
        appearanceJob?.cancel()
    }

    private fun observeAppearance(userId: Long) {
        if (appearanceUserId == userId && appearanceJob?.isActive == true) return
        appearanceUserId = userId
        appearanceJob?.cancel()
        appearanceJob = viewModelScope.launch {
            appearanceRepository.appearance(userId).collect { appearance ->
                state.update { it.copy(appearance = appearance) }
            }
        }
    }

    private fun pushAppearance(appearance: Appearance) {
        if (syncInFlight) {
            pendingSync = appearance
            return
        }
        syncInFlight = true
        if (pendingSync == null) {
            state.update { it.copy(message = UiMessage.Resource(R.string.wardrobe_syncing)) }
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
                Telemetry.event(
                    "appearance.push.success",
                    "character" to appearance.characterId,
                    "accessory" to appearance.accessoryId,
                )
                state.update { it.copy(message = UiMessage.Resource(R.string.wardrobe_synced)) }
            }.onFailure { error ->
                Telemetry.failure("appearance.push", error)
                pendingSync = appearance
                val message = if (error is ApiException) {
                    UiMessage.Resource(R.string.wardrobe_sync_failed)
                } else {
                    error.toUiMessage()
                }
                state.update { it.copy(message = message) }
            }
            syncInFlight = false
        }
    }

    private suspend fun refreshUser() {
        runCatching { repository.refreshMe() }.onSuccess { me ->
            clickCounter.syncFromServer(me.totalClickCount, me.totalClickConsume)
            state.update {
                it.copy(
                    me = me,
                    clicks = maxOf(it.clicks, me.totalClickCount),
                    consume = maxOf(it.consume, me.totalClickConsume),
                )
            }
        }
    }

    private fun postMessage(error: Throwable) {
        Telemetry.failure("home", error)
        state.update { it.copy(message = error.toUiMessage()) }
    }

    private fun postMessage(resId: Int) {
        state.update { it.copy(message = UiMessage.Resource(resId)) }
    }

    private fun nextChest(me: Me?, now: Long, available: Long): String? {
        if (me == null || available < CHEST_COST) return null
        return when {
            me.leftChest <= now -> PLACE_LEFT
            me.rightChest <= now -> PLACE_RIGHT
            else -> null
        }
    }

    private companion object {
        const val CHEST_COST = 1_000L
        const val PLACE_LEFT = "left"
        const val PLACE_RIGHT = "right"
    }
}
