package com.rainccup.wuwatappo.feature.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.ImageRepository
import com.rainccup.wuwatappo.core.data.TappoRepository
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.Preset
import com.rainccup.wuwatappo.core.model.SynthesisResult
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.toUiMessage
import com.rainccup.wuwatappo.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CollectionUiState(
    val bag: List<BagItem> = emptyList(),
    val atlas: List<AtlasItem> = emptyList(),
    val presets: List<Preset> = emptyList(),
    val bagLoading: Boolean = false,
    val atlasLoading: Boolean = false,
    val presetsLoading: Boolean = false,
    val synthesisResult: SynthesisResult? = null,
    val synthesisBusy: Boolean = false,
    val savingImage: Boolean = false,
    val message: UiMessage? = null,
)

class CollectionViewModel(
    private val repository: TappoRepository,
    private val images: ImageRepository,
) : ViewModel() {

    private val uiState = MutableStateFlow(CollectionUiState())
    val state: StateFlow<CollectionUiState> = uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.bag.collect { bag -> uiState.update { it.copy(bag = bag) } }
        }
        viewModelScope.launch {
            repository.atlas.collect { atlas -> uiState.update { it.copy(atlas = atlas) } }
        }
        viewModelScope.launch {
            repository.presets.collect { presets -> uiState.update { it.copy(presets = presets) } }
        }
    }

    fun loadBag(force: Boolean = false) {
        if (uiState.value.bagLoading) return
        if (uiState.value.bag.isNotEmpty() && !force) return
        uiState.update { it.copy(bagLoading = true) }
        viewModelScope.launch {
            runCatching { repository.refreshBag() }
                .onFailure { postMessage(it) }
            uiState.update { it.copy(bagLoading = false) }
        }
    }

    fun loadAtlas() {
        if (uiState.value.atlasLoading) return
        uiState.update { it.copy(atlasLoading = true) }
        viewModelScope.launch {
            runCatching { repository.refreshAtlas() }
                .onFailure { postMessage(it) }
            uiState.update { it.copy(atlasLoading = false) }
        }
    }

    fun loadPresets() {
        if (uiState.value.presetsLoading) return
        uiState.update { it.copy(presetsLoading = true) }
        viewModelScope.launch {
            runCatching { repository.refreshPresets() }
                .onFailure { postMessage(it) }
            uiState.update { it.copy(presetsLoading = false) }
        }
    }

    fun synthesize(assetIds: List<Long>) {
        if (uiState.value.synthesisBusy) return
        uiState.update { it.copy(synthesisBusy = true) }
        viewModelScope.launch {
            runCatching { repository.synthesize(assetIds) }
                .onSuccess { result ->
                    uiState.update { it.copy(synthesisResult = result, synthesisBusy = false) }
                    runCatching { repository.refreshBag() }
                }
                .onFailure { error ->
                    uiState.update { it.copy(synthesisBusy = false) }
                    postMessage(error)
                }
        }
    }

    fun dismissSynthesisResult() {
        uiState.update { it.copy(synthesisResult = null) }
    }

    fun exportImage(url: String?, baseName: String) {
        if (url == null) {
            postMessage(R.string.bag_save_failed)
            return
        }
        if (uiState.value.savingImage) return
        uiState.update { it.copy(savingImage = true) }
        viewModelScope.launch {
            val saved = images.exportToGallery(url, baseName)
            uiState.update { it.copy(savingImage = false) }
            postMessage(if (saved) R.string.bag_saved_image else R.string.bag_save_failed)
        }
    }

    fun clearMessage() {
        uiState.update { it.copy(message = null) }
    }

    private fun postMessage(resId: Int) {
        uiState.update { it.copy(message = UiMessage.Resource(resId)) }
    }

    private fun postMessage(error: Throwable) {
        uiState.update { it.copy(message = error.toUiMessage()) }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { CollectionViewModel(container.tappoRepository, container.images) }
        }
    }
}
