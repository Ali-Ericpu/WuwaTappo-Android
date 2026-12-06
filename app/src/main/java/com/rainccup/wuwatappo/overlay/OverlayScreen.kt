package com.rainccup.wuwatappo.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.SharedFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.core.designsystem.component.ChestArt
import com.rainccup.wuwatappo.feature.home.CharacterStage
import com.rainccup.wuwatappo.feature.home.FloatingParticle
import com.rainccup.wuwatappo.feature.home.formatDuration
import com.rainccup.wuwatappo.feature.home.formatNumber

@Composable
fun OverlayScreen(
    state: OverlayUiState,
    tapEvents: SharedFlow<Unit>,
    onTap: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onChest: (String) -> Unit,
) {
    var particles by remember { mutableStateOf<List<Long>>(emptyList()) }
    var nextParticleId by remember { mutableLongStateOf(0L) }
    var tapPulse by remember { mutableIntStateOf(0) }

    LaunchedEffect(tapEvents) {
        tapEvents.collect {
            nextParticleId += 1
            particles = particles + nextParticleId
            tapPulse += 1
        }
    }
    val colors = MaterialTheme.colorScheme
    val leftReady = (state.me?.leftChest ?: 0) <= state.now
    val rightReady = (state.me?.rightChest ?: 0) <= state.now

    Box(
        Modifier
            .wrapContentSize()
            .alpha(state.opacity.coerceIn(0.2f, 1f))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                ) { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = 8.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { onTap() }
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                CharacterStage(
                    characterId = state.characterId,
                    characterName = state.characterName,
                    accessoryId = state.accessoryId,
                    accessoryName = state.accessoryName,
                    modifier = Modifier.fillMaxSize(),
                    tapPulse = tapPulse,
                )
            }

            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 26.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (leftReady || state.alwaysShowChest) {
                    ChestBubble(
                        unlockAt = state.me?.leftChest ?: 0,
                        now = state.now,
                        ready = leftReady,
                        onClick = { onChest("left") },
                    )
                }
                if (rightReady || state.alwaysShowChest) {
                    ChestBubble(
                        unlockAt = state.me?.rightChest ?: 0,
                        now = state.now,
                        ready = rightReady,
                        onClick = { onChest("right") },
                    )
                }
            }

            particles.forEach { id ->
                key(id) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 34.dp),
                    ) {
                        FloatingParticle(
                            seed = id,
                            onFinished = { particles = particles - id },
                        )
                    }
                }
            }
            if (state.showClickCount) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surface.copy(alpha = 0.92f))
                        .border(1.dp, colors.outline, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .align(Alignment.BottomCenter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("✦", color = colors.primary, fontSize = 12.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        formatNumber(state.availableClicks),
                        color = colors.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChestBubble(
    unlockAt: Long,
    now: Long,
    ready: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(colors.surface.copy(alpha = 0.92f))
            .border(1.dp, if (ready) colors.primary else colors.outline, RoundedCornerShape(15.dp))
            .clickable(enabled = ready, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (ready) {
            ChestArt(Modifier.size(28.dp), accent = colors.primary)
            Text(
                "✦",
                color = colors.primary,
                fontSize = 8.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 3.dp),
            )
        } else {
            Text(
                formatDuration(unlockAt - now),
                color = colors.onSurfaceVariant,
                fontSize = 9.sp,
            )
        }
    }
}
