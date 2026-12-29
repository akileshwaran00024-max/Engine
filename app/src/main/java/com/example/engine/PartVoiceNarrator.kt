package com.example.engine

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Offline Android Text-to-Speech narrator that reads out each engine part's name,
 * everyday analogy, and mechanical connections when tapped.
 */
class PartVoiceNarrator(context: Context) {
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile var enabled = true

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale.US)
                    ready = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                    tts?.setSpeechRate(0.98f)
                    tts?.setPitch(1.02f)
                }
            }
        } catch (_: Throwable) {
            ready = false
        }
    }

    fun speakPart(partId: EnginePartId) {
        if (!enabled || !ready) return
        val info = EngineCatalog.infoFor(partId)
        val script = "${partId.displayName}. ${info.whatItDoes} ${info.connectsTo}"
        try {
            tts?.speak(script, TextToSpeech.QUEUE_FLUSH, null, "part_${partId.name}")
        } catch (_: Throwable) {
        }
    }

    fun speakStroke(phase: StrokePhase) {
        if (!enabled || !ready) return
        val script = "${phase.title}. ${phase.simpleSummary}"
        try {
            tts?.speak(script, TextToSpeech.QUEUE_FLUSH, null, "stroke_${phase.name}")
        } catch (_: Throwable) {
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ready = false
    }
}
