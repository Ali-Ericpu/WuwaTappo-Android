package com.rainccup.wuwatappo.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import com.rainccup.wuwatappo.core.designsystem.theme.successColor
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.asText
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 兑换码输入与结果弹窗；请求由 SettingsViewModel 负责。 */
@Composable
fun RedeemDialog(
    state: TextFieldState,
    busy: Boolean,
    success: Boolean,
    result: UiMessage?,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    WuwaDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        modifier = Modifier.heightIn(max = 520.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.redeem_title),
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.redeem_hint),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(12.dp))
            TextField(
                state = state,
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.redeem_placeholder),
                useLabelAsPlaceholder = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                lineLimits = TextFieldLineLimits.SingleLine,
                cornerRadius = 12.dp,
            )
            if (result != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    result.asText(),
                    color = if (success) successColor() else MiuixTheme.colorScheme.error,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GhostButton(
                    text = stringResource(R.string.common_cancel),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    enabled = !busy,
                    onClick = onDismiss,
                )
                GoldButton(
                    text = stringResource(R.string.redeem_submit),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    enabled = state.text.isNotBlank() && !busy,
                    loading = busy,
                    onClick = onSubmit,
                )
            }
        }
    }
}