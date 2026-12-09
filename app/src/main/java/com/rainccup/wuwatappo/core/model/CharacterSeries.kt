package com.rainccup.wuwatappo.core.model

/**
 * 角色系列的 assetCode 映射，与桌面端图鉴的系列筛选保持一致。
 */
object CharacterSeries {
    val codes: Set<String> = setOf("1001", "1002", "1003", "1004", "1005", "1006")

    fun label(assetCode: String): String? = when (assetCode) {
        "1001" -> "经典"
        "1002" -> "团团团团转"
        "1003" -> "ARE"
        "1004" -> "CHUBBY"
        "1005" -> "像素"
        "1006" -> "Miratsu"
        else -> null
    }

    fun labelFor(assetType: String, assetCode: String): String? =
        if (assetType.startsWith("character")) label(assetCode) else null
}
