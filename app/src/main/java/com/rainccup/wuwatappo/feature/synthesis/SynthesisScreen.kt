package com.rainccup.wuwatappo.feature.synthesis

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoEmptyState
import com.rainccup.wuwatappo.core.designsystem.component.TappoFilterChip
import com.rainccup.wuwatappo.core.designsystem.component.TappoLoading
import com.rainccup.wuwatappo.core.designsystem.component.TappoMessageEffect
import com.rainccup.wuwatappo.core.designsystem.component.TappoNewItemTag
import com.rainccup.wuwatappo.core.designsystem.component.TappoPage
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.rememberTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageContentPadding
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageScroll
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityCardBase
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.SynthesisRules
import com.rainccup.wuwatappo.core.model.SynthesisResult
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * 合成页：升阶/同阶两种模式，每件物品至少保留 1 个。
 *
 * 页面使用独立顶栏、玻璃分段模式和底部固定操作条；选择状态保存在页面内
 * （assetId 列表），规则由 [SynthesisRules] 保证，提交后由 CollectionViewModel 调接口并刷新背包。
 */
@Composable
fun SynthesisScreen(
    viewModel: CollectionViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = koinInject<AssetResolver>()
    var type by rememberSaveable { mutableStateOf(TYPE_CHARACTER) }
    var rarity by rememberSaveable { mutableStateOf("common") }
    var sameLevel by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<List<Long>>(emptyList()) }
    var hint by remember { mutableStateOf<Int?>(null) }
    var hintArgs by remember { mutableStateOf<List<Any>>(emptyList()) }
    val backdrop = rememberTappoBackdrop()

    LaunchedEffect(Unit) { viewModel.loadBag() }

    val rarityOptions = remember(sameLevel) { SynthesisRules.raritiesFor(sameLevel) }
    val activeRarity = rarity.takeIf { it in rarityOptions } ?: rarityOptions.first()
    LaunchedEffect(sameLevel) {
        if (rarity !in rarityOptions) rarity = rarityOptions.first()
    }

    val items = remember(state.bag, type, activeRarity) {
        state.bag.filter { it.assetType == type && it.rarity.lowercase() == activeRarity }
    }
    val need = if (sameLevel) SynthesisRules.SAME_LEVEL_NEED else SynthesisRules.NEED
    val available = remember(items) { SynthesisRules.availableTotal(items) }
    val autoFill = {
        val filled = SynthesisRules.autoFill(items, need)
        selected = filled
        if (filled.size < need) {
            hint = R.string.synthesis_not_enough
            hintArgs = listOf(filled.size, need)
        } else {
            hint = null
        }
    }

    LaunchedEffect(state.synthesisResult) {
        if (state.synthesisResult != null) selected = emptyList()
    }
    LaunchedEffect(type, activeRarity, sameLevel) {
        selected = emptyList()
        hint = null
    }

    TappoPage(
        title = stringResource(R.string.synthesis_title),
        subtitle = stringResource(
            if (sameLevel) R.string.synthesis_top_subtitle_same else R.string.synthesis_top_subtitle_upgrade,
        ),
        onBack = onBack,
        backdrop = backdrop,
        bottomBar = {
            SynthesisActionBar(
                selectedCount = selected.size,
                need = need,
                busy = state.synthesisBusy,
                onUndo = { selected = selected.dropLast(1) },
                onSubmit = { viewModel.synthesize(selected, sameLevel) },
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                modifier = Modifier.fillMaxSize().tappoPageScroll(),
                overscrollEffect = null,
                contentPadding = tappoPageContentPadding(
                    innerPadding = innerPadding,
                    horizontal = 12.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(
                    key = "synthesisHeader",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassSegmentedTabRow(
                            tabs = listOf(
                                stringResource(R.string.synthesis_mode_upgrade),
                                stringResource(R.string.synthesis_mode_same),
                            ),
                            selectedIndex = if (sameLevel) 1 else 0,
                            onSelect = { sameLevel = it == 1 },
                            backdrop = LocalTappoBackdrop.current ?: backdrop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SynthesisFilterRow(
                                    label = stringResource(R.string.synthesis_filter_type),
                                    options = TYPE_OPTIONS,
                                    selected = type,
                                    optionLabel = { value ->
                                        stringResource(
                                            when (value) {
                                                TYPE_ACCESSORY -> R.string.bag_filter_accessory
                                                TYPE_EMOTE -> R.string.bag_filter_emote
                                                else -> R.string.bag_filter_character
                                            },
                                        )
                                    },
                                    onSelect = { type = it },
                                )
                                SynthesisFilterRow(
                                    label = stringResource(R.string.atlas_filter_rarity),
                                    options = rarityOptions,
                                    selected = activeRarity,
                                    optionLabel = { value ->
                                        stringResource(
                                            when (value) {
                                                "uncommon" -> R.string.rarity_uncommon
                                                "rare" -> R.string.rarity_rare
                                                "epic" -> R.string.rarity_epic
                                                else -> R.string.rarity_common
                                            },
                                        )
                                    },
                                    onSelect = { rarity = it },
                                )
                            }
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.synthesis_available, available),
                                        color = if (available >= need) {
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        } else {
                                            MiuixTheme.colorScheme.error
                                        },
                                        style = MiuixTheme.textStyles.body2,
                                    )
                                    Text(
                                        text = stringResource(R.string.synthesis_hint),
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        style = MiuixTheme.textStyles.footnote1,
                                    )
                                }
                                TappoSecondaryButton(
                                    text = stringResource(R.string.synthesis_auto_add),
                                    onClick = autoFill,
                                    enabled = available > 0,
                                )
                            }
                            hint?.let { resId ->
                                Text(
                                    text = stringResource(resId, *hintArgs.toTypedArray()),
                                    color = MiuixTheme.colorScheme.error,
                                    style = MiuixTheme.textStyles.footnote1,
                                )
                            }
                        }
                    }
                }

                when {
                    state.bagLoading && items.isEmpty() -> item(
                        key = "synthesisLoading",
                        span = { GridItemSpan(maxLineSpan) },
                    ) { TappoLoading() }

                    items.isEmpty() -> item(
                        key = "synthesisEmpty",
                        span = { GridItemSpan(maxLineSpan) },
                    ) { TappoEmptyState(stringResource(R.string.bag_empty)) }

                    else -> items(items, key = { it.assetId }) { item ->
                        val picked = SynthesisRules.count(selected, item.assetId)
                        SynthCell(
                            item = item,
                            label = resolver.bagName(item)
                                ?: stringResource(R.string.common_id_format, item.assetId),
                            imageUrl = resolver.bagImageUrl(item),
                            fallbackUrl = resolver.fallbackForBag(item),
                            picked = picked,
                            extra = SynthesisRules.extra(item),
                            onClick = {
                                when {
                                    picked >= SynthesisRules.extra(item) -> {
                                        hint = R.string.synthesis_only_one
                                        hintArgs = listOf(
                                            resolver.bagName(item).orEmpty(),
                                            SynthesisRules.extra(item),
                                        )
                                    }

                                    selected.size >= need -> {
                                        hint = R.string.synthesis_full
                                        hintArgs = listOf(need)
                                    }

                                    else -> {
                                        selected = selected + item.assetId
                                        hint = null
                                    }
                                }
                            },
                        )
                    }
                }
            }

            TappoMessageEffect(
                message = state.message,
                onConsumed = viewModel::clearMessage,
            )

            state.synthesisResult?.let { result ->
                SynthesisResultDialog(
                    result = result,
                    resolver = resolver,
                    onDismiss = viewModel::dismissSynthesisResult,
                )
            }
        }
    }
}

