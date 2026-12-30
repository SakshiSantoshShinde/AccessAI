package com.accessai.app.ui.vqa

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.accessai.app.AccessAiApp
import com.accessai.app.R
import com.accessai.app.data.remote.ApiResult
import com.accessai.app.databinding.ActivityVqaBinding
import com.accessai.app.util.AccessibilityHelper
import com.accessai.app.util.AudioCueHelper
import com.accessai.app.voice.SpeechCommandManager
import com.accessai.app.voice.TtsManager
import com.accessai.app.voice.VoiceCommand
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Contextual multi-turn Visual Question Answering (VQA) screen.
 * Keeps the captured image and up to 6 prior Q&A turns in context so users
 * can ask natural follow-up questions by voice or text.
 */
class VqaActivity : AppCompatActivity(), SpeechCommandManager.Listener {

    private lateinit var binding: ActivityVqaBinding
    private val viewModel: VqaViewModel by viewModels()
    private val adapter = VqaAdapter()

    private lateinit var ttsManager: TtsManager
    private lateinit var speechManager: SpeechCommandManager
    private val audioCueHelper = AudioCueHelper()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingVoiceRunnable: Runnable? = null
    private var activeLanguageCode = "en"
    private var activeLanguageTag = "en-US"
    private var handsFreeEnabled = true
    private var isTypingManually = false
    private var allowConcurrentGuidanceSpeech = false
    private var concurrentEchoGuardUntilMs = 0L

