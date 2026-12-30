package com.rainccup.wuwatappo.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.data.LootHistoryRepository
import com.rainccup.wuwatappo.core.data.SessionRepository
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoMessageEffect
import com.rainccup.wuwatappo.core.designsystem.component.TappoNewItemTag
import com.rainccup.wuwatappo.core.designsystem.component.TappoPage
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoStatBlock
import com.rainccup.wuwatappo.core.designsystem.component.TappoTopBarIconButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoValueTag
import com.rainccup.wuwatappo.core.designsystem.component.rememberTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageContentPadding
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageScroll
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import com.rainccup.wuwatappo.core.designsystem.theme.rarityColor
import com.rainccup.wuwatappo.core.designsystem.theme.rarityLabelRes
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.model.ChestResult
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首页：角色台、点击按钮、宝箱倒计时、在线状态与换装入口。
 *
 * 页面采用 Miuix Scaffold + 可折叠玻璃顶栏 + LazyColumn；点击动画由 ClickCounter 的
 * tapEvents 驱动，避免把高频点击写入 Compose 状态。
 */
@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = koinInject<AssetResolver>()
    val lootHistory = koinInject<LootHistoryRepository>()
    val sessionRepository = koinInject<SessionRepository>()
    val loot by lootHistory.records.collectAsStateWithLifecycle(initialValue = emptyList())
    val me = state.me
    val session by sessionRepository.session.collectAsStateWithLifecycle()
    val sleeping by sessionRepository.deviceSleeping.collectAsStateWithLifecycle()
    val activating by sessionRepository.deviceActivating.collectAsStateWithLifecycle()
    var particles by remember { mutableStateOf<List<Long>>(emptyList()) }
    var nextParticleId by remember { mutableLongStateOf(0L) }
    var tapPulse by remember { mutableIntStateOf(0) }
    var wardrobeVisible by remember { mutableStateOf(false) }
    val backdrop = rememberTappoBackdrop()

    LaunchedEffect(viewModel) {
        viewModel.tapEvents.collect {
            nextParticleId += 1
            particles = particles + nextParticleId
            tapPulse += 1
        }
    }

    val characterId = remember(state) { state.appearance?.characterId ?: me?.characterId }
    val characterName = state.appearance?.characterName ?: me?.characterName
    val accessoryId = state.appearance?.accessoryId ?: me?.accessoryId
    val accessoryName = state.appearance?.accessoryName ?: me?.accessoryName
    val avatarUrl = session?.player?.headPhoto
    val nickname = me?.nickname?.takeIf { it.isNotBlank() }
        ?: session?.player?.playerName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.home_player_loading)
    val levelLine = stringResource(
        R.string.home_level,
        session?.player?.level ?: 0,
        me?.playerId ?: session?.player?.playerId?.toString().orEmpty(),
    )

    TappoPage(
        title = stringResource(R.string.nav_home),
        backdrop = backdrop,
        actions = {
            TappoTopBarIconButton(
                onClick = viewModel::refresh,
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                contentDescription = stringResource(R.string.common_refresh),
                enabled = !state.busy,
                loading = state.busy,
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().tappoPageScroll(),
                overscrollEffect = null,
                contentPadding = tappoPageContentPadding(
                    innerPadding = innerPadding,
                    horizontal = 12.dp,
                    top = 12.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "profile") {
                    ProfileCard(
                        avatarUrl = avatarUrl,
                        nickname = nickname,
                        levelLine = levelLine,
                        online = state.online,
                        characterId = characterId,
                        characterName = characterName,
                        accessoryId = accessoryId,
                        accessoryName = accessoryName,
                        tapPulse = tapPulse,
                        sleeping = sleeping,
                        activating = activating,
                        onActivate = viewModel::activateDevice,
                        onSwitchAppearance = {
                            viewModel.loadPresets()
                            wardrobeVisible = true
                        },
                        leftUnlockAt = me?.leftChest ?: 0,
                        rightUnlockAt = me?.rightChest ?: 0,
                        autoClaim = state.autoClaim,
                        onOpenLeft = { viewModel.openChest("left") },
                        onOpenRight = { viewModel.openChest("right") },
                        onAutoClaimChange = viewModel::toggleAutoClaim,
                    )
                }
                item(key = "tap") {
                    ClickCard(
                        clicks = formatNumber(state.availableClicks),
                        totalClicks = formatNumber(state.clicks),
                        consumedClicks = formatNumber(state.consume),
                        sleeping = sleeping,
                        onTap = viewModel::tap,
                    ) {
                        particles.forEach { id ->
                            key(id) {
                                FloatingParticle(seed = id, onFinished = { particles = particles - id })
                            }
                        }
                    }
                }
            }

            TappoMessageEffect(
                message = state.message,
                onConsumed = viewModel::clearMessage,
            )

            if (wardrobeVisible) {
                WardrobeDialog(
                    bag = state.bag,
                    presets = state.presets,
                    loot = loot,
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
    }
}

@Composable
private fun ProfileCard(
    avatarUrl: String?,
    nickname: String,
    levelLine: String,
    online: Boolean,
    characterId: Long?,
    characterName: String?,
    accessoryId: Long?,
    accessoryName: String?,
    tapPulse: Int,
    sleeping: Boolean,
    activating: Boolean,
    leftUnlockAt: Long,
    rightUnlockAt: Long,
    autoClaim: Boolean,
    onActivate: () -> Unit,
    onSwitchAppearance: () -> Unit,
    onOpenLeft: () -> Unit,
    onOpenRight: () -> Unit,
    onAutoClaimChange: (Boolean) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AvatarImage(
                    url = avatarUrl,
                    nickname = nickname,
                    modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = nickname,
                        color = colors.onSurfaceContainer,
                        style = MiuixTheme.textStyles.title3,
                        maxLines = 1,
                    )
                    Text(
                        text = levelLine,
                        color = colors.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote1,
                        maxLines = 1,
                    )
                }
                Box(
                    Modifier
                        .size(7.dp)
                        .squircleBackground(
                            color = if (online) successColor() else colors.outline,
                            cornerRadius = 50.dp,
                        ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(if (online) R.string.home_sync_online else R.string.home_offline),
                    color = colors.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                AppearanceOverlay(
                    characterId = characterId,
                    characterName = characterName,
                    accessoryId = accessoryId,
                    accessoryName = accessoryName,
                    tapPulse = tapPulse,
                    sleeping = sleeping,
                    modifier = Modifier.fillMaxSize(),
                )
                if (sleeping) {
                    TappoPrimaryButton(
                        text = stringResource(R.string.device_activate),
                        onClick = onActivate,
                        loading = activating,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    )
                } else {
                    TappoSecondaryButton(
                        text = stringResource(R.string.home_switch_appearance),
                        onClick = onSwitchAppearance,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    )
                }
            }
            BasicComponent(
                title = stringResource(R.string.home_chests),
                endActions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CooldownBubble(unlockAt = leftUnlockAt, onClick = onOpenLeft)
                        CooldownBubble(unlockAt = rightUnlockAt, onClick = onOpenRight)
                    }
                },
            )
            SwitchPreference(
                title = stringResource(R.string.home_auto_claim),
                checked = autoClaim,
                onCheckedChange = onAutoClaimChange,
            )
        }
    }
}

