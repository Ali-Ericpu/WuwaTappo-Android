package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.diagnostics.AppLog
import com.rainccup.wuwatappo.core.diagnostics.LogFormat
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.ActivityConfig
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.ChestResult
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.model.SynthesisResult
import com.rainccup.wuwatappo.core.network.AUTH_ERROR_CODES
import com.rainccup.wuwatappo.core.network.ApiEnvelope
import com.rainccup.wuwatappo.core.network.AppearanceRequest
import com.rainccup.wuwatappo.core.network.ChestOpenRequest
import com.rainccup.wuwatappo.core.network.PresetCreateRequest
import com.rainccup.wuwatappo.core.network.PresetUpdateRequest
import com.rainccup.wuwatappo.core.network.RedeemRequest
import com.rainccup.wuwatappo.core.network.RoomJoinRequest
import com.rainccup.wuwatappo.core.network.RoomPublicRequest
import com.rainccup.wuwatappo.core.network.SynthesisRequest
import com.rainccup.wuwatappo.core.network.TappoApi
import com.rainccup.wuwatappo.core.network.apiCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * 业务接口仓库：把 Retrofit DTO 映射成领域模型，并维护跨页面共享的 me/背包/图鉴/
 * 预设/活动配置。
 *
 * 开箱与合成都属于「不可逆」操作，成功/失败都会写埋点；服务端返回的宝箱冷却时间
 * 会先写入本地覆盖（[recordChestCooldown]），避免紧接着的 /user/me 把倒计时拉回旧值。
 */
