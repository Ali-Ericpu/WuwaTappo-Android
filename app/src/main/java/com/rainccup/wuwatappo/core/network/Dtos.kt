package com.rainccup.wuwatappo.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 网络 DTO。
 *
 * 服务端字段是 snake_case，这里通过 @SerialName 映射成 Kotlin 属性；所有字段都
 * 带默认值，配合 Json(ignoreUnknownKeys, coerceInputValues) 兼容接口演进。
 */
@Serializable
data class ApiEnvelope<T>(
    val code: Int = 0,
    val message: String = "",
    val msg: String = "",
    val data: T? = null,
)

@Serializable
class EmptyRequest

@Serializable
data class SdkLoginDto(
    val username: String = "",
    val cuid: String = "",
    val id: Long = 0,
    val code: String = "",
    val phone: String = "",
)

@Serializable
data class SdkTokenDto(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("expires_in") val expiresIn: Long = 0,
)

@Serializable
data class PlayerDto(
    val playerId: Long = 0,
    val playerName: String = "",
    val serverId: String = "",
    val level: Int = 0,
    val headPhoto: String = "",
)

@Serializable
data class PlayerQueryDataDto(
    val cuid: String = "",
    val items: List<PlayerDto> = emptyList(),
)

/** 登录/设备接口的 data：成功时是 token，12001 时是设备列表与临时凭证。 */
@Serializable
data class LoginResponseDto(
    val token: String = "",
    @SerialName("expire_time") val expireTime: Long = 0,
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("is_active") val isActive: Int? = null,
    @SerialName("active_device_id") val activeDeviceId: String = "",
    val devices: List<LoginDeviceDto> = emptyList(),
    val count: Int = 0,
    val limit: Int = 0,
    @SerialName("pending_device_id") val pendingDeviceId: String = "",
    @SerialName("kick_ticket") val kickTicket: String = "",
    @SerialName("kick_expire_at") val kickExpireAt: Long = 0,
)

@Serializable
data class LoginDeviceDto(
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("device_name") val deviceName: String = "",
    val platform: String = "",
    @SerialName("last_active_at") val lastActiveAt: Long = 0,
    @SerialName("is_active") val isActive: Int? = null,
)

@Serializable
data class DeviceRemoveRequest(
    @SerialName("device_id") val deviceId: String,
)

@Serializable
data class DeviceUpdateRequest(
    @SerialName("device_id") val deviceId: String,
    @SerialName("device_name") val deviceName: String,
)

@Serializable
data class UserLogoutRequest(
    @SerialName("click_num") val clickNum: Long,
)

@Serializable
data class CharacterDto(
    val id: Long = 0,
    val name: String = "",
)

@Serializable
data class MeDto(
    val id: Long = 0,
    val cuid: String = "",
    val nickname: String = "",
    @SerialName("total_click_count") val totalClickCount: Long = 0,
    @SerialName("total_click_consume") val totalClickConsume: Long = 0,
    val character: CharacterDto? = null,
    val accessory: CharacterDto? = null,
    @SerialName("left_treasure_chest") val leftChest: Long = 0,
    @SerialName("right_treasure_chest") val rightChest: Long = 0,
    @SerialName("role_id") val roleId: String = "",
    @SerialName("player_id") val playerId: String = "",
    @SerialName("server_id") val serverId: String = "",
    @SerialName("room_no") val roomNo: String = "",
    /** 1.0.7 起用于识别旧版会话（"legacy"）与当前活跃设备。 */
    @SerialName("active_device_id") val activeDeviceId: String = "",
)

@Serializable
data class ActivityConfigDto(
    @SerialName("server_time") val serverTime: Long = 0,
    @SerialName("assets_host") val assetsHost: String = "",
    @SerialName("assets_json_ts") val assetsJsonTs: Long = 0,
)

