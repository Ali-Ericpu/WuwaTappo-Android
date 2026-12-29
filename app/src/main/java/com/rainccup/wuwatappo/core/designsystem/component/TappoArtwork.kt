package com.rainccup.wuwatappo.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 悬浮窗与空状态共用的宝箱矢量图；颜色跟随主题主色。 */
@Composable
fun ChestArt(
    modifier: Modifier = Modifier,
    accent: Color = MiuixTheme.colorScheme.primary,
    dim: Boolean = false,
) {
    Canvas(modifier) {
        val width = size.width
        val height = size.height
        val bodyTop = height * 0.40f
        val bodyHeight = height * 0.46f
        val bodyWidth = width * 0.74f
        val left = (width - bodyWidth) / 2f

        drawCircle(
            brush = Brush.radialGradient(
                listOf(accent.copy(alpha = if (dim) 0.04f else 0.18f), Color.Transparent),
                center = Offset(width / 2f, height * 0.55f),
                radius = width * 0.45f,
            ),
            radius = width * 0.45f,
            center = Offset(width / 2f, height * 0.55f),
        )

        val bodyColor = if (dim) accent.copy(alpha = 0.35f) else accent
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(bodyColor, accent.copy(alpha = if (dim) 0.25f else 0.72f)),
                startY = bodyTop,
                endY = bodyTop + bodyHeight,
            ),
            topLeft = Offset(left, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(width * 0.05f),
        )
        val lid = Path().apply {
            val lidTop = height * 0.27f
            moveTo(left, bodyTop)
            lineTo(left, lidTop + height * 0.05f)
            quadraticTo(
                left + bodyWidth * 0.5f,
                lidTop - height * 0.05f,
                left + bodyWidth,
                lidTop + height * 0.05f,
            )
            lineTo(left + bodyWidth, bodyTop)
            close()
        }
        drawPath(lid, color = if (dim) accent.copy(alpha = 0.30f) else accent.copy(alpha = 0.9f))
        drawLine(
            color = Color(0xFF1A1408).copy(alpha = 0.45f),
            start = Offset(left, bodyTop),
            end = Offset(left + bodyWidth, bodyTop),
            strokeWidth = height * 0.018f,
        )
        drawRoundRect(
            color = Color(0xFF2A2114),
            topLeft = Offset(width / 2f - width * 0.06f, bodyTop + bodyHeight * 0.28f),
            size = Size(width * 0.12f, bodyHeight * 0.34f),
            cornerRadius = CornerRadius(width * 0.02f),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.12f),
            topLeft = Offset(left, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(width * 0.05f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

/** 图片加载失败时的占位，与 Miuix 的文字层级保持一致。 */
@Composable
fun FallbackArt(text: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "?",
            color = MiuixTheme.colorScheme.primary.copy(alpha = 0.7f),
            fontSize = 26.sp,
        )
        if (!text.isNullOrBlank()) {
            Text(
                text = text,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.footnote2,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}
