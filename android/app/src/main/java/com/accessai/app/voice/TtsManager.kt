package com.accessai.app.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

/**
 * Safe wrapper around Android [TextToSpeech] designed for AccessAI.
 *
 * Key features:
 * - Buffers utterances requested before TTS finishes initializing (e.g. welcome prompt).
 * - Supports repeat, stop, and sentence-level pause/resume (reliable across TTS engines).
 * - Requests transient audio focus so speech does not clash with background media.
 * - Checks locale availability for English, Hindi, and Marathi with graceful fallback.
 */
class TtsManager(
    context: Context,
    private val onStateChanged: ((isSpeaking: Boolean, isPaused: Boolean) -> Unit)? = null,
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var isInitialized = false
    private var speechRate = 1.0f
    private var preferredLocale: Locale = Locale.getDefault()

    private var pendingText: String? = null
    private var lastFullText: String? = null
    private var chunks: List<String> = emptyList()
    private var nextChunkIndex = 0
    private var isPaused = false
    private var isSpeaking = false
    private var currentActiveUtteranceId: String? = null

    private val audioFocusRequest: AudioFocusRequest = AudioFocusRequest.Builder(
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
    )
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS) {
                stop()
            }
        }
        .build()

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            isInitialized = false
            pendingText = null
            updateState(speaking = false, paused = false)
            return
        }
        isInitialized = true
        tts?.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts?.setSpeechRate(speechRate)
        applyBestLocale(preferredLocale)
        attachProgressListener()

        val queued = pendingText
        pendingText = null
        if (!queued.isNullOrBlank()) {
            speak(queued)
        }
    }

    /**
     * Checks whether the requested locale is supported by the installed TTS engine.
     * Falls back to US English if the device lacks the requested language pack.
     */
    fun setLanguage(locale: Locale): Boolean {
        preferredLocale = locale
        if (!isInitialized) return false
        return applyBestLocale(locale)
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.6f, 1.8f)
        tts?.setSpeechRate(speechRate)
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        lastFullText = text
        isPaused = false

        if (!isInitialized) {
            pendingText = text
            return
        }

        chunks = splitIntoSentences(text)
        nextChunkIndex = 0
        audioManager.requestAudioFocus(audioFocusRequest)
        tts?.stop()
        speakNextChunk()
    }

    fun repeat() {
        val text = lastFullText ?: return
        speak(text)
    }

    /**
     * Pauses playback at the current sentence boundary so [resume] continues cleanly.
     */
    fun pause() {
        if (!isSpeaking || nextChunkIndex >= chunks.size) return
        isPaused = true
        currentActiveUtteranceId = null
        tts?.stop()
        updateState(speaking = false, paused = true)
    }

    fun resume() {
        if (!isPaused || nextChunkIndex >= chunks.size) return
        isPaused = false
        audioManager.requestAudioFocus(audioFocusRequest)
        speakNextChunk()
    }

    fun stop() {
        pendingText = null
        isPaused = false
        currentActiveUtteranceId = null
        nextChunkIndex = chunks.size
        tts?.stop()
        audioManager.abandonAudioFocusRequest(audioFocusRequest)
        updateState(speaking = false, paused = false)
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }

    fun isSpeakingNow(): Boolean = isSpeaking || !pendingText.isNullOrBlank()

    fun isPausedNow(): Boolean = isPaused

    fun hasLastMessage(): Boolean = !lastFullText.isNullOrBlank()

    private fun applyBestLocale(target: Locale): Boolean {
        val engine = tts ?: return false
        val result = engine.setLanguage(target)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
            return false
        }
        return true
    }

    private fun attachProgressListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId != currentActiveUtteranceId) return
                updateState(speaking = true, paused = false)
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId != currentActiveUtteranceId) return
                mainHandler.post {
                    if (isPaused) return@post
                    nextChunkIndex++
                    if (nextChunkIndex < chunks.size) {
                        speakNextChunk()
                    } else {
                        audioManager.abandonAudioFocusRequest(audioFocusRequest)
                        updateState(speaking = false, paused = false)
                    }
                }
            }

            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                handleUtteranceError(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                handleUtteranceError(utteranceId)
            }
        })
    }

    private fun handleUtteranceError(utteranceId: String?) {
        if (utteranceId != currentActiveUtteranceId) return
        mainHandler.post {
            audioManager.abandonAudioFocusRequest(audioFocusRequest)
            updateState(speaking = false, paused = false)
        }
    }

    private fun speakNextChunk() {
        val engine = tts ?: return
        if (nextChunkIndex >= chunks.size) {
            updateState(speaking = false, paused = false)
            return
        }
        val utteranceId = UUID.randomUUID().toString()
        currentActiveUtteranceId = utteranceId
        val chunk = chunks[nextChunkIndex]
        val result = engine.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            handleUtteranceError(utteranceId)
        }
    }

    private fun updateState(speaking: Boolean, paused: Boolean) {
        isSpeaking = speaking
        isPaused = paused
        mainHandler.post { onStateChanged?.invoke(speaking, paused) }
    }

    companion object {
        internal fun splitIntoSentences(text: String): List<String> {
            return text
                .split(Regex("(?<=[.!?।])\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf(text.trim()) }
        }
    }
}
