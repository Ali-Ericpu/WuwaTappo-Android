package com.rainccup.wuwatappo.core.model

object SynthesisRules {
    const val NEED = 10
    const val SAME_LEVEL_NEED = 5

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
