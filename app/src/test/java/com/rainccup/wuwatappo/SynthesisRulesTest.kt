package com.rainccup.wuwatappo

import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.SynthesisRules
import org.junit.Assert.assertEquals
import org.junit.Test

class SynthesisRulesTest {

    private fun item(id: Long, quantity: Int) = BagItem(
        assetId = id,
        assetName = "role_${id}_1001.png",
        assetType = "character_skin",
        quantity = quantity,
        rarity = "common",
        roleId = "1201",
        assetCode = "1001",
    )

    @Test
    fun `extra keeps one copy`() {
        assertEquals(0, SynthesisRules.extra(item(1, 1)))
        assertEquals(2, SynthesisRules.extra(item(1, 3)))
    }

    @Test
    fun `cannot select more than extra copies`() {
        val bagItem = item(1, 3)
        var selection = emptyList<Long>()
        repeat(5) { selection = SynthesisRules.add(selection, bagItem) }
        assertEquals(listOf(1L, 1L), selection)
    }

    @Test
    fun `selection stops at ten`() {
        val items = listOf(item(1, 6), item(2, 6))
        var selection = emptyList<Long>()
        items.forEach { bagItem ->
            repeat(6) { selection = SynthesisRules.add(selection, bagItem) }
        }
        assertEquals(10, selection.size)
    }

    @Test
    fun `autofill takes extras only`() {
        val items = listOf(item(1, 3), item(2, 9))
        val filled = SynthesisRules.autoFill(items)
        assertEquals(10, filled.size)
        assertEquals(2, filled.count { it == 1L })
        assertEquals(8, filled.count { it == 2L })
    }

    @Test
    fun `autofill leaves short selection when not enough extras`() {
        val filled = SynthesisRules.autoFill(listOf(item(1, 3), item(2, 2)))
        assertEquals(3, filled.size)
        assertEquals(3, SynthesisRules.availableTotal(listOf(item(1, 3), item(2, 2))))
    }

    @Test
    fun `upgrade synthesis only supports common and uncommon rarities`() {
        assertEquals(
            listOf("common", "uncommon"),
            SynthesisRules.raritiesFor(sameLevel = false),
        )
        assertEquals(
            listOf("common", "uncommon", "rare", "epic"),
            SynthesisRules.raritiesFor(sameLevel = true),
        )
    }
}
