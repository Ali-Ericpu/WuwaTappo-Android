package com.rainccup.wuwatappo.feature.atlas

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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.designsystem.component.ItemDetailDialog
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.TappoEmptyState
import com.rainccup.wuwatappo.core.designsystem.component.TappoFilterChip
import com.rainccup.wuwatappo.core.designsystem.component.TappoLoading
import com.rainccup.wuwatappo.core.designsystem.component.TappoMessageEffect
import com.rainccup.wuwatappo.core.designsystem.component.TappoPage
import com.rainccup.wuwatappo.core.designsystem.component.TappoTopBarIconButton
import com.rainccup.wuwatappo.core.designsystem.component.rememberTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageContentPadding
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageScroll
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityCardBase
import com.rainccup.wuwatappo.core.designsystem.theme.rarityColor
import com.rainccup.wuwatappo.core.designsystem.theme.rarityLabelRes
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.CharacterSeries
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * 图鉴页：展示全量藏品与收集进度，支持按类型/系列/稀有度/角色筛选；未获得的卡片
 * 会叠加主题遮罩，但仍可查看详情。
 */
@Composable
fun AtlasScreen(viewModel: CollectionViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = koinInject<AssetResolver>()
    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var rarityFilter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var seriesFilter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var roleFilter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var selected by remember { mutableStateOf<AtlasItem?>(null) }
    val backdrop = rememberTappoBackdrop()

    LaunchedEffect(Unit) { viewModel.loadAtlas() }
    LaunchedEffect(filter) {
        if (filter != TYPE_CHARACTER) seriesFilter = FILTER_ALL
    }

    val seriesOptions = remember(state.atlas) {
        state.atlas.asSequence().filter { it.baseType == TYPE_CHARACTER }
            .map { it.assetCode }
            .filter { it in CharacterSeries.codes }
            .distinct()
            .sorted().toList()
    }
    val roleOptions = remember(state.atlas) {
        state.atlas.mapNotNull { it.roleCode() }.distinct().sorted()
    }
    val rarityOptions = listOf("common", "uncommon", "rare", "epic")
    val rarityLabels = mapOf(
        "common" to stringResource(R.string.rarity_common),
        "uncommon" to stringResource(R.string.rarity_uncommon),
        "rare" to stringResource(R.string.rarity_rare),
        "epic" to stringResource(R.string.rarity_epic),
    )
    val ownedNames = remember(state.bag) { state.bag.map { it.assetName.lowercase() }.toSet() }
    val items = remember(state.atlas, filter, rarityFilter, seriesFilter, roleFilter, ownedNames) {
        val rarityOrder = mapOf("epic" to 0, "rare" to 1, "uncommon" to 2, "common" to 3)
        state.atlas
            .asSequence()
            .filter { filter == FILTER_ALL || it.baseType == filter }
            .filter { rarityFilter == FILTER_ALL || it.rarity.equals(rarityFilter, ignoreCase = true) }
            .filter { seriesFilter == FILTER_ALL || (it.baseType == TYPE_CHARACTER && it.assetCode == seriesFilter) }
            .filter { roleFilter == FILTER_ALL || it.roleCode() == roleFilter }
            .sortedWith(
                compareByDescending<AtlasItem> { it.assetName.lowercase() in ownedNames }
                    .thenBy { rarityOrder[it.rarity.lowercase()] ?: 4 }
                    .thenBy { it.assetId },
            )
            .toList()
    }
    val ownedCount = remember(items, ownedNames) {
        items.count { it.assetName.lowercase() in ownedNames }
    }

    TappoPage(
        title = stringResource(R.string.atlas_title),
        subtitle = stringResource(R.string.atlas_summary, ownedCount, items.size),
        backdrop = backdrop,
        actions = {
            TappoTopBarIconButton(
                onClick = { viewModel.loadAtlas() },
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                contentDescription = stringResource(R.string.common_refresh),
                loading = state.atlasLoading,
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
                    bottom = 24.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {

                item(
                    key = "atlasFilters",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlassSegmentedTabRow(
                            tabs = listOf(
                                stringResource(R.string.bag_filter_all),
                                stringResource(R.string.bag_filter_character),
                                stringResource(R.string.bag_filter_accessory),
                                stringResource(R.string.bag_filter_emote),
                            ),
                            selectedIndex = FILTER_ORDER.indexOf(filter).coerceAtLeast(0),
                            onSelect = { index ->
                                val next = FILTER_ORDER[index]
                                if (next == TYPE_ACCESSORY) roleFilter = FILTER_ALL
                                filter = next
                            },
                            backdrop = LocalTappoBackdrop.current ?: backdrop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterRow(
                                    label = stringResource(R.string.atlas_filter_rarity),
                                    allLabel = stringResource(R.string.bag_filter_all),
                                    selected = rarityFilter,
                                    options = rarityOptions,
                                    optionLabel = { rarityLabels[it] ?: it },
                                    onSelect = { rarityFilter = it },
                                )
                                if (filter == TYPE_CHARACTER) {
                                    FilterRow(
                                        label = stringResource(R.string.atlas_filter_series),
                                        allLabel = stringResource(R.string.bag_filter_all),
                                        selected = seriesFilter,
                                        options = seriesOptions,
                                        optionLabel = { CharacterSeries.label(it) ?: it },
                                        onSelect = { seriesFilter = it },
                                    )
                                }
                                if (filter != TYPE_ACCESSORY) {
                                    FilterRow(
                                        label = stringResource(R.string.atlas_filter_character),
                                        allLabel = stringResource(R.string.bag_filter_all),
                                        selected = roleFilter,
                                        options = roleOptions,
                                        optionLabel = { role -> resolver.characterNameForRole(role) ?: role },
                                        onSelect = { roleFilter = it },
                                    )
                                }
                            }
                        }
                    }
                }

                when {
                    state.atlasLoading && state.atlas.isEmpty() -> item(
                        key = "atlasLoading",
                        span = { GridItemSpan(maxLineSpan) },
                    ) { TappoLoading() }

                    items.isEmpty() -> item(
                        key = "atlasEmpty",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        TappoEmptyState(
                            stringResource(
                                if (state.atlas.isEmpty()) R.string.atlas_loading else R.string.atlas_filter_empty,
                            ),
                        )
                    }

                    else -> items(items, key = { it.assetId }) { item ->
                        val owned = item.assetName.lowercase() in ownedNames
                        AtlasCell(
                            item = item,
                            label = resolver.atlasName(item)
                                ?: stringResource(R.string.common_id_format, item.assetId),
                            imageUrl = resolver.atlasImageUrl(item),
                            fallbackUrl = resolver.fallbackForName(item.assetName),
                            owned = owned,
                        ) { selected = item }
                    }
                }
            }

            TappoMessageEffect(
                message = state.message,
                onConsumed = viewModel::clearMessage,
            )

            selected?.let { item ->
                val owned = item.assetName.lowercase() in ownedNames
                val label = resolver.atlasName(item) ?: stringResource(R.string.common_id_format, item.assetId)
                val colors = MiuixTheme.colorScheme
                ItemDetailDialog(
                    rarity = item.rarity,
                    imageUrl = resolver.atlasImageUrl(item),
                    fallbackUrl = resolver.fallbackForName(item.assetName),
                    fallbackText = label,
                    series = CharacterSeries.labelFor(item.baseType, item.assetCode),
                    saving = state.savingImage,
                    saveLabel = stringResource(R.string.atlas_save_album),
                    onSave = { viewModel.exportImage(resolver.atlasImageUrl(item), "atlas_${item.assetId}") },
                    onDismiss = { selected = null },
                ) {
                    Text(
                        text = stringResource(rarityLabelRes(item.rarity)),
                        color = rarityColor(item.rarity),
                        style = MiuixTheme.textStyles.footnote1,
                    )
                    Text(
                        text = label,
                        color = colors.onSurface,
                        style = MiuixTheme.textStyles.body2,
                    )
                    Text(
                        text = stringResource(if (owned) R.string.atlas_owned else R.string.atlas_not_owned),
                        color = if (owned) successColor() else colors.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
            }
        }
    }
}

@Composable
private fun AtlasCell(
    item: AtlasItem,
    label: String,
    imageUrl: String?,
    fallbackUrl: String?,
    owned: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(6.dp),
        colors = CardDefaults.defaultColors(
            color = rarityCardBase(),
            contentColor = colors.onSurfaceContainer,
        ),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .squircleClip(10.dp)
                .background(
                    if (owned) rarityBackground(item.rarity) else SolidColor(colors.surfaceVariant),
                ),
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
            if (!owned) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(colors.background.copy(alpha = 0.48f)),
                )
                Text(
                    text = stringResource(R.string.atlas_not_collected),
                    color = colors.onSurface,
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .squircleClip(50.dp)
                        .background(colors.surface.copy(alpha = 0.86f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = if (owned) colors.onSurfaceContainer else colors.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun FilterRow(
    label: String,
    allLabel: String,
    selected: String,
    options: List<String>,
    optionLabel: (String) -> String,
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
            TappoFilterChip(allLabel, selected == FILTER_ALL) { onSelect(FILTER_ALL) }
            options.forEach { option ->
                TappoFilterChip(optionLabel(option), selected == option) { onSelect(option) }
            }
        }
    }
}

private const val FILTER_ALL = "all"
private const val TYPE_CHARACTER = "character_skin"
private const val TYPE_ACCESSORY = "accessory"
private const val TYPE_EMOTE = "emote"
private val FILTER_ORDER = listOf(FILTER_ALL, TYPE_CHARACTER, TYPE_ACCESSORY, TYPE_EMOTE)

private val ROLE_REGEX = Regex("""(?:role|emote)_(\d{4})_""", RegexOption.IGNORE_CASE)

private fun AtlasItem.roleCode(): String? =
    ROLE_REGEX.find(assetName)?.groupValues?.getOrNull(1)
