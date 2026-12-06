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
import androidx.compose.runtime.key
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
import com.rainccup.wuwatappo.core.designsystem.component.ChestArt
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
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val leftReady = (state.me?.leftChest ?: 0) <= state.now
    val rightReady = (state.me?.rightChest ?: 0) <= state.now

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
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = 4.dp)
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

                Column(
                    Modifier
                        .align(Alignment.CenterEnd),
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
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.showClickCount) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colors.surface.copy(alpha = 0.92f))
                            .border(1.dp, colors.outline, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("✦", color = colors.primary, fontSize = 12.sp)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            formatNumber(state.availableClicks),
                            color = colors.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(colors.surface.copy(alpha = 0.92f))
                        .border(1.dp, colors.outline, CircleShape)
                        .clickable { menuOpen = !menuOpen },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("☰", color = colors.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }

        if (menuOpen) {
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 44.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OverlayMenuItem(stringResource(R.string.overlay_menu_open)) {
                    menuOpen = false
                    onOpenApp()
                }
                OverlayMenuItem(stringResource(R.string.overlay_menu_close)) {
                    menuOpen = false
                    onClose()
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

@Composable
private fun OverlayMenuItem(text: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(colors.surface.copy(alpha = 0.96f))
            .border(1.dp, colors.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text, color = colors.onSurface, fontSize = 10.sp)
    }
}
