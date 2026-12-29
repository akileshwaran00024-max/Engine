package com.example.engine

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.gl.CameraPreset
import com.example.gl.EngineRenderParams
import com.example.gl.ProjectedLabel
import com.example.gl.TelemetrySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EngineUiState(
    val engineType: EngineType = EngineType.FOUR_STROKE,
    val isPlaying: Boolean = true,
    val rpm: Float = 42f,
    val isSlowMotion: Boolean = true,
    val isCutaway: Boolean = true,
    val explodedAmount: Float = 0f,
    val isClutchEngaged: Boolean = true,
    val selectedGear: GearRatio = GearRatio.FIRST,
    val isPowerFlowActive: Boolean = false,
    val isSoundEnabled: Boolean = false,
    val isVoiceEnabled: Boolean = true,
    val showLabels: Boolean = true,
    val soundVolume: Float = 0.72f,
    val selectedPartId: EnginePartId? = null,
    val activeTab: StudioTab = StudioTab.CONTROLS,
    val isDrawerOpen: Boolean = false,
    val crankAngleDeg: Float = 42f,
    val outputRpm: Float = 15f,
    val powerFlowStep: Int = 0,
    val labels: List<ProjectedLabel> = emptyList(),
    val stepTrigger: Int = 0,
    val activeCameraPreset: CameraPreset = CameraPreset.HERO,
    val cameraPresetSeq: Int = 0
) {
    val currentStroke: StrokePhase
        get() = if (engineType == EngineType.FOUR_STROKE) {
            when {
                crankAngleDeg < 180f -> StrokePhase.INTAKE
                crankAngleDeg < 360f -> StrokePhase.COMPRESSION
                crankAngleDeg < 540f -> StrokePhase.POWER
                else -> StrokePhase.EXHAUST
            }
        } else {
            if (crankAngleDeg < 180f) StrokePhase.TWO_STROKE_POWER_EXHAUST
            else StrokePhase.TWO_STROKE_INTAKE_COMPRESS
        }

    fun toRenderParams(): EngineRenderParams = EngineRenderParams(
        engineType = engineType,
        isPlaying = isPlaying,
        rpm = rpm,
        isCutaway = isCutaway,
        explodedAmount = explodedAmount,
        isClutchEngaged = isClutchEngaged,
        selectedGear = selectedGear,
        isPowerFlowActive = isPowerFlowActive,
        selectedPartId = selectedPartId,
        showLabels = showLabels
    )
}

class EngineViewModel(app: Application) : AndroidViewModel(app) {
    private val _uiState = MutableStateFlow(EngineUiState())
    val uiState: StateFlow<EngineUiState> = _uiState.asStateFlow()

    val soundSynth = EngineSoundSynthesizer()
    private val narrator = PartVoiceNarrator(app.applicationContext)

    init {
        soundSynth.start()
        narrator.enabled = _uiState.value.isVoiceEnabled
        syncAudio()
    }

    private fun syncAudio() {
        val s = _uiState.value
        soundSynth.updateParams(
            soundEnabled = s.isSoundEnabled,
            simPlaying = s.isPlaying,
            currentRpm = s.rpm,
            type = s.engineType,
            vol = s.soundVolume,
            isClutchEngaged = s.isClutchEngaged,
            selectedGearRatio = s.selectedGear.ratio
        )
    }

    fun setEngineType(type: EngineType) {
        _uiState.update { state ->
            val nextPart = state.selectedPartId?.let { id ->
                if ((type == EngineType.TWO_STROKE && id.fourStrokeOnly) ||
                    (type == EngineType.FOUR_STROKE && id.twoStrokeOnly)
                ) null else id
            }
            state.copy(
                engineType = type,
                selectedPartId = nextPart,
                crankAngleDeg = state.crankAngleDeg % type.cycleDegrees
            )
        }
        soundSynth.playPartSelectPing(type == EngineType.FOUR_STROKE)
        syncAudio()
    }

    fun togglePlayPause() {
        _uiState.update { it.copy(isPlaying = !it.isPlaying) }
        syncAudio()
    }

    fun stepNextStroke() {
        val nextPhase = _uiState.value.currentStroke
        _uiState.update { it.copy(isPlaying = false, stepTrigger = it.stepTrigger + 1) }
        soundSynth.playPartSelectPing()
        if (_uiState.value.isVoiceEnabled) {
            narrator.speakStroke(nextPhase)
        }
        syncAudio()
    }

