package com.example.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlayerUiState
import com.example.ui.theme.LocalStudioAccents
import com.example.ui.theme.VisualizerStyle
import kotlin.math.abs
import kotlin.math.sin

fun coverDrawableForStyle(coverStyle: String): Int = when (coverStyle) {
    "lofi" -> R.drawable.img_cover_lofi_1797189128357
    "aurora" -> R.drawable.img_cover_aurora_1797189141117
    else -> R.drawable.img_cover_cyber_1797189126369
}

@Composable
fun AlbumCoverArt(
    coverStyle: String,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    cornerRadius: Dp = 14.dp
) {
    Image(
        painter = painterResource(id = coverDrawableForStyle(coverStyle)),
        contentDescription = stringResource(id = R.string.cd_album_art),
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
    )
}

@Composable
fun OfflineStatusChip(isOnline: Boolean, offlineOnlyMode: Boolean) {
    val accents = LocalStudioAccents.current
    val activeOffline = !isOnline || offlineOnlyMode
    Surface(
        shape = RoundedCornerShape(50),
        color = if (activeOffline) accents.badgeOffline.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.border(
            1.dp,
            if (activeOffline) accents.badgeOffline.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
            RoundedCornerShape(50)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (activeOffline) Icons.Rounded.OfflinePin else Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = if (activeOffline) accents.badgeOffline else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = when {
                    !isOnline -> "Hors-ligne"
                    offlineOnlyMode -> "Mode Hors-ligne"
                    else -> "Studio Connecté"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (activeOffline) accents.badgeOffline else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun LiveAudioVisualizer(
    peaks: List<Float>,
    progressRatio: Float,
    isPlaying: Boolean,
    style: VisualizerStyle,
    modifier: Modifier = Modifier
) {
    val accents = LocalStudioAccents.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)

    val transition = rememberInfiniteTransition(label = "viz_anim")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "viz_phase"
    )

    val bars = if (peaks.isNotEmpty()) peaks else List(40) { idx ->
        (0.25f + 0.55f * abs(sin(idx * 0.45))).toFloat()
    }

    Canvas(modifier = modifier) {
        val count = bars.size
        when (style) {
            VisualizerStyle.WAVEFORM, VisualizerStyle.EQUALIZER -> {
                val gap = 3.dp.toPx()
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                val centerY = size.height / 2f
                bars.forEachIndexed { idx, amp ->
                    val ratio = idx.toFloat() / count.toFloat()
                    val animBoost = if (isPlaying) {
                        0.75f + 0.35f * sin(phase + idx * 0.45f)
                    } else 1f
                    val h = (amp * animBoost).coerceIn(0.1f, 1f) * size.height * 0.88f
                    val x = idx * (barWidth + gap)
                    val top = if (style == VisualizerStyle.WAVEFORM) centerY - h / 2f else size.height - h
                    val color = if (ratio <= progressRatio) {
                        if (idx % 3 == 0) secondary else primary
                    } else muted
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, top),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
            VisualizerStyle.VINYL_PULSE -> {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = (size.minDimension / 2f) * 0.9f
                val pulse = if (isPlaying) 0.08f * sin(phase) else 0f
                for (ring in 1..4) {
                    val r = maxR * (ring / 4f) * (1f + pulse * (ring % 2 + 1))
                    drawCircle(
                        brush = Brush.sweepGradient(listOf(primary, secondary, accents.glowPrimary, primary)),
                        radius = r,
                        center = center,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
                val barCount = 32
                for (i in 0 until barCount) {
                    val angle = (i.toFloat() / barCount) * 6.283f
                    val amp = bars[i % bars.size] * (if (isPlaying) (0.8f + 0.3f * sin(phase + i)) else 0.7f)
                    val inner = maxR * 0.45f
                    val outer = inner + maxR * 0.45f * amp
                    drawLine(
                        color = if (i.toFloat() / barCount <= progressRatio) primary else secondary.copy(alpha = 0.65f),
                        start = Offset(
                            center.x + kotlin.math.cos(angle) * inner,
                            center.y + kotlin.math.sin(angle) * inner
                        ),
                        end = Offset(
                            center.x + kotlin.math.cos(angle) * outer,
                            center.y + kotlin.math.sin(angle) * outer
                        ),
                        strokeWidth = 3.dp.toPx()
                    )
                }
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    playerState: PlayerUiState,
    onTogglePlay: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (playerState.trackId == null) return
    val accents = LocalStudioAccents.current
    val progress = if (playerState.durationMs > 0) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, accents.cardBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onExpand)
            .testTag("mini_player_bar"),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 8.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlbumCoverArt(
                    coverStyle = playerState.coverStyle,
                    size = 44.dp,
                    cornerRadius = 10.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playerState.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${playerState.artistName} • ${playerState.bpm} BPM",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("mini_player_toggle")
                ) {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(id = R.string.cd_play_pause),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                            )
                        )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayerSheet(
    playerState: PlayerUiState,
    visualizerStyle: VisualizerStyle,
    onDismiss: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLoop: () -> Unit,
    onShare: () -> Unit
) {
    val progress = if (playerState.durationMs > 0) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LECTEUR STUDIO",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fermer")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            AlbumCoverArt(
                coverStyle = playerState.coverStyle,
                size = 210.dp,
                cornerRadius = 26.dp
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = playerState.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${playerState.artistName} • ${playerState.genre} • ${playerState.bpm} BPM",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(18.dp))
            LiveAudioVisualizer(
                peaks = playerState.waveformPeaks,
                progressRatio = progress,
                isPlaying = playerState.isPlaying,
                style = visualizerStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (visualizerStyle == VisualizerStyle.VINYL_PULSE) 140.dp else 72.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))
            Slider(
                value = progress,
                onValueChange = { ratio ->
                    onSeekTo((ratio * playerState.durationMs).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMillis(playerState.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatMillis(playerState.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleLoop) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = "Boucle",
                        tint = if (playerState.isLooping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                            )
                        )
                        .clickable(onClick = onTogglePlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(id = R.string.cd_play_pause),
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(id = R.string.cd_share_track),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (playerState.lyrics.isNotBlank()) {
                Spacer(modifier = Modifier.height(18.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "PAROLES GÉNÉRÉES PAR L'IA",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = playerState.lyrics,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

fun formatMillis(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%02d:%02d".format(min, sec)
}