@Composable
private fun SynthesisFilterRow(
    label: String,
    options: List<String>,
    selected: String,
    optionLabel: @Composable (String) -> String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
            modifier = Modifier.width(52.dp),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                TappoFilterChip(
                    text = optionLabel(option),
                    selected = selected == option,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

@Composable
private fun SynthesisActionBar(
    selectedCount: Int,
    need: Int,
    busy: Boolean,
    onUndo: () -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.synthesis_selected, selectedCount, need),
                color = if (selectedCount == need) successColor() else colors.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
                modifier = Modifier.weight(1f),
            )
            if (selectedCount > 0) {
                TappoSecondaryButton(
                    text = stringResource(R.string.synthesis_undo),
                    onClick = onUndo,
                )
                Spacer(Modifier.width(8.dp))
            }
            TappoPrimaryButton(
                text = stringResource(R.string.synthesis_action),
                onClick = onSubmit,
                enabled = selectedCount == need,
                loading = busy,
            )
        }
    }
}

@Composable
private fun SynthCell(
    item: BagItem,
    label: String,
    imageUrl: String?,
    fallbackUrl: String?,
    picked: Int,
    extra: Int,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val enabled = extra > 0
    Card(
        onClick = onClick.takeIf { enabled },
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f),
        insideMargin = PaddingValues(6.dp),
        colors = CardDefaults.defaultColors(
            color = if (picked > 0) colors.primaryContainer else rarityCardBase(),
            contentColor = colors.onSurfaceContainer,
        ),
        pressFeedbackType = if (enabled) PressFeedbackType.Sink else PressFeedbackType.None,
        showIndication = enabled,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .squircleClip(10.dp)
                .background(rarityBackground(item.rarity)),
            contentAlignment = Alignment.Center,
        ) {
            RemoteImage(
                url = imageUrl,
                fallbackUrl = fallbackUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                showPlaceholder = false,
                showBackground = false,
                fallbackText = label,
            )
            if (picked > 0) {
                Text(
                    text = "×$picked",
                    color = colors.onPrimary,
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .squircleBackground(colors.primary, 50.dp)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                color = colors.onSurfaceContainer,
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "×${item.quantity}",
                color = colors.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote2,
                maxLines = 1,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}

@Composable
private fun SynthesisResultDialog(
    result: SynthesisResult,
    resolver: AssetResolver,
    onDismiss: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    TappoDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.synthesis_success_title),
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
            insideMargin = PaddingValues(0.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(rarityBackground(result.rarity)),
            ) {
                RemoteImage(
                    url = resolver.rewardImageUrl(result.assetId, result.assetName),
                    fallbackUrl = resolver.fallbackForName(result.assetName),
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    showBackground = false,
                    fallbackText = resolver.rewardName(result.assetType, result.assetName),
                )
                if (result.isNew) {
                    TappoNewItemTag(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    )
                }
            }
        }
        Text(
            text = resolver.rewardName(result.assetType, result.assetName)
                ?: stringResource(R.string.common_id_format, result.assetId),
            color = colors.onSurface,
            style = MiuixTheme.textStyles.title3,
        )
        TappoPrimaryButton(
            text = stringResource(R.string.common_close),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private const val TYPE_CHARACTER = "character_skin"
private const val TYPE_ACCESSORY = "accessory"
private const val TYPE_EMOTE = "emote"
private val TYPE_OPTIONS = listOf(TYPE_CHARACTER, TYPE_ACCESSORY, TYPE_EMOTE)
