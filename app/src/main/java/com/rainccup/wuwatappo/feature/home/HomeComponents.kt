package com.rainccup.wuwatappo.feature.home

import android.graphics.Bitmap
import android.util.LruCache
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
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.designsystem.component.RemoteImage
import com.rainccup.wuwatappo.core.model.ArtLayer
import com.rainccup.wuwatappo.core.model.CharacterArt
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.graphics.scale

@Composable
internal fun CooldownBubble(
    unlockAt: Long,
    onClick: () -> Unit,
) {
    val now by produceState(
        initialValue = System.currentTimeMillis(),
        key1 = unlockAt,
    ) {
        while (unlockAt > System.currentTimeMillis()) {
            value = System.currentTimeMillis()
            delay(1_000.milliseconds)
        }
        value = System.currentTimeMillis()
    }
    val ready = unlockAt <= now
    val timeText = if (ready) {
        stringResource(R.string.home_chest_ready)
    } else {
        formatDuration(unlockAt - now)
    }
    val colors = MiuixTheme.colorScheme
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

private const val TAP_FRAME_MILLIS = 80L
private const val BLINK_INTERVAL_MIN_MILLIS = 4_000L
private const val BLINK_INTERVAL_MAX_MILLIS = 6_000L
private const val BLINK_DURATION_MILLIS = 120L
private const val ACCESSORY_DROP_FRACTION = 0.04f
private const val ART_CANVAS_SIZE = 560

/**
 * 用桌面端的分层素材绘制角色。
 *
 * 待机 = body1+head1；点击交替使用 body2(左手)/body3(右手)；眨眼仅替换 head2。
 * 头部必须画在身体之前，手/身体才能压住头发边缘。
 */
@Composable
internal fun CharacterStage(
    modifier: Modifier = Modifier,
    characterId: Long? = null,
    characterName: String?,
    accessoryId: Long? = null,
    accessoryName: String?,
    widthFraction: Float = 0.90f,
    heightFraction: Float = 0.78f,
    tapPulse: Int = 0,
    /**
     * 悬浮窗宿主可能在前后台切换时被重建；由 ViewModel 提供眨眼状态，
     * 避免 ComposeView 重新挂载后丢失眨眼循环。
     */
    blinkOverride: Boolean? = null,
) {
    val context = LocalContext.current
    val resolver = org.koin.compose.koinInject<com.rainccup.wuwatappo.core.data.AssetResolver>()
    val art = remember(characterId, characterName) {
        resolver.characterArt(characterId, characterName)
            ?: (resolver.imageUrlByName(characterName) ?: resolver.fallbackForName(characterName))
                ?.let { CharacterArt(frames = emptyList(), full = ArtLayer(it)) }
    }
    val accessory = remember(accessoryId, accessoryName) {
        resolver.accessoryArt(accessoryId, accessoryName)
            ?: resolver.imageUrlByName(accessoryName)?.let { ArtLayer(it) }
    }

    val frames by produceState(initialValue = emptyList(), art) {
        value = coroutineScope {
            art?.frames.orEmpty().map { frame ->
                val body = async { frame.body?.let { layer -> loadLayer(context, layer) } }
                val head = async { frame.head?.let { layer -> loadLayer(context, layer) } }
                LoadedFrame(body = body.await(), head = head.await())
            }
        }
    }
    val full by produceState<BitmapLayer?>(initialValue = null, art) {
        value = art?.full?.let { layer -> loadLayer(context, layer) }
    }
    val accessoryLayer by produceState<BitmapLayer?>(initialValue = null, accessory) {
        value = accessory?.let { layer -> loadLayer(context, layer) }
    }

    var tapActive by remember(art) { mutableStateOf(false) }
    var tapSide by remember(art) { mutableIntStateOf(0) }
    var localBlinking by remember(art) { mutableStateOf(false) }
    val blinking = blinkOverride ?: localBlinking

    LaunchedEffect(tapPulse) {
        if (tapPulse == 0 || frames.size < 2) return@LaunchedEffect
        // 每次点击交替左手(body2)/右手(body3)，不要同时绘制两份身体。
        tapSide = 1 - tapSide
        tapActive = true
        delay(TAP_FRAME_MILLIS.milliseconds)
        tapActive = false
    }
    LaunchedEffect(frames.size, blinkOverride == null) {
        if (blinkOverride != null || frames.size < 2) return@LaunchedEffect
        try {
            while (isActive) {
                delay(
                    Random.nextLong(
                        BLINK_INTERVAL_MIN_MILLIS,
                        BLINK_INTERVAL_MAX_MILLIS + 1,
                    ).milliseconds
                )
                localBlinking = true
                delay(BLINK_DURATION_MILLIS.milliseconds)
                localBlinking = false
            }
        } finally {
            localBlinking = false
        }
    }

    val allLayers = remember(frames, full, accessoryLayer) {
        buildList {
            frames.forEach { addAll(it.layers) }
            full?.let(::add)
            accessoryLayer?.let(::add)
        }
    }
    val union = remember(allLayers) {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = Int.MIN_VALUE
        var bottom = Int.MIN_VALUE
        allLayers.forEach { layer ->
            val bounds = layer.bounds ?: return@forEach
            left = min(left, bounds[0] + layer.art.myOffsetX)
            top = min(top, bounds[1] + layer.art.myOffsetY)
            right = max(right, bounds[2] + layer.art.myOffsetX)
            bottom = max(bottom, bounds[3] + layer.art.myOffsetY)
        }
        if (right < left) null else intArrayOf(left, top, right, bottom)
    }

    Canvas(modifier) {
        val box = union ?: return@Canvas
        val boxWidth = (box[2] - box[0] + 1).coerceAtLeast(1)
        val boxHeight = (box[3] - box[1] + 1).coerceAtLeast(1)
        val scale = min(
            size.width * widthFraction / boxWidth,
            size.height * heightFraction / boxHeight,
        )
        val left = (size.width - boxWidth * scale) / 2f
        val top = size.height - boxHeight * scale

        val idle = frames.getOrNull(0)
        val tap = frames.getOrNull(2) ?: idle
        val base = if (tapActive) tap else idle
        val head = if (blinking) frames.getOrNull(1)?.head ?: base?.head else base?.head
        // body2 是左手，body3 是右手；每次只绘制其中一只，下一次点击切换。
        val tapBody = if (tapSide == 0) {
            frames.getOrNull(1)?.body ?: frames.getOrNull(2)?.body
        } else {
            frames.getOrNull(2)?.body ?: frames.getOrNull(1)?.body
        }
        val characterLayers = when {
            tapActive && head != null && tapBody != null -> listOf(head, tapBody)
            head != null && base?.body != null -> listOf(head, base.body)
            base != null -> base.layers
            else -> listOfNotNull(full)
        }

        fun drawLayer(layer: BitmapLayer, extraY: Float = 0f) {
            drawImage(
                image = layer.bitmap.asImageBitmap(),
                dstOffset = IntOffset(
                    (left + (layer.art.myOffsetX - box[0]) * scale).toInt(),
                    (top + (layer.art.myOffsetY - box[1]) * scale + extraY).toInt(),
                ),
                dstSize = IntSize(
                    (layer.bitmap.width * scale).toInt(),
                    (layer.bitmap.height * scale).toInt(),
                ),
            )
        }

        characterLayers.forEach { drawLayer(it) }
        accessoryLayer?.let { drawLayer(it, extraY = boxHeight * scale * ACCESSORY_DROP_FRACTION) }
    }
}

private data class BitmapLayer(val bitmap: Bitmap, val art: ArtLayer, val bounds: IntArray?) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as BitmapLayer

        if (bitmap != other.bitmap) return false
        if (art != other.art) return false
        if (!bounds.contentEquals(other.bounds)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = bitmap.hashCode()
        result = 31 * result + art.hashCode()
        result = 31 * result + (bounds?.contentHashCode() ?: 0)
        return result
    }
}

