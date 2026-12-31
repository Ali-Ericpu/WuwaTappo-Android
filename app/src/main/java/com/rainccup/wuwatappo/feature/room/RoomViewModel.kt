package com.rainccup.wuwatappo.feature.room

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.ClickCounter
import com.rainccup.wuwatappo.core.data.RoomOverlayEditState
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.diagnostics.LogFormat
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.RoomMember
import com.rainccup.wuwatappo.core.model.RoomState
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import com.rainccup.wuwatappo.overlay.OverlayService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

private const val ROOM_RECONNECT_TIMEOUT_MILLIS = 15_000L

/**
 * 怪盗模式的单次点击判定：只在房间内、开关开启、且点击来自其他玩家时计入。
 *
 * 抽成纯函数便于单测，避免服务端回显自己的点击时被重复计数。
 */
internal fun shouldStealClick(
    phantomThief: Boolean,
    roomNo: String,
    userId: Long,
    selfId: Long?,
): Boolean = phantomThief && roomNo.isNotBlank() && userId != 0L && userId != selfId

data class RoomUiState(
    val me: Me? = null,
    val room: RoomState = RoomState(),
    val online: Boolean = false,
    val phantomThief: Boolean = false,
    /** 房间页的联机玩家全屏悬浮窗开关。 */
    val roomOverlayEnabled: Boolean = false,
    /** 全屏悬浮窗是否处于编辑模式（无超时，需显式退出）。 */
    val roomOverlayEditing: Boolean = false,
    /** 是否只展示在线玩家。 */
    val roomOverlayOnlineOnly: Boolean = true,
    /** 是否显示玩家昵称。 */
    val roomOverlayShowNicknames: Boolean = true,
    /** 联机玩家悬浮窗中单独隐藏的玩家 userId。 */
    val roomOverlayHiddenUsers: Set<Long> = emptySet(),
    /** 每个成员的点击脉冲，驱动对应桌宠播放点击动作。 */
    val tapPulses: Map<Long, Int> = emptyMap(),
    val message: UiMessage? = null,
)

/**
 * 房间页 ViewModel。
 *
 * 房间号是 Socket 房间的订阅键，服务端 me 里的 roomNo 可能与本地状态短暂不一致，
 * 因此用 [syncedFromProfile]/[leavingRoom] 两个标记屏蔽「退房后又被旧数据拉回房间」。
 * 创建/加入遇到 "User is still in a room" 时会先强制退旧房再重试一次。
 */
