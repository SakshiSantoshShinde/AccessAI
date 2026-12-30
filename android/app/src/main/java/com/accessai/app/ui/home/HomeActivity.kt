package com.accessai.app.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import com.accessai.app.AccessAiApp
import com.accessai.app.R
import com.accessai.app.databinding.ActivityHomeBinding
import com.accessai.app.ui.camera.CameraActivity
import com.accessai.app.ui.camera.CameraMode
import com.accessai.app.ui.history.HistoryActivity
import com.accessai.app.ui.settings.SettingsActivity
import com.accessai.app.util.AccessibilityHelper
import com.accessai.app.util.AudioCueHelper
import com.accessai.app.voice.SpeechCommandManager
import com.accessai.app.voice.TtsManager
import com.accessai.app.voice.VoiceCommand
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * Accessible Home Screen for AccessAI (Phase 2).
 *
 * Integrates push-to-talk [SpeechCommandManager], [TtsManager] spoken instructions,
 * repeat/pause/stop controls, and navigation into [CameraActivity].
 */
class HomeActivity : AppCompatActivity(), SpeechCommandManager.Listener {

    private lateinit var binding: ActivityHomeBinding
    private val viewModel: HomeViewModel by viewModels()

    private lateinit var ttsManager: TtsManager
    private lateinit var speechManager: SpeechCommandManager
    private val audioCueHelper = AudioCueHelper()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingVoiceStartRunnable: Runnable? = null
    private var lastAnnouncementCounter = 0
    private var activeLanguageTag = "en-US"
    private var handsFreeEnabled = true
    private var askedStartupMicPermission = false
    private var allowConcurrentStartupSpeech = false
    private var concurrentEchoGuardUntilMs = 0L
    private var caregiverName = ""
    private var caregiverPhone = ""

