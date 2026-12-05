package com.rainccup.wuwatappo.core.designsystem.component

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.di.LocalAppContainer

@Composable
fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    shape: Shape = RoundedCornerShape(12.dp),
    showPlaceholder: Boolean = true,
    fallbackText: String? = null,
    fallbackUrl: String? = null,
) {
    val images = LocalAppContainer.current.images
    var bitmap by remember(url, fallbackUrl) {
        mutableStateOf(url?.let(images::cached))
    }
    var loading by remember(url, fallbackUrl) {
        mutableStateOf(url != null && bitmap == null)
    }
    var usedFallback by remember(url, fallbackUrl) { mutableStateOf(false) }

    LaunchedEffect(url, fallbackUrl) {
        if (bitmap == null) {
            if (url != null) {
                loading = true
                bitmap = images.load(url)
            }
            if (bitmap == null && fallbackUrl != null) {
                loading = true
                val fallback = images.load(fallbackUrl)
                if (fallback != null) {
                    bitmap = fallback
                    usedFallback = true
                }
            }
            loading = false
        } else {
            loading = false
        }
    }

    Box(
        modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val image: Bitmap? = bitmap
        when {
            image != null -> Image(
                bitmap = image.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize(),
            )

            loading && showPlaceholder -> CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.dp,
                modifier = Modifier.fillMaxSize(0.18f),
            )

            else -> FallbackArt(fallbackText)
        }
        if (usedFallback && image != null) {
            Text(
                stringResource(R.string.wardrobe_reference),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 7.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(3.dp)
                    .background(
                        MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
                        RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 3.dp, vertical = 1.dp),
            )
        }
    }
}
