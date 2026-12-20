package com.rainccup.wuwatappo.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.core.ui.UiMessage
import com.rainccup.wuwatappo.core.ui.asText
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun TappoBackground(
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null,
    content: @Composable () -> Unit,
) {
    val dark = com.rainccup.wuwatappo.core.designsystem.theme.LocalDarkTheme.current
    val primary = MiuixTheme.colorScheme.primary
    val base = modifier
        .fillMaxSize()
        .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
        .background(
            Brush.verticalGradient(
                if (dark) {
                    listOf(Color(0xFF0A0D13), Color(0xFF05070A))
                } else {
                    listOf(Color(0xFFFFFBF3), Color(0xFFF4EAD8))
                }
            )
        )

    Box(base) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(primary.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.15f),
                    radius = size.width * 0.8f,
                ),
                radius = size.width * 0.8f,
                center = Offset(size.width * 0.5f, size.height * 0.15f),
            )
        }
        content()
    }
}

@Composable
fun GoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.heightIn(min = 50.dp),
        cornerRadius = 14.dp,
        minHeight = 0.dp,
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColorsPrimary(
            color = MiuixTheme.colorScheme.primary,
            contentColor = MiuixTheme.colorScheme.onPrimary,
            disabledColor = MiuixTheme.colorScheme.disabledPrimaryButton,
            disabledContentColor = MiuixTheme.colorScheme.disabledOnPrimaryButton,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(
                size = 20.dp,
                strokeWidth = 2.dp,
                colors = ProgressIndicatorDefaults.progressIndicatorColors(
                    foregroundColor = MiuixTheme.colorScheme.onPrimary,
                    backgroundColor = Color.Transparent,
                ),
            )
        } else {
            Text(
                text,
                color = if (enabled) {
                    MiuixTheme.colorScheme.onPrimary
                } else {
                    MiuixTheme.colorScheme.disabledOnPrimaryButton
                },
                style = MiuixTheme.textStyles.button,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        cornerRadius = 12.dp,
        minHeight = 0.dp,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            color = MiuixTheme.colorScheme.secondaryContainer,
            contentColor = MiuixTheme.colorScheme.onSecondaryContainer,
            disabledColor = MiuixTheme.colorScheme.disabledPrimaryButton,
            disabledContentColor = MiuixTheme.colorScheme.disabledOnPrimaryButton,
        ),
    ) {
        Text(
            text,
            style = MiuixTheme.textStyles.button,
            fontSize = 13.sp,
        )
    }
}

@Composable
fun SectionLabel(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = 3.dp, height = 14.dp)
                .background(MiuixTheme.colorScheme.primary, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            color = MiuixTheme.colorScheme.onBackground,
            style = MiuixTheme.textStyles.subtitle,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun StatBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MiuixTheme.colorScheme.onBackground,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 11.sp,
        )
    }
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        cornerRadius = 18.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surface,
            contentColor = MiuixTheme.colorScheme.onSurface,
        ),
        content = content,
    )
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = if (selected) {
        ButtonDefaults.buttonColors(
            color = MiuixTheme.colorScheme.primary.copy(alpha = 0.16f),
            contentColor = MiuixTheme.colorScheme.primary,
        )
    } else {
        ButtonDefaults.buttonColors(
            color = MiuixTheme.colorScheme.secondaryContainer,
            contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
    Button(
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        cornerRadius = 50.dp,
        minWidth = 0.dp,
        minHeight = 0.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        colors = colors,
    ) {
        Text(
            text,
            color = if (selected) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 13.sp,
        )
    }
}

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
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 0.05f),
        )
        val lid = Path().apply {
            val lidTop = height * 0.27f
            moveTo(left, bodyTop)
            lineTo(left, lidTop + height * 0.05f)
            quadraticTo(
                left + bodyWidth * 0.5f,
                lidTop - height * 0.05f,
                left + bodyWidth,
                lidTop + height * 0.05f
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
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 0.02f),
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.12f),
            topLeft = Offset(left, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 0.05f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
fun ValueTag(text: String, color: Color = MiuixTheme.colorScheme.primary) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, color = color, fontSize = 10.sp)
    }
}

/** 首次获得的物品标识。 */
@Composable
fun NewItemTag(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(MiuixTheme.colorScheme.primary)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            stringResource(R.string.item_new),
            color = MiuixTheme.colorScheme.onPrimary,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun FallbackArt(text: String?, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "?",
            color = MiuixTheme.colorScheme.primary.copy(alpha = 0.7f),
            fontSize = 26.sp,
        )
        if (!text.isNullOrBlank()) {
            Text(
                text,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 8.sp,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun LoadingBar() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            size = 26.dp,
            strokeWidth = 2.dp,
            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = MiuixTheme.colorScheme.primary,
                backgroundColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.12f),
            ),
        )
    }
}

@Composable
fun ToastMessage(
    message: UiMessage?,
    onConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (message == null) return
    val text = message.asText()
    LaunchedEffect(text) {
        delay(3_000.milliseconds)
        onConsumed()
    }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .widthIn(max = 340.dp)
            .shadow(12.dp, shape)
            .clip(shape)
            .background(Color.White)
            .border(
                1.dp,
                MiuixTheme.colorScheme.onPrimary.copy(alpha = 0.25f),
                shape,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = Color.Black,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun WuwaDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Card(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = cornerRadius,
            insideMargin = PaddingValues(18.dp),
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainerHighest,
                contentColor = MiuixTheme.colorScheme.onSurface,
            ),
            content = content,
        )
    }
}
