package com.rainccup.wuwatappo.core.model

/**
 * 合成规则（纯函数，便于 JVM 单测）。
 *
 * 每个物品至少保留 1 个，只有多出来的部分可以参与合成；升阶需要 10 个，同阶需要
 * 5 个。选择列表用 assetId 重复出现来表示数量。
 */
object SynthesisRules {
    const val NEED = 10
    const val SAME_LEVEL_NEED = 5

    /** 四档稀有度，供同阶合成筛选使用。 */
    val ALL_RARITIES = listOf("common", "uncommon", "rare", "epic")

    /** 升阶合成对齐桌面端，仅支持普通/优秀两档，不再支持稀有、史诗。 */
    val UPGRADE_RARITIES = listOf("common", "uncommon")

    fun raritiesFor(sameLevel: Boolean): List<String> =
        if (sameLevel) ALL_RARITIES else UPGRADE_RARITIES

    fun extra(item: BagItem): Int = (item.quantity - 1).coerceAtLeast(0)

    fun count(selection: List<Long>, assetId: Long): Int = selection.count { it == assetId }

    fun canAdd(selection: List<Long>, item: BagItem, need: Int = NEED): Boolean =
        selection.size < need && count(selection, item.assetId) < extra(item)

    fun add(selection: List<Long>, item: BagItem, need: Int = NEED): List<Long> =
        if (canAdd(selection, item, need)) selection + item.assetId else selection

    fun remove(selection: List<Long>, assetId: Long): List<Long> {
        val index = selection.lastIndexOf(assetId)
        if (index < 0) return selection
        return selection.toMutableList().also { it.removeAt(index) }
    }

    fun autoFill(items: List<BagItem>, need: Int = NEED): List<Long> {
        val result = ArrayList<Long>(need)
        for (item in items.sortedWith(compareByDescending<BagItem> { extra(it) }.thenBy { it.assetId })) {
            repeat(extra(item)) {
                if (result.size < need) result.add(item.assetId)
            }
            if (result.size >= need) break
        }
        return result
    }

    fun availableTotal(items: List<BagItem>): Int = items.sumOf { extra(it) }
}