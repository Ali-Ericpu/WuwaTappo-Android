package com.rainccup.wuwatappo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ItemDetailDialog(
    rarity: String,
    imageUrl: String?,
    fallbackUrl: String?,
    fallbackText: String,
    series: String? = null,
    saving: Boolean,
    saveLabel: String,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    WuwaDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(rarityBackground(rarity)),
            ) {
                RemoteImage(
                    url = imageUrl,
                    fallbackUrl = fallbackUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(16.dp),
                    showPlaceholder = imageUrl != null,
                    showBackground = false,
                    fallbackText = fallbackText,
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
            if (!series.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.item_series_format, series),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            GoldButton(
                text = saveLabel,
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving,
                loading = saving,
            )
            Spacer(Modifier.height(8.dp))
            GhostButton(
                text = stringResource(R.string.common_close),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
