package com.accessai.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Wrapper around Android [SpeechRecognizer] supporting both:
 * - Hands-free continuous voice listening (default for visually impaired users,
 *   automatically pausing while TTS speaks or when a text input field is focused).
 * - Manual push-to-talk fallback via the Speak button.
 */
class SpeechCommandManager(
    context: Context,
    private val listener: Listener,
) {

    interface Listener {
        fun onListeningStarted()
        fun onCommandRecognized(command: VoiceCommand, rawText: String)
        fun onListeningError(userMessage: String)
        fun onListeningEnded()
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var continuousEnabled = false
    private var isPausedExternally = false
    private var activeLanguageTag: String = Locale.getDefault().toLanguageTag()
    private var restartRunnable: Runnable? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun setContinuousMode(enabled: Boolean, languageTag: String = activeLanguageTag) {
        continuousEnabled = enabled
        activeLanguageTag = languageTag
        if (!enabled) {
            cancelPendingRestart()
        }
    }

    fun pauseForExternalEvent() {
        isPausedExternally = true
        cancelPendingRestart()
        stopListening()
    }

    fun resumeIfContinuous(delayMs: Long = 120L) {
        isPausedExternally = false
        if (!continuousEnabled) return
        if (delayMs <= 0L) {
            cancelPendingRestart()
            startListening(activeLanguageTag)
        } else {
            scheduleRestart(delayMs)
        }
    }

    fun startListening(languageTag: String = activeLanguageTag) {
        activeLanguageTag = languageTag
        isPausedExternally = false
        cancelPendingRestart()

        if (!isAvailable()) {
            listener.onListeningError(
                "Speech recognition is not available on this device. Please install or enable Google Speech Services.",
            )
            return
        }

        if (isListening) return

        runCatching {
            val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also {
                speechRecognizer = it
                it.setRecognitionListener(createRecognitionListener())
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 550L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 400L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 200L)
            }

            isListening = true
            listener.onListeningStarted()
            recognizer.startListening(intent)
        }.onFailure {
            isListening = false
            listener.onListeningEnded()
            if (continuousEnabled && !isPausedExternally) {
                scheduleRestart(400L)
            }
        }
    }

    fun stopListening() {
        cancelPendingRestart()
        if (isListening) {
            isListening = false
            runCatching { speechRecognizer?.cancel() }
            listener.onListeningEnded()
        }
    }

    fun destroy() {
        continuousEnabled = false
        cancelPendingRestart()
        stopListening()
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun scheduleRestart(delayMs: Long) {
        cancelPendingRestart()
        if (!continuousEnabled || isPausedExternally || isListening) return
        val runnable = Runnable {
            if (continuousEnabled && !isPausedExternally && !isListening) {
                startListening(activeLanguageTag)
            }
        }
        restartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelPendingRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
            isListening = false
        }

        override fun onError(error: Int) {
            isListening = false
            listener.onListeningEnded()

            val isSilenceOrNoMatch = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

            if (continuousEnabled && !isPausedExternally) {
                when {
                    error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        continuousEnabled = false
                        listener.onListeningError(mapErrorMessage(error))
                    }
                    isSilenceOrNoMatch -> {
                        // Silently re-arm fast in hands-free mode instead of repeating error speech.
                        scheduleRestart(120L)
                    }
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        scheduleRestart(350L)
                    }
                    error == SpeechRecognizer.ERROR_CLIENT -> Unit
                    else -> {
                        listener.onListeningError(mapErrorMessage(error))
                        scheduleRestart(800L)
                    }
                }
            } else if (error != SpeechRecognizer.ERROR_CLIENT) {
                listener.onListeningError(mapErrorMessage(error))
            }
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            listener.onListeningEnded()

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val bestText = matches.firstOrNull().orEmpty()

            val matchedCommand = matches
                .map { VoiceCommandParser.parse(it) }
                .firstOrNull { it != VoiceCommand.UNKNOWN }
                ?: VoiceCommand.UNKNOWN

            listener.onCommandRecognized(matchedCommand, bestText)
        }

        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun mapErrorMessage(errorCode: Int): String = when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Please try again."
        SpeechRecognizer.ERROR_CLIENT -> "Voice input cancelled."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice commands."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        -> "Network error during voice recognition. Check your connection or download offline speech data."
        SpeechRecognizer.ERROR_NO_MATCH -> "I did not understand that command. Try saying Describe surroundings, Read text, or Help."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice recognizer is busy. Please wait a moment and try again."
        SpeechRecognizer.ERROR_SERVER -> "Speech service error. Please try again."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Speak clearly when listening is active."
        else -> "Voice recognition failed. Please try again or use the touch buttons."
    }
}
