package com.rainccup.wuwatappo.feature.atlas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.designsystem.component.Chip
import com.rainccup.wuwatappo.core.designsystem.component.EmptyHint
import com.rainccup.wuwatappo.core.designsystem.component.ItemDetailDialog
import com.rainccup.wuwatappo.core.designsystem.component.LoadingBar
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityCardBase
import com.rainccup.wuwatappo.core.designsystem.theme.rarityColor
import com.rainccup.wuwatappo.core.designsystem.theme.rarityLabelRes
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.model.CharacterSeries
import com.rainccup.wuwatappo.core.data.AssetResolver
import org.koin.compose.koinInject
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel

/**
 * 图鉴页：展示全量藏品与收集进度，支持按类型/系列/稀有度筛选；未获得的卡片
 * 会叠加遮罩，但仍可查看详情。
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
                    .thenBy { it.assetId }
            )
            .toList()
    }
    val ownedCount = remember(items, ownedNames) {
        items.count { it.assetName.lowercase() in ownedNames }
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.atlas_title),
                    color = MiuixTheme.colorScheme.onBackground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.atlas_summary, ownedCount, items.size),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp,
                )
            }
            Text(
                stringResource(R.string.common_refresh),
                color = MiuixTheme.colorScheme.primary,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { viewModel.loadAtlas() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip(stringResource(R.string.bag_filter_all), filter == FILTER_ALL) { filter = FILTER_ALL }
            Chip(stringResource(R.string.bag_filter_character), filter == TYPE_CHARACTER) { filter = TYPE_CHARACTER }
            Chip(stringResource(R.string.bag_filter_accessory), filter == TYPE_ACCESSORY) {
                roleFilter = FILTER_ALL
                filter = TYPE_ACCESSORY
            }
            Chip(stringResource(R.string.bag_filter_emote), filter == TYPE_EMOTE) { filter = TYPE_EMOTE }
        }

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

        Spacer(Modifier.height(14.dp))

        when {
            state.atlasLoading && state.atlas.isEmpty() -> LoadingBar()
            items.isEmpty() -> EmptyHint(
                stringResource(
                    if (state.atlas.isEmpty()) R.string.atlas_loading else R.string.atlas_filter_empty
                )
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(100.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { it.assetId }) { item ->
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
    }

        ToastMessage(
            message = state.message,
            onConsumed = viewModel::clearMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 110.dp),
        )
    }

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
                stringResource(rarityLabelRes(item.rarity)),
                color = rarityColor(item.rarity),
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(label, color = colors.onSurface, fontSize = 14.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(if (owned) R.string.atlas_owned else R.string.atlas_not_owned),
                color = if (owned) successColor() else colors.onSurfaceVariantSummary,
                fontSize = 11.sp,
            )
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
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(rarityCardBase())
            .border(1.dp, colors.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(5.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (owned) rarityBackground(item.rarity) else SolidColor(colors.surfaceVariant)
                ),
            contentAlignment = Alignment.Center,
        ) {
            RemoteImage(
                url = imageUrl,
                fallbackUrl = fallbackUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(10.dp),
                showPlaceholder = false,
                showBackground = false,
                fallbackText = label,
            )
            if (!owned) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                )
                Text(
                    stringResource(R.string.atlas_not_collected),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.38f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = if (owned) colors.onSurface else colors.onSurfaceVariantSummary,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val FILTER_ALL = "all"
private const val TYPE_CHARACTER = "character_skin"
private const val TYPE_ACCESSORY = "accessory"
private const val TYPE_EMOTE = "emote"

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
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 10.sp)
        Chip(allLabel, selected == FILTER_ALL) { onSelect(FILTER_ALL) }
        options.forEach { option ->
            Chip(optionLabel(option), selected == option) { onSelect(option) }
        }
    }
}

private val ROLE_REGEX = Regex("""(?:role|emote)_(\d{4})_""", RegexOption.IGNORE_CASE)

private fun AtlasItem.roleCode(): String? =
    ROLE_REGEX.find(assetName)?.groupValues?.getOrNull(1)