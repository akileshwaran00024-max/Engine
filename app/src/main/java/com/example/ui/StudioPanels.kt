package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EngineCatalog
import com.example.engine.EnginePartId
import com.example.engine.EngineType
import com.example.engine.EngineUiState
import com.example.engine.GearRatio
import com.example.engine.StudioTab
import com.example.ui.theme.ClutchDisengagedColor
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioPrimary
import com.example.ui.theme.StudioSecondary
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceVariant
import com.example.ui.theme.StudioTertiary
import kotlin.math.pow
import kotlin.math.roundToInt

/** Piecewise slider mapping 0..1 smoothly from 10..60 RPM slow-mo up to 6000 RPM */
private fun sliderToRpm(fraction: Float): Float {
    val f = fraction.coerceIn(0f, 1f)
    return if (f <= 0.45f) {
        10f + (f / 0.45f) * 50f // 10..60 RPM inspection zone
    } else {
        val hi = (f - 0.45f) / 0.55f
        60f + hi.pow(2.1f) * 5940f // 60..6000 RPM running zone
    }
}

private fun rpmToSlider(rpm: Float): Float {
    val r = rpm.coerceIn(10f, 6000f)
    return if (r <= 60f) {
        ((r - 10f) / 50f) * 0.45f
    } else {
        val hi = ((r - 60f) / 5940f).pow(1f / 2.1f)
        0.45f + hi * 0.55f
    }
}

