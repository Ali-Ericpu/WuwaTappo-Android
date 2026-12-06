package com.rainccup.wuwatappo.feature.home

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlin.math.min
import kotlin.random.Random

@Composable
internal fun CooldownBubble(
    unlockAt: Long,
    now: Long,
    onClick: () -> Unit,
) {
    val ready = unlockAt <= now
    val timeText = if (ready) {
        stringResource(R.string.home_chest_ready)
    } else {
        formatDuration(unlockAt - now)
    }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(colors.surface.copy(alpha = 0.9f))
            .border(1.dp, if (ready) colors.primary else colors.outline, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            timeText,
            color = if (ready) colors.primary else colors.onSurface,
            fontSize = 11.sp,
        )
    }
}

@Composable
internal fun CharacterStage(
    characterUrl: String?,
    accessoryUrl: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val character by produceState<Bitmap?>(initialValue = null, characterUrl) {
        value = characterUrl?.let { loadBitmap(context, it) }
    }
    val accessory by produceState<Bitmap?>(initialValue = null, accessoryUrl) {
        value = accessoryUrl?.let { loadBitmap(context, it) }
    }
    val characterBounds = remember(character) { character?.let(::opaqueBounds) }
    val accessoryBounds = remember(accessory) { accessory?.let(::opaqueBounds) }

    Canvas(modifier) {
        val charBitmap = character ?: return@Canvas
        val charImage = charBitmap.asImageBitmap()
        val scale = min(
            size.width * 0.78f / charImage.width,
            size.height * 0.92f / charImage.height,
        )
        val width = charImage.width * scale
        val height = charImage.height * scale
        val left = (size.width - width) / 2f
        val top = size.height - height
        drawImage(
            image = charImage,
            dstOffset = IntOffset(left.toInt(), top.toInt()),
            dstSize = IntSize(width.toInt(), height.toInt()),
        )

        val accBitmap = accessory ?: return@Canvas
        val accImage = accBitmap.asImageBitmap()
        val charBox = characterBounds ?: return@Canvas
        val accBox = accessoryBounds ?: return@Canvas

        val contentLeft = left + charBox[0] * scale
        val contentRight = left + charBox[2] * scale
        val contentTop = top + charBox[1] * scale
        val contentWidth = (contentRight - contentLeft).coerceAtLeast(1f)

        val accVisibleWidth = (accBox[2] - accBox[0] + 1).coerceAtLeast(1).toFloat()
        val accVisibleHeight = (accBox[3] - accBox[1] + 1).coerceAtLeast(1).toFloat()
        val accScale = min(
            contentWidth * 0.55f / accVisibleWidth,
            contentWidth * 0.45f / accVisibleHeight,
        )
        val headCenterX = contentLeft + contentWidth / 2f
        val accCenterX = (accBox[0] + accBox[2]) / 2f
        val visibleBottom = contentTop + contentWidth * 0.20f
        val targetTop = visibleBottom - accVisibleHeight * accScale
        val dstX = headCenterX - accCenterX * accScale
        val dstY = (targetTop - accBox[1] * accScale).coerceAtLeast(0f)

        drawImage(
            image = accImage,
            dstOffset = IntOffset(dstX.toInt(), dstY.toInt()),
            dstSize = IntSize(
                (accImage.width * accScale).toInt(),
                (accImage.height * accScale).toInt(),
            ),
        )
    }
}

@Composable
internal fun FloatingParticle(seed: Long, onFinished: () -> Unit) {
    val anim = remember { Animatable(0f) }
    val random = remember(seed) { Random(seed) }
    val dx = remember(seed) { random.nextInt(-135, 136).toFloat() }
    val rise = remember(seed) { random.nextInt(55, 100).toFloat() }
    val start = remember(seed) { random.nextInt(-45, -15).toFloat() }
    LaunchedEffect(Unit) {
        anim.animateTo(1f, tween(durationMillis = 900, easing = LinearEasing))
        onFinished()
    }
    Text(
        "+1",
        color = MaterialTheme.colorScheme.primary,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .offset(x = dx.dp, y = (start - anim.value * rise).dp)
            .alpha((1f - anim.value * 0.95f).coerceIn(0f, 1f)),
    )
}

@Composable
internal fun AppearanceOverlay(
    characterUrl: String?,
    accessoryUrl: String?,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        if (characterUrl == null) {
            Text(
                "TAPPO",
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 8.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            CharacterStage(characterUrl, accessoryUrl, Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun RefreshIcon(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        val arcSize = Size(size.width - stroke * 2, size.height - stroke * 2)
        drawArc(
            color = tint,
            startAngle = -50f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(stroke, stroke),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        val radius = size.minDimension / 2f - stroke
        val angle = Math.toRadians(-50.0)
        val tipX = size.width / 2f + (radius * kotlin.math.cos(angle)).toFloat()
        val tipY = size.height / 2f + (radius * kotlin.math.sin(angle)).toFloat()
        val arrow = Path().apply {
            moveTo(tipX - stroke * 1.6f, tipY - stroke * 2.2f)
            lineTo(tipX + stroke * 1.8f, tipY - stroke * 0.2f)
            lineTo(tipX - stroke * 0.8f, tipY + stroke * 1.4f)
            close()
        }
        drawPath(arrow, color = tint)
    }
}

@Composable
internal fun CountBanner(clicks: String, onRefresh: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Text("✦", color = MaterialTheme.colorScheme.primary, fontSize = 18.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            clicks,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onRefresh() }
                .padding(7.dp),
        ) {
            RefreshIcon(Modifier.size(15.dp), MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun AvatarImage(url: String?, nickname: String, modifier: Modifier = Modifier) {
    if (!url.isNullOrBlank()) {
        RemoteImage(
            url = url,
            modifier = modifier,
            shape = CircleShape,
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                nickname.take(1),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

internal fun formatDuration(ms: Long): String {
    val totalSeconds = (ms + 999) / 1000
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

internal fun formatNumber(value: Long): String {
    val text = value.toString()
    if (text.length <= 3) return text
    return buildString {
        var count = 0
        for (index in text.indices.reversed()) {
            append(text[index])
            count++
            if (count % 3 == 0 && index != 0) append(',')
        }
    }.reversed()
}

private suspend fun loadBitmap(context: android.content.Context, url: String): Bitmap? {
    val loader = SingletonImageLoader.get(context)
    val result = loader.execute(ImageRequest.Builder(context).data(url).build())
    val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return null
    return if (bitmap.config == Bitmap.Config.HARDWARE) {
        bitmap.copy(Bitmap.Config.ARGB_8888, false)
    } else {
        bitmap
    }
}

private fun opaqueBounds(bitmap: Bitmap): IntArray? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null
    var left = width
    var right = -1
    var top = -1
    var bottom = -1
    val row = IntArray(width)
    for (y in 0 until height) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        var rowHit = false
        for (x in 0 until width) {
            if ((row[x] ushr 24) > 16) {
                rowHit = true
                if (x < left) left = x
                if (x > right) right = x
            }
        }
        if (rowHit) {
            if (top < 0) top = y
            bottom = y
        }
    }
    if (right < 0 || top < 0) return null
    return intArrayOf(left, top, right, bottom)
}
