package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Rich multi-layer procedural IC engine sound synthesizer (zero external audio files).
 * Layers:
 *  - Deep combustion thump (4-Stroke every 720°) vs sharp metallic pop (2-Stroke every 360°)
 *  - Valve train / mechanical tick synced to firing events
 *  - Exhaust air chuff (band-limited noise)
 *  - Gear whine harmonic scaled by engaged gearbox output speed
 *  - Continuous RPM-tracked engine drone
 */
class EngineSoundSynthesizer {
    private val sampleRate = 22050
    private val bufferSamples = 512

    @Volatile private var running = false
    @Volatile private var enabled = false
    @Volatile private var isPlayingSim = true
    @Volatile private var rpm = 60f
    @Volatile private var engineType = EngineType.FOUR_STROKE
    @Volatile private var volume = 0.72f
    @Volatile private var clutchEngaged = true
    @Volatile private var gearRatio = 2.8f

    private var audioTrack: AudioTrack? = null
    private var synthThread: Thread? = null

    fun updateParams(
        soundEnabled: Boolean,
        simPlaying: Boolean,
        currentRpm: Float,
        type: EngineType,
        vol: Float,
        isClutchEngaged: Boolean = true,
        selectedGearRatio: Float = 2.8f
    ) {
        enabled = soundEnabled
        isPlayingSim = simPlaying
        rpm = currentRpm
        engineType = type
        volume = vol.coerceIn(0f, 1f)
        clutchEngaged = isClutchEngaged
        gearRatio = selectedGearRatio
    }

    /** Short metallic click/chime feedback when tapping a 3D part */
    @Volatile private var pendingPing = false
    @Volatile private var pingFreq = 620.0

    fun playPartSelectPing(isFourStrokeOnly: Boolean = false) {
        pingFreq = if (isFourStrokeOnly) 740.0 else 560.0
        pendingPing = true
    }

    fun start() {
        if (running) return
        running = true

        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(bufferSamples * 4)

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            running = false
            return
        }

        audioTrack = track
        try {
            track.play()
        } catch (_: Throwable) {
            release()
            return
        }

        synthThread = Thread({
            val samples = ShortArray(bufferSamples)
            val random = Random(42)
            var cyclePhase = 0.0
            var tonePhase = 0.0
            var gearPhase = 0.0
            var pingPhase = 0.0
            var pingTime = 10.0
            var noiseState = 0.0
            var smoothRpm = rpm.toDouble()
            var firePulseTime = 10.0
            var valveTickTime = 10.0

            while (running) {
                val playPing = pendingPing
                if (playPing) {
                    pendingPing = false
                    pingTime = 0.0
                }

                val activeEngine = enabled && isPlayingSim && volume > 0.001f
                if (!activeEngine && pingTime > 0.35) {
                    samples.fill(0)
                    try {
                        track.write(samples, 0, samples.size)
                    } catch (_: Throwable) {
                        break
                    }
                    Thread.sleep(16)
                    continue
                }

                val isTwoStroke = engineType == EngineType.TWO_STROKE
                val targetRpm = rpm.toDouble().coerceIn(10.0, 6500.0)
                val dt = 1.0 / sampleRate

                for (i in 0 until bufferSamples) {
                    var mix = 0.0

                    if (activeEngine) {
                        smoothRpm += (targetRpm - smoothRpm) * 0.003

                        // Firing rate: 4-stroke fires every 2 crank turns, 2-stroke every 1 turn
                        val firingsPerSec = if (isTwoStroke) {
                            (smoothRpm / 60.0).coerceAtLeast(0.45)
                        } else {
                            (smoothRpm / 120.0).coerceAtLeast(0.28)
                        }

                        val prevPhase = cyclePhase
                        cyclePhase += firingsPerSec * dt
                        firePulseTime += dt
                        valveTickTime += dt

                        if (cyclePhase >= 1.0) {
                            cyclePhase -= 1.0
                            firePulseTime = 0.0
                        }
                        // 4-Stroke mechanical valve click halfway between combustions
                        if (!isTwoStroke && prevPhase < 0.5 && cyclePhase >= 0.5) {
                            valveTickTime = 0.0
                        }

                        val rpmNorm = (smoothRpm / 6000.0).coerceIn(0.0, 1.0)
                        val baseFreq = if (isTwoStroke) {
                            132.0 + rpmNorm * 225.0
                        } else {
                            58.0 + rpmNorm * 125.0
                        }

                        tonePhase += (2.0 * PI * baseFreq) * dt
                        if (tonePhase > 2.0 * PI * 100.0) tonePhase -= 2.0 * PI * 100.0

                        // Gear train hum proportional to output speed
                        val outRpm = if (clutchEngaged && gearRatio > 0f) smoothRpm / gearRatio else 0.0
                        val gearFreq = 180.0 + (outRpm / 6000.0) * 680.0
                        gearPhase += (2.0 * PI * gearFreq) * dt
                        if (gearPhase > 2.0 * PI * 100.0) gearPhase -= 2.0 * PI * 100.0

                        // Filtered noise for exhaust chuff & intake hiss
                        val white = random.nextDouble(-1.0, 1.0)
                        val lpAlpha = if (isTwoStroke) 0.32 else 0.14
                        noiseState += lpAlpha * (white - noiseState)

                        val decayRate = if (isTwoStroke) 26.0 + rpmNorm * 20.0 else 15.0 + rpmNorm * 15.0
                        val pulseEnv = exp(-firePulseTime * decayRate)
                        val sparkSnap = exp(-firePulseTime * 190.0) * (if (isTwoStroke) 0.42 else 0.25)

                        val thump = sin(tonePhase * if (isTwoStroke) 1.0 else 0.82) * pulseEnv * 0.75
                        val harmonic = sin(tonePhase * 2.04) * pulseEnv * (if (isTwoStroke) 0.42 else 0.20)
                        val exhaustChuff = noiseState * (pulseEnv * 0.62 + 0.07 * rpmNorm)
                        val valveClick = if (!isTwoStroke) exp(-valveTickTime * 160.0) * white * 0.22 else 0.0
                        val gearWhine = if (outRpm > 40.0) sin(gearPhase) * 0.055 * (outRpm / 6000.0) else 0.0
                        val drone = sin(tonePhase * 0.5) * (0.09 + rpmNorm * 0.18)

                        mix += (thump + harmonic + sparkSnap + exhaustChuff + valveClick + gearWhine + drone) *
                            volume * (0.58 + rpmNorm * 0.34)
                    }

                    // UI selection ping sound
                    if (pingTime < 0.28) {
                        pingTime += dt
                        pingPhase += 2.0 * PI * pingFreq * dt
                        val pEnv = exp(-pingTime * 18.0)
                        mix += sin(pingPhase) * pEnv * 0.24
                    }

                    samples[i] = (mix.coerceIn(-0.95, 0.95) * 32000.0).toInt().toShort()
                }

                try {
                    track.write(samples, 0, samples.size)
                } catch (_: Throwable) {
                    break
                }
            }
        }, "EngineSoundSynth").apply {
            isDaemon = true
            start()
        }
    }

    fun release() {
        running = false
        try {
            synthThread?.join(200)
        } catch (_: Throwable) {
        }
        synthThread = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Throwable) {
        }
        audioTrack = null
    }
}
