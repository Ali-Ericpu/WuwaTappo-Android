package com.rainccup.wuwatappo.feature.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.RoomMember
import com.rainccup.wuwatappo.core.model.RoomState
import com.rainccup.wuwatappo.core.network.ClickSocket
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import com.rainccup.wuwatappo.di.AppContainer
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

    private val uiState = MutableStateFlow(RoomUiState())
    val state: StateFlow<RoomUiState> = uiState.asStateFlow()

    private var syncedFromProfile = false

    init {
        viewModelScope.launch {
            repository.me.collect { me ->
                uiState.update { it.copy(me = me) }
                if (!syncedFromProfile && me != null && me.roomNo.isNotBlank() &&
                    uiState.value.room.roomNo.isBlank()
                ) {
                    syncedFromProfile = true
                    enterRoom(me.roomNo, 0)
                }
            }
        }
        viewModelScope.launch {
            socket.status.collect { status ->
                uiState.update { it.copy(online = status == ClickSocket.Status.Online) }
            }
        }
        viewModelScope.launch {
            socket.members.collect { members -> applyMembers(members) }
        }
        viewModelScope.launch {
            socket.taps.collect { userId ->
                val name = uiState.value.room.members.firstOrNull { it.userId == userId }?.nickname
                val text = if (name.isNullOrBlank()) null else name
                uiState.update { current ->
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
        if (uiState.value.room.busy) return
        uiState.update { it.copy(room = it.room.copy(busy = true)) }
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
        if (uiState.value.room.busy) return
        uiState.update { it.copy(room = it.room.copy(busy = true)) }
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
        if (uiState.value.room.busy) return
        uiState.update { it.copy(room = it.room.copy(busy = true)) }
        viewModelScope.launch {
            roomCall { repository.randomJoin() }
                .onSuccess { (roomNo, count) -> enterRoom(roomNo, count) }
                .onFailure { error -> fail(error) }
        }
    }

    fun leaveRoom() {
        socket.leaveRoom()
        uiState.update { it.copy(room = RoomState()) }
        viewModelScope.launch {
            runCatching { repository.refreshMe() }
        }
    }

    fun tap() {
        if (uiState.value.room.roomNo.isBlank()) return
        socket.broadcastTap()
        uiState.update { it.copy(room = it.room.copy(lastTapBy = "")) }
    }

    fun clearMessage() {
        uiState.update { it.copy(message = null) }
    }

    private fun enterRoom(roomNo: String, memberCount: Int) {
        socket.joinRoom(roomNo)
        uiState.update {
            it.copy(
                room = RoomState(roomNo = roomNo, memberCount = memberCount),
            )
        }
    }

    private fun applyMembers(members: List<RoomMember>) {
        uiState.update { current ->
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
        val roomNo = uiState.value.me?.roomNo.orEmpty()
            .ifBlank { uiState.value.room.roomNo }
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
        uiState.update {
            it.copy(room = it.room.copy(busy = false), message = error.toUiMessage())
        }
    }

    private fun postMessage(resId: Int) {
        uiState.update { it.copy(message = UiMessage.Resource(resId)) }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { RoomViewModel(container.tappoRepository, container.clickSocket) }
        }
    }
}
