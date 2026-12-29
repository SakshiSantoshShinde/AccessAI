package com.accessai.app.ui.settings

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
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
import com.accessai.app.voice.TtsManager
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Accessibility, language, speech-rate, privacy, and backend server settings screen
 * backed by Android DataStore.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var ttsManager: TtsManager
    private var isBindingState = false

    private val app: AccessAiApp
        get() = application as AccessAiApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ttsManager = TtsManager(this)
        applyWindowInsets()
        setupListeners()
        observeSettings()
    }

    override fun onDestroy() {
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
                    ttsManager.setSpeechRate(settings.speechRate)
                    ttsManager.setLanguage(AccessibilityHelper.localeForCode(settings.languageCode))
                    isBindingState = false
                }
            }
        }
    }
}
