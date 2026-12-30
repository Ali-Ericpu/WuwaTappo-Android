package com.rainccup.wuwatappo.core.model

import kotlinx.serialization.Serializable

class ApiException(val code: Int, override val message: String) : Exception(message)

data class Player(
    val playerId: Long,
    val playerName: String,
    val serverId: String,
    val level: Int,
    val headPhoto: String,
)

data class SdkAccount(
    val uid: Long,
    val cuid: String,
    val cname: String,
    val phone: String,
    val accessToken: String,
)

data class Session(
    val token: String,
    val expireTime: Long,
    val player: Player,
    val account: SdkAccount,
)

data class Me(
    val id: Long,
    val cuid: String,
    val nickname: String,
    val totalClickCount: Long,
    val totalClickConsume: Long,
    val characterId: Long?,
    val characterName: String?,
    val accessoryId: Long?,
    val accessoryName: String?,
    val leftChest: Long,
    val rightChest: Long,
    val roleId: String,
    val playerId: String,
    val serverId: String,
    val roomNo: String,
    /** 1.0.7 起的当前活跃设备；"legacy" 表示旧版单设备会话。 */
    val activeDeviceId: String = "",
)

data class ActivityConfig(
    val serverTime: Long,
    val assetsHost: String,
    val assetsJsonTs: Long,
)

data class BagItem(
    val assetId: Long,
    val assetName: String,
    val assetType: String,
    val quantity: Int,
    val rarity: String,
    val roleId: String,
    val assetCode: String,
)

data class AtlasItem(
    val assetId: Long,
    val assetName: String,
    val assetCode: String,
    val assetType: String,
    val rarity: String,
) {
    val baseType: String
        get() = when {
            assetType.startsWith("character") -> "character_skin"
            assetType.startsWith("accessory") -> "accessory"
            assetType.startsWith("emote") -> "emote"
            else -> assetType.removeSuffix("_atlas")
        }
}

data class Preset(
    val presetId: Long,
    val characterAssetId: Long,
    val characterName: String,
    val accessoryAssetId: Long,
    val accessoryName: String,
    val emoteIds: List<Long>,
)

data class SynthesisResult(
    val assetId: Long,
    val assetName: String,
    val assetType: String,
    val rarity: String,
    /** 合成前背包中没有该物品，表示首次获得。 */
    val isNew: Boolean = false,
)

data class ChestResult(
    val assetId: Long,
    val assetName: String,
    val assetType: String,
    val rarity: String,
    val clickConsume: Int,
    val leftNextTime: Long,
    val rightNextTime: Long,
    /** 开箱前背包中没有该物品，表示首次获得。 */
    val isNew: Boolean = false,
)

data class RoomMember(
    val userId: Long,
    val nickname: String,
    val characterAssetId: Long,
    val accessoryAssetId: Long,
    val isOwner: Boolean = false,
    /** 服务端房间成员帧中的 l 字段：1 在线、0 离线。 */
    val online: Boolean = true,
)

data class RoomState(
    val roomNo: String = "",
    val memberCount: Int = 0,
    val members: List<RoomMember> = emptyList(),
    val busy: Boolean = false,
    val isOwner: Boolean = false,
    val isPublic: Boolean = false,
    val publicBusy: Boolean = false,
    val lastTapBy: String = "",
)

data class Appearance(
    val characterId: Long,
    val characterName: String,
    val accessoryId: Long,
    val accessoryName: String,
    val emoteIds: List<Long>,
)


@Serializable
enum class LootSource {
    CHEST,
    SYNTHESIS,
}

/**
 * 一次掉落记录，持久化用于「掉落记录」页面展示。
 */
@Serializable
data class LootRecord(
    val assetId: Long,
    val assetName: String,
    val assetType: String,
    val rarity: String,
    val createdAt: Long,
    val source: LootSource = LootSource.CHEST,
    /** 获取时是否首次拥有该物品，用于掉落记录展示标识。 */
    val isNew: Boolean = false,
)
