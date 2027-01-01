package com.rainccup.wuwatappo.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.designsystem.component.LocalTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoEmptyState
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.rememberTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityCardBase
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.LootRecord
import com.rainccup.wuwatappo.core.model.Preset
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

private const val TYPE_CHARACTER = "character_skin"
private const val TYPE_ACCESSORY = "accessory"
private const val TYPE_EMOTE = "emote"
private const val EMOTE_SLOT_COUNT = 5
private val PRESET_CARD_WIDTH = 86.dp
private val PRESET_CARD_HEIGHT = 96.dp
private val PRESET_CARD_SPACING = 8.dp
private val PRESET_HEADER_HEIGHT = 20.dp
private val PRESET_HEADER_SPACING = 6.dp
private val PRESET_GRID_WIDTH = PRESET_CARD_WIDTH * 3 + PRESET_CARD_SPACING * 2
private val PRESET_GRID_HEIGHT = PRESET_CARD_HEIGHT * 2 + PRESET_CARD_SPACING

// 宽屏顶部区域整体高度：左侧预览 + 表情槽位与右侧预设区保持一致，底边对齐。
private val WIDE_TOP_SECTION_HEIGHT =
    PRESET_HEADER_HEIGHT + PRESET_HEADER_SPACING + PRESET_GRID_HEIGHT
private val NARROW_PREVIEW_HEIGHT = 130.dp
private val EMOTE_SLOT_SPACING = 6.dp
private val WIDE_PRESET_LAYOUT_MIN_WIDTH = 480.dp

// 与重构前平台 Dialog 的面板比例保持一致：最大宽 544dp、两侧外边距 24dp、面板内边距 18dp。
private val WARDROBE_DIALOG_MAX_WIDTH = 544.dp
private val WARDROBE_DIALOG_OUTSIDE_MARGIN = DpSize(24.dp, 12.dp)
private val WARDROBE_DIALOG_INSIDE_MARGIN = DpSize(18.dp, 18.dp)

// 内容高度不足以完整显示 226dp 顶部区、筛选行、至少一行物品和底部操作时，改用横屏三栏布局。
private val WIDE_LAYOUT_MIN_HEIGHT = 480.dp
private val COMPACT_ITEM_MIN_WIDTH = 56.dp
private val PRESET_STRIP_WIDTH = PRESET_CARD_WIDTH * 2 + PRESET_CARD_SPACING
internal fun shouldUseCompactWardrobeLayout(width: Dp, height: Dp): Boolean =
    width >= WIDE_PRESET_LAYOUT_MIN_WIDTH && height < WIDE_LAYOUT_MIN_HEIGHT

private const val ABU_ROLE = "2000"
private val ROLE_REGEX = Regex("""(?:role|emote)_(\d{4})_""", RegexOption.IGNORE_CASE)
private val ROLE_ID_REGEX = Regex("""\d{4}""")
private val RARITY_ORDER = mapOf(
    "epic" to 0,
    "rare" to 1,
    "uncommon" to 2,
    "common" to 3,
)

private enum class WardrobeSortOrder {
    ObtainedTime,
    Rarity,
}

/**
 * 换装弹窗：角色/配饰/表情三个 tab，tab 右侧可切换获得时间/稀有度排序，加 6 个服务端预设槽位。
 *
 * 选择后立即写入本机并异步推送服务端；预设槽位支持覆盖，表情最多 5 个。
 */
