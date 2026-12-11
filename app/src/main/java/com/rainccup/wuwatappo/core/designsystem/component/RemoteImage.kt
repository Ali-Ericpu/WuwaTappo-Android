package com.rainccup.wuwatappo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.rainccup.wuwatappo.R
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    shape: Shape = RoundedCornerShape(12.dp),
    showPlaceholder: Boolean = true,
    showBackground: Boolean = true,
    fallbackText: String? = null,
    fallbackUrl: String? = null,
) {
    val context = LocalContext.current
    var currentUrl by remember(url, fallbackUrl) {
        mutableStateOf(url ?: fallbackUrl)
    }
    var usedFallback by remember(url, fallbackUrl) {
        mutableStateOf(url == null && fallbackUrl != null)
    }
    var loading by remember(url, fallbackUrl) {
        mutableStateOf(currentUrl != null)
    }
    var failed by remember(url, fallbackUrl) {
        mutableStateOf(currentUrl == null)
    }

    val framed = modifier.clip(shape).let { base ->
        if (showBackground) base.background(MiuixTheme.colorScheme.surfaceVariant) else base
    }
    val model = remember(context, currentUrl) {
        ImageRequest.Builder(context).data(currentUrl).crossfade(true).build()
    }
    Box(
        modifier = framed,
        contentAlignment = Alignment.Center,
    ) {
        if (failed || currentUrl == null) {
            FallbackArt(fallbackText)
        } else {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
                onLoading = { loading = true },
                onSuccess = {
                    loading = false
                    failed = false
                },
                onError = {
                    if (!usedFallback && fallbackUrl != null && currentUrl != fallbackUrl) {
                        usedFallback = true
                        failed = false
                        loading = true
                        currentUrl = fallbackUrl
                    } else {
                        loading = false
                        failed = true
                    }
                },
            )
            if (loading && showPlaceholder) {
                CircularProgressIndicator(
                    modifier = Modifier.fillMaxSize(0.18f),
                    strokeWidth = 2.dp,
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = MiuixTheme.colorScheme.primary,
                        backgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ),
                )
            }
            if (usedFallback && !failed) {
                Text(
                    stringResource(R.string.wardrobe_reference),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 7.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp)
                        .background(
                            Color.Black.copy(alpha = 0.45f),
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }
    }
}
