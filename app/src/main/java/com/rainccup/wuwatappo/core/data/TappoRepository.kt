package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.model.ActivityConfig
import com.rainccup.wuwatappo.core.model.ApiException
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.ChestResult
import com.rainccup.wuwatappo.core.model.Me
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.model.RoomState
import com.rainccup.wuwatappo.core.model.SynthesisResult
import com.rainccup.wuwatappo.core.network.ApiEnvelope
import com.rainccup.wuwatappo.core.network.AppearanceRequest
import com.rainccup.wuwatappo.core.network.ChestOpenRequest
import com.rainccup.wuwatappo.core.network.PresetUpdateRequest
import com.rainccup.wuwatappo.core.network.RoomJoinRequest
import com.rainccup.wuwatappo.core.network.RoomPublicRequest
import com.rainccup.wuwatappo.core.network.SynthesisRequest
import com.rainccup.wuwatappo.core.network.TappoApi
import com.rainccup.wuwatappo.core.network.apiCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class TappoRepository(
    private val api: TappoApi,
    private val json: Json,
    private val onSessionExpired: () -> Unit,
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

    @Volatile
    private var leftChestOverride = 0L

    @Volatile
    private var rightChestOverride = 0L

    suspend fun refreshMe(): Me = withContext(Dispatchers.IO) {
        call { api.userMe() }.toModel().mergeChestCooldown().also { me.value = it }
    }

    suspend fun refreshConfig(): ActivityConfig = withContext(Dispatchers.IO) {
        call { api.activityConfig() }.let {
            ActivityConfig(
                serverTime = it.serverTime,
                assetsHost = it.assetsHost,
                assetsJsonTs = it.assetsJsonTs,
            )
        }.also { config.value = it }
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
        }.also { bag.value = it }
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
     * 覆盖服务端已有的预设槽位。
     * 抓包确认接口为 PUT /api/frontend/presets，body 中的 preset_id 指定槽位。
     */
    suspend fun replacePreset(
        presetId: Long,
        characterId: Long,
        accessoryId: Long,
        emoteIds: List<Long>,
    ): Unit = withContext(Dispatchers.IO) {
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

    suspend fun openChest(place: String, clickNum: Long): ChestResult =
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
                ).also { result -> recordChestCooldown(place, result) }
            }
        }

    suspend fun synthesize(assetIds: List<Long>): SynthesisResult =
        withContext(Dispatchers.IO) {
            call { api.synthesis(SynthesisRequest(assetIds)) }.toSynthesisResult()
        }

    suspend fun synthesizeSameLevel(assetIds: List<Long>): SynthesisResult =
        withContext(Dispatchers.IO) {
            call { api.synthesisSameLevel(SynthesisRequest(assetIds)) }.toSynthesisResult()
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
        }.toModel().mergeChestCooldown().also { me.value = it }
    }

    suspend fun createRoom(): String = withContext(Dispatchers.IO) {
        call { api.createRoom() }.roomNo
    }

    suspend fun joinRoom(roomNo: String) = withContext(Dispatchers.IO) {
        call { api.joinRoom(RoomJoinRequest(roomNo)) }
        Unit
    }

    suspend fun randomJoin(): Pair<String, Int> = withContext(Dispatchers.IO) {
        call { api.randomJoin() }.let { it.roomNo to it.memberCount }
    }

    suspend fun setRoomPublic(roomNo: String, isPublic: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            call { api.setRoomPublic(RoomPublicRequest(roomNo, isPublic)) }.isPublic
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
            if (error.code in AUTH_ERROR_CODES) onSessionExpired()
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
    )

    private companion object {
        const val CHEST_COOLDOWN_MILLIS = 30 * 60 * 1000L
        const val PLACE_LEFT = "left"
        const val PLACE_RIGHT = "right"
        val AUTH_ERROR_CODES = setOf(401, 403, 10003)
    }
}
