package com.rainccup.wuwatappo.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.LogFormat
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.DeviceLimitException
import com.rainccup.wuwatappo.core.model.LoginDevice
import com.rainccup.wuwatappo.core.model.LoginDevices
import com.rainccup.wuwatappo.core.model.Player
import com.rainccup.wuwatappo.core.model.SdkAccount
import com.rainccup.wuwatappo.core.model.Session
import com.rainccup.wuwatappo.core.network.AUTH_ERROR_CODES
import com.rainccup.wuwatappo.core.network.AccountApi
import com.rainccup.wuwatappo.core.network.ApiEnvelope
import com.rainccup.wuwatappo.core.network.AuthLoginRequest
import com.rainccup.wuwatappo.core.network.DeviceRemoveRequest
import com.rainccup.wuwatappo.core.network.DeviceUpdateRequest
import com.rainccup.wuwatappo.core.network.LoginResponseDto
import com.rainccup.wuwatappo.core.network.KuroSdkApi
import com.rainccup.wuwatappo.core.network.PlayerQueryRequest
import com.rainccup.wuwatappo.core.network.TappoApi
import com.rainccup.wuwatappo.core.network.UidLoginRequest
import com.rainccup.wuwatappo.core.network.UidSendCodeRequest
import com.rainccup.wuwatappo.core.network.UserLogoutRequest
import com.rainccup.wuwatappo.core.network.apiEnvelope
import com.rainccup.wuwatappo.core.network.apiCall
import com.rainccup.wuwatappo.core.network.apiCallNoData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * 登录态仓库：短信/UUID 两条登录链路、角色查询、会话持久化与过期处理。
 *
 * 会话同时保存在 DataStore（跨进程重启）和 [SessionHolder]（给同步拦截器读取）。
 * 日志只记录登录阶段与脱敏后的 UID，不记录手机号、验证码、access_token。
 */
