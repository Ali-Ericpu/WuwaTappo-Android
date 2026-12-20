package com.rainccup.wuwatappo.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.NewItemTag
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.StatBlock
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.designsystem.component.ValueTag
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.model.ChestResult
import org.koin.compose.koinInject
import kotlinx.coroutines.launch

/**
 * 首页：角色台、点击按钮、宝箱倒计时、在线状态与换装入口。
 *
 * 页面只消费 [HomeViewModel] 的 UiState；点击动画由 ClickCounter 的 tapEvents 驱动，
 * 避免把高频点击写入 Compose 状态。
 */
@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = koinInject<AssetResolver>()
    val sessionRepository = koinInject<SessionRepository>()
    val me = state.me
    val session by sessionRepository.session.collectAsStateWithLifecycle()
    var particles by remember { mutableStateOf<List<Long>>(emptyList()) }
    var nextParticleId by remember { mutableLongStateOf(0L) }
    var tapPulse by remember { mutableIntStateOf(0) }
    var wardrobeVisible by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.tapEvents.collect {
            nextParticleId += 1
            particles = particles + nextParticleId
            tapPulse += 1
        }
    }

    val characterId = state.appearance?.characterId ?: me?.characterId
    val characterName = state.appearance?.characterName ?: me?.characterName
    val accessoryId = state.appearance?.accessoryId ?: me?.accessoryId
    val accessoryName = state.appearance?.accessoryName ?: me?.accessoryName

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 104.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AvatarImage(
                    url = session?.player?.headPhoto,
                    nickname = me?.nickname.orEmpty(),
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        me?.nickname ?: stringResource(R.string.home_player_loading),
                        color = MiuixTheme.colorScheme.onBackground,
                        style = MiuixTheme.textStyles.title2,
                    )
                    Text(
                        stringResource(
                            R.string.home_level,
                            session?.player?.level ?: 0,
                            me?.playerId ?: session?.player?.playerId?.toString().orEmpty(),
                        ),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 10.sp,
                    )
                }
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.online) {
                                successColor()
                            } else {
                                MiuixTheme.colorScheme.outline
                            }
                        )
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    stringResource(if (state.online) R.string.home_sync_online else R.string.home_offline),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 10.sp,
                )
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(352.dp)
                    .padding(horizontal = 8.dp),
            ) {
                AppearanceOverlay(
                    characterId = characterId,
                    characterName = characterName,
                    accessoryId = accessoryId,
                    accessoryName = accessoryName,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 6.dp),
                    tapPulse = tapPulse,
                )
                Text(
                    stringResource(R.string.home_switch_appearance),
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.9f))
                        .border(
                            1.dp,
                            MiuixTheme.colorScheme.primary.copy(alpha = 0.5f),
                            RoundedCornerShape(50)
                        )
                        .clickable {
                            viewModel.loadPresets()
                            wardrobeVisible = true
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.home_chests),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.width(10.dp))
                CooldownBubble(
                    unlockAt = me?.leftChest ?: 0,
                    onClick = { viewModel.openChest("left") },
                )
                Spacer(Modifier.width(8.dp))
                CooldownBubble(
                    unlockAt = me?.rightChest ?: 0,
                    onClick = { viewModel.openChest("right") },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.home_auto_claim),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 10.sp,
                )
                Spacer(Modifier.width(2.dp))
                Switch(
                    checked = state.autoClaim,
                    onCheckedChange = viewModel::toggleAutoClaim,
                    modifier = Modifier.scale(0.7f),
                    colors = SwitchDefaults.switchColors(
                        checkedThumbColor = MiuixTheme.colorScheme.onPrimary,
                        checkedTrackColor = MiuixTheme.colorScheme.primary,
                        uncheckedThumbColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        uncheckedTrackColor = MiuixTheme.colorScheme.secondaryContainerVariant,
                    ),
                )
            }

            CountBanner(
                clicks = formatNumber(state.availableClicks),
                refreshing = state.busy,
                onRefresh = viewModel::refresh,
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                TapButton(
                    modifier = Modifier.offset { IntOffset(0, (-6).dp.roundToPx()) },
                    onTap = viewModel::tap,
                )
                particles.forEach { id ->
                    key(id) {
                        FloatingParticle(seed = id, onFinished = { particles = particles - id })
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                StatBlock(
                    label = stringResource(R.string.home_total_clicks),
                    value = formatNumber(state.clicks),
                    modifier = Modifier.weight(1f),
                    accent = MiuixTheme.colorScheme.onBackground,
                )
                Box(
                    Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(MiuixTheme.colorScheme.outline)
                )
                StatBlock(
                    label = stringResource(R.string.home_consumed_clicks),
                    value = formatNumber(state.consume),
                    modifier = Modifier.weight(1f),
                    accent = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Box(
                    Modifier
                        .width(1.dp)
                        .height(24.dp)
                        .background(MiuixTheme.colorScheme.outline)
                )
                StatBlock(
                    label = stringResource(R.string.home_chest_cost),
                    value = "1000",
                    modifier = Modifier.weight(0.8f),
                    accent = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        ToastMessage(
            message = state.message,
            onConsumed = viewModel::clearMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 110.dp),
        )
    }

    if (wardrobeVisible) {
        WardrobeDialog(
            bag = state.bag,
            presets = state.presets,
            resolver = resolver,
            characterId = characterId,
            characterName = characterName,
            accessoryId = accessoryId,
            accessoryName = accessoryName,
            emoteIds = state.appearance?.emoteIds.orEmpty(),
            onApply = { cid, cname, aid, aname, emoteIds ->
                viewModel.applyAppearance(cid, cname, aid, aname, emoteIds)
            },
            onApplyPreset = viewModel::applyPreset,
            onReplacePreset = { presetId, cid, aid, emoteIds ->
                viewModel.replacePreset(presetId, cid, aid, emoteIds)
            },
            onCreatePreset = { cid, aid, emoteIds ->
                viewModel.createPreset(cid, aid, emoteIds)
            },
            onReset = viewModel::resetAppearance,
            onLoadPresets = viewModel::loadPresets,
            onDismiss = { wardrobeVisible = false },
        )
    }

    val queuedRewards = state.backgroundRewards
    val rewardsToShow = queuedRewards.ifEmpty { listOfNotNull(state.reward) }
    if (rewardsToShow.isNotEmpty()) {
        RewardDialog(
            rewards = rewardsToShow,
            resolver = resolver,
            onDismiss = if (queuedRewards.isNotEmpty()) {
                viewModel::dismissBackgroundRewards
            } else {
                viewModel::dismissReward
            },
        )
    }
}

@Composable
private fun TapButton(modifier: Modifier = Modifier, onTap: () -> Unit) {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(104.dp)
            .scale(scale.value)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(
                        MiuixTheme.colorScheme.primary.copy(alpha = 0.95f),
                        MiuixTheme.colorScheme.primary,
                    )
                )
            )
            .border(3.dp, MiuixTheme.colorScheme.primaryContainer, CircleShape)
            .clickable(interactionSource = interaction, indication = null) {
                onTap()
                scope.launch {
                    scale.snapTo(0.93f)
                    scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.home_tap),
                color = MiuixTheme.colorScheme.onPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.home_tap_english),
                color = MiuixTheme.colorScheme.onPrimary.copy(alpha = 0.6f),
                fontSize = 10.sp,
                letterSpacing = 3.sp,
            )
        }
    }
}

