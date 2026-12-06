package com.rainccup.wuwatappo.feature.room

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.designsystem.component.SurfaceCard
import com.rainccup.wuwatappo.core.designsystem.component.ToastMessage
import com.rainccup.wuwatappo.core.model.RoomMember
import com.rainccup.wuwatappo.core.data.AssetResolver
import com.rainccup.wuwatappo.core.data.TappoRepository
import org.koin.compose.koinInject
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import kotlinx.coroutines.launch

@Composable
fun RoomScreen(viewModel: RoomViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resolver = koinInject<AssetResolver>()
    val bag by koinInject<TappoRepository>().bag.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    var code by rememberSaveable { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val room = state.room
    val me = state.me

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(
                stringResource(R.string.room_title),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.room_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(16.dp))

            if (room.roomNo.isBlank() && !me?.roomNo.isNullOrBlank()) {
                SurfaceCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            stringResource(R.string.room_stale, me?.roomNo.orEmpty()),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.room_stale_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        GhostButton(
                            stringResource(R.string.room_leave_named, me.roomNo.orEmpty()),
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
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.trim().take(16) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text(
                                stringResource(R.string.room_code_hint),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    GoldButton(
                        text = stringResource(R.string.room_join_action),
                        onClick = { viewModel.joinRoom(code) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = code.isNotBlank(),
                    )
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.room_number, room.roomNo),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            stringResource(
                                R.string.room_members_count,
                                room.memberCount,
                                stringResource(
                                    if (state.online) R.string.settings_connected else R.string.settings_disconnected
                                ),
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                        )
                    }
                    GhostButton(
                        stringResource(R.string.room_copy_code),
                        onClick = {
                            coroutineScope.launch {
                                clipboard.setClipEntry(
                                    ClipData.newPlainText(room.roomNo, room.roomNo).toClipEntry()
                                )
                            }
                        },
                        modifier = Modifier.height(36.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    GhostButton(
                        stringResource(R.string.room_leave),
                        onClick = viewModel::leaveRoom,
                        modifier = Modifier.height(36.dp),
                    )
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.room_members_title),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                )
                Spacer(Modifier.height(8.dp))
                if (room.members.isEmpty()) {
                    Text(
                        stringResource(R.string.room_waiting_members),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    room.members.chunked(3).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            row.forEach { member ->
                                MemberCard(
                                    member = member,
                                    imageUrl = resolver.rewardImageUrl(
                                        member.characterAssetId,
                                        bag
                                            .firstOrNull { it.assetId == member.characterAssetId }
                                            ?.assetName,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }

                Spacer(Modifier.height(18.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                        .clickable { viewModel.tap() },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.room_tap_title),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.room_tap_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                        )
                        if (room.lastTapBy.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.room_tap_other, room.lastTapBy),
                                color = MaterialTheme.colorScheme.tertiary,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.room_note),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                )
            }
            Spacer(Modifier.height(20.dp))
        }

        ToastMessage(
            message = state.message,
            onConsumed = viewModel::clearMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
        )
    }
}

@Composable
private fun ActionCard(title: String, description: String, content: @Composable () -> Unit) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(2.dp))
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun MemberCard(member: RoomMember, imageUrl: String?, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (imageUrl != null) {
                RemoteImage(
                    url = imageUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = CircleShape,
                )
            } else {
                Text(
                    member.nickname.take(1),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 20.sp,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            member.nickname.ifBlank { stringResource(R.string.room_player) },
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            maxLines = 1,
        )
        Text(
            stringResource(R.string.room_player_id, member.userId),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp,
        )
    }
}
