package com.rainccup.wuwatappo.feature.login

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rainccup.wuwatappo.AppViewModel
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialogActions
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoTextButton
import com.rainccup.wuwatappo.core.ui.asText
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 业务码 12002：设备休眠时在任意页面提示激活（可稍后到设置页处理）。 */
@Composable
fun DeviceSleepingHost(appViewModel: AppViewModel) {
    val sleeping by appViewModel.deviceSleeping.collectAsStateWithLifecycle()
    val activating by appViewModel.deviceActivating.collectAsStateWithLifecycle()
    val error by appViewModel.activationError.collectAsStateWithLifecycle()
    if (!sleeping) return
    // 状态恢复或重新休眠时重新提示，不跨会话记住「稍后」。
    var dismissed by rememberSaveable(sleeping) { mutableStateOf(false) }
    if (dismissed) return
    TappoDialog(
        onDismissRequest = {
            if (!activating) {
                appViewModel.clearActivationError()
                dismissed = true
            }
        },
        title = stringResource(R.string.device_sleeping_title),
        summary = stringResource(R.string.device_sleeping_summary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        error?.let { message ->
            Text(
                text = message.asText(),
                color = MiuixTheme.colorScheme.error,
                style = MiuixTheme.textStyles.body2,
            )
        }
        TappoTextButton(
            text = stringResource(R.string.settings_logout),
            onClick = appViewModel::logoutFromDeviceSleep,
            enabled = !activating,
            modifier = Modifier.fillMaxWidth(),
        )
        TappoDialogActions {
            TappoSecondaryButton(
                text = stringResource(R.string.device_later),
                modifier = Modifier.weight(1f),
                enabled = !activating,
                onClick = {
                    appViewModel.clearActivationError()
                    dismissed = true
                },
            )
            TappoPrimaryButton(
                text = stringResource(R.string.device_activate),
                modifier = Modifier.weight(1f),
                loading = activating,
                onClick = appViewModel::activateDevice,
            )
        }
    }
}
