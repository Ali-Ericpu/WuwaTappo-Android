package com.rainccup.wuwatappo.feature.bag

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.Chip
import com.rainccup.wuwatappo.core.designsystem.component.EmptyHint
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.ItemDetailDialog
import com.rainccup.wuwatappo.core.designsystem.component.LoadingBar
import com.rainccup.wuwatappo.core.designsystem.component.NewItemTag
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.designsystem.component.ValueTag
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityCardBase
import com.rainccup.wuwatappo.core.designsystem.theme.rarityColor
import com.rainccup.wuwatappo.core.designsystem.theme.rarityLabelRes
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.CharacterSeries
import com.rainccup.wuwatappo.core.model.LootRecord
import com.rainccup.wuwatappo.core.model.LootSource
import com.rainccup.wuwatappo.core.data.AssetResolver
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel

/**
 * 背包页：按分类/稀有度浏览藏品，支持保存图片、查看掉落记录和进入合成。
 *
 * 图片与名称都通过 AssetResolver 解析，缺失时显示 FallbackArt，不阻塞列表滚动。
 */
@Composable
fun BagScreen(
    viewModel: CollectionViewModel,
    onOpenSynthesis: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = koinInject<AssetResolver>()
    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var selected by remember { mutableStateOf<BagItem?>(null) }
    var showLoot by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.loadBag() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val item = selected
        if (granted && item != null) {
            viewModel.exportImage(
                url = resolver.bagImageUrl(item),
                baseName = resolver.bagName(item).orEmpty().ifBlank { item.assetId.toString() },
            )
        }
    }

    val items = remember(state.bag, filter) {
        val rarityOrder = mapOf(
            "legendary" to 0,
            "mythic" to 0,
            "epic" to 1,
            "rare" to 2,
            "uncommon" to 3,
            "common" to 4,
        )
        state.bag
            .filter { filter == FILTER_ALL || it.assetType == filter }
            .sortedWith(
                compareBy<BagItem> { rarityOrder[it.rarity.lowercase()] ?: 5 }
                    .thenByDescending { it.quantity }
                    .thenBy { it.assetId }
            )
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
                        stringResource(R.string.bag_title),
                        color = MiuixTheme.colorScheme.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.bag_subtitle, state.bag.size),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp,
                    )
                }
                Text(
                    stringResource(R.string.bag_loot_history),
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showLoot = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text(
                    stringResource(R.string.common_refresh),
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { viewModel.loadBag(force = true) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(R.string.bag_synthesis_entry),
                    color = MiuixTheme.colorScheme.onPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MiuixTheme.colorScheme.primary)
                        .clickable { onOpenSynthesis() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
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
                state.bagLoading && state.bag.isEmpty() -> LoadingBar()
                items.isEmpty() -> EmptyHint(stringResource(R.string.bag_empty))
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
                        BagCell(
                            item = item,
                            label = resolver.bagName(item) ?: stringResource(R.string.common_id_format, item.assetId),
                            imageUrl = resolver.bagImageUrl(item),
                            fallbackUrl = resolver.fallbackForBag(item),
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

    if (showLoot) {
        LootHistoryDialog(
            records = state.loot,
            resolver = resolver,
            onClear = viewModel::clearLoot,
            onDismiss = { showLoot = false },
        )
    }

    selected?.let { item ->
        val label = resolver.bagName(item) ?: stringResource(R.string.common_id_format, item.assetId)
        val colors = MiuixTheme.colorScheme
        ItemDetailDialog(
            rarity = item.rarity,
            imageUrl = resolver.bagImageUrl(item),
            fallbackUrl = resolver.fallbackForBag(item),
            fallbackText = label,
            series = CharacterSeries.labelFor(item.assetType, item.assetCode),
            saving = state.savingImage,
            saveLabel = stringResource(R.string.bag_save_image),
            onSave = {
                val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ) != PackageManager.PERMISSION_GRANTED
                if (needsPermission) {
                    permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    viewModel.exportImage(
                        url = resolver.bagImageUrl(item),
                        baseName = resolver.bagName(item).orEmpty().ifBlank { item.assetId.toString() },
                    )
                }
            },
            onDismiss = { selected = null },
        ) {
            Text(label, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.common_id_format, item.assetId),
                color = colors.onSurfaceVariantSummary,
                fontSize = 10.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ValueTag(
                    stringResource(rarityLabelRes(item.rarity)),
                    rarityColor(item.rarity),
                )
                ValueTag("×${item.quantity}", colors.primary)
            }
        }
    }
}

@Composable
private fun LootHistoryDialog(
    records: List<LootRecord>,
    resolver: AssetResolver,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val formatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    var confirmClear by remember { mutableStateOf(false) }
    WuwaDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 520.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.loot_history_title),
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (records.isNotEmpty()) {
                    Text(
                        stringResource(R.string.loot_history_clear),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { confirmClear = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (records.isEmpty()) {
                EmptyHint(stringResource(R.string.loot_history_empty))
            } else {
                LazyColumn(Modifier.fillMaxWidth()) {
                    itemsIndexed(
                        records,
                        key = { index, record -> "$index-${record.assetId}-${record.createdAt}" },
                    ) { _, record ->
                        LootRow(record, resolver, formatter)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            GhostButton(
                text = stringResource(R.string.common_close),
                modifier = Modifier.fillMaxWidth(),
                onClick = onDismiss,
            )
        }
    }

    if (confirmClear) {
        WuwaDialog(onDismissRequest = { confirmClear = false }) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.loot_history_clear_confirm_title),
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.loot_history_clear_confirm_message),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GhostButton(
                        text = stringResource(R.string.common_cancel),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .height(50.dp),
                        onClick = { confirmClear = false },
                    )
                    GoldButton(
                        text = stringResource(R.string.loot_history_clear_confirm_action),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .height(50.dp),
                        onClick = {
                            confirmClear = false
                            onClear()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LootRow(
    record: LootRecord,
    resolver: AssetResolver,
    formatter: SimpleDateFormat,
) {
    val type = when {
        record.assetType.startsWith("character") -> stringResource(R.string.loot_type_character)
        record.assetType.startsWith("accessory") -> stringResource(R.string.loot_type_accessory)
        record.assetType.startsWith("emote") -> stringResource(R.string.loot_type_emote)
        else -> stringResource(R.string.loot_type_other)
    }
    val accent = rarityColor(record.rarity)
    val sourceLabel = stringResource(
        if (record.source == LootSource.SYNTHESIS) {
            R.string.loot_source_synthesis
        } else {
            R.string.loot_source_chest
        }
    )
    val sourceColor = if (record.source == LootSource.SYNTHESIS) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    rarityBackground(record.rarity)
                ),
        ) {
            RemoteImage(
                url = resolver.rewardImageUrl(record.assetId, record.assetName),
                fallbackUrl = resolver.fallbackForName(record.assetName),
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(10.dp),
                showBackground = false,
                fallbackText = resolver.rewardName(record.assetType, record.assetName),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                resolver.rewardName(record.assetType, record.assetName)
                    ?: record.assetName.takeIf { it.isNotBlank() && it != record.assetId.toString() }
                    ?: stringResource(R.string.common_id_format, record.assetId),
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (record.isNew) {
                    NewItemTag(Modifier)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    sourceLabel,
                    color = sourceColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(sourceColor.copy(alpha = 0.12f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "$type · ${stringResource(rarityLabelRes(record.rarity))}",
                    color = accent,
                    fontSize = 10.sp,
                )
            }
        }
        Text(
            formatter.format(Date(record.createdAt)),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun BagCell(
    item: BagItem,
    label: String,
    imageUrl: String?,
    fallbackUrl: String?,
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
                .background(rarityBackground(item.rarity)),
            contentAlignment = Alignment.Center,
        ) {
            RemoteImage(
                url = imageUrl,
                fallbackUrl = fallbackUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(10.dp),
                showPlaceholder = imageUrl != null,
                showBackground = false,
                fallbackText = label,
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                modifier = Modifier.weight(1f),
                color = colors.onSurfaceVariantSummary,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.quantity > 1) {
                Text(
                    "×${item.quantity}",
                    modifier = Modifier.padding(start = 4.dp),
                    color = colors.primary,
                    fontSize = 9.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

private const val FILTER_ALL = "all"
private const val TYPE_CHARACTER = "character_skin"
private const val TYPE_ACCESSORY = "accessory"
private const val TYPE_EMOTE = "emote"