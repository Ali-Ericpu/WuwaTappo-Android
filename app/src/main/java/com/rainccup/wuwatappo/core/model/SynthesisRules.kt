package com.rainccup.wuwatappo.core.model

object SynthesisRules {
    const val NEED = 10

    fun extra(item: BagItem): Int = (item.quantity - 1).coerceAtLeast(0)

    fun count(selection: List<Long>, assetId: Long): Int = selection.count { it == assetId }

    fun canAdd(selection: List<Long>, item: BagItem): Boolean =
        selection.size < NEED && count(selection, item.assetId) < extra(item)

    fun add(selection: List<Long>, item: BagItem): List<Long> =
        if (canAdd(selection, item)) selection + item.assetId else selection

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