class TappoRepository(
    private val api: TappoApi,
    private val json: Json,
    private val onSessionExpired: () -> Unit,
    /** 业务码 12002：设备进入休眠，保留登录态并等待激活。 */
    private val onDeviceInactive: () -> Unit = {},
    /** /user/me 成功拿到用户 ID 时通知会话层持久化，供休眠冷启动恢复外观。 */
    private val onUserLoaded: (Long) -> Unit = {},
) {
    val me: StateFlow<Me?>
        field = MutableStateFlow<Me?>(null)

    val bag: StateFlow<List<BagItem>>
        field = MutableStateFlow(emptyList())

    val atlas: StateFlow<List<AtlasItem>>
        field = MutableStateFlow(emptyList())

    val presets: StateFlow<List<Preset>>
        field = MutableStateFlow(emptyList())

    val config: StateFlow<ActivityConfig?>
        field = MutableStateFlow<ActivityConfig?>(null)

    // 首页和悬浮窗各自有开箱计时器，可能同时命中同一个宝箱。
    // 同一宝箱只允许一个请求在途，不同宝箱之间串行请求，避免服务端 10014。
    private val chestStateMutex = Mutex()
    private val chestRequestMutex = Mutex()
    private val chestsInFlight = mutableSetOf<String>()

    @Volatile
    private var leftChestOverride = 0L

    @Volatile
    private var rightChestOverride = 0L

    suspend fun refreshMe(): Me = withContext(Dispatchers.IO) {
        call { api.userMe() }.toModel().mergeChestCooldown().also {
            me.value = it
            onUserLoaded(it.id)
            AppLog.d(TAG, "me refreshed, clicks=${it.totalClickCount} consume=${it.totalClickConsume}")
        }
    }

    suspend fun refreshConfig(): ActivityConfig = withContext(Dispatchers.IO) {
        call { api.activityConfig() }.let {
            ActivityConfig(
                serverTime = it.serverTime,
                assetsHost = it.assetsHost,
                assetsJsonTs = it.assetsJsonTs,
            )
        }.also {
            config.value = it
            AppLog.d(TAG, "config refreshed, assetsTs=${it.assetsJsonTs}")
        }
    }

    suspend fun refreshBag(): List<BagItem> = withContext(Dispatchers.IO) {
        call { api.bags() }.map {
            BagItem(
                assetId = it.assetId,
                assetName = it.assetName,
                assetType = it.assetType,
                quantity = it.quantity,
                rarity = it.rarity,
                roleId = it.roleId,
                assetCode = it.assetCode,
            )
        }.also {
            bag.value = it
            AppLog.d(TAG, "bag refreshed, items=${it.size}")
        }
    }

    suspend fun refreshAtlas(): List<AtlasItem> = withContext(Dispatchers.IO) {
        call { api.atlas() }.map {
            AtlasItem(
                assetId = it.assetId,
                assetName = it.assetName,
                assetCode = it.assetCode,
                assetType = it.assetType,
                rarity = it.rarity,
            )
        }.also { atlas.value = it }
    }

    suspend fun refreshPresets(): List<Preset> = withContext(Dispatchers.IO) {
        call { api.presets() }.map {
            Preset(
                presetId = it.presetId,
                characterAssetId = it.characterAssetId,
                characterName = it.characterName,
                accessoryAssetId = it.accessoryAssetId,
                accessoryName = it.accessoryName,
                emoteIds = it.emotes.mapNotNull { emote -> emote.assetId.takeIf { id -> id > 0 } },
            )
        }.also { presets.value = it }
    }

    /**
     * 新建一个造型预设，服务端会分配到空槽位。
     * Reqable 抓包确认：POST /api/frontend/presets → data.preset_id；随后 GET 返回 6 条。
     * 与 [replacePreset] 的 PUT 不同，这里不需要 preset_id。
     */
    suspend fun createPreset(
        characterId: Long,
        accessoryId: Long,
        emoteIds: List<Long>,
    ): Long = withContext(Dispatchers.IO) {
        call {
            api.createPreset(
                PresetCreateRequest(
                    characterAssetId = characterId,
                    accessoryAssetId = accessoryId,
                    emoteAssetIds = emoteIds.take(5),
                )
            )
        }.presetId.also { presetId ->
            Telemetry.event("preset.created", "preset" to presetId)
        }
    }

    /**
     * 覆盖服务端已有的预设槽位。
     * 抓包确认接口为 PUT /api/frontend/presets，body 中的 preset_id 指定槽位。
     */
    suspend fun replacePreset(
        presetId: Long,
        characterId: Long,
        accessoryId: Long,
        emoteIds: List<Long>,
    ) {
        withContext(Dispatchers.IO) {
            call {
                api.updatePreset(
                    PresetUpdateRequest(
                        presetId = presetId,
                        characterAssetId = characterId,
                        accessoryAssetId = accessoryId,
                        emoteAssetIds = emoteIds.take(5),
                    )
                )
            }
            Unit
        }
    }

    suspend fun openChest(place: String, clickNum: Long): ChestResult? {
        val claimed = chestStateMutex.withLock { chestsInFlight.add(place) }
        if (!claimed) {
            AppLog.d(TAG, "chest open skipped: $place already in flight")
            return null
        }
        return try {
            chestRequestMutex.withLock {
                withContext(Dispatchers.IO) {
                    call { api.openChest(ChestOpenRequest(place, clickNum)) }.let {
                        ChestResult(
                            assetId = it.assetId,
                            assetName = it.assetName,
                            assetType = it.assetType,
                            rarity = it.rarity,
                            clickConsume = it.clickConsume,
                            leftNextTime = it.leftNextTime,
                            rightNextTime = it.rightNextTime,
                        ).also { result ->
                            recordChestCooldown(place, result)
                            Telemetry.event(
                                "chest.opened",
                                "place" to place,
                                "type" to result.assetType,
                                "rarity" to result.rarity,
                                "consume" to result.clickConsume,
                            )
                        }
                    }
                }
            }
        } finally {
            chestStateMutex.withLock { chestsInFlight.remove(place) }
        }
    }

    suspend fun useRedeem(code: String): Boolean = withContext(Dispatchers.IO) {
        call { api.useRedeem(RedeemRequest(code.trim())) }.also { success ->
            Telemetry.event("redeem.used", "success" to success)
        }
    }

    suspend fun synthesize(assetIds: List<Long>): SynthesisResult =
        withContext(Dispatchers.IO) {
            call { api.synthesis(SynthesisRequest(assetIds)) }.toSynthesisResult().also { result ->
                Telemetry.event(
                    "synthesis.completed",
                    "mode" to "upgrade",
                    "count" to assetIds.size,
                    "type" to result.assetType,
                    "rarity" to result.rarity,
                )
            }
        }

    suspend fun synthesizeSameLevel(assetIds: List<Long>): SynthesisResult =
        withContext(Dispatchers.IO) {
            call { api.synthesisSameLevel(SynthesisRequest(assetIds)) }.toSynthesisResult().also { result ->
                Telemetry.event(
                    "synthesis.completed",
                    "mode" to "same_level",
                    "count" to assetIds.size,
                    "type" to result.assetType,
                    "rarity" to result.rarity,
                )
            }
        }

    private fun com.rainccup.wuwatappo.core.network.SynthesisDataDto.toSynthesisResult() =
        SynthesisResult(
            assetId = assetId,
            assetName = assetName,
            assetType = assetType,
            rarity = rarity,
        )

    suspend fun updateAppearance(
        characterId: Long,
        accessoryId: Long,
        emoteIds: List<Long>,
    ): Me = withContext(Dispatchers.IO) {
        call {
            api.updateAppearance(AppearanceRequest(characterId, accessoryId, emoteIds))
        }.toModel().mergeChestCooldown().also {
            me.value = it
            onUserLoaded(it.id)
            Telemetry.event(
                "appearance.synced",
                "character" to (it.characterId ?: 0),
                "accessory" to (it.accessoryId ?: 0),
            )
        }
    }

    suspend fun createRoom(): String = withContext(Dispatchers.IO) {
        call { api.createRoom() }.roomNo.also { room ->
            Telemetry.event("room.created", "room" to LogFormat.maskId(room))
        }
    }

    suspend fun joinRoom(roomNo: String) = withContext(Dispatchers.IO) {
        call { api.joinRoom(RoomJoinRequest(roomNo)) }
        Telemetry.event("room.joined", "room" to LogFormat.maskId(roomNo))
    }

    suspend fun randomJoin(): Pair<String, Int> = withContext(Dispatchers.IO) {
        call { api.randomJoin() }.let { data ->
            Telemetry.event(
                "room.random_joined",
                "room" to LogFormat.maskId(data.roomNo),
                "members" to data.memberCount,
            )
            data.roomNo to data.memberCount
        }
    }

    suspend fun setRoomPublic(roomNo: String, isPublic: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            call { api.setRoomPublic(RoomPublicRequest(roomNo, isPublic)) }.isPublic.also { confirmed ->
                Telemetry.event(
                    "room.public_changed",
                    "room" to LogFormat.maskId(roomNo),
                    "isPublic" to confirmed,
                )
            }
        }

    /**
     * 开箱响应中的下一次可开时间先写入本地覆盖，避免紧接着的 /user/me
     * 刷新仍返回旧时间时把宝箱倒计时回滚。
     */
    private fun recordChestCooldown(place: String, result: ChestResult) {
        val fallback = System.currentTimeMillis() + CHEST_COOLDOWN_MILLIS
        val left = when {
            result.leftNextTime > 0 -> result.leftNextTime
            place == PLACE_LEFT -> fallback
            else -> 0L
        }
        val right = when {
            result.rightNextTime > 0 -> result.rightNextTime
            place == PLACE_RIGHT -> fallback
            else -> 0L
        }
        if (left > 0) leftChestOverride = maxOf(leftChestOverride, left)
        if (right > 0) rightChestOverride = maxOf(rightChestOverride, right)
        me.value = me.value?.mergeChestCooldown()
    }

    private fun Me.mergeChestCooldown(): Me {
        val now = System.currentTimeMillis()
        if (leftChestOverride <= now) leftChestOverride = 0L
        if (rightChestOverride <= now) rightChestOverride = 0L
        if (leftChestOverride == 0L && rightChestOverride == 0L) return this
        return copy(
            leftChest = maxOf(leftChest, leftChestOverride),
            rightChest = maxOf(rightChest, rightChestOverride),
        )
    }

    fun clear() {
        AppLog.d(TAG, "repository state cleared")
        me.value = null
        leftChestOverride = 0L
        rightChestOverride = 0L
        bag.value = emptyList()
        atlas.value = emptyList()
        presets.value = emptyList()
        config.value = null
    }

    private suspend fun <T> call(block: suspend () -> ApiEnvelope<T>): T =
        try {
            apiCall(json, block)
        } catch (error: ApiException) {
            if (error.code == CODE_DEVICE_INACTIVE) {
                onDeviceInactive()
            }
            if (error.code in AUTH_ERROR_CODES) {
                Telemetry.event("session.expired", "code" to error.code)
                onSessionExpired()
            }
            throw error
        }

    private fun com.rainccup.wuwatappo.core.network.MeDto.toModel() = Me(
        id = id,
        cuid = cuid,
        nickname = nickname,
        totalClickCount = totalClickCount,
        totalClickConsume = totalClickConsume,
        characterId = character?.id?.takeIf { it > 0 },
        characterName = character?.name?.takeIf { it.isNotBlank() },
        accessoryId = accessory?.id?.takeIf { it > 0 },
        accessoryName = accessory?.name?.takeIf { it.isNotBlank() },
        leftChest = leftChest,
        rightChest = rightChest,
        roleId = roleId,
        playerId = playerId,
        serverId = serverId,
        roomNo = roomNo,
        activeDeviceId = activeDeviceId,
    )

    private companion object {
        const val TAG = "TappoRepository"
        const val CHEST_COOLDOWN_MILLIS = 30 * 60 * 1000L
        const val PLACE_LEFT = "left"
        const val PLACE_RIGHT = "right"
        const val CODE_DEVICE_INACTIVE = 12002
    }
}