class SessionRepository(
    private val dataStore: DataStore<Preferences>,
    private val holder: SessionHolder,
    private val device: DeviceIdentity,
    private val sdkApi: KuroSdkApi,
    private val accountApi: AccountApi,
    private val tappoApi: TappoApi,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val session: StateFlow<Session?>
        field = MutableStateFlow<Session?>(null)

    val ready: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val lastPhone: StateFlow<String>
        field = MutableStateFlow("")

    val sessionExpired: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /** 1.0.7 设备休眠：业务码 12002 时置位，激活设备后恢复，不清理登录态。 */
    private val _deviceSleeping = MutableStateFlow(false)
    val deviceSleeping: StateFlow<Boolean> = _deviceSleeping

    /** /user/me 的用户 ID（与 session.player.playerId 不同），用于休眠冷启动时读取外观缓存。 */
    private val _meId = MutableStateFlow<Long?>(null)
    val meId: StateFlow<Long?> = _meId

    private val _deviceActivating = MutableStateFlow(false)
    val deviceActivating: StateFlow<Boolean> = _deviceActivating

    val currentDeviceId: String get() = device.loginDeviceId
    val currentDeviceName: String get() = device.loginDeviceName

    /** 上一次记录的会话玩家，避免 DataStore 每次写入都重复打日志。 */
    private var lastRestoredPlayerId: Long? = null

    /** 登出期间忽略 DataStore 中尚未清理的旧会话，避免旧快照把 session 又写回来。 */
    @Volatile
    private var logoutPending = false

    init {
        scope.launch {
            dataStore.data.collect { prefs ->
                if (logoutPending && prefs.toSession() != null) return@collect
                applyPreferences(prefs)
            }
        }
    }

    private fun applyPreferences(prefs: Preferences) {
        val restored = prefs.toSession()
        val firstLoad = !ready.value
        session.value = restored
        holder.token = restored?.token
        if (restored == null) {
            _deviceSleeping.value = false
            _deviceActivating.value = false
            _meId.value = null
        } else if (firstLoad) {
            // 冷启动时从本地恢复休眠状态；运行期间以内存状态为准，避免 DataStore 异步写回乱序覆盖。
            _deviceSleeping.value = prefs[PrefKeys.sessionSleeping] == true
            _meId.value = prefs[PrefKeys.sessionMeId]?.takeIf { it > 0 }
        }
        lastPhone.value = prefs[PrefKeys.lastPhone].orEmpty()
        ready.value = true
        val playerId = restored?.player?.playerId
        if (playerId != lastRestoredPlayerId) {
            lastRestoredPlayerId = playerId
            Telemetry.event(
                "session.restored",
                "loggedIn" to (restored != null),
                "player" to LogFormat.maskId(playerId?.toString().orEmpty()),
            )
        }
    }

    suspend fun sendPhoneCode(phone: String): Unit = withContext(Dispatchers.IO) {
        Telemetry.event("login.phone_code.request")
        apiCall(json) { sdkApi.getPhoneCode(baseForm() + mapOf("phone" to phone)) }
        Telemetry.event("login.phone_code.sent")
    }

    suspend fun verifyPhoneCode(phone: String, code: String): SdkAccount =
        withContext(Dispatchers.IO) {
            Telemetry.event("login.phone_code.verify_start")
            val login = apiCall(json) {
                sdkApi.loginByPhoneCode(
                    baseForm() + mapOf(
                        "phone" to phone,
                        "code" to code,
                        "response_type" to "code",
                        "client_id" to CLIENT_ID,
                        "deviceModel" to "Chrome",
                        "os" to "Windows",
                    )
                )
            }
            val oauthCode = login.code.ifBlank { throw ApiException(-1, "") }
            val token = apiCall(json) {
                sdkApi.getToken(
                    baseForm() + mapOf(
                        "code" to oauthCode,
                        "client_id" to CLIENT_ID,
                        "client_secret" to CLIENT_SECRET,
                        "grant_type" to "authorization_code",
                    )
                )
            }
            if (token.accessToken.isBlank()) throw ApiException(-1, "")
            Telemetry.event(
                "login.phone_code.verified",
                "uid" to LogFormat.maskId(login.id.toString()),
            )
            SdkAccount(
                uid = login.id,
                cuid = login.cuid.ifBlank { login.id.toString() },
                cname = login.username,
                phone = login.phone.ifBlank { phone },
                accessToken = token.accessToken,
            )
        }

    suspend fun queryPlayers(account: SdkAccount): List<Player> = withContext(Dispatchers.IO) {
        val data = apiCall(json) {
            accountApi.playerQuery(
                PlayerQueryRequest(
                    cuid = account.cuid,
                    isDomestic = 1,
                    accessToken = account.accessToken,
                    cname = account.cname,
                )
            )
        }
        Telemetry.event("login.players.fetched", "count" to data.items.size)
        data.items.map {
            Player(
                playerId = it.playerId,
                playerName = it.playerName,
                serverId = it.serverId,
                level = it.level,
                headPhoto = it.headPhoto,
            )
        }
    }

    suspend fun createSession(account: SdkAccount, player: Player): Session =
        withContext(Dispatchers.IO) {
            val response = requestLogin {
                accountApi.login(
                    AuthLoginRequest(
                        cuid = account.cuid,
                        puid = account.cuid,
                        channelId = 18,
                        userid = account.cuid,
                        cname = account.cname,
                        accessToken = account.accessToken,
                        source = "sdk",
                        playerId = player.playerId,
                        serverId = player.serverId,
                        isDomestic = 1,
                        deviceId = device.loginDeviceId,
                        deviceName = device.loginDeviceName,
                        platform = device.loginPlatform,
                    )
                )
            }
            if (response.token.isBlank() || response.expireTime <= 0) throw ApiException(-1, "")
            val session = Session(
                token = response.token,
                expireTime = response.expireTime,
                player = player,
                account = account,
            )
            saveSession(session, active = response.isActive != 0)
            Telemetry.event(
                "login.session.created",
                "player" to LogFormat.maskId(player.playerId.toString()),
                "server" to LogFormat.maskId(player.serverId),
            )
            session
        }

    suspend fun sendUidCode(playerId: Long) = withContext(Dispatchers.IO) {
        Telemetry.event("login.uid_code.request", "player" to LogFormat.maskId(playerId.toString()))
        apiCallNoData(json) {
            accountApi.uidSendCode(UidSendCodeRequest(playerId))
        }
        Telemetry.event("login.uid_code.sent")
    }

    suspend fun loginByUid(playerId: Long, code: String): Session =
        withContext(Dispatchers.IO) {
            Telemetry.event("login.uid.start", "player" to LogFormat.maskId(playerId.toString()))
            val codeValue = code.toIntOrNull() ?: throw ApiException(-1, "")
            val response = requestLogin {
                accountApi.uidLogin(
                    UidLoginRequest(
                        playerId = playerId,
                        code = codeValue,
                        deviceId = device.loginDeviceId,
                        deviceName = device.loginDeviceName,
                        platform = device.loginPlatform,
                    )
                )
            }
            finishUidLogin(playerId, response)
        }

    /** 登录上限流程移除旧设备后，用 kick_ticket 换来的登录态完成 UID 登录。 */
    suspend fun loginByUidAfterDeviceRemoval(playerId: Long, token: LoginResponseDto): Session =
        withContext(Dispatchers.IO) { finishUidLogin(playerId, token) }

    private suspend fun finishUidLogin(playerId: Long, response: LoginResponseDto): Session {
        if (response.token.isBlank() || response.expireTime <= 0) throw ApiException(-1, "")
        // 非活跃设备（is_active=0）暂不请求 /user/me：该接口会返回 12002，
        // 先保存最小会话并进入休眠态，激活后再由启动流程补全资料。
        val me = if (response.isActive == 0) {
            null
        } else {
            val previous = holder.token
            holder.token = response.token
            try {
                apiCall(json) { tappoApi.userMe() }
            } catch (error: Throwable) {
                holder.token = previous
                throw error
            }
        }
        val session = Session(
            token = response.token,
            expireTime = response.expireTime,
            player = Player(
                playerId = me?.playerId?.toLongOrNull() ?: playerId,
                playerName = me?.nickname?.ifBlank { playerId.toString() } ?: playerId.toString(),
                serverId = me?.serverId.orEmpty(),
                level = 0,
                headPhoto = "",
            ),
            account = SdkAccount(
                uid = playerId,
                cuid = me?.cuid.orEmpty(),
                cname = me?.nickname?.ifBlank { playerId.toString() } ?: playerId.toString(),
                phone = "",
                accessToken = response.token,
            ),
        )
        saveSession(session, active = response.isActive != 0)
        Telemetry.event(
            "login.uid.success",
            "player" to LogFormat.maskId(playerId.toString()),
        )
        return session
    }

    /** 登录上限流程移除了旧设备后，用 kick_ticket 换来的登录态完成手机号登录。 */
    suspend fun createSessionAfterDeviceRemoval(
        account: SdkAccount,
        player: Player,
        token: LoginResponseDto,
    ): Session = withContext(Dispatchers.IO) {
        if (token.token.isBlank() || token.expireTime <= 0) throw ApiException(-1, "")
        val session = Session(
            token = token.token,
            expireTime = token.expireTime,
            player = player,
            account = account,
        )
        saveSession(session, active = token.isActive != 0)
        Telemetry.event(
            "login.session.created",
            "player" to LogFormat.maskId(player.playerId.toString()),
            "server" to LogFormat.maskId(player.serverId),
        )
        session
    }

    fun logout(expired: Boolean = false) {
        Telemetry.event("session.logout", "expired" to expired)
        logoutPending = true
        sessionExpired.value = expired
        holder.token = null
        // 同步清空会话，避免 deviceSleeping 变化时被 AppViewModel 误判为仍已登录。
        session.value = null
        _deviceSleeping.value = false
        _deviceActivating.value = false
        _meId.value = null
        scope.launch {
            var cleared = false
            try {
                dataStore.edit { prefs ->
                    prefs.remove(PrefKeys.sessionToken)
                    prefs.remove(PrefKeys.sessionExpire)
                    prefs.remove(PrefKeys.sessionPlayerId)
                    prefs.remove(PrefKeys.sessionPlayerName)
                    prefs.remove(PrefKeys.sessionServerId)
                    prefs.remove(PrefKeys.sessionLevel)
                    prefs.remove(PrefKeys.sessionHeadPhoto)
                    prefs.remove(PrefKeys.sessionUid)
                    prefs.remove(PrefKeys.sessionCuid)
                    prefs.remove(PrefKeys.sessionCname)
                    prefs.remove(PrefKeys.sessionPhone)
                    prefs.remove(PrefKeys.sessionAccessToken)
                    prefs.remove(PrefKeys.sessionSleeping)
                    prefs.remove(PrefKeys.sessionMeId)
                }
                cleared = true
            } finally {
                logoutPending = false
                // 仅清理成功时才补应用最新快照（防止漏掉登出期间的新登录）；
                // 清理失败时保持内存中已登出的状态，不把旧会话重新拉回来。
                if (cleared) {
                    runCatching { applyPreferences(dataStore.data.first()) }
                        .onFailure { AppLog.w(TAG, "failed to re-apply preferences after logout", it) }
                }
            }
        }
    }

    /** 业务码 12002：当前设备处于非活跃状态，进入休眠而不是退出登录。 */
    fun markDeviceInactive() {
        if (holder.token == null || _deviceSleeping.value) return
        _deviceSleeping.value = true
        scope.launch {
            runCatching { dataStore.edit { it[PrefKeys.sessionSleeping] = true } }
                .onFailure { AppLog.w(TAG, "failed to persist sleeping state", it) }
        }
        Telemetry.event("device.inactive")
        AppLog.w(TAG, "device marked inactive by 12002")
    }

    /** /user/me 成功后记录服务端用户 ID，供休眠冷启动时定位本地外观缓存。 */
    fun updateMeId(id: Long) {
        if (id <= 0 || _meId.value == id) return
        _meId.value = id
        scope.launch {
            runCatching { dataStore.edit { it[PrefKeys.sessionMeId] = id } }
                .onFailure { AppLog.w(TAG, "failed to persist me id", it) }
        }
    }

    /** 设置页「登录设备」列表。 */
    suspend fun fetchLoginDevices(): LoginDevices = withContext(Dispatchers.IO) {
        val envelope = apiEnvelope(json) { tappoApi.devices() }
        ensureSuccess(envelope.code, envelope.message, envelope.msg)
        val data = envelope.data ?: throw ApiException(-1, "")
        data.toLoginDevices()
    }

    /** 在当前会话中登出一台其他设备（「登录设备」列表）。 */
    suspend fun removeLoginDevice(deviceId: String) = withContext(Dispatchers.IO) {
        val envelope = apiEnvelope(json) { tappoApi.removeDevice(DeviceRemoveRequest(deviceId)) }
        ensureSuccess(envelope.code, envelope.message, envelope.msg)
    }

    /** 登录上限流程：用 kick_ticket 移除旧设备，返回可继续登录的新会话凭证。 */
    suspend fun removeDeviceDuringLogin(deviceId: String, ticket: String): LoginResponseDto =
        withContext(Dispatchers.IO) {
            val response = requestLogin {
                tappoApi.removeDeviceWithTicket(
                    authorization = "Bearer $ticket",
                    body = DeviceRemoveRequest(deviceId),
                )
            }
            val valid = response.isActive == 1 &&
                response.deviceId == device.loginDeviceId &&
                response.activeDeviceId == response.deviceId &&
                response.expireTime > System.currentTimeMillis() &&
                (response.token.isBlank() || response.token == ticket)
            if (!valid) throw ApiException(CODE_DEVICE_INVALID, "")
            // 服务端以 kick_ticket 作为新会话 token；个别版本不回传 token 时补上。
            response.copy(token = ticket)
        }

    /** 激活休眠设备（12002 后）。12004 表示已激活，再用设备列表确认归属。 */
    suspend fun activateCurrentDevice() = withContext(Dispatchers.IO) {
        if (holder.token == null) throw ApiException(10003, "")
        if (_deviceActivating.value) return@withContext
        _deviceActivating.value = true
        try {
            val envelope = apiEnvelope(json) { tappoApi.activateDevice() }
            when (envelope.code) {
                0 -> {
                    val data = envelope.data ?: throw ApiException(-1, "")
                    val valid = data.token == holder.token &&
                        data.isActive == 1 &&
                        data.deviceId.isNotBlank() &&
                        data.deviceId == data.activeDeviceId &&
                        data.deviceId == device.loginDeviceId &&
                        data.expireTime > System.currentTimeMillis()
                    if (!valid) throw ApiException(CODE_DEVICE_INVALID, "")
                    updateSessionExpiry(data.expireTime)
                }
                CODE_DEVICE_ALREADY_ACTIVE -> {
                    val listEnvelope = apiEnvelope(json) { tappoApi.devices() }
                    ensureSuccess(listEnvelope.code, listEnvelope.message, listEnvelope.msg)
                    val list = listEnvelope.data?.toLoginDevices()
                    if (list?.activeDeviceId != device.loginDeviceId) {
                        throw ApiException(CODE_DEVICE_INACTIVE, "")
                    }
                }
                else -> ensureSuccess(envelope.code, envelope.message, envelope.msg)
            }
            _deviceSleeping.value = false
            scope.launch {
                runCatching { dataStore.edit { it.remove(PrefKeys.sessionSleeping) } }
                    .onFailure { AppLog.w(TAG, "failed to persist awake state", it) }
            }
            Telemetry.event("device.activated")
        } finally {
            _deviceActivating.value = false
        }
    }

    /** 旧版会话的 active_device_id 为 "legacy"，登录后补登记当前设备。 */
    suspend fun migrateLegacyDeviceIfNeeded(activeDeviceId: String) {
        if (activeDeviceId != LEGACY_DEVICE_ID || holder.token == null) return
        withContext(Dispatchers.IO) {
            runCatching {
                val envelope = apiEnvelope(json) {
                    tappoApi.updateDevice(DeviceUpdateRequest(device.loginDeviceId, device.loginDeviceName))
                }
                if (envelope.code != 0) {
                    Telemetry.event("device.migrate_failed", "code" to envelope.code)
                }
            }.onFailure { Telemetry.failure("device.migrate", it) }
        }
    }

    /** 退出登录前调用服务端接口，释放本设备占用的登录名额。 */
    suspend fun logoutOnServer(clickNum: Long) = withContext(Dispatchers.IO) {
        if (holder.token == null) return@withContext
        val envelope = apiEnvelope(json) { tappoApi.logout(UserLogoutRequest(clickNum)) }
        // 正在主动退出时不再触发「登录已过期」提示。
        if (envelope.code != 0) {
            throw ApiException(envelope.code, envelope.message.ifBlank { envelope.msg })
        }
    }

    private fun ensureSuccess(code: Int, message: String, msg: String) {
        if (code == 0) return
        val error = ApiException(code, message.ifBlank { msg })
        if (code in AUTH_ERROR_CODES) {
            Telemetry.event("session.expired", "code" to code)
            logout(expired = true)
        }
        throw error
    }

    private suspend fun requestLogin(
        block: suspend () -> ApiEnvelope<LoginResponseDto>,
    ): LoginResponseDto {
        val envelope = apiEnvelope(json, block)
        if (envelope.code == CODE_DEVICE_LIMIT) {
            val data = envelope.data
            if (data != null && data.devices.isNotEmpty()) {
                throw DeviceLimitException(data.toLoginDevices())
            }
        }
        if (envelope.code != 0) {
            val message = envelope.message.ifBlank { envelope.msg }
            AppLog.w(TAG, "login failed code=${envelope.code} message=$message")
            // 登录流程失败不触发「登录已过期」提示，直接交给登录页展示错误。
            throw ApiException(envelope.code, message)
        }
        return envelope.data ?: throw ApiException(-1, "")
    }

    private fun LoginResponseDto.toLoginDevices(): LoginDevices = LoginDevices(
        devices = devices.map {
            LoginDevice(
                deviceId = it.deviceId,
                name = it.deviceName.ifBlank { it.deviceId.ifBlank { "Android" } },
                platform = it.platform,
                lastActiveAt = it.lastActiveAt,
                isActive = it.isActive?.let { value -> value != 0 },
            )
        },
        count = count,
        limit = limit,
        activeDeviceId = activeDeviceId,
        pendingDeviceId = pendingDeviceId,
        kickTicket = kickTicket,
        kickExpireAt = kickExpireAt,
    )

    private suspend fun updateSessionExpiry(expireTime: Long) {
        val current = session.value ?: return
        if (expireTime <= current.expireTime) return
        session.value = current.copy(expireTime = expireTime)
        dataStore.edit { prefs -> prefs[PrefKeys.sessionExpire] = expireTime }
    }

    fun saveLastPhone(phone: String) {
        scope.launch { dataStore.edit { it[PrefKeys.lastPhone] = phone } }
    }

    fun consumeSessionExpired() {
        sessionExpired.value = false
    }

    private suspend fun saveSession(session: Session, active: Boolean = true) {
        holder.token = session.token
        sessionExpired.value = false
        _deviceSleeping.value = !active
        _meId.value = null
        Telemetry.event(
            "session.saved",
            "player" to LogFormat.maskId(session.player.playerId.toString()),
        )
        dataStore.edit { prefs ->
            prefs[PrefKeys.sessionToken] = session.token
            prefs[PrefKeys.sessionExpire] = session.expireTime
            prefs[PrefKeys.sessionPlayerId] = session.player.playerId
            prefs[PrefKeys.sessionPlayerName] = session.player.playerName
            prefs[PrefKeys.sessionServerId] = session.player.serverId
            prefs[PrefKeys.sessionLevel] = session.player.level.toString()
            prefs[PrefKeys.sessionHeadPhoto] = session.player.headPhoto
            prefs[PrefKeys.sessionUid] = session.account.uid
            prefs[PrefKeys.sessionCuid] = session.account.cuid
            prefs[PrefKeys.sessionCname] = session.account.cname
            prefs[PrefKeys.sessionPhone] = session.account.phone
            prefs[PrefKeys.sessionAccessToken] = session.account.accessToken
            if (active) {
                prefs.remove(PrefKeys.sessionSleeping)
            } else {
                prefs[PrefKeys.sessionSleeping] = true
            }
            prefs.remove(PrefKeys.sessionMeId)
            if (session.account.phone.isNotBlank()) {
                prefs[PrefKeys.lastPhone] = session.account.phone
            }
        }
    }

    private fun Preferences.toSession(): Session? {
        val token = this[PrefKeys.sessionToken] ?: return null
        val expire = this[PrefKeys.sessionExpire] ?: 0
        if (expire in 1 until System.currentTimeMillis()) return null
        val playerId = this[PrefKeys.sessionPlayerId] ?: 0
        if (playerId == 0L) return null
        return Session(
            token = token,
            expireTime = expire,
            player = Player(
                playerId = playerId,
                playerName = this[PrefKeys.sessionPlayerName].orEmpty(),
                serverId = this[PrefKeys.sessionServerId].orEmpty(),
                level = this[PrefKeys.sessionLevel]?.toIntOrNull() ?: 0,
                headPhoto = this[PrefKeys.sessionHeadPhoto].orEmpty(),
            ),
            account = SdkAccount(
                uid = this[PrefKeys.sessionUid] ?: 0,
                cuid = this[PrefKeys.sessionCuid].orEmpty(),
                cname = this[PrefKeys.sessionCname].orEmpty(),
                phone = this[PrefKeys.sessionPhone].orEmpty(),
                accessToken = this[PrefKeys.sessionAccessToken].orEmpty(),
            ),
        )
    }

    private fun baseForm(): Map<String, String> = mapOf(
        "redirect_uri" to "1",
        "__e__" to "1",
        "pack_mark" to "1",
        "projectId" to PROJECT_ID,
        "productId" to PRODUCT_ID,
        "platform" to "h5",
        "channelId" to CHANNEL_ID,
        "deviceNum" to device.deviceNum,
        "version" to SDK_VERSION,
        "sdkVersion" to SDK_VERSION,
    )

    private companion object {
        const val TAG = "SessionRepository"
        const val CODE_DEVICE_LIMIT = 12001
        const val CODE_DEVICE_INACTIVE = 12002
        const val CODE_DEVICE_ALREADY_ACTIVE = 12004
        const val CODE_DEVICE_INVALID = 12007
        const val LEGACY_DEVICE_ID = "legacy"
        const val PROJECT_ID = "G152"
        const val PRODUCT_ID = "A1476"
        const val CHANNEL_ID = "201"
        const val CLIENT_ID = "vvkewnskrxxwfo0yi61cy24l"
        const val CLIENT_SECRET = "g9ej0i1jf3y68wchb0ncm266"
        const val SDK_VERSION = "1.2.3w"
    }
}
