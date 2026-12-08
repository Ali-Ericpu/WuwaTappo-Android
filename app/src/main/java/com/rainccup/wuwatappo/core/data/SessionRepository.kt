package com.rainccup.wuwatappo.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.Player
import com.rainccup.wuwatappo.core.model.SdkAccount
import com.rainccup.wuwatappo.core.model.Session
import com.rainccup.wuwatappo.core.network.AccountApi
import com.rainccup.wuwatappo.core.network.AuthLoginRequest
import com.rainccup.wuwatappo.core.network.KuroSdkApi
import com.rainccup.wuwatappo.core.network.PlayerQueryRequest
import com.rainccup.wuwatappo.core.network.TappoApi
import com.rainccup.wuwatappo.core.network.UidLoginRequest
import com.rainccup.wuwatappo.core.network.UidSendCodeRequest
import com.rainccup.wuwatappo.core.network.apiCall
import com.rainccup.wuwatappo.core.network.apiCallNoData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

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

    init {
        scope.launch {
            dataStore.data.collect { prefs ->
                val restored = prefs.toSession()
                session.value = restored
                holder.token = restored?.token
                lastPhone.value = prefs[PrefKeys.lastPhone].orEmpty()
                ready.value = true
            }
        }
    }

    suspend fun sendPhoneCode(phone: String) = withContext(Dispatchers.IO) {
        apiCall(json) { sdkApi.getPhoneCode(baseForm() + mapOf("phone" to phone)) }
        Unit
    }

    suspend fun verifyPhoneCode(phone: String, code: String): SdkAccount =
        withContext(Dispatchers.IO) {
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
            val token = apiCall(json) {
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
                    )
                )
            }
            val session = Session(
                token = token.token,
                expireTime = token.expireTime,
                player = player,
                account = account,
            )
            saveSession(session)
            session
        }

    suspend fun sendUidCode(playerId: Long) = withContext(Dispatchers.IO) {
        apiCallNoData(json) {
            accountApi.uidSendCode(UidSendCodeRequest(playerId))
        }
    }

    suspend fun loginByUid(playerId: Long, code: String): Session =
        withContext(Dispatchers.IO) {
            val codeValue = code.toIntOrNull() ?: throw ApiException(-1, "")
            val token = apiCall(json) {
                accountApi.uidLogin(UidLoginRequest(playerId, codeValue))
            }
            if (token.token.isBlank() || token.expireTime <= 0) throw ApiException(-1, "")

            holder.token = token.token
            val me = try {
                apiCall(json) { tappoApi.userMe() }
            } catch (error: Throwable) {
                holder.token = null
                throw error
            }

            val session = Session(
                token = token.token,
                expireTime = token.expireTime,
                player = Player(
                    playerId = me.playerId.toLongOrNull() ?: playerId,
                    playerName = me.nickname.ifBlank { playerId.toString() },
                    serverId = me.serverId,
                    level = 0,
                    headPhoto = "",
                ),
                account = SdkAccount(
                    uid = playerId,
                    cuid = me.cuid,
                    cname = me.nickname.ifBlank { playerId.toString() },
                    phone = "",
                    accessToken = token.token,
                ),
            )
            saveSession(session)
            session
        }

    fun logout(expired: Boolean = false) {
        sessionExpired.value = expired
        holder.token = null
        scope.launch {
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
            }
        }
    }

    fun saveLastPhone(phone: String) {
        scope.launch { dataStore.edit { it[PrefKeys.lastPhone] = phone } }
    }

    fun consumeSessionExpired() {
        sessionExpired.value = false
    }

    private suspend fun saveSession(session: Session) {
        holder.token = session.token
        sessionExpired.value = false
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
        const val PROJECT_ID = "G152"
        const val PRODUCT_ID = "A1476"
        const val CHANNEL_ID = "201"
        const val CLIENT_ID = "vvkewnskrxxwfo0yi61cy24l"
        const val CLIENT_SECRET = "g9ej0i1jf3y68wchb0ncm266"
        const val SDK_VERSION = "1.2.3w"
    }
}
