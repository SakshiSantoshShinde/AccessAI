package com.accessai.app.ui.history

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
import com.accessai.app.voice.TtsManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Displays saved text-only history entries stored in Room Database.
 * Supports reading any entry aloud, deleting individual entries, and clearing all history.
 */
class HistoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistoryBinding
    private lateinit var ttsManager: TtsManager
    private lateinit var adapter: HistoryAdapter
    private var allEntries: List<HistoryEntity> = emptyList()
    private var activeFilter: Filter = Filter.ALL

    private enum class Filter { ALL, SCENES, TEXT }

    private val app: AccessAiApp
        get() = application as AccessAiApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ttsManager = TtsManager(this)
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

    override fun onDestroy() {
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
                        ttsManager.setSpeechRate(settings.speechRate)
                        ttsManager.setLanguage(AccessibilityHelper.localeForCode(settings.languageCode))
                    }
                }
                launch {
                    app.historyRepository.observeHistory().collect { entries ->
                        allEntries = entries
                        applyFilter()
                        binding.btnClearAllHistory.isEnabled = entries.isNotEmpty()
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
}
