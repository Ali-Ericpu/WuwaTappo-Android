package com.rainccup.wuwatappo.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 问题反馈弹窗。
 *
 * 只负责输入与展示；报告生成、复制和打开 GitHub 都由 SettingsViewModel 完成，
 * 这样 UI 不需要知道日志/设备信息的细节，也方便以后把入口复用到崩溃恢复页。
 */
@Composable
fun FeedbackDialog(
    note: String,
    onNoteChange: (String) -> Unit,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    WuwaDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 620.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.feedback_title),
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.feedback_privacy),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(12.dp))
            BasicTextField(
                value = note,
                onValueChange = onNoteChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 200.dp)
                    .background(
                        MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(12.dp),
                textStyle = TextStyle(
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                ),
                cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                maxLines = 8,
                decorationBox = { innerTextField ->
                    Box {
                        if (note.isBlank()) {
                            Text(
                                stringResource(R.string.feedback_hint),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 13.sp,
                            )
                        }
                        innerTextField()
                    }
                },
            )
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
                    onClick = onDismiss,
                )
                GoldButton(
                    text = stringResource(R.string.feedback_copy_and_open),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    enabled = note.isNotBlank() && !busy,
                    loading = busy,
                    onClick = onSubmit,
                )
            }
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
    WuwaDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 640.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.log_viewer_title),
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(10.dp))
            SelectionContainer {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .background(
                            MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                            RoundedCornerShape(12.dp),
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                ) {
                    Text(
                        text.ifBlank { stringResource(R.string.log_viewer_empty) },
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 13.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GhostButton(
                    text = stringResource(R.string.log_viewer_copy),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    enabled = text.isNotBlank() && !busy,
                    onClick = onCopy,
                )
                GhostButton(
                    text = stringResource(R.string.log_viewer_share),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    enabled = text.isNotBlank() && !busy,
                    onClick = onShare,
                )
                GhostButton(
                    text = stringResource(R.string.common_close),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    onClick = onDismiss,
                )
            }
        }
    }
}

/**
 * 清除诊断日志的二次确认。日志是排障资料，误删成本低，但仍给用户一次确认机会。
 */
@Composable
fun ClearLogsDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    WuwaDialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.settings_diagnostics_clear_confirm_title),
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_diagnostics_clear_confirm_message),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
            )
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
                    onClick = onDismiss,
                )
                GoldButton(
                    text = stringResource(R.string.settings_diagnostics_clear_confirm_action),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    onClick = onConfirm,
                )
            }
        }
    }
}
