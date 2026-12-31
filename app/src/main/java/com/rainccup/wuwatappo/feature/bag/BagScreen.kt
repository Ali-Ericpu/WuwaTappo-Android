package com.rainccup.wuwatappo.feature.bag

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.designsystem.component.ItemDetailDialog
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialogActions
import com.rainccup.wuwatappo.core.designsystem.component.TappoEmptyState
import com.rainccup.wuwatappo.core.designsystem.component.TappoLoading
import com.rainccup.wuwatappo.core.designsystem.component.TappoMessageEffect
import com.rainccup.wuwatappo.core.designsystem.component.TappoNewItemTag
import com.rainccup.wuwatappo.core.designsystem.component.TappoPage
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoTopBarIconButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoValueTag
import com.rainccup.wuwatappo.core.designsystem.component.rememberTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageContentPadding
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageScroll
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityCardBase
import com.rainccup.wuwatappo.core.designsystem.theme.rarityColor
import com.rainccup.wuwatappo.core.designsystem.theme.rarityLabelRes
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.CharacterSeries
import com.rainccup.wuwatappo.core.model.LootRecord
import com.rainccup.wuwatappo.core.model.LootSource
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.VolumeConversion
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 背包页：按分类浏览藏品，支持保存图片、查看掉落记录和进入合成。
 *
 * 页面使用 Miuix Scaffold + LazyVerticalGrid；分类切换走 GlassSegmentedTabRow，
 * 藏品单元统一使用 Miuix Card 的 squircle 表面与按压缩放反馈。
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
    val backdrop = rememberTappoBackdrop()

    LaunchedEffect(Unit) { viewModel.loadBag() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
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
                    .thenBy { it.assetId },
            )
    }

    TappoPage(
        title = stringResource(R.string.bag_title),
        subtitle = stringResource(R.string.bag_subtitle, state.bag.size),
        backdrop = backdrop,
        actions = {
            TappoTopBarIconButton(
                onClick = { showLoot = true },
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Notes),
                contentDescription = stringResource(R.string.bag_loot_history),
            )
            Spacer(modifier = Modifier.width(4.dp))
            TappoTopBarIconButton(
                onClick = onOpenSynthesis,
                painter = rememberSymbolPainter(MiuixIcons.Symbol.VolumeConversion),
                contentDescription = stringResource(R.string.synthesis_title),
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
                    key = "bagHeader",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val segments = listOf(
                            stringResource(R.string.bag_filter_all),
                            stringResource(R.string.bag_filter_character),
                            stringResource(R.string.bag_filter_accessory),
                            stringResource(R.string.bag_filter_emote),
                        )
                        GlassSegmentedTabRow(
                            tabs = segments,
                            selectedIndex = FILTER_ORDER.indexOf(filter).coerceAtLeast(0),
                            onSelect = { index -> filter = FILTER_ORDER[index] },
                            backdrop = LocalTappoBackdrop.current ?: backdrop,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                when {
                    state.bagLoading && state.bag.isEmpty() -> item(
                        key = "bagLoading",
                        span = { GridItemSpan(maxLineSpan) },
                    ) { TappoLoading() }

                    items.isEmpty() -> item(
                        key = "bagEmpty",
                        span = { GridItemSpan(maxLineSpan) },
                    ) { TappoEmptyState(stringResource(R.string.bag_empty)) }

                    else -> items(items, key = { it.assetId }) { item ->
                        BagCell(
                            item = item,
                            label = resolver.bagName(item) ?: stringResource(R.string.common_id_format, item.assetId),
                            imageUrl = resolver.bagImageUrl(item),
                            fallbackUrl = resolver.fallbackForBag(item),
                        ) { selected = item }
                    }
                }
            }

            TappoMessageEffect(
                message = state.message,
                onConsumed = viewModel::clearMessage,
            )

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
                    Text(
                        text = label,
                        color = colors.onSurface,
                        style = MiuixTheme.textStyles.title3,
                    )
                    Text(
                        text = stringResource(R.string.common_id_format, item.assetId),
                        color = colors.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote1,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TappoValueTag(
                            text = stringResource(rarityLabelRes(item.rarity)),
                            color = rarityColor(item.rarity),
                        )
                        TappoValueTag(
                            text = "×${item.quantity}",
                            color = colors.primary,
                        )
                    }
                }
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
    TappoDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.loot_history_title),
        modifier = Modifier.heightIn(max = 660.dp),
    ) {
        if (records.isEmpty()) {
            TappoEmptyState(stringResource(R.string.loot_history_empty))
        } else {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(0.dp),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                ) {
                    items(records) { record ->
                        LootRow(record, resolver, formatter)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TappoSecondaryButton(
                text = stringResource(R.string.loot_history_clear),
                enabled = records.isNotEmpty(),
                onClick = { confirmClear = true },
                modifier = Modifier.weight(1f)
            )
            TappoPrimaryButton(
                text = stringResource(R.string.common_close),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (confirmClear) {
        TappoDialog(
            onDismissRequest = { confirmClear = false },
            title = stringResource(R.string.loot_history_clear_confirm_title),
            summary = stringResource(R.string.loot_history_clear_confirm_message),
        ) {
            TappoDialogActions(modifier = Modifier.padding(top = 4.dp)) {
                TappoSecondaryButton(
                    text = stringResource(R.string.common_cancel),
                    modifier = Modifier.weight(1f),
                    onClick = { confirmClear = false },
                )
                TappoPrimaryButton(
                    text = stringResource(R.string.loot_history_clear_confirm_action),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        confirmClear = false
                        onClear()
                    },
                )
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
        },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .squircleClip(10.dp)
                .background(rarityBackground(record.rarity)),
        ) {
            RemoteImage(
                url = resolver.rewardImageUrl(record.assetId, record.assetName),
                fallbackUrl = resolver.fallbackForName(record.assetName),
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                showBackground = false,
                fallbackText = resolver.rewardName(record.assetType, record.assetName),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = resolver.rewardName(record.assetType, record.assetName)
                    ?: record.assetName.takeIf { it.isNotBlank() && it != record.assetId.toString() }
                    ?: stringResource(R.string.common_id_format, record.assetId),
                color = MiuixTheme.colorScheme.onSurface,
                style = MiuixTheme.textStyles.body2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (record.isNew) {
                    TappoNewItemTag()
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = sourceLabel,
                    color = MiuixTheme.colorScheme.primary,
                    style = MiuixTheme.textStyles.footnote2,
                )
                Text(
                    text = " · $type · ${stringResource(rarityLabelRes(record.rarity))}",
                    color = accent,
                    style = MiuixTheme.textStyles.footnote2,
                )
            }
        }
        Text(
            text = formatter.format(Date(record.createdAt)),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote2,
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
                .background(rarityBackground(item.rarity)),
            contentAlignment = Alignment.Center,
        ) {
            RemoteImage(
                url = imageUrl,
                fallbackUrl = fallbackUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                showPlaceholder = imageUrl != null,
                showBackground = false,
                fallbackText = label,
            )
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
            if (item.quantity > 1) {
                Text(
                    text = "×${item.quantity}",
                    modifier = Modifier.padding(start = 4.dp),
                    color = colors.primary,
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.Medium,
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
private val FILTER_ORDER = listOf(FILTER_ALL, TYPE_CHARACTER, TYPE_ACCESSORY, TYPE_EMOTE)