@Serializable
data class BagItemDto(
    @SerialName("asset_id") val assetId: Long = 0,
    @SerialName("asset_name") val assetName: String = "",
    @SerialName("asset_type") val assetType: String = "",
    @SerialName("asset_code") val assetCode: String = "",
    val quantity: Int = 1,
    val rarity: String = "common",
    @SerialName("role_id") val roleId: String = "",
)

@Serializable
data class AtlasItemDto(
    @SerialName("asset_id") val assetId: Long = 0,
    @SerialName("asset_name") val assetName: String = "",
    @SerialName("asset_type") val assetType: String = "",
    @SerialName("asset_code") val assetCode: String = "",
    val rarity: String = "common",
)

@Serializable
data class PresetDto(
    @SerialName("preset_id") val presetId: Long = 0,
    @SerialName("character_asset_id") val characterAssetId: Long = 0,
    @SerialName("character_asset_name") val characterName: String = "",
    @SerialName("accessory_asset_id") val accessoryAssetId: Long = 0,
    @SerialName("accessory_asset_name") val accessoryName: String = "",
    val emotes: List<EmoteAssetDto> = emptyList(),
)

@Serializable
data class EmoteAssetDto(
    @SerialName("asset_id") val assetId: Long = 0,
    @SerialName("asset_name") val assetName: String = "",
)

@Serializable
data class ChestOpenRequest(
    val place: String,
    @SerialName("click_num") val clickNum: Long,
)

@Serializable
data class ChestDataDto(
    @SerialName("asset_id") val assetId: Long = 0,
    @SerialName("asset_name") val assetName: String = "",
    @SerialName("asset_type") val assetType: String = "",
    @SerialName("rarity_type") val rarity: String = "common",
    @SerialName("click_consume") val clickConsume: Int = 1000,
    @SerialName("left_next_time") val leftNextTime: Long = 0,
    @SerialName("right_next_time") val rightNextTime: Long = 0,
)

@Serializable
data class SynthesisRequest(
    @SerialName("asset_ids") val assetIds: List<Long>,
)

@Serializable
data class SynthesisDataDto(
    @SerialName("asset_id") val assetId: Long = 0,
    @SerialName("asset_name") val assetName: String = "",
    @SerialName("asset_type") val assetType: String = "",
    @SerialName("rarity_type") val rarity: String = "common",
)

@Serializable
data class AppearanceRequest(
    @SerialName("character_asset_id") val characterAssetId: Long,
    @SerialName("accessory_asset_id") val accessoryAssetId: Long,
    @SerialName("emote_asset_ids") val emoteAssetIds: List<Long>,
)

@Serializable
data class RoomCreateDataDto(
    @SerialName("room_no") val roomNo: String = "",
)

@Serializable
data class RoomPublicRequest(
    @SerialName("room_no") val roomNo: String,
    @SerialName("is_public") val isPublic: Boolean,
)

@Serializable
data class RoomPublicDataDto(
    @SerialName("is_public") val isPublic: Boolean = false,
)

@Serializable
data class RoomJoinRequest(
    @SerialName("room_no") val roomNo: String,
)

@Serializable
data class RandomJoinDataDto(
    @SerialName("room_no") val roomNo: String = "",
    @SerialName("member_count") val memberCount: Int = 0,
)

@Serializable
data class PresetCreateRequest(
    @SerialName("character_asset_id") val characterAssetId: Long,
    @SerialName("accessory_asset_id") val accessoryAssetId: Long,
    @SerialName("emote_asset_ids") val emoteAssetIds: List<Long>,
)

@Serializable
data class PresetCreatedDto(
    @SerialName("preset_id") val presetId: Long = 0,
)

@Serializable
data class PresetUpdateRequest(
    @SerialName("preset_id") val presetId: Long,
    @SerialName("character_asset_id") val characterAssetId: Long,
    @SerialName("accessory_asset_id") val accessoryAssetId: Long,
    @SerialName("emote_asset_ids") val emoteAssetIds: List<Long>,
)
@Serializable
data class RedeemRequest(
    val code: String,
)