@Composable
private fun RewardDialog(
    rewards: List<ChestResult>,
    resolver: AssetResolver,
    onDismiss: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val pagerState = rememberPagerState(pageCount = { rewards.size })
    val scope = rememberCoroutineScope()
    WuwaDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
            ) { page ->
                RewardPage(reward = rewards[page], resolver = resolver)
            }
            if (rewards.size > 1) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "‹",
                        color = if (pagerState.currentPage > 0) {
                            colors.primary
                        } else {
                            colors.onSurfaceVariantSummary.copy(alpha = 0.3f)
                        },
                        fontSize = 26.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = pagerState.currentPage > 0) {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rewards.indices.forEach { index ->
                            Box(
                                Modifier
                                    .size(if (index == pagerState.currentPage) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (index == pagerState.currentPage) {
                                            colors.primary
                                        } else {
                                            colors.outline.copy(alpha = 0.4f)
                                        }
                                    )
                            )
                        }
                    }
                    Text(
                        "›",
                        color = if (pagerState.currentPage < rewards.lastIndex) {
                            colors.primary
                        } else {
                            colors.onSurfaceVariantSummary.copy(alpha = 0.3f)
                        },
                        fontSize = 26.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = pagerState.currentPage < rewards.lastIndex) {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            GoldButton(
                text = stringResource(R.string.reward_accept),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RewardPage(
    reward: ChestResult,
    resolver: AssetResolver,
) {
    val colors = MiuixTheme.colorScheme
    val title = stringResource(
        when (reward.assetType) {
            "character_skin" -> R.string.reward_character
            "accessory" -> R.string.reward_accessory
            "emote" -> R.string.reward_emote
            else -> R.string.reward_default
        }
    )
    val name = resolver.rewardName(reward.assetType, reward.assetName)
        ?: stringResource(R.string.common_id_format, reward.assetId)
    val imageUrl = resolver.rewardImageUrl(reward.assetId, reward.assetName)
    val fallbackUrl = resolver.fallbackForName(reward.assetName)
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            color = colors.onSurfaceVariantSummary,
            fontSize = 12.sp,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(rarityBackground(reward.rarity)),
        ) {
            RemoteImage(
                url = imageUrl,
                fallbackUrl = fallbackUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(16.dp),
                showPlaceholder = imageUrl != null,
                showBackground = false,
                fallbackText = name,
            )
            if (reward.isNew) {
                NewItemTag(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(name, color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        ValueTag(
            text = stringResource(
                com.rainccup.wuwatappo.core.designsystem.theme.rarityLabelRes(reward.rarity)
            ),
            color = com.rainccup.wuwatappo.core.designsystem.theme.rarityColor(reward.rarity),
        )
    }
}