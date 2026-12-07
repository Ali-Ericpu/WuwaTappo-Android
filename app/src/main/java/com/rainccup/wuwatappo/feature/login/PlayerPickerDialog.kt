package com.rainccup.wuwatappo.feature.login

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import com.rainccup.wuwatappo.core.model.Player
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun PlayerPickerDialog(
    players: List<Player>,
    onPick: (Player) -> Unit,
    onDismiss: () -> Unit,
) {
    WuwaDialog(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.login_players_title),
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 16.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.login_players_subtitle),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(12.dp))
        players.forEach { player ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MiuixTheme.colorScheme.surfaceVariant)
                    .clickable { onPick(player) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        player.playerName,
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                    )
                    Text(
                        stringResource(R.string.login_player_format, player.level, player.playerId),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp,
                    )
                }
                Text(
                    stringResource(R.string.login_player_pick),
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(4.dp))
        GhostButton(stringResource(R.string.common_cancel), onDismiss, Modifier.fillMaxWidth())
    }
}
