package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.Preset

class AssetResolver(
    private val catalog: AssetCatalogRepository,
    private val names: NameRepository,
) {
    fun bagName(item: BagItem): String? = names.bagName(item)

    fun atlasName(item: AtlasItem): String? = names.atlasName(item)

    fun presetName(preset: Preset): String? = names.presetName(preset.characterName)

    fun characterName(assetName: String?): String? = names.presetName(assetName)

    fun accessoryName(assetName: String?): String? = names.accessoryName(assetName)

    fun rewardName(assetType: String, assetName: String?): String? =
        names.rewardName(assetType, assetName)

    fun bagImageUrl(item: BagItem): String? = catalog.bagImageUrl(item)

    fun atlasImageUrl(item: AtlasItem): String? = catalog.thumbUrl(item.assetName)

    fun presetImageUrl(preset: Preset): String? = catalog.thumbUrl(preset.characterName)

    fun imageUrlByName(name: String?): String? = catalog.thumbUrl(name)

    fun fallbackForName(name: String?): String? = catalog.characterFallback(name)

    fun fallbackForBag(item: BagItem): String? =
        if (item.assetType.startsWith("character")) catalog.characterFallback(item.assetName) else null
}
