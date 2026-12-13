package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.PlayerUiState
import com.example.audio.SynthPreset
import com.example.ui.theme.LocalStudioAccents
import com.example.ui.theme.VisualizerStyle
import com.example.viewmodel.EditorDraftState
import kotlin.math.roundToInt

@Composable
fun AudioEditorScreen(
    draft: EditorDraftState,
    playerState: PlayerUiState,
    visualizerStyle: VisualizerStyle,
    onUpdateDraft: ((EditorDraftState) -> EditorDraftState) -> Unit,
    onToggleLaneStep: (lane: Int, stepIdx: Int) -> Unit,
    onToggleHiHatStep: (stepIdx: Int) -> Unit,
    onPreviewMix: () -> Unit,
    onSaveTrack: (publishToSocial: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalStudioAccents.current
    val bp = draft.blueprint
    val fx = bp.effects

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 740.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Éditeur Audio Intégré",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Séquenceur 16 pas, console de mixage, FX et découpe",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (draft.isRendering) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                }
            }

            // Metadata & Preview Bar
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.cardBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AlbumCoverArt(coverStyle = draft.coverStyle, size = 56.dp, cornerRadius = 12.dp)
                        OutlinedTextField(
                            value = draft.title,
                            onValueChange = { newTitle -> onUpdateDraft { it.copy(title = newTitle) } },
                            label = { Text("Titre du morceau") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_title_input")
                        )
                    }

                    // Cover style chips + Synth preset chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("cyber" to "Cyber", "lofi" to "Lo-Fi", "aurora" to "Aurore").forEach { (id, lbl) ->
                            FilterChip(
                                selected = draft.coverStyle == id,
                                onClick = { onUpdateDraft { it.copy(coverStyle = id) } },
                                label = { Text("Pochette $lbl") }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SynthPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = bp.synthPreset == preset,
                                onClick = {
                                    onUpdateDraft { it.copy(blueprint = it.blueprint.copy(synthPreset = preset)) }
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }

                    if (draft.lastRenderedPeaks.isNotEmpty()) {
                        LiveAudioVisualizer(
                            peaks = draft.lastRenderedPeaks,
                            progressRatio = if (playerState.trackId?.startsWith(draft.trackId) == true && playerState.durationMs > 0) {
                                (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 1f,
                            isPlaying = playerState.isPlaying && playerState.trackId?.startsWith(draft.trackId) == true,
                            style = visualizerStyle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPreviewMix,
                            enabled = !draft.isRendering,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_preview_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Aperçu")
                        }
                        OutlinedButton(
                            onClick = { onSaveTrack(false) },
                            enabled = !draft.isRendering,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_save_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Hors-ligne")
                        }
                        OutlinedButton(
                            onClick = { onSaveTrack(true) },
                            enabled = !draft.isRendering,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Publier")
                        }
                    }

                    if (!draft.lastStatusMessage.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.OfflinePin,
                                contentDescription = null,
                                tint = accents.badgeOffline,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = draft.lastStatusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = accents.badgeOffline
                            )
                        }
                    }
                }
            }

            // 16-Step Sequencer Grid
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.cardBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Séquenceur 16 Pas",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${bp.bpm} BPM • ${bp.musicalKey}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    SequencerLaneRow(
                        label = "Mélodie",
                        steps = bp.melodyNotes.map { if (it > 0) 1 else 0 },
                        activeColor = MaterialTheme.colorScheme.primary,
                        onToggle = { step -> onToggleLaneStep(0, step) }
                    )
                    SequencerLaneRow(
                        label = "Basse",
                        steps = bp.bassNotes.map { if (it > 0) 1 else 0 },
                        activeColor = MaterialTheme.colorScheme.tertiary,
                        onToggle = { step -> onToggleLaneStep(1, step) }
                    )
                    SequencerLaneRow(
                        label = "Kick",
                        steps = bp.kickSteps,
                        activeColor = MaterialTheme.colorScheme.secondary,
                        onToggle = { step -> onToggleLaneStep(2, step) }
                    )
                    SequencerLaneRow(
                        label = "Snare",
                        steps = bp.snareSteps,
                        activeColor = accents.glowSecondary,
                        onToggle = { step -> onToggleLaneStep(3, step) }
                    )
                    SequencerLaneRow(
                        label = "Hi-Hat",
                        steps = bp.hihatSteps,
                        activeColor = accents.glowPrimary,
                        onToggle = onToggleHiHatStep
                    )

                    EditorSliderRow(
                        label = "Tempo (BPM)",
                        valueText = "${bp.bpm}",
                        value = bp.bpm.toFloat(),
                        range = 60f..180f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(bpm = v.roundToInt())) }
                        }
                    )
                }
            }

            // 4-Channel Mixer
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.cardBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Console de Mixage (Niveaux)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    EditorSliderRow(
                        label = "Synthé Lead",
                        valueText = "${(fx.leadVolume * 100).roundToInt()}%",
                        value = fx.leadVolume,
                        range = 0f..1.4f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(leadVolume = v))) }
                        }
                    )
                    EditorSliderRow(
                        label = "Basse",
                        valueText = "${(fx.bassVolume * 100).roundToInt()}%",
                        value = fx.bassVolume,
                        range = 0f..1.4f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(bassVolume = v))) }
                        }
                    )
                    EditorSliderRow(
                        label = "Accords Pad",
                        valueText = "${(fx.chordsVolume * 100).roundToInt()}%",
                        value = fx.chordsVolume,
                        range = 0f..1.4f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(chordsVolume = v))) }
                        }
                    )
                    EditorSliderRow(
                        label = "Batterie",
                        valueText = "${(fx.drumsVolume * 100).roundToInt()}%",
                        value = fx.drumsVolume,
                        range = 0f..1.4f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(drumsVolume = v))) }
                        }
                    )
                }
            }

            // FX Rack & Trim
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, accents.cardBorder, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Effets Audio & Découpe (Trim)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    EditorSliderRow(
                        label = "Réverbération",
                        valueText = "${(fx.reverbMix * 100).roundToInt()}%",
                        value = fx.reverbMix,
                        range = 0f..1f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(reverbMix = v))) }
                        }
                    )
                    EditorSliderRow(
                        label = "Écho / Delay",
                        valueText = "${(fx.echoMix * 100).roundToInt()}%",
                        value = fx.echoMix,
                        range = 0f..1f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(echoMix = v))) }
                        }
                    )
                    EditorSliderRow(
                        label = "Brillance (Filtre)",
                        valueText = "${(fx.brightness * 100).roundToInt()}%",
                        value = fx.brightness,
                        range = 0.2f..1f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(brightness = v))) }
                        }
                    )
                    EditorSliderRow(
                        label = "Boost Basses",
                        valueText = "${(fx.bassBoost * 100).roundToInt()}%",
                        value = fx.bassBoost,
                        range = 0f..1f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(bassBoost = v))) }
                        }
                    )
                    EditorSliderRow(
                        label = "Découpe Début",
                        valueText = "${(fx.trimStartRatio * 100).roundToInt()}%",
                        value = fx.trimStartRatio,
                        range = 0f..0.4f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(trimStartRatio = v))) }
                        }
                    )
                    EditorSliderRow(
                        label = "Découpe Fin",
                        valueText = "${(fx.trimEndRatio * 100).roundToInt()}%",
                        value = fx.trimEndRatio,
                        range = 0.6f..1f,
                        onValueChange = { v ->
                            onUpdateDraft { it.copy(blueprint = it.blueprint.copy(effects = fx.copy(trimEndRatio = v))) }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Fondu de sortie doux (Fade-Out)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = fx.fadeOutEnabled,
                            onCheckedChange = { checked ->
                                onUpdateDraft {
                                    it.copy(blueprint = it.blueprint.copy(effects = fx.copy(fadeOutEnabled = checked)))
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(96.dp))
        }
    }
}

@Composable
private fun SequencerLaneRow(
    label: String,
    steps: List<Int>,
    activeColor: Color,
    onToggle: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (idx in 0 until 16) {
                val isActive = steps.getOrElse(idx) { 0 } > 0
                val isBeatStart = idx % 4 == 0
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                isActive -> activeColor
                                isBeatStart -> MaterialTheme.colorScheme.surfaceVariant
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (isActive) activeColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onToggle(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
