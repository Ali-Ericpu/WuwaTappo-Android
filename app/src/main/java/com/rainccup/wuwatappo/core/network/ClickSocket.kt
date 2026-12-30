package com.rainccup.wuwatappo.core.network

import com.rainccup.wuwatappo.core.data.SessionHolder
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.LogFormat
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.RoomMember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

/**
 * 点击同步与房间状态的 Socket.IO 客户端。
 *
 * 服务端使用 Socket.IO v3 协议，但项目没有引入 Socket.IO 客户端，而是直接用
 * OkHttp WebSocket 手写帧解析：
 * - `0` 是握手，服务端随后自动发送 `40`；
 * - 客户端每 25 秒发送 `2` 心跳，服务端回 `3`；
 * - `4x` 开头的帧去掉长度前缀后是 JSON 事件数组。
 *
 * 重连由 [start] 中的循环负责（失败后 5 秒重试）。所有对外状态都是 StateFlow，
 * 首页、房间、悬浮窗共享同一连接，避免重复上报点击。
 */
class ClickSocket(
    private val client: OkHttpClient,
    private val holder: SessionHolder,
    private val json: Json,
    /** 服务端 fd 事件下发 90003：本设备被其他设备挤下线，进入休眠而非退出登录。 */
    private val onDeviceSleeping: () -> Unit = {},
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
    private var heartbeatJob: Job? = null
    private var socket: WebSocket? = null
    private val ackId = AtomicLong(1)
    private val connectionSeq = AtomicLong(0)
    private val reconnectGeneration = MutableStateFlow(0L)

    @Volatile
    private var active = false

    /** 设备休眠时暂停重连但保留房间订阅信息，激活后 resume 即可重新订阅。 */
    private val pausedState = MutableStateFlow(false)

    @Volatile
    private var roomNo: String? = null

    private var userId: Long = 0

    @Volatile
    private var lastFailureLogAt = 0L

    @Volatile
    private var lastRoomDetailRequestAt = 0L

    fun start(userId: Long) {
        if (active && this.userId == userId) return
        stop()
        this.userId = userId
        active = true
        Telemetry.event("socket.start", "user" to LogFormat.maskId(userId.toString()))
        launchLoop()
    }

    private fun launchLoop() {
        loopJob = scope.launch {
            while (isActive && active) {
                pausedState.first { !it }
                if (!active) break
                val generation = reconnectGeneration.value
                connectOnce()
                if (active) {
                    withTimeoutOrNull(RECONNECT_DELAY_MILLIS.milliseconds) {
                        reconnectGeneration.first { it != generation }
                    }
                }
            }
        }
    }

    /** 设备休眠（12002）：断开连接并暂停重连，保留当前房间/成员状态。 */
    fun pauseForDeviceSleep() {
        if (!active || pausedState.value) return
        pausedState.value = true
        Telemetry.event("socket.paused")
        reconnectGeneration.update { it + 1 }
        connectionSeq.incrementAndGet()
        stopHeartbeat()
        updateStatus(Status.Offline)
        val current = socket
        socket = null
        current?.close(1000, "device-sleep")
    }

    /** 设备激活后恢复连接；握手完成后仍按原 roomNo 重新订阅房间。 */
    fun resumeAfterDeviceSleep() {
        if (!active || !pausedState.value) return
        pausedState.value = false
        Telemetry.event("socket.resumed")
        reconnectGeneration.update { it + 1 }
    }

    /** 手动重连：立即断开当前连接/等待，保留当前房间并重新订阅。 */
    fun reconnect() {
        if (!active || pausedState.value) return
        Telemetry.event("socket.reconnect.request")
        reconnectGeneration.update { it + 1 }
        connectionSeq.incrementAndGet()
        stopHeartbeat()
        updateStatus(Status.Connecting)
        val current = socket
        socket = null
        if (current != null) {
            current.close(1000, "reconnect")
        } else {
            loopJob?.cancel()
            launchLoop()
        }
    }

    fun stop() {
        if (active) Telemetry.event("socket.stop")
        active = false
        pausedState.value = false
        connectionSeq.incrementAndGet()
        stopHeartbeat()
        socket?.close(1000, "bye")
        socket = null
        loopJob?.cancel()
        loopJob = null
        roomNo = null
        joinedRoomState.value = null
        ownerIdState.value = null
        roomPublicState.value = false
        membersState.value = emptyList()
        lastRoomDetailRequestAt = 0L
        updateStatus(Status.Offline)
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
        lastRoomDetailRequestAt = 0L
        Telemetry.event("room.join.request", "room" to LogFormat.maskId(room))
        send("42${nextAck()}[\"rm\",{\"r\":\"$room\"}]")
    }

    fun leaveRoom() {
        roomNo?.let { room ->
            Telemetry.event("room.leave.request", "room" to LogFormat.maskId(room))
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
        Telemetry.event("room.force_leave.request", "room" to LogFormat.maskId(room))
        send("42${nextAck()}[\"rl\",{\"r\":\"$room\"}]")
    }

    fun broadcastTap() {
        send("42[\"rc\"]")
    }

    private fun nextAck(): Long = ackId.getAndIncrement() % 1000

    /**
     * 发送一帧。掉线时静默丢弃：点击是高频操作，不能因为 Socket 不可用而阻塞 UI。
     * 仅用 VERBOSE 记录，避免反馈日志被大量 "frame dropped" 淹没。
     */
    private fun send(frame: String) {
        val sent = runCatching { socket?.send(frame) }.getOrNull() == true
        if (!sent) AppLog.v(TAG, "socket frame dropped (offline)")
    }

    private suspend fun connectOnce() {
        if (pausedState.value) return
        val token = holder.token
        if (token.isNullOrBlank()) {
            AppLog.d(TAG, "connect skipped: no token")
            return
        }
        val url = "wss://api-mc-wuwatappo.kurogames-global.com/socket.io/?token=$token&rm=$userId&EIO=3&transport=websocket"
        // 只输出脱敏后的地址，查询串中的 token 不会进入日志文件。
        AppLog.v(TAG, "connecting to ${LogFormat.sanitizeUrl(url)}")
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkModule.USER_AGENT)
            .header("Origin", "http://tauri.localhost")
            .build()

        val seq = connectionSeq.incrementAndGet()
        updateStatus(Status.Connecting)
        suspendCancellableCoroutine { continuation ->
            val listener = object : WebSocketListener() {
                private fun stale(): Boolean = connectionSeq.get() != seq

                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (stale()) {
                        webSocket.close(1000, "stale")
                        if (continuation.isActive) continuation.resume(Unit)
                        return
                    }
                    socket = webSocket
                    updateStatus(Status.Online)
                    Telemetry.event("socket.connected")
                    stopHeartbeat()
                    heartbeatJob = scope.launch {
                        while (isActive) {
                            delay(HEARTBEAT_INTERVAL_MILLIS.milliseconds)
                            if (socket !== webSocket) break
                            send("2")
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (!stale()) handleFrame(text)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (!stale()) {
                        stopHeartbeat()
                        socket = null
                        updateStatus(Status.Offline)
                        val now = System.currentTimeMillis()
                        if (now - lastFailureLogAt > FAILURE_LOG_INTERVAL_MILLIS) {
                            lastFailureLogAt = now
                            AppLog.w(TAG, "socket failure: ${t.message}", t)
                            Telemetry.event(
                                "socket.failed",
                                "type" to t.javaClass.simpleName,
                                "message" to t.message.orEmpty(),
                            )
                        }
                    }
                    if (continuation.isActive) continuation.resume(Unit)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (!stale()) {
                        stopHeartbeat()
                        socket = null
                        updateStatus(Status.Offline)
                        AppLog.d(TAG, "socket closed code=$code reason=$reason")
                    }
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
            val webSocket = client.newWebSocket(request, listener)
            continuation.invokeOnCancellation {
                webSocket.close(1000, "cancel")
                if (connectionSeq.get() == seq) {
                    stopHeartbeat()
                    socket = null
                }
            }
        }
    }

    /**
     * Socket.IO 帧分发：心跳、握手和事件帧。事件帧形如
     * `42["rc",{"a":"123|456"}]` 或 `42["rm",{...}]`。
     */
    private fun handleFrame(text: String) {
        when {
            text == "2" -> send("3")
            text.startsWith("0") -> {
                // 服务端会自动发送 40 完成默认命名空间连接；这里只恢复房间订阅。
                roomNo?.let { send("42${nextAck()}[\"rm\",{\"r\":\"$it\"}]") }
            }

            text.startsWith("4") -> {
                var index = 2
                while (index < text.length && text[index].isDigit()) index++
                if (index < text.length) parsePayload(text.substring(index))
            }
        }
    }

    /**
     * 房间状态帧只带成员 id/在线标记，桌宠素材 b/c 在 rd 返回的成员列表里。
     * 两秒内最多请求一次，避免房间状态频繁变化时刷帧。
     */
    private fun requestRoomDetail(force: Boolean = false) {
        val room = roomNo ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastRoomDetailRequestAt < 2_000) return
        lastRoomDetailRequestAt = now
        send("42" + nextAck() + "[\"rd\",{\"r\":\"" + room + "\"}]")
    }

    /** 重新订阅当前房间以刷新公开状态与成员快照（不清空本地房间）。 */
    private fun requestRoomSnapshot() {
        val room = roomNo ?: return
        send("42" + nextAck() + "[\"rm\",{\"r\":\"" + room + "\"}]")
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    /** 状态只在变化时写日志/埋点，避免心跳导致日志抖动。 */
    private fun updateStatus(status: Status) {
        if (statusState.value == status) return
        statusState.value = status
        Telemetry.event("socket.status", "status" to status.name)
    }

    private fun parsePayload(payload: String) {
        val array = runCatching { json.parseToJsonElement(payload).jsonArray }.getOrNull()
            ?: run {
                AppLog.v(TAG, "ignored malformed socket payload")
                return
            }
        val first = array.firstOrNull()
        if (first is JsonPrimitive) {
            when {
                first.content == "rc" -> {
                    val value = (array.getOrNull(1) as? JsonObject)
                        ?.get("a")?.jsonPrimitive?.content
                        .orEmpty()
                    emitTaps(value)
                    return
                }

                // 设备状态通知：c=90003 表示其他设备激活后本设备转入休眠（桌面端 onDeviceSleeping）。
                first.content == "fd" -> {
                    val payload = array.getOrNull(1) as? JsonObject ?: return
                    val code = payload["c"]?.jsonPrimitive?.content?.toIntOrNull() ?: return
                    Telemetry.event("socket.fd", "code" to code)
                    if (code == 90003) {
                        AppLog.w(TAG, "device sleeping signal received via socket fd")
                        onDeviceSleeping()
                    }
                    return
                }

                // 房主转移：1.0.7 起房主连续离线满 72 小时会由服务端随机转移（也用于手动转让）。
                first.content == "rt" -> {
                    val payload = array.getOrNull(1) as? JsonObject ?: return
                    val previousOwner = payload["a"]?.jsonPrimitive?.content?.toLongOrNull() ?: return
                    val newOwner = payload["o"]?.jsonPrimitive?.content?.toLongOrNull() ?: return
                    if (previousOwner <= 0 || newOwner <= 0 || previousOwner == newOwner) return
                    ownerIdState.value = newOwner
                    membersState.value = membersState.value.map {
                        it.copy(isOwner = it.userId == newOwner)
                    }
                    Telemetry.event("room.owner_transferred", "newOwner" to LogFormat.maskId(newOwner.toString()))
                    // 新房主需要拿到最新的公开房状态；非房主也刷新一次成员快照以对齐服务端。
                    requestRoomSnapshot()
                    return
                }
                // 成员离线：只更新在线标记，保留在成员列表中。
                first.content == "ro" -> {
                    val payload = array.getOrNull(1) as? JsonObject ?: return
                    val userId = payload["a"]?.jsonPrimitive?.content?.toLongOrNull() ?: return
                    if (userId > 0) {
                        membersState.value = membersState.value.map {
                            if (it.userId == userId) it.copy(online = false) else it
                        }
                    }
                    return
                }
                first.content == "rj" -> {
                    val payload = array.getOrNull(1) as? JsonObject ?: return
                    val userId = payload["a"]?.jsonPrimitive?.content?.toLongOrNull() ?: return
                    val current = membersState.value
                    val existing = current.firstOrNull { it.userId == userId }
                    val joined = RoomMember(
                        userId = userId,
                        nickname = payload["n"]?.jsonPrimitive?.content.orEmpty(),
                        characterAssetId = payload["b"]?.jsonPrimitive?.content?.toLongOrNull()
                            ?: 0,
                        accessoryAssetId = payload["c"]?.jsonPrimitive?.content?.toLongOrNull()
                            ?: 0,
                        isOwner = existing?.isOwner ?: false,
                        online = true,
                    )
                    membersState.value = if (existing == null) {
                        current + joined
                    } else {
                        current.map { if (it.userId == userId) joined else it }
                    }
                    requestRoomDetail()
                    return
                }
                // 退房回执：本地已经清空房间，无需处理。
                first.content == "rs" -> return
                first.content == "rl" -> {
                    val payload = array.getOrNull(1) as? JsonObject ?: return
                    val userId = payload["a"]?.jsonPrimitive?.content?.toLongOrNull() ?: return
                    membersState.value = membersState.value.filterNot { it.userId == userId }
                    return
                }
            }
        }
        array.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            (obj["d"] as? JsonObject)?.let { room ->
                room["p"]?.jsonPrimitive?.content?.toIntOrNull()?.let { publicFlag ->
                    roomPublicState.value = publicFlag == 1
                }
                room["m"]?.let { list ->
                    val known = membersState.value.associateBy { it.userId }
                    val members = parseMembers(list.jsonArray, withUserId = false, withOwner = true)
                        .map { member ->
                            val previous = known[member.userId]
                            // 房间状态帧只带 o/n/u/l，不带 b/c；保留上一帧解析到的桌宠素材。
                            member.copy(
                                characterAssetId = member.characterAssetId
                                    .takeIf { it > 0 } ?: previous?.characterAssetId ?: 0,
                                accessoryAssetId = member.accessoryAssetId
                                    .takeIf { it > 0 } ?: previous?.accessoryAssetId ?: 0,
                            )
                        }
                    ownerIdState.value = members.firstOrNull { it.isOwner }?.userId
                    membersState.value = members
                    val missingAssets = members.filter { it.characterAssetId == 0L }
                    if (missingAssets.any { it.userId !in known }) {
                        // 中途加入的新成员还没有 b/c，强制补一次 rd。
                        requestRoomDetail(force = true)
                    } else if (missingAssets.isNotEmpty()) {
                        requestRoomDetail()
                    }
                }
            }
            obj["l"]?.let { list ->
                val ownerId = ownerIdState.value
                val known = membersState.value.associateBy { it.userId }
                membersState.value = parseMembers(list.jsonArray, withUserId = true)
                    .map { member ->
                        val previous = known[member.userId]
                        member.copy(
                            isOwner = ownerId != null && member.userId == ownerId,
                            // 成员列表帧没有 online 字段，沿用房间信息帧里的 l 标记。
                            online = previous?.online ?: member.online,
                            characterAssetId = member.characterAssetId
                                .takeIf { it > 0 } ?: previous?.characterAssetId ?: 0,
                            accessoryAssetId = member.accessoryAssetId
                                .takeIf { it > 0 } ?: previous?.accessoryAssetId ?: 0,
                        )
                    }
                val missingAssets = membersState.value.filter { it.characterAssetId == 0L }
                if (missingAssets.any { it.userId !in known }) {
                    requestRoomDetail(force = true)
                } else if (missingAssets.isNotEmpty()) {
                    requestRoomDetail()
                }
            }
        }
    }

    private fun emitTaps(value: String) {
        value.split('|').forEach { part ->
            part.trim().toLongOrNull()?.let { tapsState.tryEmit(it) }
        }
    }

    private fun parseMembers(
        array: JsonArray,
        withUserId: Boolean,
        withOwner: Boolean = false,
    ): List<RoomMember> = array.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val userId = obj[if (withUserId) "a" else "u"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0
        val nickname = obj["n"]?.jsonPrimitive?.content.orEmpty()
        if (userId == 0L && nickname.isBlank()) return@mapNotNull null
        RoomMember(
            userId = userId,
            nickname = nickname,
            characterAssetId = obj["b"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0,
            accessoryAssetId = obj["c"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0,
            isOwner = withOwner && obj["o"]?.jsonPrimitive?.content?.toIntOrNull() == 1,
            online = obj["l"]?.jsonPrimitive?.content?.toIntOrNull() != 0,
        )
    }

    private companion object {
        const val TAG = "ClickSocket"
        const val RECONNECT_DELAY_MILLIS = 5_000L
        const val FAILURE_LOG_INTERVAL_MILLIS = 60_000L
        const val HEARTBEAT_INTERVAL_MILLIS = 25_000L
    }
}
