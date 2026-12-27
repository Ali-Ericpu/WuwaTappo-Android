package com.rainccup.wuwatappo.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.GhostButton
import com.rainccup.wuwatappo.core.designsystem.component.GoldButton
import com.rainccup.wuwatappo.core.designsystem.component.WuwaDialog
import com.rainccup.wuwatappo.core.update.UpdateRelease
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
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
    WuwaDialog(
        onDismissRequest = if (downloading) onMinimize else onDismiss,
        modifier = Modifier.heightIn(max = 640.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.update_title, release.version),
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.update_current_version, currentVersion),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.update_notes_title),
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 220.dp)
                    .background(
                        MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        RoundedCornerShape(12.dp),
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                MarkdownText(
                    markdown = release.notes.ifBlank { stringResource(R.string.update_notes_empty) },
                )
            }
            if (downloading) {
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.update_downloading, progress),
                    color = MiuixTheme.colorScheme.primary,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { progress / 100f })
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (downloading) {
                    GhostButton(
                        text = stringResource(R.string.update_cancel_download),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        onClick = onCancelDownload,
                    )
                    GoldButton(
                        text = stringResource(R.string.update_minimize),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        onClick = onMinimize,
                    )
                } else {
                    GhostButton(
                        text = stringResource(R.string.update_later),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        onClick = onDismiss,
                    )
                    GoldButton(
                        text = stringResource(
                            if (downloaded) R.string.update_install else R.string.update_download
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        onClick = if (downloaded) onInstall else onDownload,
                    )
                }
            }
            if (!downloading) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.update_ignore_version),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onIgnore)
                        .padding(vertical = 8.dp),
                )
            }
        }
    }
}