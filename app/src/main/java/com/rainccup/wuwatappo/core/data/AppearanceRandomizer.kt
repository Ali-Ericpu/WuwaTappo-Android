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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

data class PickedAsset(val id: Long, val name: String)

data class RandomAppearancePlan(
    val appearance: Appearance,
    val characterChanged: Boolean,
    val accessoryChanged: Boolean,
    val fullPresetApplied: Boolean,
)

object AppearancePicker {
    private const val MAX_EMOTES = 5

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

    /**
     * 计算一次随机换装结果。`presetPool` 是可用于整套应用的预设；
     * 预设范围下角色随机必须整套切换角色/配饰/表情，预设不可用时返回 null，
     * 绝不回退成只换角色而保留旧配饰与表情。
     */
    fun planRandomAppearance(
        randomCharacter: Boolean,
        randomAccessory: Boolean,
        scope: String,
        current: Appearance?,
        meCharacter: PickedAsset,
        meAccessory: PickedAsset,
        validBag: List<BagItem>,
        presetPool: List<Preset>,
        validAccessoryPresets: List<Preset>,
        random: Random = Random.Default,
    ): RandomAppearancePlan? {
        val randomAccessoryAllowed = randomAccessory &&
            !(randomCharacter && scope == SettingsRepository.SCOPE_PRESETS)
        var emoteIds = current?.emoteIds.orEmpty()
        var character = PickedAsset(
            current?.characterId ?: meCharacter.id,
            current?.characterName ?: meCharacter.name,
        )
        var accessory = PickedAsset(
            current?.accessoryId ?: meAccessory.id,
            current?.accessoryName ?: meAccessory.name,
        )
        var characterChanged = false
        var accessoryChanged = false
        var fullPresetApplied = false

        if (randomCharacter) {
            if (scope == SettingsRepository.SCOPE_PRESETS) {
                val preset = presetPool.filter { it.characterAssetId > 0 }.randomOrNull(random)
                    ?: return null
                character = PickedAsset(preset.characterAssetId, preset.characterName)
                accessory = PickedAsset(preset.accessoryAssetId, preset.accessoryName)
                emoteIds = preset.emoteIds.take(MAX_EMOTES)
                characterChanged = true
                accessoryChanged = true
                fullPresetApplied = true
            } else {
                val picked = characterFromBag(validBag, random)
                if (picked != null) {
                    character = picked
                    characterChanged = true
                }
            }
        }

        if (randomAccessoryAllowed) {
            val picked = when {
                scope == SettingsRepository.SCOPE_PRESETS ->
                    accessoryFromPresets(validAccessoryPresets, random)
                        ?: accessoryFromBag(validBag, random)
                else ->
                    accessoryFromBag(validBag, random)
                        ?: accessoryFromPresets(validAccessoryPresets, random)
            }
            if (picked != null) {
                accessory = picked
                accessoryChanged = true
            }
        }
        if (!characterChanged && !accessoryChanged) return null
        if (character.id == 0L) return null
        return RandomAppearancePlan(
            appearance = Appearance(
                characterId = character.id,
                characterName = character.name,
                accessoryId = accessory.id,
                accessoryName = accessory.name,
                emoteIds = emoteIds,
            ),
            characterChanged = characterChanged,
            accessoryChanged = accessoryChanged,
            fullPresetApplied = fullPresetApplied,
        )
    }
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
    private val randomizeMutex = Mutex()

    init {
        scope.launch {
            while (isActive) {
                delay(INTERVAL_MS.milliseconds)
                runCatching { randomizeNow() }
                    .onFailure { Telemetry.failure("appearance.randomize_tick", it) }
            }
        }
    }

    suspend fun randomizeNow() = randomizeMutex.withLock {
        val randomCharacter = settings.randomCharacter.first()
        val rawRandomAccessory = settings.randomAccessory.first()
        if (!randomCharacter && !rawRandomAccessory) return@withLock
        val me = tappo.me.value ?: return@withLock
        val source = settings.randomScope.first()
        val presets = if (source == SettingsRepository.SCOPE_PRESETS) {
            runCatching { tappo.refreshPresets() }
                .getOrElse {
                    Telemetry.failure("appearance.randomize_presets", it)
                    tappo.presets.value
                }
        } else {
            emptyList()
        }
        val bag = runCatching { tappo.refreshBag() }.getOrDefault(emptyList())
        val current = appearanceRepository.appearance(me.id).first()
        val validBag = bag.filter { resolver.bagImageUrl(it) != null }
        val presetCandidates = presets.filter { it.characterAssetId > 0 }
        // 图片无法解析时仍以预设数据为准，避免因目录缺图把所有预设过滤掉。
        val presetPool = presetCandidates
            .filter { resolver.presetImageUrl(it) != null }
            .ifEmpty { presetCandidates }
        val validAccessoryPresets = presets.filter {
            resolver.rewardImageUrl(it.accessoryAssetId, it.accessoryName) != null
        }

        val plan = AppearancePicker.planRandomAppearance(
            randomCharacter = randomCharacter,
            randomAccessory = rawRandomAccessory,
            scope = source,
            current = current,
            meCharacter = PickedAsset(
                me.characterId ?: 0,
                me.characterName.orEmpty(),
            ),
            meAccessory = PickedAsset(
                me.accessoryId ?: 0,
                me.accessoryName.orEmpty(),
            ),
            validBag = validBag,
            presetPool = presetPool,
            validAccessoryPresets = validAccessoryPresets,
        )
        if (plan == null) {
            if (randomCharacter && source == SettingsRepository.SCOPE_PRESETS && presetPool.isEmpty()) {
                Telemetry.event("appearance.randomize_skipped", "reason" to "no_presets")
            }
            return@withLock
        }
        val appearance = plan.appearance
        appearanceRepository.save(me.id, appearance)
        Telemetry.event(
            "appearance.randomized",
            "scope" to source,
            "characterChanged" to plan.characterChanged,
            "accessoryChanged" to plan.accessoryChanged,
            "preset" to plan.fullPresetApplied,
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