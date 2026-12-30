package com.accessai.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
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
import com.accessai.app.data.remote.ApiResult
import com.accessai.app.data.remote.NetworkClient
import com.accessai.app.databinding.ActivitySettingsBinding
import com.accessai.app.util.AccessibilityHelper
import com.accessai.app.voice.SpeechCommandManager
import com.accessai.app.voice.TtsManager
import com.accessai.app.voice.VoiceCommand
import com.accessai.app.voice.VoiceCommandParser
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Accessibility, language, speech-rate, privacy, and backend server settings screen
 * backed by Android DataStore, with simultaneous hands-free voice control.
 */
class SettingsActivity : AppCompatActivity(), SpeechCommandManager.Listener {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var ttsManager: TtsManager
    private lateinit var speechManager: SpeechCommandManager
    private var isBindingState = false
    private var activeLanguageTag = "en-US"
    private var handsFreeEnabled = true
    private var isEditingTextField = false
    private var allowConcurrentGuidanceSpeech = false
    private var concurrentEchoGuardUntilMs = 0L

    private val app: AccessAiApp
        get() = application as AccessAiApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ttsManager = TtsManager(this) { speaking, paused ->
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
                if (!paused && handsFreeEnabled && !isEditingTextField && hasMicPermission() &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    speechManager.resumeIfContinuous(if (wasGuidance) 80L else 120L)
                }
            }
        }
        speechManager = SpeechCommandManager(this, this)
        applyWindowInsets()
        setupListeners()
        observeSettings()

        if (savedInstanceState == null) {
            allowConcurrentGuidanceSpeech = true
            concurrentEchoGuardUntilMs = System.currentTimeMillis() + 14_000L
            ttsManager.speak(getString(R.string.settings_intro_commands))
        }
    }

    override fun onResume() {
        super.onResume()
        if (handsFreeEnabled && !isEditingTextField && hasMicPermission()) {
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

    override fun onDestroy() {
        speechManager.destroy()
        ttsManager.shutdown()
        super.onDestroy()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootSettings) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.settingsTopBar.updatePadding(top = systemBars.top + 12)
            insets
        }
    }

    private fun setupListeners() {
        binding.btnSettingsBack.setOnClickListener {
            ttsManager.stop()
            finish()
        }

        val editFields = listOf(binding.etCaregiverName, binding.etCaregiverPhone, binding.etBackendUrl)
        for (field in editFields) {
            field.setOnFocusChangeListener { _, _ ->
                isEditingTextField = editFields.any { it.hasFocus() }
                if (isEditingTextField) {
                    speechManager.pauseForExternalEvent()
                } else if (handsFreeEnabled && hasMicPermission() && !ttsManager.isSpeakingNow()) {
                    speechManager.resumeIfContinuous(80L)
                }
            }
        }

        binding.rgLanguage.setOnCheckedChangeListener { _, checkedId ->
            if (isBindingState) return@setOnCheckedChangeListener
            val code = when (checkedId) {
                R.id.rbLangHi -> "hi"
                R.id.rbLangMr -> "mr"
                else -> "en"
            }
            lifecycleScope.launch {
                app.settingsDataStore.setLanguage(code)
                val locale = AccessibilityHelper.localeForCode(code)
                val ttsSupported = ttsManager.setLanguage(locale)
                AccessibilityHelper.applyAppLanguage(code)
                val msg = if (ttsSupported) {
                    getString(R.string.settings_language_updated)
                } else {
                    getString(R.string.settings_tts_pack_missing)
                }
                binding.tvSettingsStatus.text = msg
                ttsManager.speak(msg)
            }
        }

        binding.sliderSpeechRate.addOnChangeListener { _, value, fromUser ->
            binding.tvSpeechRateLabel.text = getString(R.string.settings_speech_rate_value, value)
            if (!fromUser || isBindingState) return@addOnChangeListener
            ttsManager.setSpeechRate(value)
            lifecycleScope.launch {
                app.settingsDataStore.setSpeechRate(value)
            }
        }

        binding.btnRateSlower.setOnClickListener {
            adjustSpeechRate(-0.1f)
        }

        binding.btnRateFaster.setOnClickListener {
            adjustSpeechRate(0.1f)
        }

        binding.btnTestVoice.setOnClickListener {
            ttsManager.speak(getString(R.string.settings_test_voice_sample))
        }

        binding.switchHighContrast.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingState) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                app.settingsDataStore.setHighContrast(isChecked)
                AccessibilityHelper.applyHighContrastMode(isChecked)
            }
        }

        binding.switchLargeText.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingState) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                app.settingsDataStore.setLargeText(isChecked)
                val msg = getString(R.string.settings_large_text_saved)
                binding.tvSettingsStatus.text = msg
                ttsManager.speak(msg)
            }
        }

        binding.switchSaveHistory.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingState) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                app.settingsDataStore.setSaveHistory(isChecked)
            }
        }

        binding.switchHandsFreeVoice.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingState) return@setOnCheckedChangeListener
            lifecycleScope.launch {
                app.settingsDataStore.setHandsFreeVoice(isChecked)
                val msg = if (isChecked) {
                    getString(R.string.settings_hands_free_on)
                } else {
                    getString(R.string.settings_hands_free_off)
                }
                binding.tvSettingsStatus.text = msg
                ttsManager.speak(msg)
            }
        }

        binding.btnSaveCaregiver.setOnClickListener {
            val name = binding.etCaregiverName.text?.toString().orEmpty().trim()
            val phone = binding.etCaregiverPhone.text?.toString().orEmpty().trim()
            if (phone.isEmpty()) {
                val msg = getString(R.string.settings_caregiver_phone_required)
                binding.tvSettingsStatus.text = msg
                ttsManager.speak(msg)
                return@setOnClickListener
            }
            lifecycleScope.launch {
                app.settingsDataStore.setCaregiverContact(name, phone)
                val label = name.ifBlank { phone }
                val msg = getString(R.string.settings_caregiver_saved, label)
                binding.tvSettingsStatus.text = msg
                ttsManager.speak(msg)
            }
        }

        binding.btnSaveBackendUrl.setOnClickListener {
            val normalized = NetworkClient.normalizeBaseUrl(binding.etBackendUrl.text?.toString().orEmpty())
            binding.etBackendUrl.setText(normalized)
            lifecycleScope.launch {
                app.settingsDataStore.setBackendUrl(normalized)
                val msg = getString(R.string.settings_url_saved, normalized)
                binding.tvSettingsStatus.text = msg
                ttsManager.speak(msg)
            }
        }

        binding.btnTestBackend.setOnClickListener {
            val normalized = NetworkClient.normalizeBaseUrl(binding.etBackendUrl.text?.toString().orEmpty())
            binding.tvSettingsStatus.text = getString(R.string.settings_testing_connection)
            lifecycleScope.launch {
                app.settingsDataStore.setBackendUrl(normalized)
                when (val res = app.visionRepository.checkHealth()) {
                    is ApiResult.Success -> {
                        val msg = getString(
                            R.string.settings_connection_ok,
                            res.data.aiProvider,
                            res.data.aiConfigured.toString(),
                        )
                        binding.tvSettingsStatus.text = msg
                        ttsManager.speak(msg)
                    }
                    is ApiResult.Error -> {
                        val msg = getString(R.string.camera_upload_error, res.userMessage)
                        binding.tvSettingsStatus.text = msg
                        ttsManager.speak(msg)
                    }
                }
            }
        }
    }

    private fun adjustSpeechRate(delta: Float) {
        val current = binding.sliderSpeechRate.value
        val next = ((current + delta) * 10f).roundToInt() / 10f
        val clamped = next.coerceIn(0.7f, 1.6f)
        binding.sliderSpeechRate.value = clamped
        ttsManager.setSpeechRate(clamped)
        lifecycleScope.launch {
            app.settingsDataStore.setSpeechRate(clamped)
            ttsManager.speak(getString(R.string.settings_speech_rate_value, clamped))
        }
    }

    private fun observeSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.settingsDataStore.settingsFlow.collect { settings ->
                    isBindingState = true
                    when (settings.languageCode) {
                        "hi" -> binding.rgLanguage.check(R.id.rbLangHi)
                        "mr" -> binding.rgLanguage.check(R.id.rbLangMr)
                        else -> binding.rgLanguage.check(R.id.rbLangEn)
                    }
                    binding.sliderSpeechRate.value = settings.speechRate
                    binding.tvSpeechRateLabel.text = getString(R.string.settings_speech_rate_value, settings.speechRate)
                    binding.switchHighContrast.isChecked = settings.highContrastMode
                    binding.switchLargeText.isChecked = settings.largeTextMode
                    binding.switchSaveHistory.isChecked = settings.saveHistoryEnabled
                    binding.switchHandsFreeVoice.isChecked = settings.handsFreeVoiceEnabled
                    if (binding.etBackendUrl.text.isNullOrBlank()) {
                        binding.etBackendUrl.setText(settings.backendBaseUrl)
                    }
                    if (binding.etCaregiverName.text.isNullOrBlank() && settings.caregiverName.isNotBlank()) {
                        binding.etCaregiverName.setText(settings.caregiverName)
                    }
                    if (binding.etCaregiverPhone.text.isNullOrBlank() && settings.caregiverPhone.isNotBlank()) {
                        binding.etCaregiverPhone.setText(settings.caregiverPhone)
                    }
                    val locale = AccessibilityHelper.localeForCode(settings.languageCode)
                    activeLanguageTag = locale.toLanguageTag()
                    handsFreeEnabled = settings.handsFreeVoiceEnabled
                    ttsManager.setSpeechRate(settings.speechRate)
                    ttsManager.setLanguage(locale)
                    speechManager.setContinuousMode(
                        enabled = handsFreeEnabled && hasMicPermission(),
                        languageTag = activeLanguageTag,
                    )
                    if (!handsFreeEnabled || isEditingTextField) {
                        speechManager.pauseForExternalEvent()
                    } else if (((!ttsManager.isSpeakingNow() && !ttsManager.isPausedNow()) || allowConcurrentGuidanceSpeech) &&
                        hasMicPermission() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        speechManager.resumeIfContinuous(0L)
                    }
                    isBindingState = false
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

    override fun onListeningStarted() = Unit

    override fun onListeningEnded() = Unit

    override fun onListeningError(userMessage: String) {
        if (allowConcurrentGuidanceSpeech) {
            speechManager.resumeIfContinuous(120L)
            return
        }
        binding.tvSettingsStatus.text = userMessage
        ttsManager.speak(userMessage)
    }

    override fun onCommandRecognized(command: VoiceCommand, rawText: String) {
        if ((allowConcurrentGuidanceSpeech || System.currentTimeMillis() <= concurrentEchoGuardUntilMs) &&
            VoiceCommandParser.isWelcomeEcho(rawText)
        ) {
            speechManager.resumeIfContinuous(80L)
            return
        }
        if (allowConcurrentGuidanceSpeech) {
            allowConcurrentGuidanceSpeech = false
            ttsManager.stop()
        }
        when (command) {
            VoiceCommand.SET_ENGLISH -> binding.rbLangEn.performClick()
            VoiceCommand.SET_HINDI -> binding.rbLangHi.performClick()
            VoiceCommand.SET_MARATHI -> binding.rbLangMr.performClick()
            VoiceCommand.RATE_FASTER -> adjustSpeechRate(0.1f)
            VoiceCommand.RATE_SLOWER -> adjustSpeechRate(-0.1f)
            VoiceCommand.TEST_VOICE -> binding.btnTestVoice.performClick()
            VoiceCommand.TOGGLE_HIGH_CONTRAST -> binding.switchHighContrast.toggle()
            VoiceCommand.TEST_SERVER -> binding.btnTestBackend.performClick()
            VoiceCommand.REPEAT -> ttsManager.repeat()
            VoiceCommand.STOP -> ttsManager.stop()
            VoiceCommand.GO_BACK -> finish()
            else -> {
                val msg = getString(R.string.voice_unknown_command, rawText)
                binding.tvSettingsStatus.text = msg
                ttsManager.speak(msg)
            }
        }
    }
}
