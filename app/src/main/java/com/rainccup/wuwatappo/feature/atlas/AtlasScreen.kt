package com.rainccup.wuwatappo.feature.atlas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.Chip
import com.rainccup.wuwatappo.core.designsystem.component.EmptyHint
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.LoadingBar
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.theme.rarityColor
import com.rainccup.wuwatappo.core.designsystem.theme.rarityLabelRes
import com.rainccup.wuwatappo.core.model.AtlasItem
import com.rainccup.wuwatappo.core.data.AssetResolver
import org.koin.compose.koinInject
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel

@Composable
fun AtlasScreen(viewModel: CollectionViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = koinInject<AssetResolver>()
    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var selected by remember { mutableStateOf<AtlasItem?>(null) }

    LaunchedEffect(Unit) { viewModel.loadAtlas() }

    val ownedNames = remember(state.bag) { state.bag.map { it.assetName.lowercase() }.toSet() }
    val items = remember(state.atlas, filter, ownedNames) {
        val rarityOrder = mapOf("epic" to 0, "rare" to 1, "uncommon" to 2, "common" to 3)
        state.atlas
            .filter { filter == FILTER_ALL || it.baseType == filter }
            .sortedWith(
                compareByDescending<AtlasItem> { it.assetName.lowercase() in ownedNames }
                    .thenBy { rarityOrder[it.rarity.lowercase()] ?: 4 }
                    .thenBy { it.assetId }
            )
    }
    val ownedCount = remember(items, ownedNames) {
        items.count { it.assetName.lowercase() in ownedNames }
    }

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
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.atlas_summary, ownedCount, items.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                )
            }
            Text(
                stringResource(R.string.common_refresh),
                color = MaterialTheme.colorScheme.primary,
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
            Chip(stringResource(R.string.bag_filter_accessory), filter == TYPE_ACCESSORY) { filter = TYPE_ACCESSORY }
            Chip(stringResource(R.string.bag_filter_emote), filter == TYPE_EMOTE) { filter = TYPE_EMOTE }
        }

        Spacer(Modifier.height(14.dp))

        when {
            state.atlasLoading && state.atlas.isEmpty() -> LoadingBar()
            items.isEmpty() -> EmptyHint(stringResource(R.string.atlas_loading))
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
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

    selected?.let { item ->
        val owned = item.assetName.lowercase() in ownedNames
        AtlasDetail(
            item = item,
            label = resolver.atlasName(item) ?: stringResource(R.string.common_id_format, item.assetId),
            imageUrl = resolver.atlasImageUrl(item),
            fallbackUrl = resolver.fallbackForName(item.assetName),
            owned = owned,
            onDismiss = { selected = null },
        )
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
    val colors = MaterialTheme.colorScheme
    val rarity = rarityColor(item.rarity)
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(
                1.dp,
                if (owned) rarity.copy(alpha = 0.7f) else colors.outline.copy(alpha = 0.6f),
                RoundedCornerShape(14.dp),
            )
            .clickable { onClick() }
            .padding(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            RemoteImage(
                url = imageUrl,
                fallbackUrl = fallbackUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(10.dp),
                showPlaceholder = false,
                fallbackText = label,
            )
            if (!owned) {
                Text(
                    stringResource(R.string.atlas_not_collected),
                    color = colors.onSurfaceVariant,
                    fontSize = 9.sp,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = if (owned) colors.onSurface else colors.onSurfaceVariant,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AtlasDetail(
    item: AtlasItem,
    label: String,
    imageUrl: String?,
    fallbackUrl: String?,
    owned: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surface)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceVariant),
            ) {
                RemoteImage(
                    url = imageUrl,
                    fallbackUrl = fallbackUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(16.dp),
                    fallbackText = label,
                )
            }
            Spacer(Modifier.height(12.dp))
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
                color = if (owned) colors.tertiary else colors.onSurfaceVariant,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(14.dp))
            GoldButton(stringResource(R.string.common_close), onDismiss, Modifier.fillMaxWidth())
        }
    }
}

private const val FILTER_ALL = "all"
private const val TYPE_CHARACTER = "character_skin"
private const val TYPE_ACCESSORY = "accessory"
private const val TYPE_EMOTE = "emote"
