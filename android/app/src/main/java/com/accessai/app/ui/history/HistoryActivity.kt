package com.accessai.app.ui.history

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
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
import com.accessai.app.data.local.HistoryEntity
import com.accessai.app.databinding.ActivityHistoryBinding
import com.accessai.app.util.AccessibilityHelper
import com.accessai.app.voice.SpeechCommandManager
import com.accessai.app.voice.TtsManager
import com.accessai.app.voice.VoiceCommand
import com.accessai.app.voice.VoiceCommandParser
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Displays saved text-only history entries stored in Room Database.
 * Supports hands-free voice commands, reading aloud, filtering, and deletion.
 */
class HistoryActivity : AppCompatActivity(), SpeechCommandManager.Listener {

    private lateinit var binding: ActivityHistoryBinding
    private lateinit var ttsManager: TtsManager
    private lateinit var speechManager: SpeechCommandManager
    private lateinit var adapter: HistoryAdapter
    private var allEntries: List<HistoryEntity> = emptyList()
    private var activeFilter: Filter = Filter.ALL
    private var activeLanguageTag = "en-US"
    private var handsFreeEnabled = true
    private var allowConcurrentGuidanceSpeech = false
    private var concurrentEchoGuardUntilMs = 0L
    private var announcedEntryCommands = false

    private enum class Filter { ALL, SCENES, TEXT }

