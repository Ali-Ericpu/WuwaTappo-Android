package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.Appearance
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.Preset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

data class PickedAsset(val id: Long, val name: String)

object AppearancePicker {
    fun characterFromBag(bag: List<BagItem>, random: Random = Random.Default): PickedAsset? =
        bag.filter { it.assetType.startsWith("character") && it.quantity > 0 }
            .randomOrNull(random)
            ?.let { PickedAsset(it.assetId, it.assetName) }

    fun accessoryFromBag(bag: List<BagItem>, random: Random = Random.Default): PickedAsset? =
        bag.filter { it.assetType.startsWith("accessory") && it.quantity > 0 }
            .randomOrNull(random)
            ?.let { PickedAsset(it.assetId, it.assetName) }

    fun characterFromPresets(presets: List<Preset>, random: Random = Random.Default): PickedAsset? =
        presets.filter { it.characterAssetId > 0 }
            .randomOrNull(random)
            ?.let { PickedAsset(it.characterAssetId, it.characterName) }

    fun accessoryFromPresets(presets: List<Preset>, random: Random = Random.Default): PickedAsset? =
        presets.filter { it.accessoryAssetId > 0 }
            .randomOrNull(random)
            ?.let { PickedAsset(it.accessoryAssetId, it.accessoryName) }
}

/**
 * 按设置每 30 分钟随机更换一次桌面角色/配件，来源可选背包或造型预设。
 */
class AppearanceRandomizer(
    private val tappo: TappoRepository,
    private val appearanceRepository: AppearanceRepository,
    private val settings: SettingsRepository,
    private val resolver: AssetResolver,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            while (isActive) {
                delay(INTERVAL_MS.milliseconds)
                runCatching { randomizeNow() }
                    .onFailure { Telemetry.failure("appearance.randomize_tick", it) }
            }
        }
    }

    suspend fun randomizeNow() {
        val randomCharacter = settings.randomCharacter.first()
        val rawRandomAccessory = settings.randomAccessory.first()
        if (!randomCharacter && !rawRandomAccessory) return
        val me = tappo.me.value ?: return
        val source = settings.randomScope.first()
        val randomAccessory = rawRandomAccessory &&
            !(randomCharacter && source == SettingsRepository.SCOPE_PRESETS)
        val presets = if (source == SettingsRepository.SCOPE_PRESETS) {
            runCatching { tappo.refreshPresets() }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        val bag = runCatching { tappo.refreshBag() }.getOrDefault(emptyList())
        val current = appearanceRepository.appearance(me.id).first()
        var emoteIds = current?.emoteIds ?: emptyList()
        val validBag = bag.filter { resolver.bagImageUrl(it) != null }
        val validPresets = presets.filter { resolver.presetImageUrl(it) != null }
        val validAccessoryPresets = presets.filter {
            resolver.rewardImageUrl(it.accessoryAssetId, it.accessoryName) != null
        }

        var character = PickedAsset(
            current?.characterId ?: me.characterId ?: 0,
            current?.characterName ?: me.characterName.orEmpty(),
        )
        var accessory = PickedAsset(
            current?.accessoryId ?: me.accessoryId ?: 0,
            current?.accessoryName ?: me.accessoryName.orEmpty(),
        )
        var characterChanged = false
        var accessoryChanged = false
        var fullPresetApplied = false

        // 范围选择“预设”时，随机角色必须整组套用预设，配饰和表情一起切换。
        if (randomCharacter && source == SettingsRepository.SCOPE_PRESETS) {
            val preset = validPresets.randomOrNull()
            if (preset != null) {
                character = PickedAsset(preset.characterAssetId, preset.characterName)
                accessory = PickedAsset(preset.accessoryAssetId, preset.accessoryName)
                emoteIds = preset.emoteIds
                characterChanged = true
                accessoryChanged = true
                fullPresetApplied = true
            }
        }
        if (randomCharacter && !fullPresetApplied) {
            val picked = when {
                source == SettingsRepository.SCOPE_PRESETS ->
                    AppearancePicker.characterFromPresets(validPresets)
                        ?: AppearancePicker.characterFromBag(validBag)
                else ->
                    AppearancePicker.characterFromBag(validBag)
                        ?: AppearancePicker.characterFromPresets(validPresets)
            }
            if (picked != null) {
                character = picked
                characterChanged = true
            }
        }

        if (randomAccessory) {
            val picked = when {
                source == SettingsRepository.SCOPE_PRESETS ->
                    AppearancePicker.accessoryFromPresets(validAccessoryPresets)
                        ?: AppearancePicker.accessoryFromBag(validBag)
                else ->
                    AppearancePicker.accessoryFromBag(validBag)
                        ?: AppearancePicker.accessoryFromPresets(validAccessoryPresets)
            }
            if (picked != null) {
                accessory = picked
                accessoryChanged = true
            }
        }
        if (!characterChanged && !accessoryChanged) return
        if (character.id == 0L) return

        val appearance = Appearance(
            characterId = character.id,
            characterName = character.name,
            accessoryId = accessory.id,
            accessoryName = accessory.name,
            emoteIds = emoteIds,
        )
        appearanceRepository.save(me.id, appearance)
        Telemetry.event(
            "appearance.randomized",
            "scope" to source,
            "characterChanged" to characterChanged,
            "accessoryChanged" to accessoryChanged,
            "preset" to fullPresetApplied,
        )
        runCatching {
            tappo.updateAppearance(
                characterId = appearance.characterId,
                accessoryId = appearance.accessoryId,
                emoteIds = appearance.emoteIds,
            )
        }.onFailure { Telemetry.failure("appearance.randomize_push", it) }
    }

    private companion object {
        const val INTERVAL_MS = 30 * 60 * 1000L
    }
}