package com.accessai.app.util

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Plays brief non-speech audio cues (earcons) so visually impaired users get
 * instant confirmation when the microphone opens, a photo is captured, or an error occurs.
 */
class AudioCueHelper {

    fun playListeningStart() {
        playTone(ToneGenerator.TONE_PROP_BEEP, durationMs = 110)
    }

    fun playCaptureSuccess() {
        playTone(ToneGenerator.TONE_PROP_ACK, durationMs = 160)
    }

    fun playError() {
        playTone(ToneGenerator.TONE_PROP_NACK, durationMs = 180)
    }

    private fun playTone(toneType: Int, durationMs: Int) {
        runCatching {
            val generator = ToneGenerator(AudioManager.STREAM_ACCESSIBILITY, 70)
            generator.startTone(toneType, durationMs)
            generator.release()
        }
    }
}
