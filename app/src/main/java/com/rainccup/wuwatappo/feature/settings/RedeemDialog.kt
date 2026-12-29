package com.rainccup.wuwatappo.feature.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialogActions
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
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
    TappoDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = stringResource(R.string.redeem_title),
        summary = stringResource(R.string.redeem_hint),
        modifier = Modifier.heightIn(max = 520.dp),
    ) {
        TextField(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(R.string.redeem_placeholder),
            useLabelAsPlaceholder = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            lineLimits = TextFieldLineLimits.SingleLine,
        )
        if (result != null) {
            Text(
                text = result.asText(),
                color = if (success) successColor() else MiuixTheme.colorScheme.error,
                style = MiuixTheme.textStyles.body2,
            )
        }
        TappoDialogActions(modifier = Modifier.padding(top = 4.dp)) {
            TappoSecondaryButton(
                text = stringResource(R.string.common_cancel),
                modifier = Modifier.weight(1f),
                enabled = !busy,
                onClick = onDismiss,
            )
            TappoPrimaryButton(
                text = stringResource(R.string.redeem_submit),
                modifier = Modifier.weight(1f),
                enabled = state.text.isNotBlank() && !busy,
                loading = busy,
                onClick = onSubmit,
            )
        }
    }
}
