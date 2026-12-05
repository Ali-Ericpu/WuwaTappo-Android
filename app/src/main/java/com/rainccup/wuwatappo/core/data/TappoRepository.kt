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
import com.rainccup.wuwatappo.core.network.RoomJoinRequest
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
    private val meState = MutableStateFlow<Me?>(null)
    val me: StateFlow<Me?> = meState

    private val bagState = MutableStateFlow<List<BagItem>>(emptyList())
    val bag: StateFlow<List<BagItem>> = bagState

    private val atlasState = MutableStateFlow<List<AtlasItem>>(emptyList())
    val atlas: StateFlow<List<AtlasItem>> = atlasState

    private val presetsState = MutableStateFlow<List<Preset>>(emptyList())
    val presets: StateFlow<List<Preset>> = presetsState

    private val configState = MutableStateFlow<ActivityConfig?>(null)
    val config: StateFlow<ActivityConfig?> = configState

    suspend fun refreshMe(): Me = withContext(Dispatchers.IO) {
        call { api.userMe() }.toModel().also { meState.value = it }
    }

    suspend fun refreshConfig(): ActivityConfig = withContext(Dispatchers.IO) {
        call { api.activityConfig() }.let {
            ActivityConfig(
                serverTime = it.serverTime,
                assetsHost = it.assetsHost,
                assetsJsonTs = it.assetsJsonTs,
            )
        }.also { configState.value = it }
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
        }.also { bagState.value = it }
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
        }.also { atlasState.value = it }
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
        }.also { presetsState.value = it }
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
                )
            }
        }

    suspend fun synthesize(assetIds: List<Long>): SynthesisResult =
        withContext(Dispatchers.IO) {
            call { api.synthesis(SynthesisRequest(assetIds)) }.let {
                SynthesisResult(
                    assetId = it.assetId,
                    assetName = it.assetName,
                    assetType = it.assetType,
                    rarity = it.rarity,
                )
            }
        }

    suspend fun updateAppearance(
        characterId: Long,
        accessoryId: Long,
        emoteIds: List<Long>,
    ): Me = withContext(Dispatchers.IO) {
        call {
            api.updateAppearance(AppearanceRequest(characterId, accessoryId, emoteIds))
        }.toModel().also { meState.value = it }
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

    fun clear() {
        meState.value = null
        bagState.value = emptyList()
        atlasState.value = emptyList()
        presetsState.value = emptyList()
        configState.value = null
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
        val AUTH_ERROR_CODES = setOf(401, 403, 10003)
    }
}
