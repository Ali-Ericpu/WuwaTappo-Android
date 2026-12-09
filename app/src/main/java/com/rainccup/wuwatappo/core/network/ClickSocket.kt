package com.rainccup.wuwatappo.core.network

import com.rainccup.wuwatappo.core.data.SessionHolder
import com.rainccup.wuwatappo.core.model.RoomMember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

class ClickSocket(
    private val client: OkHttpClient,
    private val holder: SessionHolder,
    private val json: Json,
) {
    enum class Status { Offline, Connecting, Online }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val statusState = MutableStateFlow(Status.Offline)
    val status: StateFlow<Status> = statusState

    private val membersState = MutableStateFlow<List<RoomMember>>(emptyList())
    val members: StateFlow<List<RoomMember>> = membersState

    private val joinedRoomState = MutableStateFlow<String?>(null)
    val joinedRoom: StateFlow<String?> = joinedRoomState

    private val ownerIdState = MutableStateFlow<Long?>(null)
    val ownerId: StateFlow<Long?> = ownerIdState

    private val roomPublicState = MutableStateFlow(false)
    val roomPublic: StateFlow<Boolean> = roomPublicState

    private val tapsState = MutableSharedFlow<Long>(extraBufferCapacity = 64)
    val taps: SharedFlow<Long> = tapsState

    private var loopJob: Job? = null
    private var socket: WebSocket? = null
    private val ackId = AtomicLong(1)

    @Volatile
    private var active = false

    @Volatile
    private var roomNo: String? = null

    private var userId: Long = 0

    fun start(userId: Long) {
        if (active && this.userId == userId) return
        stop()
        this.userId = userId
        active = true
        loopJob = scope.launch {
            while (isActive && active) {
                connectOnce()
                if (active) delay(5_000)
            }
        }
    }

    fun stop() {
        active = false
        socket?.close(1000, "bye")
        socket = null
        loopJob?.cancel()
        loopJob = null
        roomNo = null
        joinedRoomState.value = null
        ownerIdState.value = null
        roomPublicState.value = false
        membersState.value = emptyList()
        statusState.value = Status.Offline
    }

    fun report(totalClicks: Long) {
        send("42${nextAck()}[\"cr\",{\"num\":$totalClicks}]")
    }

    fun joinRoom(room: String) {
        roomNo = room
        joinedRoomState.value = room
        ownerIdState.value = null
        roomPublicState.value = false
        membersState.value = emptyList()
        send("42${nextAck()}[\"rm\",{\"r\":\"$room\"}]")
    }

    fun leaveRoom() {
        roomNo?.let { room ->
            send("42${nextAck()}[\"rl\",{\"r\":\"$room\"}]")
        }
        roomNo = null
        joinedRoomState.value = null
        ownerIdState.value = null
        roomPublicState.value = false
        membersState.value = emptyList()
    }

    fun forceLeave(room: String) {
        roomNo = null
        joinedRoomState.value = null
        ownerIdState.value = null
        roomPublicState.value = false
        membersState.value = emptyList()
        send("42${nextAck()}[\"rl\",{\"r\":\"$room\"}]")
    }

    fun broadcastTap() {
        send("42[\"rc\"]")
    }

    private fun nextAck(): Long = ackId.getAndIncrement() % 1000

    private fun send(frame: String) {
        runCatching { socket?.send(frame) }
    }

    private suspend fun connectOnce() {
        val token = holder.token ?: return
        val url = "wss://api-mc-wuwatappo.kurogames-global.com/socket.io/" +
            "?token=$token&rm=$userId&EIO=3&transport=websocket"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkModule.USER_AGENT)
            .header("Origin", "http://tauri.localhost")
            .build()

        statusState.value = Status.Connecting
        suspendCancellableCoroutine { continuation ->
            val listener = object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    socket = webSocket
                    statusState.value = Status.Online
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleFrame(text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    socket = null
                    statusState.value = Status.Offline
                    if (continuation.isActive) continuation.resume(Unit)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    socket = null
                    statusState.value = Status.Offline
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
            val webSocket = client.newWebSocket(request, listener)
            continuation.invokeOnCancellation {
                webSocket.close(1000, "cancel")
                socket = null
            }
        }
    }

    private fun handleFrame(text: String) {
        when {
            text == "2" -> send("3")
            text.startsWith("0") -> {
                send("40")
                roomNo?.let { send("42${nextAck()}[\"rm\",{\"r\":\"$it\"}]") }
            }
            text.startsWith("4") -> {
                var index = 2
                while (index < text.length && text[index].isDigit()) index++
                if (index < text.length) parsePayload(text.substring(index))
            }
        }
    }

    private fun parsePayload(payload: String) {
        val array = runCatching { json.parseToJsonElement(payload).jsonArray }.getOrNull() ?: return
        val first = array.firstOrNull()
        if (first is JsonPrimitive && first.content == "rc") {
            val value = (array.getOrNull(1) as? kotlinx.serialization.json.JsonObject)
                ?.get("a")?.jsonPrimitive?.content
                .orEmpty()
            emitTaps(value)
            return
        }
        array.forEach { element ->
            val obj = element as? kotlinx.serialization.json.JsonObject ?: return@forEach
            (obj["d"] as? kotlinx.serialization.json.JsonObject)?.let { room ->
                room["p"]?.jsonPrimitive?.content?.toIntOrNull()?.let { publicFlag ->
                    roomPublicState.value = publicFlag == 1
                }
                room["m"]?.let { list ->
                    val members = parseMembers(list.jsonArray, withUserId = false, withOwner = true)
                    ownerIdState.value = members.firstOrNull { it.isOwner }?.userId
                    membersState.value = members
                }
            }
            obj["l"]?.let { list ->
                val ownerId = ownerIdState.value
                membersState.value = parseMembers(list.jsonArray, withUserId = true)
                    .map { it.copy(isOwner = ownerId != null && it.userId == ownerId) }
            }
            obj["a"]?.jsonPrimitive?.content?.let { emitTaps(it) }
        }
    }

    private fun emitTaps(value: String) {
        value.split('|').forEach { part ->
            part.trim().toLongOrNull()?.let { tapsState.tryEmit(it) }
        }
    }

    private fun parseMembers(
        array: kotlinx.serialization.json.JsonArray,
        withUserId: Boolean,
        withOwner: Boolean = false,
    ): List<RoomMember> = array.mapNotNull { element ->
        val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
        val userId = obj[if (withUserId) "a" else "u"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0
        val nickname = obj["n"]?.jsonPrimitive?.content.orEmpty()
        if (userId == 0L && nickname.isBlank()) return@mapNotNull null
        RoomMember(
            userId = userId,
            nickname = nickname,
            characterAssetId = obj["b"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0,
            accessoryAssetId = obj["c"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0,
            isOwner = withOwner && obj["o"]?.jsonPrimitive?.content?.toIntOrNull() == 1,
        )
    }
}
