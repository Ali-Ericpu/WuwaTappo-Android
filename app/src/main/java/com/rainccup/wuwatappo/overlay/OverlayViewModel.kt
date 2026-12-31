package com.rainccup.wuwatappo.overlay

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.core.data.AppForegroundState
import com.rainccup.wuwatappo.core.data.AppearanceRepository
import com.rainccup.wuwatappo.core.data.AssetCatalogRepository
import com.rainccup.wuwatappo.core.data.BackgroundRewardStore
import com.rainccup.wuwatappo.core.data.ChestVisibility
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.LootHistoryRepository
import com.rainccup.wuwatappo.core.data.NameRepository
import com.rainccup.wuwatappo.core.data.OverlayScaleState
import com.rainccup.wuwatappo.core.data.RoomOverlayEditState
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.Appearance
import com.rainccup.wuwatappo.core.model.ChestResult
import com.rainccup.wuwatappo.core.model.LootRecord
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.Session
import com.rainccup.wuwatappo.core.network.ClickSocket
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

data class OverlayUiState(
    val me: Me? = null,
    val characterId: Long? = null,
    val characterName: String? = null,
    val accessoryId: Long? = null,
    val accessoryName: String? = null,
    val clicks: Long = 0,
    val consume: Long = 0,
    val online: Boolean = false,
    val autoClaim: Boolean = false,
    val autoReplenishClicks: Boolean = false,
    val chestVisibility: ChestVisibility = ChestVisibility.READY,
    val showClickCount: Boolean = true,
    val showChestReward: Boolean = true,
    val blinking: Boolean = false,
    val sleeping: Boolean = false,
    val darkTheme: Boolean = false,
    val reward: ChestResult? = null,
    val opacity: Float = 1f,
    val overlayScale: Float = 1f,
    val emoteIds: List<Long> = emptyList(),
    val now: Long = System.currentTimeMillis(),
) {
    val availableClicks: Long get() = (clicks - consume).coerceAtLeast(0)
}

/**
 * 悬浮窗的 ViewModel。
 *
 * 与首页共用 [ClickCounter]/Socket：点击计数由点击层统一上报，悬浮窗只负责展示与
 * 开箱；悬浮窗进程中的 ComposeView 会随宿主重建，因此眨眼、开箱奖励等短时状态
 * 放在 ViewModel 而不是 Composable 里。
 */