@Composable
private fun ClickCard(
    clicks: String,
    totalClicks: String,
    consumedClicks: String,
    sleeping: Boolean,
    onTap: () -> Unit,
    particles: @Composable () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.home_available_clicks),
                color = colors.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
            Text(
                text = clicks,
                color = colors.onSurfaceContainer,
                style = MiuixTheme.textStyles.title1,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TapButton(onTap = onTap, enabled = !sleeping)
                particles()
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TappoStatBlock(
                    label = stringResource(R.string.home_total_clicks),
                    value = totalClicks,
                    modifier = Modifier.weight(1f),
                    accent = colors.onSurfaceContainer,
                )
                StatDivider()
                TappoStatBlock(
                    label = stringResource(R.string.home_consumed_clicks),
                    value = consumedClicks,
                    modifier = Modifier.weight(1f),
                    accent = colors.onSurfaceVariantSummary,
                )
                StatDivider()
                TappoStatBlock(
                    label = stringResource(R.string.home_chest_cost),
                    value = "1000",
                    modifier = Modifier.weight(0.85f),
                    accent = colors.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun TapButton(modifier: Modifier = Modifier, onTap: () -> Unit, enabled: Boolean = true) {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val colors = MiuixTheme.colorScheme
    Button(
        enabled = enabled,
        onClick = {
            onTap()
            scope.launch {
                scale.snapTo(0.97f)
                scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        colors = ButtonDefaults.buttonColorsPrimary(
            color = colors.primary,
            contentColor = colors.onPrimary,
            disabledColor = colors.disabledPrimaryButton,
            disabledContentColor = colors.disabledOnPrimaryButton,
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.home_tap),
                color = colors.onPrimary,
                style = MiuixTheme.textStyles.title3,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.home_tap_english),
                color = colors.onPrimary.copy(alpha = 0.7f),
                style = MiuixTheme.textStyles.footnote2,
            )
        }
    }
}

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(28.dp)
            .squircleBackground(
                color = MiuixTheme.colorScheme.outline.copy(alpha = 0.7f),
                cornerRadius = 50.dp,
            ),
    )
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
    TappoDialog(onDismissRequest = onDismiss) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp),
        ) { page ->
            RewardPage(reward = rewards[page], resolver = resolver)
        }
        if (rewards.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                        }
                    },
                    enabled = pagerState.currentPage > 0,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                        contentDescription = stringResource(R.string.common_previous),
                        tint = if (pagerState.currentPage > 0) {
                            colors.primary
                        } else {
                            colors.disabledOnSurface
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rewards.indices.forEach { index ->
                        val selected = index == pagerState.currentPage
                        Box(
                            Modifier
                                .size(width = if (selected) 16.dp else 6.dp, height = 6.dp)
                                .squircleBackground(
                                    color = if (selected) colors.primary else colors.outline,
                                    cornerRadius = 50.dp,
                                ),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    },
                    enabled = pagerState.currentPage < rewards.lastIndex,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                        contentDescription = stringResource(R.string.common_next),
                        tint = if (pagerState.currentPage < rewards.lastIndex) {
                            colors.primary
                        } else {
                            colors.disabledOnSurface
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        TappoPrimaryButton(
            text = stringResource(R.string.reward_accept),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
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
        },
    )
    val name = resolver.rewardName(reward.assetType, reward.assetName)
        ?: stringResource(R.string.common_id_format, reward.assetId)
    val imageUrl = resolver.rewardImageUrl(reward.assetId, reward.assetName)
    val fallbackUrl = resolver.fallbackForName(reward.assetName)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            color = colors.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.footnote1,
        )
        Spacer(Modifier.height(10.dp))
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .height(212.dp),
            insideMargin = PaddingValues(0.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(rarityBackground(reward.rarity)),
            ) {
                RemoteImage(
                    url = imageUrl,
                    fallbackUrl = fallbackUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    showPlaceholder = imageUrl != null,
                    showBackground = false,
                    fallbackText = name,
                )
                if (reward.isNew) {
                    TappoNewItemTag(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = name,
            color = colors.onSurface,
            style = MiuixTheme.textStyles.title3,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        TappoValueTag(
            text = stringResource(rarityLabelRes(reward.rarity)),
            color = rarityColor(reward.rarity),
        )
    }
}
