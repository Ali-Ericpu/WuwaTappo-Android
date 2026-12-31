package com.rainccup.wuwatappo

import com.rainccup.wuwatappo.core.data.AppearancePicker
import com.rainccup.wuwatappo.core.data.PickedAsset
import com.rainccup.wuwatappo.core.data.SettingsRepository
import com.rainccup.wuwatappo.core.model.Appearance
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.Preset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AppearancePickerTest {

    private fun bag(id: Long, type: String, quantity: Int = 1) = BagItem(
        assetId = id,
        assetName = if (type == "character_skin") "role_1201_1001.png" else "accessory_1001.png",
        assetType = type,
        quantity = quantity,
        rarity = "common",
        roleId = "1201",
        assetCode = "1001",
    )

    private fun preset(
        id: Long,
        characterId: Long,
        accessoryId: Long,
        emoteIds: List<Long> = emptyList(),
    ) = Preset(
        presetId = id,
        characterAssetId = characterId,
        characterName = "role_1201_1001.png",
        accessoryAssetId = accessoryId,
        accessoryName = "accessory_1001.png",
        emoteIds = emoteIds,
    )

    @Test
    fun `character is picked from owned bag items only`() {
        val items = listOf(
            bag(1, "character_skin"),
            bag(2, "accessory"),
            bag(3, "character_skin", quantity = 0),
        )
        val picked = AppearancePicker.characterFromBag(items, Random(1))
        assertEquals(1L, picked?.id)
    }

    @Test
    fun `accessory is picked from bag`() {
        val picked = AppearancePicker.accessoryFromBag(
            listOf(bag(1, "character_skin"), bag(2, "accessory")),
            Random(1),
        )
        assertEquals(2L, picked?.id)
    }

    @Test
    fun `character can be picked from presets`() {
        val picked = AppearancePicker.characterFromPresets(
            listOf(preset(1, 11, 21), preset(2, 12, 22)),
            Random(1),
        )
        assertTrue(picked?.id == 11L || picked?.id == 12L)
    }

    @Test
    fun `presets without accessory are skipped`() {
        val picked = AppearancePicker.accessoryFromPresets(
            listOf(preset(1, 11, 0), preset(2, 12, 22)),
            Random(1),
        )
        assertEquals(22L, picked?.id)
    }

    @Test
    fun `empty source returns null`() {
        assertNull(AppearancePicker.characterFromBag(emptyList()))
        assertNull(AppearancePicker.accessoryFromPresets(emptyList()))
    }

    @Test
    fun `preset scope applies character accessory and emotes together`() {
        val current = Appearance(10, "old.png", 20, "old-accessory.png", listOf(99))
        val chosen = preset(1, 11, 21, listOf(101, 102))
        val plan = AppearancePicker.planRandomAppearance(
            randomCharacter = true,
            randomAccessory = false,
            scope = SettingsRepository.SCOPE_PRESETS,
            current = current,
            meCharacter = PickedAsset(10, "old.png"),
            meAccessory = PickedAsset(20, "old-accessory.png"),
            validBag = listOf(bag(1, "character_skin"), bag(2, "accessory")),
            presetPool = listOf(chosen),
            validAccessoryPresets = listOf(chosen),
            random = Random(1),
        )

        assertNotNull(plan)
        assertEquals(11L, plan!!.appearance.characterId)
        assertEquals(21L, plan.appearance.accessoryId)
        assertEquals(listOf(101L, 102L), plan.appearance.emoteIds)
        assertTrue(plan.fullPresetApplied)
        assertTrue(plan.characterChanged)
        assertTrue(plan.accessoryChanged)
    }

    @Test
    fun `preset scope never falls back to bag character when presets are unavailable`() {
        val current = Appearance(10, "old.png", 20, "old-accessory.png", listOf(99))
        val plan = AppearancePicker.planRandomAppearance(
            randomCharacter = true,
            randomAccessory = true,
            scope = SettingsRepository.SCOPE_PRESETS,
            current = current,
            meCharacter = PickedAsset(10, "old.png"),
            meAccessory = PickedAsset(20, "old-accessory.png"),
            validBag = listOf(bag(1, "character_skin"), bag(2, "accessory")),
            presetPool = emptyList(),
            validAccessoryPresets = emptyList(),
            random = Random(1),
        )

        assertNull(plan)
    }
}