@Composable
internal fun WardrobeDialog(
    bag: List<BagItem>,
    presets: List<Preset>,
    loot: List<LootRecord>,
    resolver: AssetResolver,
    characterId: Long?,
    characterName: String?,
    accessoryId: Long?,
    accessoryName: String?,
    emoteIds: List<Long>,
    onApply: (Long?, String?, Long?, String?, List<Long>) -> Unit,
    onApplyPreset: (Preset) -> Unit,
    onReplacePreset: (Long, Long, Long, List<Long>) -> Unit,
    onCreatePreset: (Long, Long, List<Long>) -> Unit,
    onLoadPresets: () -> Unit,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) { onLoadPresets() }
    var tab by remember { mutableStateOf(TYPE_CHARACTER) }
    var sortOrder by rememberSaveable { mutableStateOf(WardrobeSortOrder.ObtainedTime) }
    val itemGridState = rememberLazyGridState()
    LaunchedEffect(sortOrder) { itemGridState.animateScrollToItem(0) }
    var selectedCharacter by remember(characterName, bag) {
        mutableStateOf(
            bag.firstOrNull {
                it.assetType == TYPE_CHARACTER && it.assetName.equals(
                    characterName,
                    true
                )
            }
        )
    }
    var selectedAccessory by remember(accessoryName, bag) {
        mutableStateOf(
            bag.firstOrNull {
                it.assetType == TYPE_ACCESSORY && it.assetName.equals(
                    accessoryName,
                    true
                )
            }
        )
    }
    var selectedEmotes by remember(emoteIds) { mutableStateOf(emoteIds.take(EMOTE_SLOT_COUNT)) }

    val currentRole = remember(selectedCharacter, characterName) {
        roleOf(selectedCharacter?.roleId ?: characterName)
    }
    val allowedEmotes = remember(bag, currentRole) {
        bag.filter { item ->
            item.assetType == TYPE_EMOTE && isEmoteAllowed(item, currentRole)
        }
    }
    LaunchedEffect(currentRole, allowedEmotes) {
        if (bag.isNotEmpty()) {
            selectedEmotes = selectedEmotes
                .filter { id -> allowedEmotes.any { it.assetId == id } }
                .take(EMOTE_SLOT_COUNT)
        }
    }

    // 背包接口不返回获得时间，这里取本地掉落记录中每个物品最近一次获得的时间。
    // 没有记录的物品保留在末尾，并维持背包原始顺序。
    val obtainedAt = remember(loot) {
        buildMap<Long, Long> {
            loot.forEach { record ->
                val previous = this[record.assetId]
                if (previous == null || record.createdAt > previous) {
                    this[record.assetId] = record.createdAt
                }
            }
        }
    }
    val items = remember(tab, bag, allowedEmotes, sortOrder, obtainedAt) {
        val filtered = when (tab) {
            TYPE_CHARACTER -> bag.filter { it.assetType == TYPE_CHARACTER }
            TYPE_ACCESSORY -> bag.filter { it.assetType == TYPE_ACCESSORY }
            else -> allowedEmotes
        }
        when (sortOrder) {
            WardrobeSortOrder.ObtainedTime -> filtered.sortedWith(
                compareByDescending<BagItem> { obtainedAt[it.assetId] != null }
                    .thenByDescending { obtainedAt[it.assetId] ?: 0L },
            )

            WardrobeSortOrder.Rarity -> filtered.sortedBy {
                RARITY_ORDER[it.rarity.lowercase()] ?: Int.MAX_VALUE
            }
        }
    }

    TappoDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.wardrobe_title),
        modifier = Modifier.fillMaxHeight(0.9f),
        maxWidth = WARDROBE_DIALOG_MAX_WIDTH,
        outsideMargin = WARDROBE_DIALOG_OUTSIDE_MARGIN,
        insideMargin = WARDROBE_DIALOG_INSIDE_MARGIN,
        contentModifier = Modifier.fillMaxHeight(),
    ) {
        val saveCharacterId = selectedCharacter?.assetId ?: characterId
        val saveAccessoryId = selectedAccessory?.assetId ?: accessoryId ?: 0
        val previewCharacterId = selectedCharacter?.assetId ?: characterId
        val previewCharacter = selectedCharacter?.assetName ?: characterName
        val previewAccessoryId = selectedAccessory?.assetId ?: accessoryId
        val previewAccessory = selectedAccessory?.assetName ?: accessoryName
        val applyEnabled = selectedCharacter != null ||
                selectedAccessory != null ||
                selectedEmotes.isNotEmpty()
        val applySelection = {
            onApply(
                selectedCharacter?.assetId ?: characterId,
                selectedCharacter?.assetName ?: characterName,
                selectedAccessory?.assetId ?: accessoryId,
                selectedAccessory?.assetName ?: accessoryName,
                selectedEmotes,
            )
            onDismiss()
        }
        val toggleSort = {
            sortOrder = when (sortOrder) {
                WardrobeSortOrder.ObtainedTime -> WardrobeSortOrder.Rarity
                WardrobeSortOrder.Rarity -> WardrobeSortOrder.ObtainedTime
            }
        }
        val itemClick: (BagItem) -> Unit = { item ->
            when (tab) {
                TYPE_CHARACTER -> selectedCharacter = item
                TYPE_ACCESSORY -> selectedAccessory = item
                else -> {
                    selectedEmotes = if (item.assetId in selectedEmotes) {
                        selectedEmotes - item.assetId
                    } else if (selectedEmotes.size < EMOTE_SLOT_COUNT) {
                        selectedEmotes + item.assetId
                    } else {
                        selectedEmotes
                    }
                }
            }
        }
        val presetSlot: @Composable (Int) -> Unit = { slot ->
            val preset = presets.getOrNull(slot)
            if (preset != null && preset.presetId != 0L) {
                PresetCard(
                    preset = preset,
                    slot = slot,
                    name = resolver.characterName(preset.characterName)
                        ?: preset.characterName,
                    onClick = {
                        onApplyPreset(preset)
                        onDismiss()
                    },
                    onReplace = {
                        saveCharacterId?.let { id ->
                            onReplacePreset(
                                preset.presetId,
                                id,
                                saveAccessoryId,
                                selectedEmotes,
                            )
                        }
                    },
                )
            } else {
                ServerEmptyPreset(
                    slot = slot,
                    canSave = saveCharacterId != null,
                    onReplace = {
                        saveCharacterId?.let { id ->
                            onCreatePreset(id, saveAccessoryId, selectedEmotes)
                        }
                    },
                )
            }
        }

        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val contentWidth = maxWidth
            val compactLandscape = shouldUseCompactWardrobeLayout(contentWidth, maxHeight)
            if (compactLandscape) {
                // 横屏低高度：筛选、排序与主次操作合为顶部工具栏，预览/预设/物品三栏并排。
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WardrobeTabs(
                            tab = tab,
                            onTabChange = { tab = it },
                            modifier = Modifier.weight(1f),
                        )
                        WardrobeSortButton(
                            sortOrder = sortOrder,
                            onClick = toggleSort,
                        )
                        TappoSecondaryButton(
                            text = stringResource(R.string.common_close),
                            onClick = onDismiss,
                        )
                        TappoPrimaryButton(
                            text = stringResource(R.string.common_apply),
                            onClick = applySelection,
                            enabled = applyEnabled,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            WardrobePreview(
                                characterId = previewCharacterId,
                                characterName = previewCharacter,
                                accessoryId = previewAccessoryId,
                                accessoryName = previewAccessory,
                                resolver = resolver,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            )
                            AnimatedVisibility(
                                visible = tab == TYPE_EMOTE,
                                enter = fadeIn(tween(durationMillis = 180)) +
                                        expandVertically(tween(durationMillis = 220)),
                                exit = fadeOut(tween(durationMillis = 140)) +
                                        shrinkVertically(tween(durationMillis = 180)),
                            ) {
                                Column {
                                    Spacer(Modifier.height(6.dp))
                                    EmoteSlotsSection(
                                        selectedEmotes = selectedEmotes,
                                        resolver = resolver,
                                        onRemove = { id -> selectedEmotes = selectedEmotes - id },
                                        showRule = false,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier
                                .width(PRESET_STRIP_WIDTH)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            PresetHeader(
                                Modifier
                                    .fillMaxWidth()
                                    .height(PRESET_HEADER_HEIGHT),
                            )
                            Spacer(Modifier.height(PRESET_HEADER_SPACING))
                            LazyRow(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(PRESET_CARD_SPACING),
                            ) {
                                items((0 until 6).toList(), key = { it }) { slot ->
                                    presetSlot(slot)
                                }
                            }
                        }
                        WardrobeItemsSection(
                            items = items,
                            tab = tab,
                            selectedCharacterId = selectedCharacter?.assetId,
                            selectedAccessoryId = selectedAccessory?.assetId,
                            selectedEmotes = selectedEmotes,
                            resolver = resolver,
                            gridState = itemGridState,
                            onItemClick = itemClick,
                            adaptiveColumns = true,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (contentWidth >= WIDE_PRESET_LAYOUT_MIN_WIDTH) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                Modifier
                                    .weight(1f)
                                    .height(WIDE_TOP_SECTION_HEIGHT),
                            ) {
                                WardrobePreview(
                                    characterId = previewCharacterId,
                                    characterName = previewCharacter,
                                    accessoryId = previewAccessoryId,
                                    accessoryName = previewAccessory,
                                    resolver = resolver,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                )
                                Spacer(Modifier.height(8.dp))
                                EmoteSlotsSection(
                                    selectedEmotes = selectedEmotes,
                                    resolver = resolver,
                                    onRemove = { id -> selectedEmotes = selectedEmotes - id },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Column(Modifier.width(PRESET_GRID_WIDTH)) {
                                PresetHeader(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(PRESET_HEADER_HEIGHT),
                                )
                                Spacer(Modifier.height(PRESET_HEADER_SPACING))
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(PRESET_CARD_SPACING),
                                ) {
                                    repeat(2) { row ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(
                                                PRESET_CARD_SPACING
                                            ),
                                        ) {
                                            repeat(3) { column ->
                                                presetSlot(row * 3 + column)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth()) {
                            WardrobePreview(
                                characterId = previewCharacterId,
                                characterName = previewCharacter,
                                accessoryId = previewAccessoryId,
                                accessoryName = previewAccessory,
                                resolver = resolver,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(NARROW_PREVIEW_HEIGHT),
                            )
                            AnimatedVisibility(
                                visible = tab == TYPE_EMOTE,
                                enter = fadeIn(tween(durationMillis = 180)) +
                                        expandVertically(tween(durationMillis = 220)),
                                exit = fadeOut(tween(durationMillis = 140)) +
                                        shrinkVertically(tween(durationMillis = 180)),
                            ) {
                                EmoteSlotsSection(
                                    selectedEmotes = selectedEmotes,
                                    resolver = resolver,
                                    onRemove = { id -> selectedEmotes = selectedEmotes - id },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            PresetHeader(
                                Modifier
                                    .fillMaxWidth()
                                    .height(PRESET_HEADER_HEIGHT),
                            )
                            LazyRow(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(PRESET_CARD_SPACING),
                            ) {
                                items((0 until 6).toList(), key = { it }) { slot ->
                                    presetSlot(slot)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WardrobeTabs(
                            tab = tab,
                            onTabChange = { tab = it },
                            modifier = Modifier.weight(1f),
                        )
                        WardrobeSortButton(
                            sortOrder = sortOrder,
                            onClick = toggleSort,
                        )
                    }

                    WardrobeItemsSection(
                        items = items,
                        tab = tab,
                        selectedCharacterId = selectedCharacter?.assetId,
                        selectedAccessoryId = selectedAccessory?.assetId,
                        selectedEmotes = selectedEmotes,
                        resolver = resolver,
                        gridState = itemGridState,
                        onItemClick = itemClick,
                        adaptiveColumns = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TappoSecondaryButton(
                            text = stringResource(id = R.string.common_close),
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        TappoPrimaryButton(
                            text = stringResource(R.string.common_apply),
                            onClick = applySelection,
                            modifier = Modifier.weight(1f),
                            enabled = applyEnabled,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WardrobeTabs(
    tab: String,
    onTabChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSegmentedTabRow(
        tabs = listOf(
            stringResource(R.string.wardrobe_tab_character),
            stringResource(R.string.wardrobe_tab_accessory),
            stringResource(R.string.wardrobe_tab_emote),
        ),
        selectedIndex = when (tab) {
            TYPE_CHARACTER -> 0
            TYPE_ACCESSORY -> 1
            else -> 2
        },
        onSelect = { index ->
            onTabChange(
                when (index) {
                    0 -> TYPE_CHARACTER
                    1 -> TYPE_ACCESSORY
                    else -> TYPE_EMOTE
                }
            )
        },
        backdrop = LocalTappoBackdrop.current ?: rememberTappoBackdrop(),
        modifier = modifier,
    )
}

@Composable
private fun WardrobeSortButton(
    sortOrder: WardrobeSortOrder,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier.width(64.dp),
        cornerRadius = 50.dp,
        minWidth = 0.dp,
        minHeight = 40.dp,
        insideMargin = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            disabledColor = colors.surfaceContainer,
            disabledContentColor = colors.disabledOnSurface,
        ),
    ) {
        Text(
            text = stringResource(
                if (sortOrder == WardrobeSortOrder.ObtainedTime) {
                    R.string.wardrobe_sort_time
                } else {
                    R.string.wardrobe_sort_rarity
                },
            ),
            color = colors.onSecondaryContainer,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun WardrobeItemsSection(
    items: List<BagItem>,
    tab: String,
    selectedCharacterId: Long?,
    selectedAccessoryId: Long?,
    selectedEmotes: List<Long>,
    resolver: AssetResolver,
    gridState: LazyGridState,
    onItemClick: (BagItem) -> Unit,
    adaptiveColumns: Boolean,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            TappoEmptyState(
                stringResource(
                    if (tab == TYPE_EMOTE) R.string.wardrobe_emote_empty
                    else R.string.bag_empty
                )
            )
        }
    } else {
        LazyVerticalGrid(
            columns = if (adaptiveColumns) {
                GridCells.Adaptive(COMPACT_ITEM_MIN_WIDTH)
            } else {
                GridCells.Fixed(4)
            },
            state = gridState,
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(items, key = { it.assetId }) { item ->
                val selected = when (tab) {
                    TYPE_CHARACTER -> selectedCharacterId == item.assetId
                    TYPE_ACCESSORY -> selectedAccessoryId == item.assetId
                    else -> item.assetId in selectedEmotes
                }
                WardrobeCell(
                    item = item,
                    name = resolver.bagName(item)
                        ?: stringResource(R.string.common_id_format, item.assetId),
                    imageUrl = resolver.bagImageUrl(item),
                    fallbackUrl = resolver.fallbackForBag(item),
                    selected = selected,
                    onClick = { onItemClick(item) },
                )
            }
        }
    }
}

@Composable
private fun EmoteSlotsSection(
    selectedEmotes: List<Long>,
    resolver: AssetResolver,
    onRemove: (Long) -> Unit,
    modifier: Modifier = Modifier,
    showRule: Boolean = true,
) {
    val colors = MiuixTheme.colorScheme
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                stringResource(
                    R.string.wardrobe_emote_slots,
                    selectedEmotes.size,
                    EMOTE_SLOT_COUNT
                ),
                color = colors.onSurfaceVariantSummary,
                fontSize = 10.sp,
            )
            if (showRule) {
                Text(
                    stringResource(R.string.wardrobe_emote_rule),
                    color = colors.onSurfaceVariantSummary,
                    fontSize = 10.sp,
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(EMOTE_SLOT_SPACING)) {
            repeat(EMOTE_SLOT_COUNT) { index ->
                val id = selectedEmotes.getOrNull(index)
                EmoteSlot(
                    emoteId = id,
                    resolver = resolver,
                    onClick = { if (id != null) onRemove(id) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PresetHeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.wardrobe_presets),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 11.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.wardrobe_preset_server_hint),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun WardrobePreview(
    characterId: Long?,
    characterName: String?,
    accessoryId: Long?,
    accessoryName: String?,
    resolver: AssetResolver,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = modifier
            .squircleBackground(colors.surfaceVariant, 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        CharacterStage(
            characterId = characterId,
            characterName = characterName,
            accessoryId = accessoryId,
            accessoryName = accessoryName,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp),
        )
        Text(
            stringResource(R.string.wardrobe_preview),
            color = colors.onSurfaceVariantSummary,
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
        )
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                resolver.characterName(characterName) ?: characterName.orEmpty(),
                color = colors.onSurface,
                fontSize = 10.sp,
                maxLines = 1,
            )
            Text(
                resolver.accessoryName(accessoryName)
                    ?: resolver.characterName(accessoryName)
                    ?: accessoryName.orEmpty(),
                color = colors.primary,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ServerEmptyPreset(
    slot: Int,
    canSave: Boolean,
    onReplace: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        Modifier
            .width(PRESET_CARD_WIDTH)
            .height(PRESET_CARD_HEIGHT)
            .squircleBackground(colors.surfaceVariant, 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("—", color = colors.onSurfaceVariantSummary, fontSize = 14.sp)
        Text(
            stringResource(R.string.wardrobe_preset_empty, slot + 1),
            color = colors.onSurfaceVariantSummary,
            fontSize = 8.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.wardrobe_preset_replace),
            color = if (canSave) colors.onPrimary else colors.onSurfaceVariantSummary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .squircleSurface(
                    if (canSave) colors.primary else colors.surfaceContainerHigh,
                    8.dp,
                )
                .clickable(enabled = canSave, onClick = onReplace)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun PresetCard(
    preset: Preset,
    slot: Int,
    name: String,
    onClick: () -> Unit,
    onReplace: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = Modifier
            .width(PRESET_CARD_WIDTH)
            .height(PRESET_CARD_HEIGHT),
        insideMargin = PaddingValues(4.dp),
        colors = CardDefaults.defaultColors(
            color = colors.surfaceVariant,
            contentColor = colors.onSurfaceContainer,
        ),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CharacterStage(
                    characterId = preset.characterAssetId,
                    characterName = preset.characterName,
                    accessoryId = preset.accessoryAssetId.takeIf { it > 0 },
                    accessoryName = preset.accessoryName,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp),
                    widthFraction = 0.95f,
                    heightFraction = 0.95f,
                    blinkOverride = false,
                )
                Text(
                    text = name,
                    color = colors.onSurfaceContainer,
                    fontSize = 8.sp,
                    maxLines = 1,
                )
            }
            Text(
                text = "${slot + 1}",
                color = colors.primary,
                fontSize = 8.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 2.dp),
            )
            Text(
                text = stringResource(R.string.wardrobe_preset_replace),
                color = colors.onPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .squircleSurface(colors.primary, 8.dp)
                    .clickable(onClick = onReplace)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            )
            if (preset.emoteIds.isNotEmpty()) {
                Text(
                    text = "×${preset.emoteIds.size}",
                    color = colors.onSurfaceVariantSummary,
                    fontSize = 7.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun EmoteSlot(
    emoteId: Long?,
    resolver: AssetResolver,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (emoteId != null) colors.primaryContainer else colors.surfaceVariant,
        animationSpec = tween(durationMillis = 180),
        label = "emoteSlotColor",
    )
    Box(
        modifier
            .aspectRatio(1f)
            .squircleSurface(containerColor, 10.dp)
            .clickable(enabled = emoteId != null, onClick = onClick)
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = emoteId,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                (
                        fadeIn(tween(durationMillis = 180)) +
                                scaleIn(tween(durationMillis = 180), initialScale = 0.72f)
                        ) togetherWith (
                        fadeOut(tween(durationMillis = 140)) +
                                scaleOut(tween(durationMillis = 140), targetScale = 0.72f)
                        )
            },
            contentAlignment = Alignment.Center,
            label = "emoteSlotContent",
        ) { id ->
            if (id == null) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                    contentDescription = null,
                    tint = colors.onSurfaceVariantSummary,
                    modifier = Modifier.scale(0.5f),
                )
            } else {
                RemoteImage(
                    url = resolver.rewardImageUrl(id, null),
                    modifier = Modifier
                        .fillMaxSize()
                        .squircleClip(7.dp),
                    shape = RectangleShape,
                    showPlaceholder = false,
                    showBackground = false,
                )
            }
        }
    }
}

@Composable
private fun WardrobeCell(
    item: BagItem,
    name: String,
    imageUrl: String?,
    fallbackUrl: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(4.dp),
        colors = CardDefaults.defaultColors(
            color = if (selected) colors.primaryContainer else rarityCardBase(),
            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceContainer,
        ),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .squircleClip(8.dp)
                    .background(rarityBackground(item.rarity)),
            ) {
                RemoteImage(
                    url = imageUrl,
                    fallbackUrl = fallbackUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    showPlaceholder = false,
                    showBackground = false,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = name,
                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceContainer,
                fontSize = 9.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

private fun roleOf(raw: String?): String? {
    val value = raw.orEmpty()
    if (ROLE_ID_REGEX.matches(value)) return value
    return ROLE_REGEX.find(value)?.groupValues?.getOrNull(1)
}

private fun isEmoteAllowed(item: BagItem, currentRole: String?): Boolean {
    val role = roleOf(item.roleId) ?: roleOf(item.assetName)
    // Abu 的表情资源通常命名为 emote_angry.png，没有 role 数字。
    if (role == null) return item.assetName.startsWith("emote_", ignoreCase = true)
    return role == currentRole || role == ABU_ROLE
}