class OverlayViewModel(
    private val repository: TappoRepository,
    private val sessionRepository: SessionRepository,
    private val settings: SettingsRepository,
    private val appearanceRepository: AppearanceRepository,
    private val catalog: AssetCatalogRepository,
    private val names: NameRepository,
    private val clickCounter: ClickCounter,
    private val lootHistory: LootHistoryRepository,
    private val socket: ClickSocket,
    private val backgroundRewards: BackgroundRewardStore,
    private val appForeground: AppForegroundState,
) : ViewModel() {

    val state: StateFlow<OverlayUiState>
        field = MutableStateFlow(OverlayUiState())

    val tapEvents = clickCounter.tapEvents

    private val emoteEventFlow = MutableSharedFlow<Long>(extraBufferCapacity = 64)
    val emoteEvents: SharedFlow<Long> = emoteEventFlow

    val closeEvents: SharedFlow<Unit>
        field = MutableSharedFlow(extraBufferCapacity = 1)

    /** 全屏联机桌宠悬浮窗状态（与自身桌宠悬浮窗分开）。 */
    val roomOverlayState: StateFlow<RoomOverlayUiState>
        field = MutableStateFlow(RoomOverlayUiState())

    private var roomOverlayEnabled = false
    private var roomOverlayOnlineOnly = true
    private var roomOverlayShowNicknames = true
    private var roomOverlayHiddenUsers: Set<Long> = emptySet()
    private var roomPositionsLoaded = false
    private var persistedRoomPositions: Map<Long, Pair<Float, Float>> = emptyMap()
    private var ownOverlayGeometry: OwnOverlayGeometry? = null
    private var selfRoomPosition: Pair<Float, Float>? = null
    private var selfPositionDirty = false
    private val roomTapPulses = mutableMapOf<Long, MutableIntState>()

    private var appearanceJob: Job? = null
    private var appearanceUserId: Long? = null
    private var appearance: Appearance? = null
    private var lastOpenAt = 0L
    private var lastOpenFailureAt = 0L
    private var openInFlight = false
    private var rewardJob: Job? = null

    @Volatile
    private var emoteChance = 0.30f

    init {
        viewModelScope.launch {
            sessionRepository.ready.first { it }
            if (sessionRepository.session.value == null) {
                Telemetry.event("overlay.close_no_session")
                closeEvents.emit(Unit)
                return@launch
            }
            // 先按已持久化的服务端用户 ID 加载本地缓存外观，保证休眠冷启动也能画出角色。
            sessionRepository.meId.value?.let { observeAppearance(it) }
            bootstrap()
        }
        viewModelScope.launch {
            sessionRepository.ready.first { it }
            sessionRepository.meId.collect { userId ->
                if (userId != null) observeAppearance(userId)
            }
        }
        viewModelScope.launch {
            sessionRepository.ready.first { it }
            sessionRepository.session.collect { session ->
                if (session == null) closeEvents.emit(Unit)
                refreshRoomOverlay()
            }
        }
        viewModelScope.launch {
            sessionRepository.deviceSleeping.collect { sleeping ->
                state.update { it.copy(sleeping = sleeping) }
            }
        }
        viewModelScope.launch {
            clickCounter.clicks.collect { clicks -> state.update { it.copy(clicks = maxOf(it.clicks, clicks)) } }
        }
        viewModelScope.launch {
            clickCounter.consumed.collect { consumed ->
                state.update { it.copy(consume = maxOf(it.consume, consumed)) }
            }
        }
        viewModelScope.launch {
            repository.me.collect { me ->
                if (me == null) return@collect
                clickCounter.syncFromServer(me.totalClickCount, me.totalClickConsume)
                state.update {
                    it.copy(
                        me = me,
                        clicks = maxOf(it.clicks, me.totalClickCount),
                        consume = maxOf(it.consume, me.totalClickConsume),
                    )
                }
                updateUrls()
                refreshRoomOverlay()
                if (appearanceUserId != me.id) observeAppearance(me.id)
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
            settings.overlayShowChestReward.collect { enabled ->
                if (!enabled) {
                    rewardJob?.cancel()
                    state.update { it.copy(showChestReward = false, reward = null) }
                } else {
                    state.update { it.copy(showChestReward = true) }
                }
            }
        }
        viewModelScope.launch {
            settings.darkTheme.collect { enabled ->
                state.update { it.copy(darkTheme = enabled) }
                roomOverlayState.update { it.copy(darkTheme = enabled) }
            }
        }
        viewModelScope.launch {
            settings.roomOverlayEnabled.collect { enabled ->
                roomOverlayEnabled = enabled
                refreshRoomOverlay()
            }
        }
        viewModelScope.launch {
            settings.roomOverlayOnlineOnly.collect { enabled ->
                roomOverlayOnlineOnly = enabled
                refreshRoomOverlay()
            }
        }
        viewModelScope.launch {
            settings.roomOverlayShowNicknames.collect { enabled ->
                roomOverlayShowNicknames = enabled
                roomOverlayState.update { it.copy(showNicknames = enabled) }
            }
        }
        viewModelScope.launch {
            settings.roomOverlayPositions.collect { positions ->
                persistedRoomPositions = positions
                roomPositionsLoaded = true
                refreshRoomOverlay()
            }
        }
        viewModelScope.launch {
            settings.roomOverlayHiddenUsers.collect { hidden ->
                roomOverlayHiddenUsers = hidden
                refreshRoomOverlay()
            }
        }
        viewModelScope.launch {
            RoomOverlayEditState.editing.collect { editing ->
                roomOverlayState.update { it.copy(editing = it.active && editing) }
            }
        }
        viewModelScope.launch {
            socket.members.collect { refreshRoomOverlay() }
        }
        viewModelScope.launch {
            socket.joinedRoom.collect { refreshRoomOverlay() }
        }
        viewModelScope.launch {
            socket.taps.collect { userId ->
                // 点击只推进该成员的脉冲状态，不重建整份房间状态，也不会触发整屏重组。
                roomTapPulses.getOrPut(userId) { mutableIntStateOf(0) }.intValue += 1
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
            settings.overlayOpacity.collect { opacity ->
                state.update { it.copy(opacity = opacity) }
                roomOverlayState.update { it.copy(opacity = opacity) }
            }
        }
        viewModelScope.launch {
            OverlayScaleState.scale.collect { scale ->
                state.update { it.copy(overlayScale = scale) }
                roomOverlayState.update { it.copy(overlayScale = scale) }
            }
        }
        viewModelScope.launch {
            settings.emoteChance.collect { chance -> emoteChance = chance }
        }
        viewModelScope.launch {
            // 表情由全局点击触发，不只是悬浮窗自身被点击。
            clickCounter.tapEvents.collect { maybeShowEmote() }
        }
        viewModelScope.launch {
            // 宿主 ComposeView 在前后台切换时可能重建，眨眼由 ViewModel 驱动。
            try {
                while (isActive) {
                    delay(
                        Random.nextLong(
                            BLINK_INTERVAL_MIN_MILLIS,
                            BLINK_INTERVAL_MAX_MILLIS + 1,
                        ).milliseconds
                    )
                    // 全屏联机桌宠显示时自身悬浮窗不可见，暂停眨眼状态更新，避免无意义重组。
                    if (roomOverlayState.value.active) continue
                    state.update { it.copy(blinking = true) }
                    delay(BLINK_DURATION_MILLIS.milliseconds)
                    state.update { it.copy(blinking = false) }
                }
            } finally {
                state.update { it.copy(blinking = false) }
            }
        }
        viewModelScope.launch {
            socket.status.collect { status ->
                state.update { it.copy(online = status == ClickSocket.Status.Online) }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(1_000.milliseconds)
                val now = System.currentTimeMillis()
                // 全屏联机桌宠显示时自身悬浮窗不可见，不再每秒写入 now，避免隐藏窗口每秒重组；
                // autoClaim 仍使用本地 now，openChest 用真实时间校验，功能不受影响。
                if (!roomOverlayState.value.active) {
                    state.update { it.copy(now = now) }
                }
                val current = state.value
                if (current.autoClaim && now - lastOpenFailureAt > 30_000) {
                    val availableForCheck =
                        if (current.autoReplenishClicks) CHEST_COST else current.availableClicks
                    val place = nextChest(current.me, now, availableForCheck)
                    if (place != null) openChest(place)
                }
            }
        }
    }

    fun tap() {
        if (state.value.sleeping) return
        clickCounter.tap()
        state.update { it.copy(clicks = maxOf(it.clicks, clickCounter.clicks.value)) }
    }

    fun openChest(place: String) {
        val current = state.value
        if (current.sleeping || openInFlight) return
        Telemetry.event("chest.request", "place" to place, "source" to "overlay")
        val bagBefore = repository.bag.value
        val chestAt = if (place == PLACE_LEFT) current.me?.leftChest ?: 0 else current.me?.rightChest ?: 0
        if (chestAt > System.currentTimeMillis()) return

        var clickNum = maxOf(current.clicks, clickCounter.clicks.value)
        if (clickNum - current.consume < CHEST_COST) {
            if (!current.autoReplenishClicks) return
            clickCounter.add(CHEST_COST)
            clickNum = maxOf(clickNum, clickCounter.clicks.value)
            state.update { it.copy(clicks = maxOf(it.clicks, clickNum)) }
        }
        if (clickNum - current.consume < CHEST_COST) return

        openInFlight = true
        viewModelScope.launch {
            runCatching { repository.openChest(place, clickNum) }
                .onSuccess { result ->
                    if (result == null) {
                        openInFlight = false
                        return@onSuccess
                    }
                    openInFlight = false
                    lastOpenAt = System.currentTimeMillis()
                    val isNew = bagBefore.none { it.assetId == result.assetId }
                    val reward = result.copy(isNew = isNew)
                    if (!appForeground.foreground.value) backgroundRewards.add(reward)
                    showReward(reward)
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
                    state.update {
                        it.copy(me = updated)
                    }
                    runCatching { repository.refreshMe() }
                    runCatching { repository.refreshBag() }
                }
                .onFailure { error ->
                    openInFlight = false
                    lastOpenFailureAt = System.currentTimeMillis()
                    Telemetry.failure("overlay.chest", error)
                }
        }
    }

    private suspend fun bootstrap() {
        if (sessionRepository.deviceSleeping.value) return
        val me = runCatching { repository.refreshMe() }.getOrElse { error ->
            Telemetry.failure("overlay.bootstrap", error)
            return
        }
        socket.start(me.id)
        val config = runCatching { repository.refreshConfig() }.getOrNull()
        if (config != null) {
            runCatching { catalog.ensure(config.assetsHost, config.assetsJsonTs) }
            runCatching { names.ensure(config.assetsHost, config.assetsJsonTs) }
            updateUrls()
        }
    }

    private fun observeAppearance(userId: Long) {
        if (appearanceUserId == userId && appearanceJob?.isActive == true) return
        appearanceUserId = userId
        appearanceJob?.cancel()
        appearanceJob = viewModelScope.launch {
            appearanceRepository.appearance(userId).collect { local ->
                appearance = local
                updateUrls()
            }
        }
    }

    private fun updateUrls() {
        val current = state.value
        val characterId = appearance?.characterId ?: current.me?.characterId
        val characterName = appearance?.characterName ?: current.me?.characterName
        val accessoryId = appearance?.accessoryId ?: current.me?.accessoryId
        val accessoryName = appearance?.accessoryName ?: current.me?.accessoryName
        state.update {
            it.copy(
                characterId = characterId,
                characterName = characterName,
                accessoryId = accessoryId,
                accessoryName = accessoryName,
                emoteIds = appearance?.emoteIds.orEmpty(),
            )
        }
        refreshRoomOverlay()
    }

    /**
     * 刷新全屏联机桌宠悬浮窗：成员、开关、编辑状态与位置。
     *
     * 位置以 userId 为 key 归一化保存；首次出现的玩家分配默认网格位置并落盘。
     */
    private fun refreshRoomOverlay() {
        val session = sessionRepository.session.value
        val main = state.value
        val me = main.me
        val active = roomOverlayEnabled && session != null && me != null &&
            me.roomNo.isNotBlank() && socket.joinedRoom.value == me.roomNo
        // 登录/me 尚未加载完成时保持编辑状态；只有确认退出房间或关闭功能才复位。
        val leaveEdit = session == null || !roomOverlayEnabled || (me != null && me.roomNo.isBlank())
        if (leaveEdit && RoomOverlayEditState.editing.value) {
            RoomOverlayEditState.update(false)
        }
        val members = if (active) buildRoomOverlayMembers(me, session, main) else emptyList()
        val previous = roomOverlayState.value
        val selfId = me?.id
        val shiftedMembers = members.filterNot { it.isSelf }
        val merged = LinkedHashMap<Long, Pair<Float, Float>>()
        merged.putAll(persistedRoomPositions)
        // 非房间状态只保留已持久化坐标，退出房间清空持久化后内存里的旧坐标不会残留或回写。
        if (active) merged.putAll(previous.positions)
        // 自己的桌宠跟随普通悬浮窗位置，不再使用联机坐标。
        if (selfId != null) merged.remove(selfId)
        var addedDefaults = false
        if (active && roomPositionsLoaded) {
            shiftedMembers.forEachIndexed { index, member ->
                if (merged[member.userId] == null) {
                    merged[member.userId] = defaultRoomPosition(index, shiftedMembers.size)
                    addedDefaults = true
                }
            }
        }
        val selfPosition = selfRoomPosition ?: previous.selfPosition
        roomOverlayState.update {
            it.copy(
                enabled = roomOverlayEnabled,
                active = active,
                editing = active && RoomOverlayEditState.editing.value,
                darkTheme = main.darkTheme,
                overlayScale = main.overlayScale,
                opacity = main.opacity,
                showNicknames = roomOverlayShowNicknames,
                members = members,
                positions = merged,
                selfPosition = selfPosition,
            )
        }
        if (addedDefaults) {
            viewModelScope.launch { settings.saveRoomOverlayPositions(merged) }
        }
    }

    /** 由 OverlayService 推送普通悬浮窗的当前位置与屏幕几何信息。 */
    fun updateOwnOverlayGeometry(geometry: OwnOverlayGeometry) {
        ownOverlayGeometry = geometry
        val normalized = geometry.normalizedCenter() ?: return
        selfRoomPosition = normalized
        refreshRoomOverlay()
    }

    private fun buildRoomOverlayMembers(
        me: Me,
        session: Session?,
        main: OverlayUiState,
    ): List<RoomOverlayMember> {
        val selfId = me.id
        val list = mutableListOf<RoomOverlayMember>()
        if (selfId !in roomOverlayHiddenUsers) {
            list += RoomOverlayMember(
                userId = selfId,
                nickname = me.nickname.ifBlank { session?.player?.playerName.orEmpty() },
                characterId = main.characterId?.takeIf { it > 0 }
                    ?: me.characterId?.takeIf { it > 0 },
                accessoryId = main.accessoryId?.takeIf { it > 0 }
                    ?: me.accessoryId?.takeIf { it > 0 },
                isSelf = true,
                tapPulse = roomTapPulses.getOrPut(selfId) { mutableIntStateOf(0) },
            )
        }
        socket.members.value.forEach { member ->
            if (member.userId == selfId) return@forEach
            if (member.userId in roomOverlayHiddenUsers) return@forEach
            if (roomOverlayOnlineOnly && !member.online) return@forEach
            list += RoomOverlayMember(
                userId = member.userId,
                nickname = member.nickname,
                characterId = member.characterAssetId.takeIf { it > 0 },
                accessoryId = member.accessoryAssetId.takeIf { it > 0 },
                isSelf = false,
                tapPulse = roomTapPulses.getOrPut(member.userId) { mutableIntStateOf(0) },
            )
        }
        return list
    }

    /** 默认位置：最多 4 列，从下往上排列。坐标是全屏窗口内的归一化中心点。 */
    private fun defaultRoomPosition(index: Int, count: Int): Pair<Float, Float> {
        val columns = minOf(4, maxOf(1, count))
        val column = index % columns
        val row = index / columns
        val x = (column + 0.5f) / columns
        val y = (0.72f + row * 0.16f).coerceAtMost(0.92f)
        return x to y
    }

    /** 编辑模式下拖动时只更新内存位置，抬手后再持久化。 */
    fun moveRoomOverlayMember(userId: Long, x: Float, y: Float) {
        val current = roomOverlayState.value
        if (!current.editing || !current.active) return
        val clamped = x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
        if (userId == state.value.me?.id) {
            selfRoomPosition = clamped
            selfPositionDirty = true
            roomOverlayState.update { it.copy(selfPosition = clamped) }
            return
        }
        roomOverlayState.update { state ->
            state.copy(positions = state.positions + (userId to clamped))
        }
    }

    /** 拖动结束（或取消）后保存所有玩家的位置；自己的位置写回普通悬浮窗位置。 */
    fun commitRoomOverlayPositions() {
        val current = roomOverlayState.value
        val selfId = state.value.me?.id
        val geometry = ownOverlayGeometry
        val selfPosition = current.selfPosition
        if (selfPositionDirty && selfId != null && geometry != null && selfPosition != null) {
            selfPositionDirty = false
            val (x, y) = geometry.windowPositionFor(selfPosition)
            ownOverlayGeometry = geometry.copy(positionX = x, positionY = y)
            viewModelScope.launch {
                if (geometry.landscape) {
                    settings.setOverlayLandscapePosition(x, y)
                } else {
                    settings.setOverlayPosition(x, y)
                }
            }
        }
        val positions = current.positions
        if (positions.isNotEmpty()) {
            viewModelScope.launch { settings.saveRoomOverlayPositions(positions) }
        }
    }

    /**
     * 悬浮窗的点击反馈用已装备表情替代 +1，概率由设置控制。
     */
    private fun maybeShowEmote() {
        if (state.value.sleeping) return
        val ids = state.value.emoteIds
        if (ids.isEmpty() || Random.nextFloat() >= emoteChance) return
        val picked = ids[Random.nextInt(ids.size)]
        AppLog.v("Overlay", "emote shown, asset=$picked")
        emoteEventFlow.tryEmit(picked)
    }

    /**
     * 随机展示开箱结果，2.5 秒后自动收起，不阻塞悬浮窗其他交互。
     */
    private fun showReward(result: ChestResult) {
        if (!state.value.showChestReward) return
        state.update { it.copy(reward = result) }
        rewardJob?.cancel()
        rewardJob = viewModelScope.launch {
            delay(REWARD_DURATION_MILLIS.milliseconds)
            state.update { it.copy(reward = null) }
        }
    }

    fun dismissReward() {
        state.update { it.copy(reward = null) }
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
        const val REWARD_DURATION_MILLIS = 2_500L
        const val BLINK_INTERVAL_MIN_MILLIS = 4_000L
        const val BLINK_INTERVAL_MAX_MILLIS = 6_000L
        const val BLINK_DURATION_MILLIS = 120L
    }
}