class RoomViewModel(
    private val repository: TappoRepository,
    private val socket: ClickSocket,
    private val settings: SettingsRepository,
    private val clickCounter: ClickCounter,
    private val app: Application,
) : ViewModel() {

    val state: StateFlow<RoomUiState>
        field = MutableStateFlow(RoomUiState())

    private var syncedFromProfile = false
    private var leavingRoom = false

    /** 刚退出/清理的旧房间，用于服务端仍认为我们在房间时强制退房重试。 */
    private var lastLeftRoom: String? = null

    init {
        viewModelScope.launch {
            repository.me.collect { me ->
                if (me == null) {
                    syncedFromProfile = false
                    leavingRoom = false
                    lastLeftRoom = null
                    val phantomThief = state.value.phantomThief
                    state.value = RoomUiState(phantomThief = phantomThief)
                    return@collect
                }
                // 退房后服务端 me 可能还会短暂返回旧 roomNo，先屏蔽，避免界面又显示“仍在房间”。
                val profileMe = if (leavingRoom && me.roomNo.isNotBlank()) {
                    me.copy(roomNo = "")
                } else {
                    if (me.roomNo.isBlank()) leavingRoom = false
                    me
                }
                val ownerId = socket.ownerId.value
                state.update {
                    it.copy(
                        me = profileMe,
                        room = it.room.copy(isOwner = ownerId != null && ownerId == profileMe.id),
                    )
                }
                if (!syncedFromProfile && profileMe.roomNo.isNotBlank() &&
                    state.value.room.roomNo.isBlank()
                ) {
                    // 应用启动/重新登录时先尝试恢复旧房间，失败后再退出并提示。
                    syncedFromProfile = true
                    reconnectStaleRoom(profileMe.roomNo)
                }
            }
        }
        viewModelScope.launch {
            settings.phantomThief.collect { enabled ->
                state.update { it.copy(phantomThief = enabled) }
            }
        }
        viewModelScope.launch {
            settings.roomOverlayEnabled.collect { enabled ->
                state.update { it.copy(roomOverlayEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            RoomOverlayEditState.editing.collect { editing ->
                state.update { it.copy(roomOverlayEditing = editing) }
            }
        }
        viewModelScope.launch {
            settings.roomOverlayOnlineOnly.collect { enabled ->
                state.update { it.copy(roomOverlayOnlineOnly = enabled) }
            }
        }
        viewModelScope.launch {
            settings.roomOverlayShowNicknames.collect { enabled ->
                state.update { it.copy(roomOverlayShowNicknames = enabled) }
            }
        }
        viewModelScope.launch {
            settings.roomOverlayHiddenUsers.collect { hidden ->
                state.update { it.copy(roomOverlayHiddenUsers = hidden) }
            }
        }
        viewModelScope.launch {
            socket.status.collect { status ->
                state.update { it.copy(online = status == ClickSocket.Status.Online) }
            }
        }
        viewModelScope.launch {
            socket.members.collect { members -> applyMembers(members) }
        }
        viewModelScope.launch {
            socket.ownerId.collect { ownerId ->
                state.update { current ->
                    current.copy(
                        room = current.room.copy(
                            isOwner = ownerId != null && ownerId == current.me?.id,
                        ),
                    )
                }
            }
        }
        viewModelScope.launch {
            socket.roomPublic.collect { isPublic ->
                state.update { current ->
                    if (current.room.publicBusy) {
                        current
                    } else {
                        current.copy(room = current.room.copy(isPublic = isPublic))
                    }
                }
            }
        }
        viewModelScope.launch {
            socket.taps.collect { userId ->
                val current = state.value
                val selfId = current.me?.id
                if (shouldStealClick(current.phantomThief, current.room.roomNo, userId, selfId)) {
                    // 怪盗模式：其他玩家每点一次，自己的点击数 +1，由 ClickCounter 统一上报。
                    clickCounter.steal()
                }
                val name = current.room.members.firstOrNull { it.userId == userId }?.nickname
                val text = if (name.isNullOrBlank()) null else name
                state.update { state ->
                    val pulse = (state.tapPulses[userId] ?: 0) + 1
                    state.copy(
                        room = state.room.copy(
                            lastTapBy = text ?: state.room.lastTapBy,
                            memberCount = state.room.memberCount,
                        ),
                        tapPulses = state.tapPulses + (userId to pulse),
                    )
                }
            }
        }
    }

    fun createRoom() {
        if (state.value.room.busy) return
        Telemetry.event("room.create.request")
        state.update { it.copy(room = it.room.copy(busy = true)) }
        viewModelScope.launch {
            roomCall { repository.createRoom() }
                .onSuccess { roomNo -> enterRoom(roomNo, 1) }
                .onFailure { error -> fail(error) }
        }
    }

    fun joinRoom(roomNo: String) {
        val code = roomNo.trim()
        if (code.isBlank()) {
            postMessage(R.string.room_enter_code)
            return
        }
        if (state.value.room.busy) return
        Telemetry.event("room.join.request", "room" to LogFormat.maskId(code))
        state.update { it.copy(room = it.room.copy(busy = true)) }
        viewModelScope.launch {
            roomCall {
                repository.joinRoom(code)
                code
            }
                .onSuccess { entered -> enterRoom(entered, 0) }
                .onFailure { error -> fail(error) }
        }
    }

    fun randomJoin() {
        if (state.value.room.busy) return
        Telemetry.event("room.random.request")
        state.update { it.copy(room = it.room.copy(busy = true)) }
        viewModelScope.launch {
            roomCall { repository.randomJoin() }
                .onSuccess { [roomNo, count] -> enterRoom(roomNo, count) }
                .onFailure { error -> fail(error) }
        }
    }

    fun leaveRoom() {
        Telemetry.event("room.leave")
        RoomOverlayEditState.update(false)
        syncedFromProfile = true
        leavingRoom = true
        val roomNo = state.value.room.roomNo
            .ifBlank { state.value.me?.roomNo.orEmpty() }
        lastLeftRoom = roomNo.ifBlank { null }
        if (roomNo.isNotBlank()) {
            socket.forceLeave(roomNo)
        } else {
            socket.leaveRoom()
        }
        state.update {
            it.copy(
                me = it.me?.copy(roomNo = ""),
                room = RoomState(),
                tapPulses = emptyMap(),
                roomOverlayHiddenUsers = emptySet(),
            )
        }
        viewModelScope.launch {
            runCatching { settings.clearRoomOverlayMemberState() }
            runCatching { repository.refreshMe() }
        }
    }

    fun reconnect() {
        val roomNo = state.value.room.roomNo.ifBlank { state.value.me?.roomNo.orEmpty() }
        if (roomNo.isBlank()) return
        Telemetry.event("room.reconnect.request", "room" to LogFormat.maskId(roomNo))
        socket.reconnect()
    }

    fun setRoomPublic(isPublic: Boolean) {
        val current = state.value.room
        if (!current.isOwner || current.roomNo.isBlank() || current.publicBusy) return
        Telemetry.event("room.public.request", "isPublic" to isPublic)
        state.update {
            it.copy(room = it.room.copy(isPublic = isPublic, publicBusy = true))
        }
        viewModelScope.launch {
            runCatching { repository.setRoomPublic(current.roomNo, isPublic) }
                .onSuccess { confirmed ->
                    state.update {
                        it.copy(room = it.room.copy(isPublic = confirmed, publicBusy = false))
                    }
                }
                .onFailure { error ->
                    Telemetry.failure("room.public", error)
                    state.update {
                        it.copy(
                            room = it.room.copy(isPublic = current.isPublic, publicBusy = false),
                            message = error.toUiMessage(),
                        )
                    }
                }
        }
    }

    fun setPhantomThief(enabled: Boolean) {
        Telemetry.event("room.phantom_toggle", "enabled" to enabled)
        state.update { it.copy(phantomThief = enabled) }
        viewModelScope.launch { settings.setPhantomThief(enabled) }
    }

    /**
     * 房间页功能开关：开启后由 OverlayService 在房间内挂载全屏联机桌宠窗口；
     * 关闭时若自身悬浮窗也关闭，则停止前台服务。
     */
    fun setRoomOverlayEnabled(enabled: Boolean) {
        Telemetry.event("room.overlay_toggle", "enabled" to enabled)
        viewModelScope.launch {
            if (enabled && !android.provider.Settings.canDrawOverlays(app)) return@launch
            settings.setRoomOverlayEnabled(enabled)
            if (enabled) {
                ContextCompat.startForegroundService(app, Intent(app, OverlayService::class.java))
            } else {
                RoomOverlayEditState.update(false)
                if (!settings.overlayEnabled.first()) {
                    app.stopService(Intent(app, OverlayService::class.java))
                }
            }
        }
    }

    /** 进入/退出全屏桌宠编辑模式；编辑模式没有时间限制，只能通过显式按钮退出。 */
    fun setRoomOverlayEditing(enabled: Boolean) {
        val current = state.value
        if (enabled) {
            if (!current.roomOverlayEnabled || current.room.roomNo.isBlank()) {
                postMessage(R.string.room_overlay_edit_need_room)
                return
            }
            if (!android.provider.Settings.canDrawOverlays(app)) return
        }
        Telemetry.event("room.overlay_edit", "enabled" to enabled)
        RoomOverlayEditState.update(enabled)
        if (enabled) {
            ContextCompat.startForegroundService(app, Intent(app, OverlayService::class.java))
        }
    }

    fun setRoomOverlayOnlineOnly(enabled: Boolean) {
        Telemetry.event("room.overlay_online_only", "enabled" to enabled)
        state.update { it.copy(roomOverlayOnlineOnly = enabled) }
        viewModelScope.launch { settings.setRoomOverlayOnlineOnly(enabled) }
    }

    fun setRoomOverlayShowNicknames(enabled: Boolean) {
        Telemetry.event("room.overlay_show_nicknames", "enabled" to enabled)
        state.update { it.copy(roomOverlayShowNicknames = enabled) }
        viewModelScope.launch { settings.setRoomOverlayShowNicknames(enabled) }
    }

    /** 单独控制某位玩家的桌宠是否显示在联机玩家悬浮窗中。 */
    fun setRoomOverlayUserVisible(userId: Long, visible: Boolean) {
        if (userId <= 0) return
        Telemetry.event("room.overlay_member_visible", "visible" to visible)
        state.update { current ->
            current.copy(
                roomOverlayHiddenUsers = if (visible) {
                    current.roomOverlayHiddenUsers - userId
                } else {
                    current.roomOverlayHiddenUsers + userId
                },
            )
        }
        viewModelScope.launch { settings.setRoomOverlayUserVisible(userId, visible) }
    }

    fun clearMessage() {
        state.update { it.copy(message = null) }
    }

    private fun enterRoom(roomNo: String, memberCount: Int) {
        // 主动创建/加入后标记已同步，避免退房时旧的 me.roomNo 又把界面拉回房间。
        Telemetry.event(
            "room.entered",
            "room" to LogFormat.maskId(roomNo),
            "members" to memberCount,
        )
        syncedFromProfile = true
        leavingRoom = false
        lastLeftRoom = null
        socket.joinRoom(roomNo)
        state.update {
            it.copy(
                room = RoomState(roomNo = roomNo, memberCount = memberCount),
                tapPulses = emptyMap(),
            )
        }
        viewModelScope.launch { runCatching { repository.refreshMe() } }
    }

    private fun reconnectStaleRoom(roomNo: String) {
        Telemetry.event("room.reconnect.start", "room" to LogFormat.maskId(roomNo))
        leavingRoom = false
        lastLeftRoom = roomNo
        state.update { it.copy(room = RoomState(roomNo = roomNo)) }
        viewModelScope.launch {
            val online = withTimeoutOrNull(ROOM_RECONNECT_TIMEOUT_MILLIS.milliseconds) {
                socket.status.first { it == ClickSocket.Status.Online }
            } != null
            if (state.value.room.roomNo != roomNo) return@launch
            if (!online) {
                failRoomReconnect(roomNo)
                return@launch
            }
            socket.joinRoom(roomNo)
            val connected = withTimeoutOrNull(ROOM_RECONNECT_TIMEOUT_MILLIS.milliseconds) {
                combine(socket.status, socket.members) { status, members ->
                    status == ClickSocket.Status.Online && members.isNotEmpty()
                }.first { it }
            } != null
            // 等待期间用户可能已经主动离开或开了新房间，不要误处理旧房间。
            if (state.value.room.roomNo != roomNo) return@launch
            if (connected) {
                Telemetry.event("room.reconnect.success", "room" to LogFormat.maskId(roomNo))
                runCatching { repository.refreshMe() }
            } else {
                failRoomReconnect(roomNo)
            }
        }
    }

    private fun failRoomReconnect(roomNo: String) {
        Telemetry.event("room.reconnect.failed", "room" to LogFormat.maskId(roomNo))
        cleanupStaleRoom(roomNo)
        postMessage(R.string.room_reconnect_failed)
    }

    private fun cleanupStaleRoom(roomNo: String) {
        Telemetry.event("room.stale_cleanup", "room" to LogFormat.maskId(roomNo))
        leavingRoom = true
        lastLeftRoom = roomNo
        state.update {
            it.copy(
                me = it.me?.copy(roomNo = ""),
                room = RoomState(),
                roomOverlayHiddenUsers = emptySet(),
            )
        }
        viewModelScope.launch {
            socket.status.first { it == ClickSocket.Status.Online }
            // 如果等待期间用户已经开了新房间，不要把新房间误退掉。
            if (state.value.room.roomNo.isNotBlank()) return@launch
            runCatching { settings.clearRoomOverlayMemberState() }
            socket.forceLeave(roomNo)
            delay(500.milliseconds)
            runCatching { repository.refreshMe() }
        }
    }

    private fun applyMembers(members: List<RoomMember>) {
        state.update { current ->
            val memberCount = if (members.isEmpty()) current.room.memberCount else members.size
            if (current.room.roomNo.isBlank() ||
                (current.room.members == members && current.room.memberCount == memberCount)
            ) {
                current
            } else {
                current.copy(
                    room = current.room.copy(
                        members = members,
                        memberCount = memberCount,
                    )
                )
            }
        }
    }

    private suspend fun <T> roomCall(block: suspend () -> T): Result<T> {
        val first = runCatching { block() }
        val error = first.exceptionOrNull() ?: return first
        if (!isStillInRoom(error)) return first
        val roomNo = sequenceOf(
            state.value.me?.roomNo,
            state.value.room.roomNo,
            lastLeftRoom,
        ).firstOrNull { !it.isNullOrBlank() }.orEmpty()
        if (roomNo.isNotBlank()) {
            socket.forceLeave(roomNo)
            delay(800.milliseconds)
        }
        runCatching { repository.refreshMe() }
        return runCatching { block() }
    }

    private fun isStillInRoom(error: Throwable): Boolean {
        if (error !is ApiException) return false
        val message = error.message.lowercase()
        return message.contains("still in a room") || message.contains("still in room")
    }

    private fun fail(error: Throwable) {
        Telemetry.failure("room", error)
        state.update {
            it.copy(room = it.room.copy(busy = false), message = error.toUiMessage())
        }
    }

    private fun postMessage(resId: Int) {
        state.update { it.copy(message = UiMessage.Resource(resId)) }
    }
}