    private val app: AccessAiApp
        get() = application as AccessAiApp

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            speechManager.setContinuousMode(handsFreeEnabled, activeLanguageTag)
            if (!ttsManager.isSpeakingNow() || allowConcurrentStartupSpeech) {
                if (handsFreeEnabled) {
                    speechManager.resumeIfContinuous(0L)
                } else {
                    beginPushToTalk()
                }
            }
        } else {
            val message = getString(R.string.voice_permission_denied)
            viewModel.showCustomStatus(message)
            audioCueHelper.playError()
            ttsManager.speak(message)
        }
    }

    private val callPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val phone = caregiverPhone.trim()
        if (phone.isEmpty()) return@registerForActivityResult
        if (granted) {
            placeDirectCall(phone)
        } else {
            val fallbackMsg = getString(R.string.caregiver_permission_fallback)
            viewModel.showCustomStatus(fallbackMsg)
            ttsManager.speak(fallbackMsg)
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ttsManager = TtsManager(this) { speaking, paused ->
            viewModel.onSpeechStateChanged(speaking, paused)
            if (speaking) {
                if (!allowConcurrentStartupSpeech) {
                    speechManager.pauseForExternalEvent()
                }
            } else {
                val wasStartupSpeech = allowConcurrentStartupSpeech
                if (wasStartupSpeech) {
                    allowConcurrentStartupSpeech = false
                    concurrentEchoGuardUntilMs = System.currentTimeMillis() + 1_000L
                }
                if (!paused && handsFreeEnabled && hasMicPermission() &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    speechManager.resumeIfContinuous(if (wasStartupSpeech) 80L else 120L)
                }
            }
        }
        speechManager = SpeechCommandManager(this, this)

        applyWindowInsets()
        setupActionListeners()
        observeUiState()
        observeSettings()

        if (savedInstanceState == null && !AccessibilityHelper.isTalkBackActive(this)) {
            allowConcurrentStartupSpeech = true
            concurrentEchoGuardUntilMs = System.currentTimeMillis() + 15_000L
            ttsManager.speak(getString(R.string.home_welcome_message))
        }
    }

    override fun onResume() {
        super.onResume()
        if (!handsFreeEnabled) return
        if (!hasMicPermission()) {
            if (!askedStartupMicPermission) {
                askedStartupMicPermission = true
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        } else {
            speechManager.setContinuousMode(true, activeLanguageTag)
            if ((!ttsManager.isSpeakingNow() && !ttsManager.isPausedNow()) || allowConcurrentStartupSpeech) {
                speechManager.resumeIfContinuous(0L)
            }
        }
    }

    override fun onPause() {
        speechManager.pauseForExternalEvent()
        super.onPause()
    }

    override fun onStop() {
        pendingVoiceStartRunnable?.let { mainHandler.removeCallbacks(it) }
        speechManager.stopListening()
        super.onStop()
    }

    override fun onDestroy() {
        pendingVoiceStartRunnable?.let { mainHandler.removeCallbacks(it) }
        speechManager.destroy()
        ttsManager.shutdown()
        super.onDestroy()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootHome) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.scrollContent.updatePadding(
                top = systemBars.top + resources.getDimensionPixelSize(R.dimen.screen_padding),
            )
            binding.voiceBarContainer.updatePadding(
                bottom = systemBars.bottom + 16,
            )
            insets
        }
    }

    private fun setupActionListeners() {
        binding.btnDescribeSurroundings.setOnClickListener {
            openCameraMode(CameraMode.DESCRIBE_SURROUNDINGS, HomeAction.DESCRIBE_SURROUNDINGS)
        }
        binding.btnReadText.setOnClickListener {
            openCameraMode(CameraMode.READ_TEXT, HomeAction.READ_TEXT)
        }
        binding.btnIdentifyObjects.setOnClickListener {
            openCameraMode(CameraMode.IDENTIFY_OBJECTS, HomeAction.IDENTIFY_OBJECTS)
        }
        binding.btnIdentifyCurrency.setOnClickListener {
            openCameraMode(CameraMode.IDENTIFY_CURRENCY, HomeAction.IDENTIFY_CURRENCY)
        }
        binding.btnCallCaregiver.setOnClickListener {
            callCaregiver()
        }
        binding.btnHistory.setOnClickListener {
            ttsManager.stop()
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        binding.btnSettings.setOnClickListener {
            ttsManager.stop()
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnRepeat.setOnClickListener {
            if (ttsManager.hasLastMessage()) {
                ttsManager.repeat()
            } else {
                ttsManager.speak(binding.tvStatusMessage.text.toString())
            }
        }
        binding.btnPauseResume.setOnClickListener {
            if (ttsManager.isPausedNow()) {
                ttsManager.resume()
            } else {
                ttsManager.pause()
            }
        }
        binding.btnStopSpeech.setOnClickListener {
            ttsManager.stop()
            speechManager.stopListening()
            viewModel.showCustomStatus(getString(R.string.voice_stopped))
        }
        binding.btnVoiceCommand.setOnClickListener {
            if (viewModel.uiState.value.isListening) {
                speechManager.stopListening()
            } else {
                requestMicAndListen()
            }
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val message = state.customStatusText ?: getString(state.statusMessageRes)
                    binding.tvStatusMessage.text = message

                    binding.btnVoiceCommand.text = if (state.isListening) {
                        getString(R.string.action_listening)
                    } else {
                        getString(R.string.action_voice_command)
                    }
                    binding.btnPauseResume.text = if (state.isPaused) {
                        getString(R.string.action_resume)
                    } else {
                        getString(R.string.action_pause)
                    }
                    binding.btnPauseResume.contentDescription = binding.btnPauseResume.text

                    if (state.announcementCounter > lastAnnouncementCounter) {
                        lastAnnouncementCounter = state.announcementCounter
                        showAccessibleSnackbar(message)
                    }
                }
            }
        }
    }

    private fun openCameraMode(mode: CameraMode, action: HomeAction) {
        viewModel.onActionSelected(action)
        ttsManager.stop()
        startActivity(CameraActivity.createIntent(this, mode))
    }

    private fun selectAndSpeak(action: HomeAction) {
        viewModel.onActionSelected(action)
        ttsManager.speak(getString(action.statusMessageRes))
    }

    private fun showAccessibleSnackbar(message: String) {
        Snackbar.make(binding.rootHome, message, Snackbar.LENGTH_LONG)
            .setAnchorView(binding.voiceBarContainer)
            .show()
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMicAndListen() {
        if (hasMicPermission()) {
            beginPushToTalk()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun beginPushToTalk() {
        // Stop TTS and wait briefly after the cue tone so the microphone never hears itself.
        ttsManager.stop()
        audioCueHelper.playListeningStart()
        viewModel.showCustomStatus(getString(R.string.voice_listening_status))

        pendingVoiceStartRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            speechManager.startListening(activeLanguageTag)
        }
        pendingVoiceStartRunnable = runnable
        mainHandler.postDelayed(runnable, 100L)
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.settingsDataStore.settingsFlow.collect { settings ->
                    AccessibilityHelper.applyHighContrastMode(settings.highContrastMode)
                    ttsManager.setSpeechRate(settings.speechRate)
                    val locale = AccessibilityHelper.localeForCode(settings.languageCode)
                    ttsManager.setLanguage(locale)
                    activeLanguageTag = locale.toLanguageTag()
                    caregiverName = settings.caregiverName
                    caregiverPhone = settings.caregiverPhone
                    handsFreeEnabled = settings.handsFreeVoiceEnabled
                    speechManager.setContinuousMode(
                        enabled = handsFreeEnabled && hasMicPermission(),
                        languageTag = activeLanguageTag,
                    )
                    if (!handsFreeEnabled) {
                        speechManager.pauseForExternalEvent()
                    } else if (((!ttsManager.isSpeakingNow() && !ttsManager.isPausedNow()) || allowConcurrentStartupSpeech) &&
                        hasMicPermission() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        speechManager.resumeIfContinuous(0L)
                    }

                    val statusSize = if (settings.largeTextMode) 20f else 16f
                    val subtitleSize = if (settings.largeTextMode) 22f else 18f
                    binding.tvStatusMessage.textSize = statusSize
                    binding.tvSubtitle.textSize = subtitleSize
                }
            }
        }
    }

    override fun onListeningStarted() {
        viewModel.onListeningChanged(true)
    }

    override fun onListeningEnded() {
        viewModel.onListeningChanged(false)
    }

    override fun onListeningError(userMessage: String) {
        if (allowConcurrentStartupSpeech) {
            speechManager.resumeIfContinuous(120L)
            return
        }
        viewModel.showCustomStatus(userMessage)
        audioCueHelper.playError()
        ttsManager.speak(userMessage)
    }

    override fun onCommandRecognized(command: VoiceCommand, rawText: String) {
        if ((allowConcurrentStartupSpeech || System.currentTimeMillis() <= concurrentEchoGuardUntilMs) &&
            com.accessai.app.voice.VoiceCommandParser.isWelcomeEcho(rawText)
        ) {
            speechManager.resumeIfContinuous(80L)
            return
        }
        if (allowConcurrentStartupSpeech) {
            allowConcurrentStartupSpeech = false
            ttsManager.stop()
        }
        when (command) {
            VoiceCommand.DESCRIBE_SURROUNDINGS ->
                openCameraMode(CameraMode.DESCRIBE_SURROUNDINGS, HomeAction.DESCRIBE_SURROUNDINGS)
            VoiceCommand.READ_TEXT ->
                openCameraMode(CameraMode.READ_TEXT, HomeAction.READ_TEXT)
            VoiceCommand.IDENTIFY_OBJECTS ->
                openCameraMode(CameraMode.IDENTIFY_OBJECTS, HomeAction.IDENTIFY_OBJECTS)
            VoiceCommand.ASK_QUESTION ->
                openCameraMode(CameraMode.ASK_QUESTION, HomeAction.ASK_QUESTION)
            VoiceCommand.SMART_AGENT ->
                openCameraMode(CameraMode.SMART_AGENT, HomeAction.SMART_AGENT)
            VoiceCommand.IDENTIFY_CURRENCY ->
                openCameraMode(CameraMode.IDENTIFY_CURRENCY, HomeAction.IDENTIFY_CURRENCY)
            VoiceCommand.CALL_CAREGIVER -> callCaregiver()
            VoiceCommand.OPEN_HISTORY -> {
                ttsManager.stop()
                startActivity(Intent(this, HistoryActivity::class.java))
            }
            VoiceCommand.OPEN_SETTINGS -> {
                ttsManager.stop()
                startActivity(Intent(this, SettingsActivity::class.java))
            }
            VoiceCommand.FLASH_ON,
            VoiceCommand.FLASH_OFF,
            -> {
                val msg = getString(R.string.voice_flash_open_camera_first)
                viewModel.showCustomStatus(msg)
                ttsManager.speak(msg)
            }
            VoiceCommand.REPEAT -> ttsManager.repeat()
            VoiceCommand.STOP -> {
                ttsManager.stop()
                viewModel.showCustomStatus(getString(R.string.voice_stopped))
            }
            VoiceCommand.HELP -> selectAndSpeak(HomeAction.HELP)
            VoiceCommand.CAPTURE -> {
                val msg = getString(R.string.voice_capture_on_home)
                viewModel.showCustomStatus(msg)
                ttsManager.speak(msg)
            }
            VoiceCommand.GO_BACK -> {
                val msg = getString(R.string.voice_already_home)
                viewModel.showCustomStatus(msg)
                ttsManager.speak(msg)
            }
            else -> {
                val msg = getString(R.string.voice_unknown_command, rawText)
                viewModel.showCustomStatus(msg)
                ttsManager.speak(msg)
            }
        }
    }

    private fun callCaregiver() {
        val phone = caregiverPhone.trim()
        if (phone.isEmpty()) {
            val msg = getString(R.string.caregiver_not_configured)
            viewModel.showCustomStatus(msg)
            ttsManager.speak(msg)
            return
        }
        val hasCallPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CALL_PHONE,
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCallPermission) {
            placeDirectCall(phone)
        } else {
            callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }

    private fun placeDirectCall(phone: String) {
        val label = caregiverName.ifBlank { getString(R.string.caregiver_default_label) }
        val msg = getString(R.string.caregiver_dialing, label)
        viewModel.showCustomStatus(msg)
        ttsManager.speak(msg)
        val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phone"))
        startActivity(callIntent)
    }
}
