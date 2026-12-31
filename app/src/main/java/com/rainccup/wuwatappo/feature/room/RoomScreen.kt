package com.rainccup.wuwatappo.feature.room

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.TappoEmptyState
import com.rainccup.wuwatappo.core.designsystem.component.TappoMessageEffect
import com.rainccup.wuwatappo.core.designsystem.component.TappoPage
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoTopBarIconButton
import com.rainccup.wuwatappo.core.designsystem.component.rememberTappoBackdrop
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageContentPadding
import com.rainccup.wuwatappo.core.designsystem.component.tappoPageScroll
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.model.RoomMember
import com.rainccup.wuwatappo.core.model.RoomState
import com.rainccup.wuwatappo.core.system.isClickAccessibilityEnabled
import com.rainccup.wuwatappo.core.system.needsNotificationPermission
import com.rainccup.wuwatappo.feature.home.CharacterStage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Remove1
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration.Companion.milliseconds

private fun roomCodeInput(): InputTransformation = InputTransformation {
    if (length > 16) revertAllChanges()
}

/**
 * 房间页：创建/随机/房间号加入、公开房开关、成员列表与点击广播提示。
 *
 * 入房前后分别使用 LazyColumn 与 LazyVerticalGrid；标题、复制操作和连接状态由玻璃顶栏承担，
 * 设置行直接复用 Miuix Preference，不再缩放字体密度。
 */
