package com.rainccup.wuwatappo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.theme.rarityBackground
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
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
    val colors = MiuixTheme.colorScheme
    TappoDialog(onDismissRequest = onDismiss) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .height(212.dp),
            insideMargin = PaddingValues(0.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(rarityBackground(rarity)),
                contentAlignment = Alignment.Center,
            ) {
                RemoteImage(
                    url = imageUrl,
                    fallbackUrl = fallbackUrl,
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    showPlaceholder = imageUrl != null,
                    showBackground = false,
                    fallbackText = fallbackText,
                )
            }
        }
        content()
        if (!series.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.item_series_format, series),
                color = colors.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote1,
            )
        }
        TappoDialogActions(modifier = Modifier.height(IntrinsicSize.Min)) {
            TappoSecondaryButton(
                text = stringResource(R.string.common_close),
                onClick = onDismiss,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            TappoPrimaryButton(
                text = saveLabel,
                onClick = onSave,
                enabled = !saving,
                loading = saving,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}
