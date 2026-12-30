package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.model.ArtLayer
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.CharacterArt
import com.rainccup.wuwatappo.core.model.Preset
import kotlinx.coroutines.flow.StateFlow

/**
 * 素材解析门面：把「名称 / 图片 URL / 角色立绘」的查询统一到一处，界面层不直接
 * 依赖 [AssetCatalogRepository] 或 [NameRepository] 的索引细节。
 */
class AssetResolver(
    private val catalog: AssetCatalogRepository,
    private val names: NameRepository,
) {
    val catalogRevision: StateFlow<Long> get() = catalog.revision

    fun bagName(item: BagItem): String? = names.bagName(item)

    fun atlasName(item: AtlasItem): String? = names.atlasName(item)

    fun presetName(preset: Preset): String? = names.presetName(preset.characterName)

    fun characterName(assetName: String?): String? = names.presetName(assetName)

    fun characterNameForRole(role: String?): String? = names.characterNameForRole(role)

    fun accessoryName(assetName: String?): String? = names.accessoryName(assetName)

    fun rewardName(assetType: String, assetName: String?): String? =
        names.rewardName(assetType, assetName)

    fun bagImageUrl(item: BagItem): String? = catalog.bagImageUrl(item)

    fun atlasImageUrl(item: AtlasItem): String? = catalog.atlasImageUrl(item)

    fun presetImageUrl(preset: Preset): String? =
        catalog.rewardImageUrl(preset.characterAssetId, preset.characterName)

    fun imageUrlByName(name: String?): String? = catalog.thumbUrl(name)

    fun characterArt(id: Long?, name: String?): CharacterArt? = catalog.characterArt(id, name)

    fun accessoryArt(id: Long?, name: String?): ArtLayer? = catalog.accessoryArt(id, name)

    fun rewardImageUrl(assetId: Long, name: String?): String? =
        catalog.rewardImageUrl(assetId, name)

    fun emoteAtlasImageUrl(assetId: Long): String? = catalog.emoteAtlasImageUrl(assetId)

    fun fallbackForName(name: String?): String? = catalog.characterFallback(name)

    fun fallbackForBag(item: BagItem): String? =
        if (item.assetType.startsWith("character")) catalog.characterFallback(item.assetName) else null
}