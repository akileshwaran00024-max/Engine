package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.EngineUiState
import com.example.engine.EngineViewModel
import com.example.engine.StudioTab
import com.example.gl.EngineGLView
import com.example.ui.ComparePanel
import com.example.ui.ControlsPanel
import com.example.ui.FloatingPartLabelsLayer
import com.example.ui.FloatingWebsiteDock
import com.example.ui.PartExplanationCard
import com.example.ui.PartsGuidePanel
import com.example.ui.StudioTabSelector
import com.example.ui.StudioTopBar
import com.example.ui.ViewportTelemetryOverlay
import com.example.ui.theme.EngineStudioTheme
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface

class MainActivity : ComponentActivity() {
    private val viewModel: EngineViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            EngineStudioTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                EngineStudioScreen(state = state, viewModel = viewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.pauseAudio()
    }

    override fun onResume() {
        super.onResume()
        viewModel.resumeAudio()
    }
}

@Composable
private fun EngineStudioScreen(
    state: EngineUiState,
    viewModel: EngineViewModel
) {
    BackHandler(enabled = state.selectedPartId != null) {
        viewModel.selectPart(null)
    }
    BackHandler(enabled = state.selectedPartId == null && state.isDrawerOpen) {
        viewModel.setDrawerOpen(false)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground)
    ) {
        // FULL-SCREEN 100% BLEED 3D WEBSITE-STYLE CANVAS
        EngineGLView(
            renderParams = state.toRenderParams(),
            stepTrigger = state.stepTrigger,
            cameraPresetRequest = state.activeCameraPreset to state.cameraPresetSeq,
            onPartTapped = { part -> viewModel.selectPart(part) },
            onTelemetry = viewModel::onTelemetry,
            modifier = Modifier.fillMaxSize()
        )

        // INTERACTIVE 3D-PROJECTED FLOATING LABELS OVER MOVING PARTS
        if (state.showLabels && !state.isDrawerOpen) {
            FloatingPartLabelsLayer(
                labels = state.labels,
                selectedPartId = state.selectedPartId,
                onSelectPart = { part -> viewModel.selectPart(part) },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Safe-area HUD & floating glass chrome
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            val isWideScreen = maxWidth >= 680.dp
            val sheetHeight = (maxHeight * 0.54f).coerceAtLeast(280.dp)

            Column(modifier = Modifier.fillMaxSize()) {
                // Sleek floating top bar
                StudioTopBar(
                    engineType = state.engineType,
                    isSoundEnabled = state.isSoundEnabled,
                    isVoiceEnabled = state.isVoiceEnabled,
                    showLabels = state.showLabels,
                    onSelectEngineType = viewModel::setEngineType,
                    onToggleSound = viewModel::toggleSound,
                    onToggleVoice = viewModel::toggleVoice,
                    onToggleLabels = viewModel::toggleLabels
                )

                // Middle open 3D stage with minimal corner telemetry
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    ViewportTelemetryOverlay(
                        state = state,
                        onSelectPart = { part -> viewModel.selectPart(part) },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Part Explanation Card floats above the bottom dock
                    PartExplanationCard(
                        partId = state.selectedPartId,
                        onSpeakAgain = { id -> viewModel.speakPartAgain(id) },
                        onDismiss = { viewModel.selectPart(null) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .let { if (isWideScreen) it.width(420.dp) else it }
                    )

                    // Expandable floating glass drawer (side on wide screens, sheet on phones)
                    if (isWideScreen) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.isDrawerOpen,
                            enter = slideInHorizontally { it } + fadeIn(),
                            exit = slideOutHorizontally { it } + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(10.dp)
                        ) {
                            DrawerSurface(
                                state = state,
                                viewModel = viewModel,
                                modifier = Modifier
                                    .width(356.dp)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.isDrawerOpen,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            DrawerSurface(
                                state = state,
                                viewModel = viewModel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(sheetHeight)
                            )
                        }
                    }
                }

                // Sleek floating bottom website toolbar
                FloatingWebsiteDock(
                    state = state,
                    onTogglePlay = viewModel::togglePlayPause,
                    onStepStroke = viewModel::stepNextStroke,
                    onSelectPreset = viewModel::selectCameraPreset,
                    onSelectTab = viewModel::setTab
                )
            }
        }
    }
}

@Composable
private fun DrawerSurface(
    state: EngineUiState,
    viewModel: EngineViewModel,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = StudioSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, StudioOutline),
        tonalElevation = 12.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.activeTab.label.uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = { viewModel.setDrawerOpen(false) }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close drawer",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            StudioTabSelector(
                activeTab = state.activeTab,
                onSelectTab = { tab ->
                    if (tab == state.activeTab) viewModel.setDrawerOpen(false)
                    else viewModel.setTab(tab)
                }
            )
            HorizontalDivider(color = StudioOutline, thickness = 1.dp)

            Box(modifier = Modifier.weight(1f)) {
                when (state.activeTab) {
                    StudioTab.CONTROLS -> ControlsPanel(
                        state = state,
                        onTogglePlay = viewModel::togglePlayPause,
                        onStepStroke = viewModel::stepNextStroke,
                        onSetRpm = viewModel::setRpm,
                        onToggleSlowMo = viewModel::toggleSlowMotion,
                        onToggleCutaway = viewModel::toggleCutaway,
                        onSetExploded = viewModel::setExplodedAmount,
                        onToggleClutch = viewModel::toggleClutch,
                        onSelectGear = viewModel::selectGear,
                        onTogglePowerFlow = viewModel::togglePowerFlow,
                        onToggleSound = viewModel::toggleSound,
                        onSetVolume = viewModel::setSoundVolume
                    )
                    StudioTab.COMPARE -> ComparePanel(
                        currentType = state.engineType,
                        onSwitchType = viewModel::setEngineType
                    )
                    StudioTab.PARTS -> PartsGuidePanel(
                        selectedPartId = state.selectedPartId,
                        onSelectPart = { id -> viewModel.selectPart(id) }
                    )
                }
            }
        }
    }
}