@Composable
fun StudioTabSelector(
    activeTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val icon = when (tab) {
                StudioTab.CONTROLS -> Icons.Filled.Settings
                StudioTab.COMPARE -> Icons.Filled.CompareArrows
                StudioTab.PARTS -> Icons.Outlined.Info
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_${tab.name.lowercase()}")
                    .clickable { onSelectTab(tab) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) StudioPrimary.copy(alpha = 0.16f) else StudioSurfaceVariant,
                border = BorderStroke(1.dp, if (selected) StudioPrimary else StudioOutline)
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) StudioPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) StudioPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun ControlsPanel(
    state: EngineUiState,
    onTogglePlay: () -> Unit,
    onStepStroke: () -> Unit,
    onSetRpm: (Float) -> Unit,
    onToggleSlowMo: () -> Unit,
    onToggleCutaway: () -> Unit,
    onSetExploded: (Float) -> Unit,
    onToggleClutch: () -> Unit,
    onSelectGear: (GearRatio) -> Unit,
    onTogglePowerFlow: () -> Unit,
    onToggleSound: () -> Unit,
    onSetVolume: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Live Stroke Explanation Banner
        item {
            val phase = state.currentStroke
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = phase.color.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, phase.color.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Text(
                        text = "${phase.title}  •  ${phase.angleRange}",
                        style = MaterialTheme.typography.labelLarge,
                        color = phase.color
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = phase.simpleSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Playback Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("play_pause_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isPlaying) StudioSecondary else StudioPrimary,
                        contentColor = Color(0xFF0A1220)
                    )
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (state.isPlaying) "Pause" else "Play",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
                FilledTonalButton(
                    onClick = onStepStroke,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("step_stroke_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Step", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onToggleSlowMo,
                    modifier = Modifier
                        .weight(1.15f)
                        .height(48.dp)
                        .testTag("slow_motion_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (state.isSlowMotion) StudioPrimary.copy(alpha = 0.24f) else StudioSurfaceVariant,
                        contentColor = if (state.isSlowMotion) StudioPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(Icons.Filled.SlowMotionVideo, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Slow", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }

        // RPM Speed Slider Card
        item {
            ControlCard(title = "ENGINE SPEED", badge = "${state.rpm.roundToInt()} RPM", badgeColor = StudioPrimary) {
                Slider(
                    value = rpmToSlider(state.rpm),
                    onValueChange = { onSetRpm(sliderToRpm(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rpm_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioPrimary,
                        activeTrackColor = StudioPrimary,
                        inactiveTrackColor = StudioOutline
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("10 RPM Inspect", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("600", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("6000 RPM Max", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Drivetrain: Clutch Engage/Disengage & Gear Selector
        item {
            ControlCard(
                title = "CLUTCH & GEARBOX",
                badge = if (state.isClutchEngaged) "ENGAGED" else "DISENGAGED",
                badgeColor = if (state.isClutchEngaged) StudioTertiary else ClutchDisengagedColor
            ) {
                Button(
                    onClick = onToggleClutch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("clutch_toggle_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isClutchEngaged) StudioTertiary.copy(alpha = 0.22f)
                        else ClutchDisengagedColor.copy(alpha = 0.22f),
                        contentColor = if (state.isClutchEngaged) StudioTertiary else ClutchDisengagedColor
                    ),
                    border = BorderStroke(1.dp, if (state.isClutchEngaged) StudioTertiary else ClutchDisengagedColor)
                ) {
                    Text(
                        text = if (state.isClutchEngaged) "Clutch Engaged — Tap to Disengage" else "Clutch Disengaged — Tap to Engage",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GearRatio.entries.forEach { gear ->
                        val active = gear == state.selectedGear
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gear_${gear.shortLabel.lowercase()}")
                                .clickable { onSelectGear(gear) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) StudioTertiary else StudioSurface,
                            border = BorderStroke(1.dp, if (active) StudioTertiary else StudioOutline)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = gear.shortLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) Color(0xFF042619) else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (gear.ratio > 0f) "${gear.ratio}:1" else "Free",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = if (active) Color(0xFF042619) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.selectedGear.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // View & Learning Aids: Cutaway, Power Flow Tracer, Exploded View
        item {
            ControlCard(
                title = "3D VIEW & POWER FLOW",
                badge = "${(state.explodedAmount * 100).roundToInt()}% SPLIT",
                badgeColor = StudioSecondary
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onToggleCutaway,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cutaway_toggle_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (state.isCutaway) StudioPrimary.copy(alpha = 0.22f) else StudioSurface,
                            contentColor = if (state.isCutaway) StudioPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = if (state.isCutaway) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("X-Ray", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onTogglePowerFlow,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("power_flow_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (state.isPowerFlowActive) StudioSecondary.copy(alpha = 0.24f) else StudioSurface,
                            contentColor = if (state.isPowerFlowActive) StudioSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Power Flow", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Layers, contentDescription = null, tint = StudioSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exploded View", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
                Slider(
                    value = state.explodedAmount,
                    onValueChange = onSetExploded,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exploded_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioSecondary,
                        activeTrackColor = StudioSecondary,
                        inactiveTrackColor = StudioOutline
                    )
                )
            }
        }

        // Synthesized Sound Card
        item {
            ControlCard(
                title = "SYNTHESIZED SOUND",
                badge = if (state.isSoundEnabled) state.engineType.label.uppercase() else "MUTED",
                badgeColor = if (state.isSoundEnabled) StudioTertiary else MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onToggleSound,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("panel_sound_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (state.isSoundEnabled) StudioTertiary.copy(alpha = 0.24f) else StudioSurface,
                            contentColor = if (state.isSoundEnabled) StudioTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = if (state.isSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isSoundEnabled) "On" else "Off", style = MaterialTheme.typography.labelLarge)
                    }
                    Slider(
                        value = state.soundVolume,
                        onValueChange = onSetVolume,
                        enabled = state.isSoundEnabled,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("volume_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioTertiary,
                            activeTrackColor = StudioTertiary
                        )
                    )
                }
                Text(
                    text = if (state.engineType == EngineType.FOUR_STROKE)
                        "Deep rhythmic thump — fires once every 2 crank turns."
                    else
                        "Sharp buzzy pop — fires once every single crank turn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ComparePanel(
    currentType: EngineType,
    onSwitchType: (EngineType) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "4-Stroke vs. 2-Stroke",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Tap either button below to instantly switch the live 3D engine and compare them side by side.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EngineType.entries.forEach { type ->
                    val active = type == currentType
                    val accent = if (type == EngineType.FOUR_STROKE) StudioPrimary else StudioSecondary
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { onSwitchType(type) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) accent.copy(alpha = 0.22f) else StudioSurfaceVariant,
                        border = BorderStroke(1.dp, if (active) accent else StudioOutline)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "View ${type.label}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        items(EngineCatalog.comparisons) { row ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioSurfaceVariant,
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = row.topic.uppercase(),
                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.6.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioPrimary.copy(alpha = if (currentType == EngineType.FOUR_STROKE) 0.16f else 0.06f))
                                .padding(9.dp)
                        ) {
                            Text("4-STROKE", style = MaterialTheme.typography.labelSmall, color = StudioPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(row.fourStroke, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSecondary.copy(alpha = if (currentType == EngineType.TWO_STROKE) 0.16f else 0.06f))
                                .padding(9.dp)
                        ) {
                            Text("2-STROKE", style = MaterialTheme.typography.labelSmall, color = StudioSecondary)
                            Spacer(Modifier.height(2.dp))
                            Text(row.twoStroke, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = row.beginnerNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun PartsGuidePanel(
    selectedPartId: EnginePartId?,
    onSelectPart: (EnginePartId) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = "Tap any part to highlight it in 3D",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        items(EngineCatalog.parts) { info ->
            val id = info.id
            val active = id == selectedPartId
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("guide_part_${id.name.lowercase()}")
                    .clickable { onSelectPart(id) },
                shape = RoundedCornerShape(14.dp),
                color = if (active) id.accentColor.copy(alpha = 0.18f) else StudioSurfaceVariant,
                border = BorderStroke(1.dp, if (active) id.accentColor else StudioOutline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(id.accentColor)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = id.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = buildString {
                                append(id.category)
                                if (id.fourStrokeOnly) append(" • 4-Stroke Only")
                                if (id.twoStrokeOnly) append(" • 2-Stroke Only")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = if (active) id.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlCard(
    title: String,
    badge: String,
    badgeColor: Color,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudioSurfaceVariant,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.7.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}
