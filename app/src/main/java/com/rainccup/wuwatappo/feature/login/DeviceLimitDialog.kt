package com.rainccup.wuwatappo.feature.login

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialogActions
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.model.LoginDevice
import com.rainccup.wuwatappo.core.model.LoginDevices
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.asText
import com.rainccup.wuwatappo.core.ui.deviceSummaryText
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 登录上限（12001）弹窗：用 kick_ticket 登出一台已有设备后继续登录。 */
@Composable
internal fun DeviceLimitDialog(
    limit: LoginDevices,
    busy: Boolean,
    error: UiMessage?,
    onDismiss: () -> Unit,
    onRemove: (LoginDevice) -> Unit,
) {
    var pending by remember { mutableStateOf<LoginDevice?>(null) }
    val canRemove = limit.canRemoveWithTicket()
    val maxDevices = limit.limit.takeIf { it > 0 } ?: 3
    val colors = MiuixTheme.colorScheme
    TappoDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = stringResource(R.string.login_devices_title),
        summary = stringResource(R.string.login_devices_limit_help, maxDevices),
        modifier = Modifier.heightIn(max = 560.dp),
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
            insideMargin = PaddingValues(0.dp),
        ) {
            if (limit.devices.isEmpty()) {
                BasicComponent(
                    title = stringResource(R.string.login_devices_empty),
                )
            } else {
                limit.devices.forEach { device ->
                    val isCurrent = device.deviceId == limit.pendingDeviceId
                    val removable = !isCurrent && canRemove && !busy
                    BasicComponent(
                        title = device.name.ifBlank { device.deviceId },
                        summary = deviceSummaryText(device),
                        endActions = {
                            if (isCurrent) {
                                Text(
                                    text = stringResource(R.string.login_devices_current),
                                    color = colors.primary,
                                    style = MiuixTheme.textStyles.body2,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.login_devices_remove),
                                    color = if (removable) colors.error else colors.disabledOnSurface,
                                    style = MiuixTheme.textStyles.body2,
                                )
                            }
                        },
                        onClick = { if (removable) pending = device },
                    )
                }
            }
        }
        if (error != null) {
            Text(
                text = error.asText(),
                color = colors.error,
                style = MiuixTheme.textStyles.body2,
            )
        }
        TappoSecondaryButton(
            text = stringResource(R.string.common_cancel),
            onClick = onDismiss,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    pending?.let { device ->
        TappoDialog(
            onDismissRequest = { if (!busy) pending = null },
            title = stringResource(R.string.login_devices_confirm_title),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = device.name.ifBlank { device.deviceId },
                color = colors.onSurface,
                style = MiuixTheme.textStyles.body1,
            )
            if (error != null) {
                Text(
                    text = error.asText(),
                    color = colors.error,
                    style = MiuixTheme.textStyles.body2,
                )
            }
            TappoDialogActions {
                TappoSecondaryButton(
                    text = stringResource(R.string.common_cancel),
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    onClick = { pending = null },
                )
                TappoPrimaryButton(
                    text = stringResource(R.string.login_devices_confirm),
                    modifier = Modifier.weight(1f),
                    enabled = canRemove,
                    loading = busy,
                    onClick = {
                        pending = null
                        onRemove(device)
                    },
                )
            }
        }
    }
}
