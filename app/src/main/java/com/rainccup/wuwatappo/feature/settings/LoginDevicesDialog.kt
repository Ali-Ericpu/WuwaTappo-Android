package com.rainccup.wuwatappo.feature.settings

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
import com.rainccup.wuwatappo.core.ui.asText
import com.rainccup.wuwatappo.core.ui.deviceSummaryText
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 设置页「登录设备」：查看并登出账号下的其他设备。 */
@Composable
internal fun LoginDevicesDialog(
    state: DeviceListUiState,
    currentDeviceId: String,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: (LoginDevice) -> Unit,
) {
    var pending by remember { mutableStateOf<LoginDevice?>(null) }
    val colors = MiuixTheme.colorScheme
    val data = state.data
    val removing = state.removingId != null
    val summary = if (state.loaded && data.limit > 0) {
        stringResource(R.string.login_devices_count, data.count, data.limit)
    } else {
        stringResource(R.string.login_devices_tip)
    }
    TappoDialog(
        onDismissRequest = { if (!removing) onDismiss() },
        title = stringResource(R.string.login_devices_title),
        summary = summary,
        modifier = Modifier.heightIn(max = 560.dp),
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
            insideMargin = PaddingValues(0.dp),
        ) {
            when {
                state.loading && data.devices.isEmpty() -> {
                    BasicComponent(title = stringResource(R.string.login_devices_loading))
                }
                data.devices.isEmpty() -> {
                    BasicComponent(title = stringResource(R.string.login_devices_empty))
                }
                else -> data.devices.forEach { device ->
                    val isCurrent = device.deviceId == currentDeviceId
                    val removable = !isCurrent && !removing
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
        if (state.error != null) {
            Text(
                text = state.error.asText(),
                color = colors.error,
                style = MiuixTheme.textStyles.body2,
            )
        }
        TappoDialogActions {
            TappoSecondaryButton(
                text = stringResource(R.string.common_refresh),
                modifier = Modifier.weight(1f),
                enabled = !state.loading && !removing,
                onClick = onRefresh,
            )
            TappoSecondaryButton(
                text = stringResource(R.string.common_close),
                modifier = Modifier.weight(1f),
                enabled = !removing,
                onClick = onDismiss,
            )
        }
    }
    pending?.let { device ->
        TappoDialog(
            onDismissRequest = { if (!removing) pending = null },
            title = stringResource(R.string.login_devices_confirm_title),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = device.name.ifBlank { device.deviceId },
                color = colors.onSurface,
                style = MiuixTheme.textStyles.body1,
            )
            TappoDialogActions {
                TappoSecondaryButton(
                    text = stringResource(R.string.common_cancel),
                    modifier = Modifier.weight(1f),
                    enabled = !removing,
                    onClick = { pending = null },
                )
                TappoPrimaryButton(
                    text = stringResource(R.string.login_devices_confirm),
                    modifier = Modifier.weight(1f),
                    loading = state.removingId == device.deviceId,
                    onClick = {
                        pending = null
                        onRemove(device)
                    },
                )
            }
        }
    }
}
