package com.rainccup.wuwatappo.feature.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.ImageExportRepository
import com.rainccup.wuwatappo.core.data.LootHistoryRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.diagnostics.Telemetry
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.LootRecord
import com.rainccup.wuwatappo.core.model.LootSource
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.model.SynthesisResult
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CollectionUiState(
    val bag: List<BagItem> = emptyList(),
    val atlas: List<AtlasItem> = emptyList(),
    val loot: List<LootRecord> = emptyList(),
    val presets: List<Preset> = emptyList(),
    val bagLoading: Boolean = false,
    val atlasLoading: Boolean = false,
    val presetsLoading: Boolean = false,
    val synthesisResult: SynthesisResult? = null,
    val synthesisBusy: Boolean = false,
    val savingImage: Boolean = false,
    val message: UiMessage? = null,
)

/**
 * 背包 / 图鉴 / 合成页共享的 ViewModel。
 *
 * 三个页面读取同一份仓库 StateFlow；合成成功后刷新背包并写入掉落记录，保存图片
 * 交给 [ImageExportRepository] 处理 MediaStore/旧版存储差异。
 */
class CollectionViewModel(
    private val repository: TappoRepository,
    private val exporter: ImageExportRepository,
    private val lootHistory: LootHistoryRepository,
) : ViewModel() {

    val state: StateFlow<CollectionUiState>
        field = MutableStateFlow(CollectionUiState())

    init {
        viewModelScope.launch {
            repository.bag.collect { bag -> state.update { it.copy(bag = bag) } }
        }
        viewModelScope.launch {
            repository.atlas.collect { atlas -> state.update { it.copy(atlas = atlas) } }
        }
        viewModelScope.launch {
            repository.presets.collect { presets -> state.update { it.copy(presets = presets) } }
        }
        viewModelScope.launch {
            lootHistory.records.collect { loot -> state.update { it.copy(loot = loot) } }
        }
    }

    fun loadBag(force: Boolean = false) {
        if (state.value.bagLoading) return
        if (state.value.bag.isNotEmpty() && !force) return
        Telemetry.event("bag.load", "force" to force)
        state.update { it.copy(bagLoading = true) }
        viewModelScope.launch {
            runCatching { repository.refreshBag() }
                .onFailure { postMessage(it) }
            state.update { it.copy(bagLoading = false) }
        }
    }

    fun loadAtlas() {
        if (state.value.atlasLoading) return
        Telemetry.event("atlas.load")
        state.update { it.copy(atlasLoading = true) }
        viewModelScope.launch {
            runCatching { repository.refreshAtlas() }
                .onFailure { postMessage(it) }
            state.update { it.copy(atlasLoading = false) }
        }
    }

    fun synthesize(assetIds: List<Long>, sameLevel: Boolean = false) {
        if (state.value.synthesisBusy) return
        Telemetry.event(
            "synthesis.request",
            "mode" to if (sameLevel) "same_level" else "upgrade",
            "count" to assetIds.size,
        )
        val bagBefore = repository.bag.value
        state.update { it.copy(synthesisBusy = true) }
        viewModelScope.launch {
            runCatching {
                if (sameLevel) repository.synthesizeSameLevel(assetIds) else repository.synthesize(assetIds)
            }
                .onSuccess { result ->
                    val isNew = bagBefore.none { it.assetId == result.assetId }
                    state.update {
                        it.copy(
                            synthesisResult = result.copy(isNew = isNew),
                            synthesisBusy = false,
                        )
                    }
                    viewModelScope.launch {
                        runCatching {
                            lootHistory.add(
                                LootRecord(
                                    assetId = result.assetId,
                                    assetName = result.assetName,
                                    assetType = result.assetType,
                                    rarity = result.rarity,
                                    createdAt = System.currentTimeMillis(),
                                    source = LootSource.SYNTHESIS,
                                    isNew = isNew,
                                )
                            )
                        }
                    }
                    runCatching { repository.refreshBag() }
                }
                .onFailure { error ->
                    state.update { it.copy(synthesisBusy = false) }
                    postMessage(error)
                }
        }
    }

    fun dismissSynthesisResult() {
        state.update { it.copy(synthesisResult = null) }
    }

    fun exportImage(url: String?, baseName: String) {
        if (url == null) {
            postMessage(R.string.bag_save_failed)
            return
        }
        if (state.value.savingImage) return
        state.update { it.copy(savingImage = true) }
        viewModelScope.launch {
            val saved = exporter.exportToGallery(url, baseName)
            Telemetry.event("image.export", "success" to saved)
            state.update { it.copy(savingImage = false) }
            postMessage(if (saved) R.string.bag_saved_image else R.string.bag_save_failed)
        }
    }

    fun clearLoot() {
        Telemetry.event("loot.clear")
        viewModelScope.launch { lootHistory.clear() }
    }

    fun clearMessage() {
        state.update { it.copy(message = null) }
    }

    private fun postMessage(resId: Int) {
        state.update { it.copy(message = UiMessage.Resource(resId)) }
    }

    private fun postMessage(error: Throwable) {
        Telemetry.failure("collection", error)
        state.update { it.copy(message = error.toUiMessage()) }
    }
}