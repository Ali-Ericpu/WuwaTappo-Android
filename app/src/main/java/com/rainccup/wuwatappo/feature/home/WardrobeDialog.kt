package com.rainccup.wuwatappo.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.designsystem.component.Chip
import com.rainccup.wuwatappo.core.designsystem.component.EmptyHint
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.Preset

@Composable
internal fun WardrobeDialog(
    bag: List<BagItem>,
    presets: List<Preset>,
    resolver: AssetResolver,
    characterId: Long?,
    characterName: String?,
    accessoryId: Long?,
    accessoryName: String?,
    onApply: (Long?, String?, Long?, String?) -> Unit,
    onApplyPreset: (Preset) -> Unit,
    onReset: () -> Unit,
    onLoadPresets: () -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableStateOf(TYPE_CHARACTER) }
    var selectedCharacter by remember(characterName, bag) {
        mutableStateOf(bag.firstOrNull { it.assetType == TYPE_CHARACTER && it.assetName.equals(characterName, true) })
    }
    var selectedAccessory by remember(accessoryName, bag) {
        mutableStateOf(bag.firstOrNull { it.assetType == TYPE_ACCESSORY && it.assetName.equals(accessoryName, true) })
    }

    LaunchedEffect(Unit) { onLoadPresets() }

    val items = bag.filter { it.assetType == tab }
    val colors = MaterialTheme.colorScheme

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surface)
                .padding(18.dp),
        ) {
            Text(
                stringResource(R.string.wardrobe_title),
                color = colors.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                stringResource(R.string.wardrobe_subtitle),
                color = colors.onSurfaceVariant,
                fontSize = 10.sp,
            )

            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.wardrobe_presets),
                color = colors.onSurfaceVariant,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(6.dp))
            if (presets.isEmpty()) {
                Text(
                    stringResource(R.string.settings_presets_loading),
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp,
                )
            } else {
                LazyRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(presets, key = { it.presetId }) { preset ->
                        PresetCard(
                            preset = preset,
                            name = resolver.presetName(preset)
                                ?: stringResource(R.string.common_id_format, preset.presetId),
                            imageUrl = resolver.presetImageUrl(preset),
                            fallbackUrl = resolver.fallbackForName(preset.characterName),
                            onClick = {
                                onApplyPreset(preset)
                                onDismiss()
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(stringResource(R.string.wardrobe_tab_character), tab == TYPE_CHARACTER) { tab = TYPE_CHARACTER }
                Chip(stringResource(R.string.wardrobe_tab_accessory), tab == TYPE_ACCESSORY) { tab = TYPE_ACCESSORY }
            }
            Spacer(Modifier.height(8.dp))

            val previewCharacterId = selectedCharacter?.assetId ?: characterId
            val previewCharacter = selectedCharacter?.assetName ?: characterName
            val previewAccessoryId = selectedAccessory?.assetId ?: accessoryId
            val previewAccessory = selectedAccessory?.assetName ?: accessoryName
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                CharacterStage(
                    characterId = previewCharacterId,
                    characterName = previewCharacter,
                    accessoryId = previewAccessoryId,
                    accessoryName = previewAccessory,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                )
                Text(
                    stringResource(R.string.wardrobe_preview),
                    color = colors.onSurfaceVariant,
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
                        resolver.characterName(previewCharacter) ?: previewCharacter.orEmpty(),
                        color = colors.onSurface,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                    Text(
                        resolver.accessoryName(previewAccessory)
                            ?: resolver.characterName(previewAccessory)
                            ?: previewAccessory.orEmpty(),
                        color = colors.primary,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (items.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    EmptyHint(stringResource(R.string.bag_empty))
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
                        WardrobeCell(
                            item = item,
                            name = resolver.bagName(item)
                                ?: stringResource(R.string.common_id_format, item.assetId),
                            imageUrl = resolver.bagImageUrl(item),
                            fallbackUrl = resolver.fallbackForBag(item),
                            selected = if (tab == TYPE_CHARACTER) {
                                selectedCharacter?.assetId == item.assetId
                            } else {
                                selectedAccessory?.assetId == item.assetId
                            },
                            onClick = {
                                if (tab == TYPE_CHARACTER) selectedCharacter = item else selectedAccessory = item
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldButton(
                    text = stringResource(R.string.common_apply),
                    onClick = {
                        val character = selectedCharacter
                        val accessory = selectedAccessory
                        onApply(character?.assetId, character?.assetName, accessory?.assetId, accessory?.assetName)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = selectedCharacter != null || selectedAccessory != null,
                )
                GhostButton(
                    stringResource(R.string.wardrobe_reset),
                    onClick = {
                        onReset()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(50.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            GhostButton(stringResource(R.string.common_close), onDismiss, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PresetCard(
    preset: Preset,
    name: String,
    imageUrl: String?,
    fallbackUrl: String?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(92.dp)
            .height(108.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outline.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RemoteImage(
            url = imageUrl,
            fallbackUrl = fallbackUrl,
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            shape = RoundedCornerShape(8.dp),
            showPlaceholder = false,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            name,
            color = colors.onSurfaceVariant,
            fontSize = 9.sp,
            maxLines = 1,
        )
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
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceVariant)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) colors.primary else colors.outline,
                RoundedCornerShape(10.dp),
            )
            .clickable { onClick() }
            .padding(3.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            RemoteImage(
                url = imageUrl,
                fallbackUrl = fallbackUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(8.dp),
                showPlaceholder = false,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            name,
            color = colors.onSurfaceVariant,
            fontSize = 8.sp,
            maxLines = 1,
        )
    }
}

private const val TYPE_CHARACTER = "character_skin"
private const val TYPE_ACCESSORY = "accessory"