private data class LoadedFrame(val body: BitmapLayer?, val head: BitmapLayer?) {
    val layers get() = listOfNotNull(body, head)
}

private val artBoundsCache = LruCache<String, IntArray>(128)

// 同一素材会在首页、悬浮窗、预设和房间多个 CharacterStage 中复用。
// 只缓存解码后的图层（约 1.25 MB/张），上限 16 MB，避免反复构建 Coil 请求和软件位图。
private val layerCache = object : LruCache<ArtLayer, BitmapLayer>(16 * 1024 * 1024) {
    override fun sizeOf(key: ArtLayer, value: BitmapLayer): Int =
        value.bitmap.byteCount.coerceAtLeast(1)
}

private suspend fun loadLayer(context: android.content.Context, layer: ArtLayer): BitmapLayer? {
    layerCache.get(layer)?.let { return it }
    // 解码后的缩放/软件位图转换也可能很重，统一放到 IO 线程。
    val bitmap = withContext(Dispatchers.IO) { loadBitmap(context, layer.url) } ?: return null
    // opaqueBounds 要逐像素扫描 560x560 画布，房间多桌宠时不能放在主线程做；
    // 切出再进入房间会重新组合，按素材 URL 缓存一次结果。
    val bounds = artBoundsCache.get(layer.url) ?: withContext(Dispatchers.Default) {
        opaqueBounds(bitmap)
    }?.also { artBoundsCache.put(layer.url, it) }
    return BitmapLayer(bitmap, layer, bounds).also { layerCache.put(layer, it) }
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
        color = MiuixTheme.colorScheme.primary,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .offset {
                IntOffset(
                    x = dx.dp.roundToPx(),
                    y = (start - anim.value * rise).dp.roundToPx(),
                )
            }
            .alpha((1f - anim.value * 0.95f).coerceIn(0f, 1f)),
    )
}