    fun setRpm(rpm: Float) {
        val clamped = rpm.coerceIn(10f, 6000f)
        _uiState.update { it.copy(rpm = clamped, isSlowMotion = clamped <= 120f) }
        syncAudio()
    }

    fun toggleSlowMotion() {
        _uiState.update { state ->
            val goSlow = !state.isSlowMotion
            state.copy(isSlowMotion = goSlow, rpm = if (goSlow) 36f else 1800f)
        }
        syncAudio()
    }

    fun toggleCutaway() {
        _uiState.update { it.copy(isCutaway = !it.isCutaway) }
    }

    fun setExplodedAmount(amount: Float) {
        _uiState.update { it.copy(explodedAmount = amount.coerceIn(0f, 1f)) }
    }

    fun toggleClutch() {
        _uiState.update { it.copy(isClutchEngaged = !it.isClutchEngaged) }
        soundSynth.playPartSelectPing()
        syncAudio()
    }

    fun selectGear(gear: GearRatio) {
        _uiState.update { it.copy(selectedGear = gear) }
        soundSynth.playPartSelectPing()
        syncAudio()
    }

    fun togglePowerFlow() {
        _uiState.update { it.copy(isPowerFlowActive = !it.isPowerFlowActive) }
    }

    fun toggleSound() {
        _uiState.update { it.copy(isSoundEnabled = !it.isSoundEnabled) }
        syncAudio()
    }

    fun toggleVoice() {
        _uiState.update {
            val next = !it.isVoiceEnabled
            narrator.enabled = next
            if (!next) narrator.stop()
            it.copy(isVoiceEnabled = next)
        }
    }

    fun toggleLabels() {
        _uiState.update { it.copy(showLabels = !it.showLabels) }
    }

    fun setSoundVolume(vol: Float) {
        _uiState.update { it.copy(soundVolume = vol.coerceIn(0f, 1f)) }
        syncAudio()
    }

    fun selectPart(partId: EnginePartId?, speakAloud: Boolean = true) {
        _uiState.update { state ->
            val nextType = when {
                partId != null && partId.fourStrokeOnly && state.engineType != EngineType.FOUR_STROKE -> EngineType.FOUR_STROKE
                partId != null && partId.twoStrokeOnly && state.engineType != EngineType.TWO_STROKE -> EngineType.TWO_STROKE
                else -> state.engineType
            }
            state.copy(
                selectedPartId = partId,
                engineType = nextType,
                isDrawerOpen = if (partId != null) false else state.isDrawerOpen
            )
        }
        if (partId != null) {
            soundSynth.playPartSelectPing(partId.fourStrokeOnly)
            if (speakAloud && _uiState.value.isVoiceEnabled) {
                narrator.speakPart(partId)
            }
        } else {
            narrator.stop()
        }
        syncAudio()
    }

    fun speakPartAgain(partId: EnginePartId) {
        soundSynth.playPartSelectPing(partId.fourStrokeOnly)
        narrator.enabled = true
        _uiState.update { it.copy(isVoiceEnabled = true) }
        narrator.speakPart(partId)
    }

    fun setTab(tab: StudioTab) {
        _uiState.update {
            val sameAndOpen = it.isDrawerOpen && it.activeTab == tab
            it.copy(
                activeTab = tab,
                isDrawerOpen = !sameAndOpen,
                selectedPartId = if (!sameAndOpen) null else it.selectedPartId
            )
        }
    }

    fun setDrawerOpen(open: Boolean) {
        _uiState.update { it.copy(isDrawerOpen = open) }
    }

    fun selectCameraPreset(preset: CameraPreset) {
        _uiState.update {
            it.copy(activeCameraPreset = preset, cameraPresetSeq = it.cameraPresetSeq + 1)
        }
    }

    fun resetCamera() {
        selectCameraPreset(CameraPreset.HERO)
    }

    fun onTelemetry(snapshot: TelemetrySnapshot) {
        _uiState.update {
            it.copy(
                crankAngleDeg = snapshot.crankAngleDeg,
                outputRpm = snapshot.outputRpm,
                powerFlowStep = snapshot.powerFlowStep,
                labels = snapshot.labels
            )
        }
    }

    fun pauseAudio() {
        soundSynth.updateParams(false, false, _uiState.value.rpm, _uiState.value.engineType, _uiState.value.soundVolume)
        narrator.stop()
    }

    fun resumeAudio() {
        syncAudio()
    }

    override fun onCleared() {
        super.onCleared()
        soundSynth.release()
        narrator.release()
    }
}
