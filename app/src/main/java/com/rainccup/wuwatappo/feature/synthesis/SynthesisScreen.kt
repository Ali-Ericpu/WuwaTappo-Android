package com.rainccup.wuwatappo.feature.synthesis

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.designsystem.component.Chip
import com.rainccup.wuwatappo.core.designsystem.component.EmptyHint
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.NewItemTag
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityCardBase
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.model.BagItem
import com.rainccup.wuwatappo.core.model.SynthesisRules
import com.rainccup.wuwatappo.feature.collection.CollectionViewModel
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 合成页：升阶/同阶两种模式，每件物品至少保留 1 个。
 *
 * 选择状态保存在页面内（assetId 列表），规则由 [SynthesisRules] 保证；提交后由
 * CollectionViewModel 调接口并刷新背包。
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

    LaunchedEffect(Unit) { viewModel.loadBag() }

    val items = remember(state.bag, type, rarity) {
        state.bag.filter { it.assetType == type && it.rarity.lowercase() == rarity }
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
    LaunchedEffect(type, rarity, sameLevel) {
        selected = emptyList()
        hint = null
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
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.common_close),
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.size(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.synthesis_title),
                        color = MiuixTheme.colorScheme.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(
                            if (sameLevel) R.string.synthesis_same_subtitle else R.string.synthesis_subtitle
                        ),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                }
            }

            TabRowWithContour(
                tabs = listOf(
                    stringResource(R.string.synthesis_mode_upgrade),
                    stringResource(R.string.synthesis_mode_same),
                ),
                colors = TabRowDefaults.tabRowColors(
                    backgroundColor = MiuixTheme.colorScheme.background,
                    selectedContentColor = MiuixTheme.colorScheme.surface,
                    selectedBackgroundColor = MiuixTheme.colorScheme.primary
                ),
                selectedTabIndex = if (sameLevel) 1 else 0,
                onTabSelected = { sameLevel = it == 1 },
                modifier = Modifier.padding(horizontal = 16.dp),
                minWidth = 120.dp,
                maxWidth = 200.dp,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Chip(stringResource(R.string.bag_filter_character), type == TYPE_CHARACTER) { type = TYPE_CHARACTER }
                Chip(stringResource(R.string.bag_filter_accessory), type == TYPE_ACCESSORY) { type = TYPE_ACCESSORY }
                Chip(stringResource(R.string.bag_filter_emote), type == TYPE_EMOTE) { type = TYPE_EMOTE }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("common", "uncommon", "rare", "epic").forEach { value ->
                    Chip(
                        stringResource(
                            when (value) {
                                "uncommon" -> R.string.rarity_uncommon
                                "rare" -> R.string.rarity_rare
                                "epic" -> R.string.rarity_epic
                                else -> R.string.rarity_common
                            }
                        ),
                        rarity == value,
                    ) { rarity = value }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.synthesis_available, available, items.size),
                        color = if (available >= need) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        } else {
                            MiuixTheme.colorScheme.error
                        },
                        fontSize = 11.sp,
                    )
                    Text(
                        stringResource(R.string.synthesis_hint),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 9.sp,
                    )
                }
                GhostButton(
                    stringResource(R.string.synthesis_auto_add),
                    onClick = autoFill,
                    modifier = Modifier.height(36.dp),
                    enabled = available > 0,
                )
            }

            hint?.let { resId ->
                Text(
                    stringResource(resId, *hintArgs.toTypedArray()),
                    color = MiuixTheme.colorScheme.error,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
            }

            Spacer(Modifier.height(8.dp))

            if (items.isEmpty()) {
                EmptyHint(stringResource(R.string.bag_empty))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(100.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { it.assetId }) { item ->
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
                                        hintArgs = listOf(resolver.bagName(item).orEmpty(), SynthesisRules.extra(item))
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

            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.synthesis_selected, selected.size, need),
                    color = if (selected.size == need) {
                        successColor()
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                if (selected.isNotEmpty()) {
                    GhostButton(
                        stringResource(R.string.synthesis_undo),
                        onClick = { selected = selected.dropLast(1) },
                        modifier = Modifier.height(44.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                }
                GoldButton(
                    text = stringResource(R.string.synthesis_action),
                    onClick = { viewModel.synthesize(selected, sameLevel) },
                    enabled = selected.size == need,
                    loading = state.synthesisBusy,
                    modifier = Modifier.height(44.dp),
                )
            }
        }

        ToastMessage(
            message = state.message,
            onConsumed = viewModel::clearMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
        )
    }

    state.synthesisResult?.let { result ->
        WuwaDialog(onDismissRequest = viewModel::dismissSynthesisResult) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.synthesis_success_title),
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            rarityBackground(result.rarity)
                        ),
                ) {
                    RemoteImage(
                        url = resolver.rewardImageUrl(result.assetId, result.assetName),
                        fallbackUrl = resolver.fallbackForName(result.assetName),
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(16.dp),
                        showBackground = false,
                        fallbackText = resolver.rewardName(result.assetType, result.assetName),
                    )
                    if (result.isNew) {
                        NewItemTag(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    resolver.rewardName(result.assetType, result.assetName)
                        ?: stringResource(R.string.common_id_format, result.assetId),
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(14.dp))
                GoldButton(
                    stringResource(R.string.common_close),
                    viewModel::dismissSynthesisResult,
                    Modifier.fillMaxWidth(),
                )
            }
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
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(rarityCardBase())
            .border(
                if (picked > 0) 2.dp else 1.dp,
                if (picked > 0) colors.primary else colors.outline.copy(alpha = if (enabled) 0.45f else 0.2f),
                RoundedCornerShape(12.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(4.dp),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(rarityBackground(item.rarity)),
                contentAlignment = Alignment.Center,
            ) {
                RemoteImage(
                    url = imageUrl,
                    fallbackUrl = fallbackUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(8.dp),
                    showPlaceholder = false,
                    showBackground = false,
                    fallbackText = label,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 3.dp, start = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    color = colors.onSurface,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "×${item.quantity}",
                    color = colors.onSurfaceVariantSummary,
                    fontSize = 8.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
        if (picked > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "×$picked",
                    color = colors.onPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private const val TYPE_CHARACTER = "character_skin"
private const val TYPE_ACCESSORY = "accessory"
private const val TYPE_EMOTE = "emote"