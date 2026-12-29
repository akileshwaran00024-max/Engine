package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LabelOff
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VoiceOverOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EngineCatalog
import com.example.engine.EnginePartId
import com.example.engine.EngineType
import com.example.engine.EngineUiState
import com.example.engine.StudioTab
import com.example.gl.CameraPreset
import com.example.gl.ProjectedLabel
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioPrimary
import com.example.ui.theme.StudioSecondary
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTertiary
import kotlin.math.roundToInt

/** Sleek floating website-style glass navigation bar */
@Composable
fun StudioTopBar(
    engineType: EngineType,
    isSoundEnabled: Boolean,
    isVoiceEnabled: Boolean,
    showLabels: Boolean,
    onSelectEngineType: (EngineType) -> Unit,
    onToggleSound: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleLabels: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        color = StudioSurface.copy(alpha = 0.80f),
        border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.85f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 4-Stroke / 2-Stroke segmented pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A111F).copy(alpha = 0.72f))
                    .padding(2.dp)
            ) {
                EngineType.entries.forEach { type ->
                    val selected = type == engineType
                    Box(
                        modifier = Modifier
                            .testTag("mode_${type.name.lowercase()}")
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) {
                                    if (type == EngineType.FOUR_STROKE) StudioPrimary else StudioSecondary
                                } else Color.Transparent
                            )
                            .clickable { onSelectEngineType(type) }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = type.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                            color = if (selected) Color(0xFF07121E) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Quick toggles: Labels, Voice Narration (TTS), Engine Sound
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleLabels,
                    modifier = Modifier.testTag("toggle_labels_button")
                ) {
                    Icon(
                        imageVector = if (showLabels) Icons.Filled.Label else Icons.Filled.LabelOff,
                        contentDescription = "Toggle 3D part labels",
                        tint = if (showLabels) StudioPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onToggleVoice,
                    modifier = Modifier.testTag("toggle_voice_button")
                ) {
                    Icon(
                        imageVector = if (isVoiceEnabled) Icons.Filled.RecordVoiceOver else Icons.Filled.VoiceOverOff,
                        contentDescription = "Toggle spoken voice guide",
                        tint = if (isVoiceEnabled) StudioSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onToggleSound,
                    modifier = Modifier.testTag("top_sound_button")
                ) {
                    Icon(
                        imageVector = if (isSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Toggle engine sound",
                        tint = if (isSoundEnabled) StudioTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

/** Floating interactive 3D callout pills projected directly onto live moving parts */
@Composable
fun FloatingPartLabelsLayer(
    labels: List<ProjectedLabel>,
    selectedPartId: EnginePartId?,
    onSelectPart: (EnginePartId) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        labels.forEach { item ->
            val active = item.partId == selectedPartId
            val x = (item.normX * wPx).roundToInt() - 42
            val y = (item.normY * hPx).roundToInt() - 14
            Surface(
                modifier = Modifier
                    .offset { IntOffset(x.coerceIn(6, (wPx - 110).toInt().coerceAtLeast(6)), y.coerceIn(58, (hPx - 140).toInt().coerceAtLeast(58))) }
                    .clickable { onSelectPart(item.partId) },
                shape = RoundedCornerShape(10.dp),
                color = if (active) item.partId.accentColor.copy(alpha = 0.92f)
                else Color(0xFF0A1221).copy(alpha = 0.72f),
                border = BorderStroke(
                    width = if (active) 1.5.dp else 1.dp,
                    color = item.partId.accentColor.copy(alpha = if (active) 1f else 0.75f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (active) Color(0xFF07121E) else item.partId.accentColor)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (active) Color(0xFF07121E) else Color(0xFFEBF2FA),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/** Compact floating telemetry corners (Stroke Phase left, Digital RPM right) */
@Composable
fun ViewportTelemetryOverlay(
    state: EngineUiState,
    onSelectPart: (EnginePartId) -> Unit,
    modifier: Modifier = Modifier
) {
    val phase = state.currentStroke
    Box(modifier = modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
        // Stroke phase pill
        Surface(
            modifier = Modifier.align(Alignment.TopStart),
            shape = RoundedCornerShape(12.dp),
            color = StudioSurface.copy(alpha = 0.74f),
            border = BorderStroke(1.dp, phase.color.copy(alpha = 0.65f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(phase.color)
                )
                Spacer(Modifier.width(6.dp))
                Column {
                    Text(
                        text = phase.shortTitle.uppercase(),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                        color = phase.color,
                        maxLines = 1
                    )
                    Text(
                        text = "${state.crankAngleDeg.roundToInt()}° / ${state.engineType.cycleDegrees.roundToInt()}°",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Digital RPM chip
        Surface(
            modifier = Modifier.align(Alignment.TopEnd),
            shape = RoundedCornerShape(12.dp),
            color = StudioSurface.copy(alpha = 0.74f),
            border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.85f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${state.rpm.roundToInt()} RPM",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    color = StudioPrimary
                )
                Text(
                    text = "OUT ${state.outputRpm.roundToInt()} • ${if (state.isClutchEngaged) state.selectedGear.shortLabel else "OFF"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = if (state.outputRpm > 0.5f) StudioTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Power Flow Breadcrumb when active
        if (state.isPowerFlowActive) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = StudioSurface.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, StudioSecondary.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EngineCatalog.powerFlowSteps.forEachIndexed { idx, step ->
                        val active = idx == state.powerFlowStep
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) step.color.copy(alpha = 0.25f) else Color.Transparent,
                            border = if (active) BorderStroke(1.dp, step.color) else null,
                            modifier = Modifier.clickable { onSelectPart(step.partId) }
                        ) {
                            Text(
                                text = step.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (active) step.color else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                maxLines = 1
                            )
                        }
                        if (idx < EngineCatalog.powerFlowSteps.lastIndex) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = if (active) StudioSecondary else StudioOutline,
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .size(11.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Website-style compact floating bottom dock: Camera Presets + Quick Playback + Panel Buttons */
@Composable
fun FloatingWebsiteDock(
    state: EngineUiState,
    onTogglePlay: () -> Unit,
    onStepStroke: () -> Unit,
    onSelectPreset: (CameraPreset) -> Unit,
    onSelectTab: (StudioTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Horizontal Camera Angle Presets Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CameraPreset.entries.forEach { preset ->
                val active = preset == state.activeCameraPreset
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) StudioPrimary.copy(alpha = 0.25f) else StudioSurface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, if (active) StudioPrimary else StudioOutline.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .testTag("cam_${preset.name.lowercase()}")
                        .clickable { onSelectPreset(preset) }
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (active) StudioPrimary else Color(0xFFD5E1EE),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Main Floating Toolbar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, StudioOutline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.testTag("dock_play_pause")
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = if (state.isPlaying) StudioSecondary else StudioPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(
                        onClick = onStepStroke,
                        modifier = Modifier.testTag("dock_step")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Step next stroke",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Drawer Tab Triggers (Studio / Compare / Parts)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    StudioTab.entries.forEach { tab ->
                        val active = state.isDrawerOpen && state.activeTab == tab
                        val icon = when (tab) {
                            StudioTab.CONTROLS -> Icons.Filled.Tune
                            StudioTab.COMPARE -> Icons.Filled.CompareArrows
                            StudioTab.PARTS -> Icons.Outlined.Info
                        }
                        Surface(
                            modifier = Modifier
                                .testTag("dock_tab_${tab.name.lowercase()}")
                                .clickable { onSelectTab(tab) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) StudioPrimary else StudioSurfaceVariant,
                            border = BorderStroke(1.dp, if (active) StudioPrimary else StudioOutline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (active) Color(0xFF07121E) else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                    color = if (active) Color(0xFF07121E) else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PartExplanationCard(
    partId: EnginePartId?,
    onSpeakAgain: (EnginePartId) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = partId != null,
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
        modifier = modifier
    ) {
        partId?.let { id ->
            val info = EngineCatalog.infoFor(id)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = StudioSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.3.dp, id.accentColor.copy(alpha = 0.85f)),
                tonalElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("part_explanation_card")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(id.accentColor)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = id.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = id.category.uppercase() +
                                    when {
                                        id.fourStrokeOnly -> " • 4-STROKE ONLY"
                                        id.twoStrokeOnly -> " • 2-STROKE ONLY"
                                        else -> ""
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = id.accentColor
                            )
                        }
                        FilledTonalButton(
                            onClick = { onSpeakAgain(id) },
                            modifier = Modifier.height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = id.accentColor.copy(alpha = 0.22f),
                                contentColor = id.accentColor
                            )
                        ) {
                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Listen", style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp))
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_part_card_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close explanation",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    ExplanationLine(Icons.Filled.Visibility, "What it looks like", info.looksLike, StudioPrimary)
                    Spacer(Modifier.height(6.dp))
                    ExplanationLine(Icons.Filled.Bolt, "What it does", info.whatItDoes, StudioSecondary)
                    Spacer(Modifier.height(6.dp))
                    ExplanationLine(Icons.Filled.Link, "What it connects to", info.connectsTo, StudioTertiary)
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StudioSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = Color(0xFFFDE047),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(info.tip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExplanationLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    tint: Color
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(15.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp), color = tint)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