@Composable
fun RoomScreen(viewModel: RoomViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val codeState = rememberTextFieldState()
    val coroutineScope = rememberCoroutineScope()
    val codeBringIntoView = remember { BringIntoViewRequester() }
    val room = state.room
    val me = state.me
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val backdrop = rememberTappoBackdrop()
    var accessibilityActive by remember { mutableStateOf(isClickAccessibilityEnabled(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityActive = isClickAccessibilityEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        if (Settings.canDrawOverlays(context)) {
            viewModel.setRoomOverlayEnabled(true)
        }
    }
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (Settings.canDrawOverlays(context)) {
            if (needsNotificationPermission(context)) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.setRoomOverlayEnabled(true)
            }
        } else {
            Toast.makeText(
                context,
                R.string.settings_overlay_permission_denied,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val inRoom = room.roomNo.isNotBlank()
    TappoPage(
        title = if (inRoom) {
            stringResource(R.string.room_number, room.roomNo)
        } else {
            stringResource(R.string.room_title)
        },
        subtitle = if (inRoom) {
            stringResource(
                R.string.room_members_count,
                room.memberCount,
                stringResource(if (state.online) R.string.settings_connected else R.string.settings_disconnected),
            )
        } else {
            stringResource(R.string.room_subtitle)
        },
        backdrop = backdrop,
        actions = {
            if (inRoom) {
                TappoTopBarIconButton(
                    onClick = {
                        coroutineScope.launch {
                            clipboard.setClipEntry(
                                ClipData.newPlainText(room.roomNo, room.roomNo).toClipEntry(),
                            )
                        }
                    },
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Copy),
                    contentDescription = stringResource(R.string.room_copy_code),
                )
                Spacer(modifier = Modifier.width(4.dp))
                TappoTopBarIconButton(
                    onClick = viewModel::leaveRoom,
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Remove1),
                    contentDescription = stringResource(R.string.room_leave),
                )
            }
        },
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            if (!inRoom) {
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
                    if (!me?.roomNo.isNullOrBlank()) {
                        item(key = "staleRoom") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                insideMargin = PaddingValues(16.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.room_stale, me.roomNo),
                                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                                    style = MiuixTheme.textStyles.body2,
                                )
                                Text(
                                    text = stringResource(R.string.room_stale_hint),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    style = MiuixTheme.textStyles.footnote1,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                                )
                                TappoSecondaryButton(
                                    text = stringResource(R.string.room_leave_named, me.roomNo),
                                    onClick = viewModel::leaveRoom,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    item(key = "createRoom") {
                        RoomActionCard(
                            title = stringResource(R.string.room_create_title),
                            description = stringResource(R.string.room_create_desc),
                        ) {
                            TappoPrimaryButton(
                                text = stringResource(R.string.room_create_action),
                                onClick = viewModel::createRoom,
                                modifier = Modifier.fillMaxWidth(),
                                loading = room.busy,
                            )
                        }
                    }
                    item(key = "randomRoom") {
                        RoomActionCard(
                            title = stringResource(R.string.room_random_title),
                            description = stringResource(R.string.room_random_desc),
                        ) {
                            TappoPrimaryButton(
                                text = stringResource(R.string.room_random_action),
                                onClick = viewModel::randomJoin,
                                modifier = Modifier.fillMaxWidth(),
                                loading = room.busy,
                            )
                        }
                    }
                    item(key = "joinRoom") {
                        RoomActionCard(title = stringResource(R.string.room_join_title)) {
                            TextField(
                                state = codeState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(codeBringIntoView)
                                    .onFocusChanged { focus ->
                                        if (focus.isFocused) {
                                            coroutineScope.launch {
                                                delay(120.milliseconds)
                                                codeBringIntoView.bringIntoView()
                                            }
                                        }
                                    },
                                label = stringResource(R.string.room_code_hint),
                                useLabelAsPlaceholder = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                inputTransformation = remember { roomCodeInput() },
                                lineLimits = TextFieldLineLimits.SingleLine,
                            )
                            TappoPrimaryButton(
                                text = stringResource(R.string.room_join_action),
                                onClick = { viewModel.joinRoom(codeState.text.toString().trim()) },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = codeState.text.isNotBlank(),
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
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
                        key = "roomControls",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
//                            RoomControlsCard(
//                                online = state.online,
//                                onReconnect = viewModel::reconnect,
//                                onLeave = viewModel::leaveRoom,
//                            )
                            RoomSettingsCard(
                                room = room,
                                phantomThief = state.phantomThief,
                                roomOverlayEnabled = state.roomOverlayEnabled,
                                roomOverlayEditing = state.roomOverlayEditing,
                                roomOverlayOnlineOnly = state.roomOverlayOnlineOnly,
                                roomOverlayShowNicknames = state.roomOverlayShowNicknames,
                                accessibilityActive = accessibilityActive,
                                onSetRoomPublic = viewModel::setRoomPublic,
                                onSetPhantomThief = viewModel::setPhantomThief,
                                onEditOverlay = { viewModel.setRoomOverlayEditing(!state.roomOverlayEditing) },
                                onSetRoomOverlayOnlineOnly = viewModel::setRoomOverlayOnlineOnly,
                                onSetRoomOverlayShowNicknames = viewModel::setRoomOverlayShowNicknames,
                                onOpenAccessibility = {
                                    if (!accessibilityActive) {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }
                                },
                                onRoomOverlayChange = { checked ->
                                    when {
                                        !checked -> viewModel.setRoomOverlayEnabled(false)
                                        !Settings.canDrawOverlays(context) -> overlayPermissionLauncher.launch(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                "package:${context.packageName}".toUri(),
                                            ),
                                        )
                                        needsNotificationPermission(context) ->
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        else -> viewModel.setRoomOverlayEnabled(true)
                                    }
                                },
                            )
                            Text(
                                text = stringResource(R.string.room_members_title),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                style = MiuixTheme.textStyles.body2,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (room.members.isEmpty()) {
                        item(
                            key = "roomMembersEmpty",
                            span = { GridItemSpan(maxLineSpan) },
                        ) { TappoEmptyState(stringResource(R.string.room_waiting_members)) }
                    } else {
                        items(room.members, key = { it.userId }) { member ->
                            MemberCard(
                                member = member,
                                tapPulse = state.tapPulses[member.userId] ?: 0,
                                roomOverlayEnabled = state.roomOverlayEnabled,
                                overlayVisible = member.userId !in state.roomOverlayHiddenUsers,
                                onOverlayVisibleChange = { visible ->
                                    viewModel.setRoomOverlayUserVisible(member.userId, visible)
                                },
                            )
                        }
                    }
                    item(
                        key = "roomSessionNote",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Text(
                            text = stringResource(R.string.room_note),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = MiuixTheme.textStyles.footnote1,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            TappoMessageEffect(
                message = state.message,
                onConsumed = viewModel::clearMessage,
            )
        }
    }
}

@Composable
private fun RoomActionCard(
    title: String,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = title,
                color = MiuixTheme.colorScheme.onSurfaceContainer,
                style = MiuixTheme.textStyles.title3,
            )
            description?.let {
                Text(
                    text = description,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            }
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun RoomSettingsCard(
    room: RoomState,
    phantomThief: Boolean,
    roomOverlayEnabled: Boolean,
    roomOverlayEditing: Boolean,
    roomOverlayOnlineOnly: Boolean,
    roomOverlayShowNicknames: Boolean,
    accessibilityActive: Boolean,
    onSetRoomPublic: (Boolean) -> Unit,
    onSetPhantomThief: (Boolean) -> Unit,
    onEditOverlay: () -> Unit,
    onSetRoomOverlayOnlineOnly: (Boolean) -> Unit,
    onSetRoomOverlayShowNicknames: (Boolean) -> Unit,
    onOpenAccessibility: () -> Unit,
    onRoomOverlayChange: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        if (room.isOwner) {
            SwitchPreference(
                title = stringResource(R.string.room_public_title),
                summary = stringResource(R.string.room_public_desc),
                checked = room.isPublic,
                onCheckedChange = onSetRoomPublic,
                enabled = !room.publicBusy,
            )
        }
        SwitchPreference(
            title = stringResource(R.string.room_phantom_title),
            summary = stringResource(R.string.room_phantom_desc),
            checked = phantomThief,
            onCheckedChange = onSetPhantomThief,
        )
        SwitchPreference(
            title = stringResource(R.string.room_overlay_title),
            summary = stringResource(R.string.room_overlay_desc),
            checked = roomOverlayEnabled,
            onCheckedChange = onRoomOverlayChange,
        )
        if (roomOverlayEnabled) {
            ArrowPreference(
                title = stringResource(
                    if (roomOverlayEditing) R.string.room_overlay_edit_exit else R.string.room_overlay_edit,
                ),
                onClick = onEditOverlay,
            )
            SwitchPreference(
                title = stringResource(R.string.room_overlay_online_only),
                checked = roomOverlayOnlineOnly,
                onCheckedChange = onSetRoomOverlayOnlineOnly,
            )
            SwitchPreference(
                title = stringResource(R.string.room_overlay_show_nicknames),
                checked = roomOverlayShowNicknames,
                onCheckedChange = onSetRoomOverlayShowNicknames,
            )
            SwitchPreference(
                title = stringResource(R.string.room_overlay_accessibility_title),
                summary = stringResource(R.string.room_overlay_accessibility_desc),
                checked = accessibilityActive,
                onCheckedChange = { open ->
                    if (open && !accessibilityActive) onOpenAccessibility()
                },
            )
        }
    }
}

@Composable
private fun MemberCard(
    member: RoomMember,
    tapPulse: Int,
    roomOverlayEnabled: Boolean,
    overlayVisible: Boolean,
    onOverlayVisibleChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val statusText = stringResource(if (member.online) R.string.room_online else R.string.room_offline)
    val displayName = member.nickname.ifBlank { stringResource(R.string.room_player) }
    val overlayToggleDescription = stringResource(
        if (overlayVisible) {
            R.string.room_overlay_member_hide
        } else {
            R.string.room_overlay_member_show
        },
        displayName,
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .squircleClip(10.dp)
                .background(colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (member.characterAssetId > 0) {
                CharacterStage(
                    modifier = Modifier.fillMaxSize(),
                    characterId = member.characterAssetId,
                    characterName = null,
                    accessoryId = member.accessoryAssetId.takeIf { it > 0 },
                    accessoryName = null,
                    widthFraction = 0.95f,
                    heightFraction = 0.95f,
                    tapPulse = tapPulse,
                )
            } else {
                Text(
                    text = member.nickname.take(1),
                    color = colors.primary,
                    style = MiuixTheme.textStyles.title1,
                )
            }
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(9.dp)
                    .squircleBackground(if (member.online) successColor() else colors.outline, 50.dp)
                    .semantics { contentDescription = statusText },
            )
            if (roomOverlayEnabled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(28.dp)
                        .squircleSurface(
                            if (overlayVisible) {
                                colors.primary.copy(alpha = 0.16f)
                            } else {
                                colors.surfaceContainerHigh
                            },
                            50.dp,
                        )
                        .clickable(
                            role = Role.Button,
                            onClick = { onOverlayVisibleChange(!overlayVisible) },
                        )
                        .semantics { contentDescription = overlayToggleDescription },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(
                            if (overlayVisible) MiuixIcons.Symbol.Show else MiuixIcons.Symbol.Hide
                        ),
                        contentDescription = null,
                        tint = if (overlayVisible) colors.primary else colors.onSurfaceVariantSummary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (member.isOwner) {
                Text(
                    text = stringResource(R.string.room_owner),
                    color = colors.onPrimary,
                    style = MiuixTheme.textStyles.footnote2,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .squircleBackground(colors.primary, 50.dp)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
            Text(
                text = displayName,
                color = colors.onSurfaceContainer,
                style = MiuixTheme.textStyles.footnote1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
