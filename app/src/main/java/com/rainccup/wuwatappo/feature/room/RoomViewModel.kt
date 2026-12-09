package com.rainccup.wuwatappo.feature.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.RoomMember
import com.rainccup.wuwatappo.core.model.RoomState
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RoomUiState(
    val me: Me? = null,
    val room: RoomState = RoomState(),
    val online: Boolean = false,
    val message: UiMessage? = null,
)

class RoomViewModel(
    private val repository: TappoRepository,
    private val socket: ClickSocket,
) : ViewModel() {

    val state: StateFlow<RoomUiState>
        field = MutableStateFlow(RoomUiState())

    private var syncedFromProfile = false

    init {
        viewModelScope.launch {
            repository.me.collect { me ->
                if (me == null) {
                    syncedFromProfile = false
                    state.value = RoomUiState()
                    return@collect
                }
                val ownerId = socket.ownerId.value
                state.update {
                    it.copy(
                        me = me,
                        room = it.room.copy(isOwner = ownerId != null && ownerId == me.id),
                    )
                }
                if (!syncedFromProfile && me.roomNo.isNotBlank() &&
                    state.value.room.roomNo.isBlank()
                ) {
                    syncedFromProfile = true
                    enterRoom(me.roomNo, 0)
                }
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
                val name = state.value.room.members.firstOrNull { it.userId == userId }?.nickname
                val text = if (name.isNullOrBlank()) null else name
                state.update { current ->
                    current.copy(
                        room = current.room.copy(
                            lastTapBy = text ?: current.room.lastTapBy,
                            memberCount = current.room.memberCount,
                        )
                    )
                }
            }
        }
    }

    fun createRoom() {
        if (state.value.room.busy) return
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
        state.update { it.copy(room = it.room.copy(busy = true)) }
        viewModelScope.launch {
            roomCall { repository.randomJoin() }
                .onSuccess { (roomNo, count) -> enterRoom(roomNo, count) }
                .onFailure { error -> fail(error) }
        }
    }

    fun leaveRoom() {
        socket.leaveRoom()
        state.update { it.copy(room = RoomState()) }
        viewModelScope.launch {
            runCatching { repository.refreshMe() }
        }
    }

    fun setRoomPublic(isPublic: Boolean) {
        val current = state.value.room
        if (!current.isOwner || current.roomNo.isBlank() || current.publicBusy) return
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
                    state.update {
                        it.copy(
                            room = it.room.copy(isPublic = current.isPublic, publicBusy = false),
                            message = error.toUiMessage(),
                        )
                    }
                }
        }
    }

    fun clearMessage() {
        state.update { it.copy(message = null) }
    }

    private fun enterRoom(roomNo: String, memberCount: Int) {
        socket.joinRoom(roomNo)
        state.update {
            it.copy(
                room = RoomState(roomNo = roomNo, memberCount = memberCount),
            )
        }
        viewModelScope.launch { runCatching { repository.refreshMe() } }
    }

    private fun applyMembers(members: List<RoomMember>) {
        state.update { current ->
            if (current.room.roomNo.isBlank()) {
                current
            } else {
                current.copy(
                    room = current.room.copy(
                        members = members,
                        memberCount = if (members.isEmpty()) current.room.memberCount else members.size,
                    )
                )
            }
        }
    }

    private suspend fun <T> roomCall(block: suspend () -> T): Result<T> {
        val first = runCatching { block() }
        val error = first.exceptionOrNull() ?: return first
        if (!isStillInRoom(error)) return first
        val roomNo = state.value.me?.roomNo.orEmpty()
            .ifBlank { state.value.room.roomNo }
        if (roomNo.isNotBlank()) {
            socket.forceLeave(roomNo)
            delay(800)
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
        state.update {
            it.copy(room = it.room.copy(busy = false), message = error.toUiMessage())
        }
    }

    private fun postMessage(resId: Int) {
        state.update { it.copy(message = UiMessage.Resource(resId)) }
    }
}