    private val app: AccessAiApp
        get() = application as AccessAiApp

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            beginVoiceQuestion()
        } else {
            val msg = getString(R.string.voice_permission_denied)
            viewModel.setStatus(msg)
            audioCueHelper.playError()
            ttsManager.speak(msg)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityVqaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val imagePath = intent.getStringExtra(EXTRA_IMAGE_PATH).orEmpty()
        viewModel.setImagePath(imagePath)

        ttsManager = TtsManager(this) { speaking, paused ->
            viewModel.onSpeechStateChanged(speaking, paused)
            if (speaking) {
                if (!allowConcurrentGuidanceSpeech) {
                    speechManager.pauseForExternalEvent()
                }
            } else {
                val wasGuidance = allowConcurrentGuidanceSpeech
                if (wasGuidance) {
                    allowConcurrentGuidanceSpeech = false
                    concurrentEchoGuardUntilMs = System.currentTimeMillis() + 1_000L
                }
                if (!paused && handsFreeEnabled && !isTypingManually && hasMicPermission() &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    speechManager.resumeIfContinuous(if (wasGuidance) 80L else 120L)
                }
            }
        }
        speechManager = SpeechCommandManager(this, this)

        binding.rvVqaTurns.layoutManager = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.rvVqaTurns.adapter = adapter

        applyWindowInsets()
        loadThumbnail(imagePath)
        setupListeners()
        observeUiState()
        observeSettings()

        if (savedInstanceState == null) {
            val initialContext = intent.getStringExtra(EXTRA_INITIAL_CONTEXT).orEmpty()
            val prompt = if (initialContext.isNotBlank()) {
                getString(R.string.vqa_ready_with_context)
            } else {
                getString(R.string.vqa_ready_prompt)
            }
            viewModel.setStatus(prompt)
            allowConcurrentGuidanceSpeech = true
            concurrentEchoGuardUntilMs = System.currentTimeMillis() + 12_000L
            ttsManager.speak(prompt)
        }
    }

    override fun onResume() {
        super.onResume()
        if (handsFreeEnabled && !isTypingManually && hasMicPermission()) {
            speechManager.setContinuousMode(true, activeLanguageTag)
            if ((!ttsManager.isSpeakingNow() && !ttsManager.isPausedNow()) || allowConcurrentGuidanceSpeech) {
                speechManager.resumeIfContinuous(0L)
            }
        }
    }

    override fun onPause() {
        speechManager.pauseForExternalEvent()
        super.onPause()
    }

    override fun onStop() {
        pendingVoiceRunnable?.let { mainHandler.removeCallbacks(it) }
        speechManager.stopListening()
        super.onStop()
    }

    override fun onDestroy() {
        pendingVoiceRunnable?.let { mainHandler.removeCallbacks(it) }
        speechManager.destroy()
        ttsManager.shutdown()
        super.onDestroy()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootVqa) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.vqaTopBar.updatePadding(top = systemBars.top + 12)
            binding.vqaInputBar.updatePadding(bottom = systemBars.bottom + 16)
            insets
        }
    }

    private fun loadThumbnail(path: String) {
        val file = File(path)
        if (file.exists()) {
            binding.ivVqaThumb.setImageBitmap(BitmapFactory.decodeFile(path))
        }
    }

    private fun setupListeners() {
        binding.btnVqaBack.setOnClickListener {
            ttsManager.stop()
            finish()
        }

        binding.btnVqaClear.setOnClickListener {
            val msg = getString(R.string.vqa_cleared)
            viewModel.clearConversation(msg)
            ttsManager.speak(msg)
        }

        binding.etVqaQuestion.setOnFocusChangeListener { _, hasFocus ->
            isTypingManually = hasFocus
            if (hasFocus) {
                speechManager.pauseForExternalEvent()
            } else if (handsFreeEnabled && hasMicPermission() && !ttsManager.isSpeakingNow()) {
                speechManager.resumeIfContinuous(400L)
            }
        }

        binding.btnVqaSend.setOnClickListener {
            val question = binding.etVqaQuestion.text?.toString().orEmpty().trim()
            binding.etVqaQuestion.clearFocus()
            isTypingManually = false
            submitQuestion(question)
        }

        binding.etVqaQuestion.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                val question = binding.etVqaQuestion.text?.toString().orEmpty().trim()
                submitQuestion(question)
                true
            } else {
                false
            }
        }

        binding.btnVqaSpeak.setOnClickListener {
            if (viewModel.uiState.value.isListening) {
                speechManager.stopListening()
            } else {
                requestMicAndAsk()
            }
        }

        binding.btnVqaRepeat.setOnClickListener {
            if (ttsManager.hasLastMessage()) {
                ttsManager.repeat()
            } else {
                val lastAnswer = viewModel.uiState.value.turns.lastOrNull()?.answer
                    ?: viewModel.uiState.value.statusMessage
                ttsManager.speak(lastAnswer)
            }
        }

        binding.btnVqaPauseResume.setOnClickListener {
            if (ttsManager.isPausedNow()) ttsManager.resume() else ttsManager.pause()
        }

        binding.btnVqaStop.setOnClickListener {
            ttsManager.stop()
            speechManager.stopListening()
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.tvVqaStatus.text = state.statusMessage
                    binding.progressVqa.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    binding.tvVqaEmpty.visibility = if (state.turns.isEmpty() && !state.isLoading) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                    adapter.submitList(state.turns) {
                        if (state.turns.isNotEmpty()) {
                            binding.rvVqaTurns.scrollToPosition(state.turns.lastIndex)
                        }
                    }

                    binding.btnVqaSend.isEnabled = !state.isLoading
                    binding.btnVqaSpeak.text = if (state.isListening) {
                        getString(R.string.action_listening)
                    } else {
                        getString(R.string.vqa_ask_voice)
                    }
                    binding.btnVqaPauseResume.text = if (state.isPaused) {
                        getString(R.string.action_resume)
                    } else {
                        getString(R.string.action_pause)
                    }
                    binding.btnVqaPauseResume.contentDescription = binding.btnVqaPauseResume.text
                }
            }
        }
    }

    private fun submitQuestion(question: String) {
        if (question.isBlank()) {
            val msg = getString(R.string.vqa_empty_question_error)
            viewModel.setStatus(msg)
            ttsManager.speak(msg)
            return
        }

        val file = File(viewModel.uiState.value.imagePath)
        if (!file.exists()) {
            val msg = getString(R.string.ocr_missing_image)
            viewModel.onError(msg)
            ttsManager.speak(msg)
            return
        }

        val historyJson = viewModel.buildHistoryJson()
        binding.etVqaQuestion.setText("")

        val loadingMsg = getString(R.string.vqa_thinking)
        viewModel.onLoadingStarted(loadingMsg)
        ttsManager.speak(loadingMsg)

        lifecycleScope.launch {
            when (
                val res = app.visionRepository.askAboutImage(
                    imageFile = file,
                    question = question,
                    historyJson = historyJson,
                    language = currentLanguageCode(),
                )
            ) {
                is ApiResult.Success -> {
                    val answer = res.data.answer
                    viewModel.onTurnAnswered(
                        question = question,
                        answer = answer,
                        statusMessage = getString(R.string.vqa_answered_status),
                    )
                    app.historyRepository.saveIfEnabled(
                        mode = "ASK_QUESTION",
                        title = question,
                        content = answer,
                        languageCode = activeLanguageCode,
                    )
                    ttsManager.speak(answer)
                }
                is ApiResult.Error -> {
                    val msg = getString(R.string.camera_upload_error, res.userMessage)
                    viewModel.onError(msg)
                    ttsManager.speak(msg)
                }
            }
        }
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMicAndAsk() {
        if (hasMicPermission()) {
            beginVoiceQuestion()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun beginVoiceQuestion() {
        ttsManager.stop()
        audioCueHelper.playListeningStart()
        viewModel.setStatus(getString(R.string.vqa_listening_question))

        pendingVoiceRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { speechManager.startListening(activeLanguageTag) }
        pendingVoiceRunnable = runnable
        mainHandler.postDelayed(runnable, 100L)
    }

    override fun onListeningStarted() {
        viewModel.onListeningChanged(true)
    }

    override fun onListeningEnded() {
        viewModel.onListeningChanged(false)
    }

    override fun onListeningError(userMessage: String) {
        if (allowConcurrentGuidanceSpeech) {
            speechManager.resumeIfContinuous(120L)
            return
        }
        viewModel.setStatus(userMessage)
        audioCueHelper.playError()
        ttsManager.speak(userMessage)
    }

    override fun onCommandRecognized(command: VoiceCommand, rawText: String) {
        if ((allowConcurrentGuidanceSpeech || System.currentTimeMillis() <= concurrentEchoGuardUntilMs) &&
            com.accessai.app.voice.VoiceCommandParser.isWelcomeEcho(rawText)
        ) {
            speechManager.resumeIfContinuous(80L)
            return
        }
        if (allowConcurrentGuidanceSpeech) {
            allowConcurrentGuidanceSpeech = false
            ttsManager.stop()
        }
        when (command) {
            VoiceCommand.REPEAT -> ttsManager.repeat()
            VoiceCommand.STOP -> {
                ttsManager.stop()
                viewModel.setStatus(getString(R.string.voice_stopped))
            }
            VoiceCommand.GO_BACK -> finish()
            VoiceCommand.CLEAR -> {
                val msg = getString(R.string.vqa_cleared)
                viewModel.clearConversation(msg)
                ttsManager.speak(msg)
            }
            else -> {
                // Any spoken question (e.g. "What color is the bottle?") is submitted to VQA.
                if (rawText.isNotBlank()) {
                    binding.etVqaQuestion.setText(rawText)
                    submitQuestion(rawText.trim())
                } else {
                    val msg = getString(R.string.vqa_empty_question_error)
                    viewModel.setStatus(msg)
                    ttsManager.speak(msg)
                }
            }
        }
    }

    private fun currentLanguageCode(): String = activeLanguageCode

    private fun observeSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.settingsDataStore.settingsFlow.collect { settings ->
                    activeLanguageCode = settings.languageCode
                    val locale = AccessibilityHelper.localeForCode(settings.languageCode)
                    activeLanguageTag = locale.toLanguageTag()
                    ttsManager.setSpeechRate(settings.speechRate)
                    ttsManager.setLanguage(locale)
                    handsFreeEnabled = settings.handsFreeVoiceEnabled
                    speechManager.setContinuousMode(
                        enabled = handsFreeEnabled && hasMicPermission(),
                        languageTag = activeLanguageTag,
                    )
                    if (!handsFreeEnabled || isTypingManually) {
                        speechManager.pauseForExternalEvent()
                    } else if (!ttsManager.isSpeakingNow() && !ttsManager.isPausedNow() &&
                        hasMicPermission() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        speechManager.resumeIfContinuous(80L)
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_IMAGE_PATH = "extra_vqa_image_path"
        const val EXTRA_INITIAL_CONTEXT = "extra_vqa_initial_context"

        fun createIntent(
            context: Context,
            imagePath: String,
            initialContext: String = "",
        ): Intent {
            return Intent(context, VqaActivity::class.java).apply {
                putExtra(EXTRA_IMAGE_PATH, imagePath)
                putExtra(EXTRA_INITIAL_CONTEXT, initialContext)
            }
        }
    }
}
