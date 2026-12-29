package com.rainccup.wuwatappo.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialog
import com.rainccup.wuwatappo.core.designsystem.component.TappoDialogActions
import com.rainccup.wuwatappo.core.designsystem.component.TappoPrimaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoSecondaryButton
import com.rainccup.wuwatappo.core.designsystem.component.TappoTextButton
import com.rainccup.wuwatappo.core.update.UpdateRelease
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 新版本说明与下载/安装操作；安装由系统 PackageInstaller 确认，不静默覆盖。 */
@Composable
fun UpdateDialog(
    release: UpdateRelease,
    currentVersion: String,
    downloading: Boolean,
    progress: Int,
    downloaded: Boolean,
    onDismiss: () -> Unit,
    onMinimize: () -> Unit,
    onCancelDownload: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onIgnore: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    TappoDialog(
        onDismissRequest = if (downloading) onMinimize else onDismiss,
        title = stringResource(R.string.update_title, release.version),
        summary = stringResource(R.string.update_current_version, currentVersion),
        modifier = Modifier.heightIn(max = 640.dp),
    ) {
        Text(
            text = stringResource(R.string.update_notes_title),
            color = colors.onSurface,
            style = MiuixTheme.textStyles.subtitle,
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 220.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                MarkdownText(
                    markdown = release.notes.ifBlank { stringResource(R.string.update_notes_empty) },
                )
            }
        }
        if (downloading) {
            Text(
                text = stringResource(R.string.update_downloading, progress),
                color = colors.primary,
                style = MiuixTheme.textStyles.body2,
            )
            LinearProgressIndicator(progress = { progress / 100f })
        }
        TappoDialogActions(modifier = Modifier.padding(top = 4.dp)) {
            if (downloading) {
                TappoSecondaryButton(
                    text = stringResource(R.string.update_cancel_download),
                    modifier = Modifier.weight(1f),
                    onClick = onCancelDownload,
                )
                TappoPrimaryButton(
                    text = stringResource(R.string.update_minimize),
                    modifier = Modifier.weight(1f),
                    onClick = onMinimize,
                )
            } else {
                TappoSecondaryButton(
                    text = stringResource(R.string.update_later),
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
                TappoPrimaryButton(
                    text = stringResource(
                        if (downloaded) R.string.update_install else R.string.update_download,
                    ),
                    modifier = Modifier.weight(1f),
                    onClick = if (downloaded) onInstall else onDownload,
                )
            }
        }
        if (!downloading) {
            TappoTextButton(
                text = stringResource(R.string.update_ignore_version),
                onClick = onIgnore,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
