package com.rainccup.wuwatappo.feature.room

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.SurfaceCard
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.model.RoomMember
import com.rainccup.wuwatappo.core.system.isClickAccessibilityEnabled
import com.rainccup.wuwatappo.core.system.needsNotificationPermission
import com.rainccup.wuwatappo.feature.home.CharacterStage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration.Companion.milliseconds

private fun roomCodeInput(): InputTransformation = InputTransformation {
    if (length > 16) revertAllChanges()
}

/**
 * 房间页：创建/随机/房间号加入、公开房开关、成员列表与点击广播提示。
 *
 * Socket 的成员/房主/公开状态通过 RoomViewModel 汇总；页面本身不直接发帧。
 */
@Composable
fun RoomScreen(viewModel: RoomViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val codeState = rememberTextFieldState()
    val coroutineScope = rememberCoroutineScope()
    val codeBringIntoView = remember { BringIntoViewRequester() }
    val scrollState = rememberScrollState()
    val room = state.room
    val me = state.me
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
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

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .statusBarsPadding()
                .then(
                    if (room.roomNo.isBlank()) {
                        Modifier.verticalScroll(scrollState)
                    } else {
                        Modifier
                    }
                )
                .padding(start = 20.dp, end = 20.dp, top = 16.dp),
        ) {
            if (room.roomNo.isBlank()) {
                Text(
                    stringResource(R.string.room_title),
                    color = MiuixTheme.colorScheme.onBackground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(16.dp))
            }
            if (room.roomNo.isBlank() && !me?.roomNo.isNullOrBlank()) {
                SurfaceCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.room_stale, me.roomNo),
                            color = MiuixTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.room_stale_hint),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 10.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        GhostButton(
                            stringResource(R.string.room_leave_named, me.roomNo),
                            onClick = viewModel::leaveRoom,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (room.roomNo.isBlank()) {
                ActionCard(
                    title = stringResource(R.string.room_create_title),
                    description = stringResource(R.string.room_create_desc),
                ) {
                    GoldButton(
                        text = stringResource(R.string.room_create_action),
                        onClick = viewModel::createRoom,
                        modifier = Modifier.fillMaxWidth(),
                        loading = room.busy,
                    )
                }
                Spacer(Modifier.height(12.dp))
                ActionCard(
                    title = stringResource(R.string.room_random_title),
                    description = stringResource(R.string.room_random_desc),
                ) {
                    GoldButton(
                        text = stringResource(R.string.room_random_action),
                        onClick = viewModel::randomJoin,
                        modifier = Modifier.fillMaxWidth(),
                        loading = room.busy,
                    )
                }
                Spacer(Modifier.height(12.dp))
                ActionCard(
                    title = stringResource(R.string.room_join_title),
                    description = stringResource(R.string.room_note),
                ) {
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
                        cornerRadius = 14.dp,
                    )
                    Spacer(Modifier.height(8.dp))
                    GoldButton(
                        text = stringResource(R.string.room_join_action),
                        onClick = { viewModel.joinRoom(codeState.text.toString().trim()) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = codeState.text.isNotBlank(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Text(
                                stringResource(R.string.room_number, room.roomNo),
                                color = MiuixTheme.colorScheme.onBackground,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_copy),
                                contentDescription = stringResource(R.string.room_copy_code),
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        coroutineScope.launch {
                                            clipboard.setClipEntry(
                                                ClipData.newPlainText(room.roomNo, room.roomNo)
                                                    .toClipEntry()
                                            )
                                        }
                                    }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(
                                    R.string.room_members_count,
                                    room.memberCount,
                                    stringResource(
                                        if (state.online) R.string.settings_connected else R.string.settings_disconnected
                                    ),
                                ),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 10.sp,
                            )
                            Spacer(Modifier.width(6.dp))
                            if (!state.online) {
                                Text(
                                    stringResource(R.string.room_reconnect),
                                    color = MiuixTheme.colorScheme.primary,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MiuixTheme.colorScheme.primaryContainer)
                                        .clickable(onClick = viewModel::reconnect)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    GhostButton(
                        stringResource(R.string.room_leave),
                        onClick = viewModel::leaveRoom,
                        modifier = Modifier.height(36.dp),
                    )
                }

                Spacer(Modifier.height(12.dp))
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density * 0.7f, density.fontScale),
                ) {
                    SurfaceCard {
                        if (room.isOwner) {
                            SwitchPreference(
                                title = stringResource(R.string.room_public_title),
                                summary = stringResource(R.string.room_public_desc),
                                checked = room.isPublic,
                                onCheckedChange = viewModel::setRoomPublic,
                                enabled = !room.publicBusy
                            )
                        }
                        SwitchPreference(
                            title = stringResource(R.string.room_phantom_title),
                            summary = stringResource(R.string.room_phantom_desc),
                            checked = state.phantomThief,
                            onCheckedChange = viewModel::setPhantomThief
                        )
                        SwitchPreference(
                            title = stringResource(R.string.room_overlay_title),
                            summary = stringResource(R.string.room_overlay_desc),
                            checked = state.roomOverlayEnabled,
                            onCheckedChange = { checked ->
                                when {
                                    !checked -> viewModel.setRoomOverlayEnabled(false)
                                    !Settings.canDrawOverlays(context) -> overlayPermissionLauncher.launch(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            "package:${context.packageName}".toUri(),
                                        )
                                    )
                                    needsNotificationPermission(context) ->
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    else -> viewModel.setRoomOverlayEnabled(true)
                                }
                            }
                        )
                        if (state.roomOverlayEnabled) {
                            ArrowPreference(
                                title = stringResource(R.string.room_overlay_edit),
                                onClick = { viewModel.setRoomOverlayEditing(!state.roomOverlayEditing) }
                            )
                            SwitchPreference(
                                title = stringResource(R.string.room_overlay_online_only),
                                checked = state.roomOverlayOnlineOnly,
                                onCheckedChange = viewModel::setRoomOverlayOnlineOnly
                            )
                            SwitchPreference(
                                title = stringResource(R.string.room_overlay_show_nicknames),
                                checked = state.roomOverlayShowNicknames,
                                onCheckedChange = viewModel::setRoomOverlayShowNicknames
                            )
                            SwitchPreference(
                                title = stringResource(R.string.room_overlay_accessibility_title),
                                summary = stringResource(R.string.room_overlay_accessibility_desc),
                                checked = accessibilityActive,
                                onCheckedChange = { open ->
                                    if (open && !accessibilityActive) {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.room_note),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(8.dp))
                if (room.members.isEmpty()) {
                    Text(
                        stringResource(R.string.room_waiting_members),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(100.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 120.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(room.members, key = { it.userId }) { member ->
                            MemberCard(
                                member = member,
                                tapPulse = state.tapPulses[member.userId] ?: 0,
                            )
                        }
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
}

@Composable
private fun ActionCard(title: String, description: String, content: @Composable () -> Unit) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title,
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 10.sp
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun MemberCard(member: RoomMember, tapPulse: Int, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val statusText =
        stringResource(if (member.online) R.string.room_online else R.string.room_offline)
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.outline, RoundedCornerShape(14.dp)),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(10.dp))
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
                        member.nickname.take(1),
                        color = colors.primary,
                        fontSize = 24.sp,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                member.nickname.ifBlank { stringResource(R.string.room_player) },
                color = colors.onSurface,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }

        // 在线状态：绿色=在线，灰色=离线
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(7.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(if (member.online) successColor() else colors.outline)
                .border(1.dp, colors.surface, CircleShape)
                .semantics { contentDescription = statusText },
        )

        if (member.isOwner) {
            Text(
                stringResource(R.string.room_owner),
                color = colors.onPrimary,
                fontSize = 8.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.primary)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}
