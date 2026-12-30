package com.rainccup.wuwatappo.feature.login

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.AppViewModel
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialogActions
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 旧版本升级到 1.0.7 后的一次性兼容性提示。 */
@Composable
fun UpdateCompatibilityHost(appViewModel: AppViewModel) {
    val visible by appViewModel.updateCompatibilityVisible.collectAsStateWithLifecycle()
    val sleeping by appViewModel.deviceSleeping.collectAsStateWithLifecycle()
    val session by appViewModel.session.collectAsStateWithLifecycle()
    if (!visible || sleeping || session == null) return
    TappoDialog(
        onDismissRequest = appViewModel::dismissUpdateCompatibility,
        title = stringResource(R.string.update_compat_title),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(R.string.update_compat_message),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2,
        )
        TappoDialogActions {
            TappoSecondaryButton(
                text = stringResource(R.string.update_compat_later),
                modifier = Modifier.weight(1f),
                onClick = appViewModel::dismissUpdateCompatibility,
            )
            TappoPrimaryButton(
                text = stringResource(R.string.update_compat_relogin),
                modifier = Modifier.weight(1f),
                onClick = appViewModel::reloginForUpdateCompatibility,
            )
        }
    }
}
