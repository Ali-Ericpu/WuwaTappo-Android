package com.rainccup.wuwatappo.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialogActions
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoTextButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 问题反馈弹窗。
 *
 * 只负责输入与展示；报告生成、复制和打开 GitHub 都由 SettingsViewModel 完成，
 * 这样 UI 不需要知道日志/设备信息的细节，也方便以后把入口复用到崩溃恢复页。
 */
@Composable
fun FeedbackDialog(
    state: TextFieldState,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    TappoDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.feedback_title),
        summary = stringResource(R.string.feedback_privacy),
        modifier = Modifier.heightIn(max = 620.dp),
    ) {
        TextField(
            state = state,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(R.string.feedback_hint),
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.MultiLine(
                minHeightInLines = 4,
                maxHeightInLines = 8,
            ),
        )
        TappoDialogActions(modifier = Modifier.padding(top = 4.dp)) {
            TappoSecondaryButton(
                text = stringResource(R.string.common_cancel),
                modifier = Modifier.weight(1f),
                onClick = onDismiss,
            )
            TappoPrimaryButton(
                text = stringResource(R.string.feedback_copy_and_open),
                modifier = Modifier.weight(1f),
                enabled = state.text.isNotBlank() && !busy,
                loading = busy,
                onClick = onSubmit,
            )
        }
    }
}

/**
 * 运行日志查看器。
 *
 * 文本可长按选择；内容来自 AppLog 的内存快照，不包含完整 URL、token 或手机号。
 */
@Composable
fun LogViewerDialog(
    text: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    TappoDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.log_viewer_title),
        modifier = Modifier.heightIn(max = 640.dp),
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(0.dp),
        ) {
            SelectionContainer {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    Text(
                        text = text.ifBlank { stringResource(R.string.log_viewer_empty) },
                        color = colors.onSurface,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 14.sp,
                    )
                }
            }
        }
        TappoDialogActions(modifier = Modifier.padding(top = 4.dp)) {
            TappoSecondaryButton(
                text = stringResource(R.string.log_viewer_copy),
                modifier = Modifier.weight(1f),
                enabled = text.isNotBlank() && !busy,
                onClick = onCopy,
            )
            TappoSecondaryButton(
                text = stringResource(R.string.log_viewer_share),
                modifier = Modifier.weight(1f),
                enabled = text.isNotBlank() && !busy,
                onClick = onShare,
            )
        }
        TappoTextButton(
            text = stringResource(R.string.common_close),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 清除诊断日志的二次确认。日志是排障资料，误删成本低，但仍给用户一次确认机会。 */
@Composable
fun ClearLogsDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    TappoDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.settings_diagnostics_clear_confirm_title),
        summary = stringResource(R.string.settings_diagnostics_clear_confirm_message),
    ) {
        TappoDialogActions(modifier = Modifier.padding(top = 4.dp)) {
            TappoSecondaryButton(
                text = stringResource(R.string.common_cancel),
                modifier = Modifier.weight(1f),
                onClick = onDismiss,
            )
            TappoPrimaryButton(
                text = stringResource(R.string.settings_diagnostics_clear_confirm_action),
                modifier = Modifier.weight(1f),
                onClick = onConfirm,
            )
        }
    }
}
