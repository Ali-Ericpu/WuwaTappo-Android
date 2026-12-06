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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rainccup.wuwatappo.R
import com.rainccup.wuwatappo.feature.home.CharacterStage
import com.rainccup.wuwatappo.feature.home.FloatingParticle
import com.rainccup.wuwatappo.feature.home.formatDuration
import com.rainccup.wuwatappo.feature.home.formatNumber

@Composable
fun OverlayScreen(
    state: OverlayUiState,
    onTap: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onClose: () -> Unit,
    onOpenApp: () -> Unit,
    onChest: (String) -> Unit,
) {
    var particles by remember { mutableStateOf<List<Long>>(emptyList()) }
    var nextParticleId by remember { mutableLongStateOf(0L) }
    val colors = MaterialTheme.colorScheme

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .padding(4.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.surface.copy(alpha = 0.9f))
                        .border(1.dp, colors.outline, RoundedCornerShape(50))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("✦", color = colors.primary, fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        formatNumber(state.availableClicks),
                        color = colors.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (state.online) colors.tertiary else colors.outline)
                    )
                }
                Spacer(Modifier.weight(1f))
                OverlayButton("↗", onOpenApp)
                Spacer(Modifier.width(5.dp))
                OverlayButton("×", onClose)
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures {
                                nextParticleId += 1
                                particles = particles + nextParticleId
                                onTap()
                            }
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    CharacterStage(
                        characterUrl = state.characterUrl,
                        accessoryUrl = state.accessoryUrl,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                particles.forEach { id ->
                    androidx.compose.runtime.key(id) {
                        FloatingParticle(
                            seed = id,
                            onFinished = { particles = particles - id },
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ChestChip(
                    label = stringResource(R.string.overlay_chest_left),
                    unlockAt = state.me?.leftChest ?: 0,
                    now = state.now,
                    modifier = Modifier.weight(1f),
                ) { onChest("left") }
                ChestChip(
                    label = stringResource(R.string.overlay_chest_right),
                    unlockAt = state.me?.rightChest ?: 0,
                    now = state.now,
                    modifier = Modifier.weight(1f),
                ) { onChest("right") }
            }
        }
    }
}

@Composable
private fun OverlayButton(text: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(colors.surface.copy(alpha = 0.9f))
            .border(1.dp, colors.outline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = colors.onSurfaceVariant, fontSize = 13.sp)
    }
}

@Composable
private fun ChestChip(
    label: String,
    unlockAt: Long,
    now: Long,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val ready = unlockAt <= now
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(colors.surface.copy(alpha = 0.9f))
            .border(
                1.dp,
                if (ready) colors.primary else colors.outline,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = colors.onSurfaceVariant, fontSize = 9.sp)
        Spacer(Modifier.width(4.dp))
        Text(
            if (ready) stringResource(R.string.overlay_chest_ready) else formatDuration(unlockAt - now),
            color = if (ready) colors.primary else colors.onSurface,
            fontSize = 10.sp,
        )
    }
}