@Composable
internal fun AppearanceOverlay(
    characterId: Long?,
    characterName: String?,
    accessoryId: Long?,
    accessoryName: String?,
    modifier: Modifier = Modifier,
    tapPulse: Int = 0,
) {
    Box(modifier) {
        if (characterId == null && characterName == null) {
            Text(
                "TAPPO",
                color = MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 8.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            CharacterStage(
                characterId = characterId,
                characterName = characterName,
                accessoryId = accessoryId,
                accessoryName = accessoryName,
                modifier = Modifier.fillMaxSize(),
                tapPulse = tapPulse,
            )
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
internal fun CountBanner(clicks: String, refreshing: Boolean, onRefresh: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Text("✦", color = MiuixTheme.colorScheme.primary, fontSize = 18.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            clicks,
            color = MiuixTheme.colorScheme.onBackground,
            fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .clip(CircleShape)
                .background(MiuixTheme.colorScheme.surfaceVariant)
                .clickable(enabled = !refreshing) { onRefresh() }
                .padding(7.dp),
        ) {
            if (refreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    size = 15.dp,
                    strokeWidth = 2.dp,
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = MiuixTheme.colorScheme.primary,
                        backgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ),
                )
            } else {
                RefreshIcon(Modifier.size(15.dp), MiuixTheme.colorScheme.primary)
            }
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
            modifier.background(MiuixTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                nickname.take(1),
                color = MiuixTheme.colorScheme.primary,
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
    val software = if (bitmap.config == Bitmap.Config.HARDWARE) {
        bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
    } else {
        bitmap
    }
    // 官方素材绝大多数是 560 画布；新素材可能是 1500 画布，
    // 不归一会被按原始像素放大并偏离角色坐标系。
    return if (software.width == ART_CANVAS_SIZE && software.height == ART_CANVAS_SIZE) {
        software
    } else {
        software.scale(ART_CANVAS_SIZE, ART_CANVAS_SIZE)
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
