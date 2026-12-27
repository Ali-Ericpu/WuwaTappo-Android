package com.rainccup.wuwatappo.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.designsystem.component.Chip
import com.rainccup.wuwatappo.core.designsystem.component.EmptyHint
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityCardBase
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.Preset
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
private const val ABU_ROLE = "2000"
private val ROLE_REGEX = Regex("""(?:role|emote)_(\d{4})_""", RegexOption.IGNORE_CASE)
private val ROLE_ID_REGEX = Regex("""\d{4}""")

/**
 * 换装弹窗：角色/配饰/表情三个 tab，加 6 个服务端预设槽位。
 *
 * 选择后立即写入本机并异步推送服务端；预设槽位支持覆盖，表情最多 5 个。
 */
@Composable
internal fun WardrobeDialog(
    bag: List<BagItem>,
    presets: List<Preset>,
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
    onReset: () -> Unit,
    onLoadPresets: () -> Unit,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) { onLoadPresets() }
    var tab by remember { mutableStateOf(TYPE_CHARACTER) }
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

    val colors = MiuixTheme.colorScheme
    val items = remember(tab, bag, allowedEmotes) {
        when (tab) {
            TYPE_CHARACTER -> bag.filter { it.assetType == TYPE_CHARACTER }
            TYPE_ACCESSORY -> bag.filter { it.assetType == TYPE_ACCESSORY }
            else -> allowedEmotes
        }
    }

    WuwaDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.92f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.wardrobe_title),
                        color = colors.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        stringResource(R.string.wardrobe_subtitle),
                        color = colors.onSurfaceVariantSummary,
                        fontSize = 10.sp,
                    )
                }
                val resetLabel = stringResource(R.string.wardrobe_reset)
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceVariant)
                        .clickable {
                            onReset()
                            onDismiss()
                        }
                        .semantics { contentDescription = resetLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    RefreshIcon(Modifier.size(15.dp), colors.primary)
                }
            }

            val saveCharacterId = selectedCharacter?.assetId ?: characterId
            val saveAccessoryId = selectedAccessory?.assetId ?: accessoryId ?: 0
            val previewCharacterId = selectedCharacter?.assetId ?: characterId
            val previewCharacter = selectedCharacter?.assetName ?: characterName
            val previewAccessoryId = selectedAccessory?.assetId ?: accessoryId
            val previewAccessory = selectedAccessory?.assetName ?: accessoryName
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

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= WIDE_PRESET_LAYOUT_MIN_WIDTH) {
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
                                .height(NARROW_PREVIEW_HEIGHT),
                        )
                        if (tab == TYPE_EMOTE) {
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
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.wardrobe_tab_character), tab == TYPE_CHARACTER) {
                    tab = TYPE_CHARACTER
                }
                Chip(stringResource(R.string.wardrobe_tab_accessory), tab == TYPE_ACCESSORY) {
                    tab = TYPE_ACCESSORY
                }
                Chip(stringResource(R.string.wardrobe_tab_emote), tab == TYPE_EMOTE) {
                    tab = TYPE_EMOTE
                }
            }
            Spacer(Modifier.height(8.dp))

            if (items.isEmpty()) {
                Box(Modifier
                    .fillMaxWidth()
                    .weight(1f), contentAlignment = Alignment.Center) {
                    EmptyHint(
                        stringResource(
                            if (tab == TYPE_EMOTE) R.string.wardrobe_emote_empty
                            else R.string.bag_empty
                        )
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(items, key = { it.assetId }) { item ->
                        val selected = when (tab) {
                            TYPE_CHARACTER -> selectedCharacter?.assetId == item.assetId
                            TYPE_ACCESSORY -> selectedAccessory?.assetId == item.assetId
                            else -> item.assetId in selectedEmotes
                        }
                        WardrobeCell(
                            item = item,
                            name = resolver.bagName(item)
                                ?: stringResource(R.string.common_id_format, item.assetId),
                            imageUrl = resolver.bagImageUrl(item),
                            fallbackUrl = resolver.fallbackForBag(item),
                            selected = selected,
                            onClick = {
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
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GoldButton(
                    text = stringResource(R.string.common_apply),
                    onClick = {
                        onApply(
                            selectedCharacter?.assetId ?: characterId,
                            selectedCharacter?.assetName ?: characterName,
                            selectedAccessory?.assetId ?: accessoryId,
                            selectedAccessory?.assetName ?: accessoryName,
                            selectedEmotes,
                        )
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = selectedCharacter != null ||
                            selectedAccessory != null ||
                            selectedEmotes.isNotEmpty(),
                )
                GhostButton(
                    text = stringResource(id = R.string.common_close),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(50.dp)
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
            Text(
                stringResource(R.string.wardrobe_emote_rule),
                color = colors.onSurfaceVariantSummary,
                fontSize = 10.sp,
            )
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
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceVariant),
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
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline, RoundedCornerShape(10.dp)),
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
            color = if (canSave) colors.primary else colors.onSurfaceVariantSummary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(colors.primary.copy(alpha = if (canSave) 0.16f else 0f))
                .clickable(enabled = canSave, onClick = onReplace)
                .padding(horizontal = 6.dp, vertical = 3.dp),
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
    Box(
        modifier = Modifier
            .width(PRESET_CARD_WIDTH)
            .height(PRESET_CARD_HEIGHT)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.primary.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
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
                name,
                color = colors.onSurfaceVariantSummary,
                fontSize = 8.sp,
                maxLines = 1,
            )
        }
        Text(
            "${slot + 1}",
            color = colors.primary,
            fontSize = 8.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 2.dp),
        )
        Text(
            stringResource(R.string.wardrobe_preset_replace),
            color = colors.primary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.primary.copy(alpha = 0.16f))
                .clickable(onClick = onReplace)
                .padding(horizontal = 5.dp, vertical = 3.dp),
        )
        if (preset.emoteIds.isNotEmpty()) {
            Text(
                "×${preset.emoteIds.size}",
                color = colors.onSurfaceVariantSummary,
                fontSize = 7.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 2.dp),
            )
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
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceVariant)
            .border(
                if (emoteId != null) 2.dp else 1.dp,
                if (emoteId != null) colors.primary else colors.outline,
                RoundedCornerShape(10.dp),
            )
            .clickable(enabled = emoteId != null, onClick = onClick)
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (emoteId == null) {
            Text("+", color = colors.onSurfaceVariantSummary, fontSize = 18.sp)
        } else {
            RemoteImage(
                url = resolver.rewardImageUrl(emoteId, null),
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(7.dp),
                showPlaceholder = false,
            )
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
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(rarityCardBase())
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) colors.primary else colors.outline.copy(alpha = 0.45f),
                RoundedCornerShape(10.dp),
            )
            .clickable { onClick() }
            .padding(3.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(rarityBackground(item.rarity)),
        ) {
            RemoteImage(
                url = imageUrl,
                fallbackUrl = fallbackUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(8.dp),
                showPlaceholder = false,
                showBackground = false,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            name,
            color = colors.onSurfaceVariantSummary,
            fontSize = 8.sp,
            maxLines = 1,
        )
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