    private val app: AccessAiApp
        get() = application as AccessAiApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryBinding.inflate(layoutInflater)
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
                if (!paused && handsFreeEnabled && hasMicPermission() &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    speechManager.resumeIfContinuous(if (wasGuidance) 80L else 120L)
                }
            }
        }
        speechManager = SpeechCommandManager(this, this)
        adapter = HistoryAdapter(
            onReadAloud = { entry -> ttsManager.speak("${entry.title}. ${entry.content}") },
            onDelete = { entry ->
                lifecycleScope.launch {
                    app.historyRepository.deleteEntry(entry.id)
                    ttsManager.speak(getString(R.string.history_entry_deleted))
                }
            },
        )

        binding.rvHistory.layoutManager = LinearLayoutManager(this)
        binding.rvHistory.adapter = adapter

        applyWindowInsets()
        setupListeners()
        observeSettingsAndHistory()
    }

    override fun onResume() {
        super.onResume()
        if (handsFreeEnabled && hasMicPermission()) {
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
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootHistory) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.historyTopBar.updatePadding(top = systemBars.top + 12)
            binding.historyAudioBar.updatePadding(bottom = systemBars.bottom + 12)
            insets
        }
    }

    private fun setupListeners() {
        binding.btnHistoryBack.setOnClickListener {
            ttsManager.stop()
            finish()
        }

        binding.btnHistoryStopSpeech.setOnClickListener {
            ttsManager.stop()
        }

        binding.btnFilterAll.setOnClickListener { setFilter(Filter.ALL) }
        binding.btnFilterScenes.setOnClickListener { setFilter(Filter.SCENES) }
        binding.btnFilterText.setOnClickListener { setFilter(Filter.TEXT) }

        binding.btnClearAllHistory.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.history_clear_confirm_title)
                .setMessage(R.string.history_clear_confirm_body)
                .setPositiveButton(R.string.action_clear_all) { _, _ ->
                    lifecycleScope.launch {
                        app.historyRepository.clearAll()
                        ttsManager.speak(getString(R.string.history_cleared))
                    }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun observeSettingsAndHistory() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    app.settingsDataStore.settingsFlow.collect { settings ->
                        val locale = AccessibilityHelper.localeForCode(settings.languageCode)
                        activeLanguageTag = locale.toLanguageTag()
                        ttsManager.setSpeechRate(settings.speechRate)
                        ttsManager.setLanguage(locale)
                        handsFreeEnabled = settings.handsFreeVoiceEnabled
                        speechManager.setContinuousMode(
                            enabled = handsFreeEnabled && hasMicPermission(),
                            languageTag = activeLanguageTag,
                        )
                        if (!handsFreeEnabled) {
                            speechManager.pauseForExternalEvent()
                        } else if (((!ttsManager.isSpeakingNow() && !ttsManager.isPausedNow()) || allowConcurrentGuidanceSpeech) &&
                            hasMicPermission() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                        ) {
                            speechManager.resumeIfContinuous(0L)
                        }
                    }
                }
                launch {
                    app.historyRepository.observeHistory().collect { entries ->
                        allEntries = entries
                        applyFilter()
                        binding.btnClearAllHistory.isEnabled = entries.isNotEmpty()
                        if (!announcedEntryCommands) {
                            announcedEntryCommands = true
                            speakConcurrentGuidance(getString(R.string.history_intro_commands, entries.size))
                        }
                    }
                }
            }
        }
    }

    private fun setFilter(filter: Filter) {
        activeFilter = filter
        updateFilterPills()
        applyFilter()
    }

    private fun applyFilter() {
        val filtered = when (activeFilter) {
            Filter.ALL -> allEntries
            Filter.SCENES -> allEntries.filter {
                it.mode == "DESCRIBE_SURROUNDINGS" || it.mode == "IDENTIFY_OBJECTS" || it.mode == "ASK_QUESTION"
            }
            Filter.TEXT -> allEntries.filter {
                it.mode == "READ_TEXT" || it.mode == "READ_TEXT_CLOUD" || it.mode == "OCR_SUMMARY"
            }
        }
        adapter.submitList(filtered)
        binding.tvHistoryEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun updateFilterPills() {
        val primary = ContextCompat.getColor(this, R.color.access_primary)
        val onPrimary = ContextCompat.getColor(this, R.color.access_on_primary)
        val surface = ContextCompat.getColor(this, R.color.access_surface)
        val textPrimary = ContextCompat.getColor(this, R.color.access_text_primary)

        val mapping = listOf(
            binding.btnFilterAll to (activeFilter == Filter.ALL),
            binding.btnFilterScenes to (activeFilter == Filter.SCENES),
            binding.btnFilterText to (activeFilter == Filter.TEXT),
        )
        for ((button, selected) in mapping) {
            button.setBackgroundColor(if (selected) primary else surface)
            button.setTextColor(if (selected) onPrimary else textPrimary)
        }
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun speakConcurrentGuidance(message: String) {
        allowConcurrentGuidanceSpeech = true
        concurrentEchoGuardUntilMs = System.currentTimeMillis() + 14_000L
        ttsManager.speak(message)
        if (handsFreeEnabled && hasMicPermission() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            speechManager.resumeIfContinuous(0L)
        }
    }

    override fun onListeningStarted() = Unit

    override fun onListeningEnded() = Unit

    override fun onListeningError(userMessage: String) {
        if (allowConcurrentGuidanceSpeech) {
            speechManager.resumeIfContinuous(120L)
            return
        }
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
            VoiceCommand.READ_LATEST -> {
                val top = adapter.currentList.firstOrNull()
                if (top == null) {
                    ttsManager.speak(getString(R.string.history_nothing_to_read))
                } else {
                    ttsManager.speak("${top.title}. ${top.content}")
                }
            }
            VoiceCommand.FILTER_ALL -> setFilter(Filter.ALL)
            VoiceCommand.FILTER_SCENES -> setFilter(Filter.SCENES)
            VoiceCommand.FILTER_TEXT -> setFilter(Filter.TEXT)
            VoiceCommand.CLEAR -> binding.btnClearAllHistory.performClick()
            VoiceCommand.REPEAT -> ttsManager.repeat()
            VoiceCommand.STOP -> ttsManager.stop()
            VoiceCommand.GO_BACK -> finish()
            else -> ttsManager.speak(getString(R.string.voice_unknown_command, rawText))
        }
    }
}
