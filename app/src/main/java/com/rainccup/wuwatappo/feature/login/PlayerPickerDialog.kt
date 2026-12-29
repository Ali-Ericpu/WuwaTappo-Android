package com.rainccup.wuwatappo.feature.login

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.model.Player
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun PlayerPickerDialog(
    players: List<Player>,
    onPick: (Player) -> Unit,
    onDismiss: () -> Unit,
) {
    TappoDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.login_players_title),
        summary = stringResource(R.string.login_players_subtitle),
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            insideMargin = PaddingValues(0.dp),
        ) {
            players.forEach { player ->
                BasicComponent(
                    title = player.playerName,
                    summary = stringResource(R.string.login_player_format, player.level, player.playerId),
                    endActions = {
                        Text(
                            text = stringResource(R.string.login_player_pick),
                            color = MiuixTheme.colorScheme.primary,
                            style = MiuixTheme.textStyles.body2,
                        )
                    },
                    onClick = { onPick(player) },
                )
            }
        }
        TappoSecondaryButton(
            text = stringResource(R.string.common_cancel),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
