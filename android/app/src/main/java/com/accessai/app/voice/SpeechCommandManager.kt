package com.accessai.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Push-to-talk wrapper around Android [SpeechRecognizer].
 *
 * Intentionally does NOT perform always-on background listening (battery, privacy,
 * and TalkBack/TTS collision safety).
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
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(languageTag: String = Locale.getDefault().toLanguageTag()) {
        if (!isAvailable()) {
            listener.onListeningError(
                "Speech recognition is not available on this device. Please install or enable Google Speech Services.",
            )
            return
        }

        stopListening()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(createRecognitionListener())

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

        isListening = true
        listener.onListeningStarted()
        recognizer.startListening(intent)
    }

    fun stopListening() {
        if (isListening) {
            isListening = false
            speechRecognizer?.cancel()
            listener.onListeningEnded()
        }
    }

    fun destroy() {
        stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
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
            listener.onListeningError(mapErrorMessage(error))
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            listener.onListeningEnded()

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val bestText = matches.firstOrNull().orEmpty()

            // Try each candidate hypothesis in order before falling back to UNKNOWN.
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
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the microphone button and speak clearly."
        else -> "Voice recognition failed. Please try again or use the touch buttons."
    }
}
