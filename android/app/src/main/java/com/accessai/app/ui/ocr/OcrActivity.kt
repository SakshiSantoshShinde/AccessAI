package com.accessai.app.ui.ocr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import com.accessai.app.databinding.ActivityOcrBinding
import com.accessai.app.ocr.MlKitOcrManager
import com.accessai.app.ocr.OcrScriptMode
import com.accessai.app.util.AccessibilityHelper
import com.accessai.app.voice.TtsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Accessible Smart Text Reader screen powered by on-device ML Kit OCR v2
 * (Latin + Devanagari, works offline). Supports optional backend summarization
 * and cloud VLM OCR fallback for difficult handwriting/stylized text.
 */
class OcrActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOcrBinding
    private val viewModel: OcrViewModel by viewModels()

    private lateinit var ttsManager: TtsManager
    private val ocrManager = MlKitOcrManager()
    private var activeLanguageCode = "en"

    private val app: AccessAiApp
        get() = application as AccessAiApp

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityOcrBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val imagePath = intent.getStringExtra(EXTRA_IMAGE_PATH).orEmpty()
        viewModel.setImagePath(imagePath)

        ttsManager = TtsManager(this) { speaking, paused ->
            viewModel.onSpeechStateChanged(speaking, paused)
        }

        applyWindowInsets()
        loadThumbnail(imagePath)
        setupListeners()
        observeUiState()
        observeSettings()

        if (savedInstanceState == null) {
            runOnDeviceOcr(OcrScriptMode.AUTO)
        }
    }

    override fun onDestroy() {
        ocrManager.close()
        ttsManager.shutdown()
        super.onDestroy()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootOcr) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.ocrTopBar.updatePadding(top = systemBars.top + 12)
            binding.ocrControls.updatePadding(bottom = systemBars.bottom + 16)
            insets
        }
    }

    private fun loadThumbnail(path: String) {
        val file = File(path)
        if (file.exists()) {
            binding.ivOcrThumb.setImageBitmap(BitmapFactory.decodeFile(path))
        }
    }

    private fun setupListeners() {
        binding.btnOcrBack.setOnClickListener {
            ttsManager.stop()
            finish()
        }

        binding.btnScriptAuto.setOnClickListener { runOnDeviceOcr(OcrScriptMode.AUTO) }
        binding.btnScriptLatin.setOnClickListener { runOnDeviceOcr(OcrScriptMode.LATIN) }
        binding.btnScriptDevanagari.setOnClickListener { runOnDeviceOcr(OcrScriptMode.DEVANAGARI) }

        binding.btnSummarizeOcr.setOnClickListener { summarizeExtractedText() }
        binding.btnCloudOcrFallback.setOnClickListener { runCloudOcrFallback() }
        binding.btnCopyOcr.setOnClickListener { copyExtractedText() }

        binding.btnOcrRepeat.setOnClickListener {
            if (ttsManager.hasLastMessage()) {
                ttsManager.repeat()
            } else if (viewModel.uiState.value.hasText) {
                ttsManager.speak(viewModel.uiState.value.extractedText)
            }
        }
        binding.btnOcrPauseResume.setOnClickListener {
            if (ttsManager.isPausedNow()) ttsManager.resume() else ttsManager.pause()
        }
        binding.btnOcrStop.setOnClickListener { ttsManager.stop() }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.tvOcrStatus.text = state.statusMessage
                    binding.tvOcrSource.text = state.sourceLabel.ifBlank {
                        getString(R.string.ocr_source_on_device)
                    }
                    binding.progressOcr.visibility = if (state.isLoading) View.VISIBLE else View.GONE
                    binding.tvExtractedText.text = state.extractedText.ifBlank {
                        getString(R.string.ocr_empty_placeholder)
                    }
                    binding.cardOcrSummary.visibility = if (state.summaryText.isNotBlank()) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                    binding.tvOcrSummary.text = state.summaryText
                    binding.btnSummarizeOcr.isEnabled = !state.isLoading && state.hasText
                    binding.btnCopyOcr.isEnabled = !state.isLoading && state.hasText
                    binding.btnCloudOcrFallback.isEnabled = !state.isLoading
                    binding.btnOcrPauseResume.text = if (state.isPaused) {
                        getString(R.string.action_resume)
                    } else {
                        getString(R.string.action_pause)
                    }
                    binding.btnOcrPauseResume.contentDescription = binding.btnOcrPauseResume.text
                }
            }
        }
    }

    private fun runOnDeviceOcr(mode: OcrScriptMode) {
        val file = File(viewModel.uiState.value.imagePath)
        if (!file.exists()) {
            val msg = getString(R.string.ocr_missing_image)
            viewModel.onError(msg)
            ttsManager.speak(msg)
            return
        }

        viewModel.setScriptMode(mode)
        val scanningMsg = getString(R.string.ocr_scanning)
        viewModel.onLoadingStarted(scanningMsg)
        ttsManager.stop()

        lifecycleScope.launch {
            val result = withContext(Dispatchers.Default) {
                ocrManager.extractText(this@OcrActivity, file, mode)
            }
            result.onSuccess { text ->
                if (text.isBlank()) {
                    val emptyMsg = getString(R.string.ocr_no_text_found)
                    viewModel.onTextExtracted("", getString(R.string.ocr_source_on_device), emptyMsg)
                    ttsManager.speak(emptyMsg)
                } else {
                    val readyMsg = getString(R.string.ocr_ready_status, text.length)
                    viewModel.onTextExtracted(text, getString(R.string.ocr_source_on_device), readyMsg)
                    app.historyRepository.saveIfEnabled(
                        mode = "READ_TEXT",
                        title = getString(R.string.ocr_screen_title),
                        content = text,
                        languageCode = activeLanguageCode,
                    )
                    ttsManager.speak(text)
                }
            }.onFailure { err ->
                val msg = getString(R.string.ocr_failed, err.localizedMessage ?: "unknown error")
                viewModel.onError(msg)
                ttsManager.speak(msg)
            }
        }
    }

    private fun summarizeExtractedText() {
        val text = viewModel.uiState.value.extractedText.trim()
        if (text.length < 40) {
            val msg = getString(R.string.ocr_too_short_to_summarize)
            viewModel.onError(msg)
            ttsManager.speak(msg)
            return
        }

        val loadingMsg = getString(R.string.ocr_summarizing)
        viewModel.onLoadingStarted(loadingMsg)
        ttsManager.speak(loadingMsg)

        lifecycleScope.launch {
            when (val res = app.visionRepository.summarizeText(text, currentLanguageCode())) {
                is ApiResult.Success -> {
                    viewModel.onSummaryReady(res.data.summary, getString(R.string.ocr_summary_ready))
                    app.historyRepository.saveIfEnabled(
                        mode = "OCR_SUMMARY",
                        title = getString(R.string.ocr_summary_heading),
                        content = res.data.summary,
                        languageCode = activeLanguageCode,
                    )
                    ttsManager.speak(res.data.summary)
                }
                is ApiResult.Error -> {
                    val msg = getString(R.string.camera_upload_error, res.userMessage)
                    viewModel.onError(msg)
                    ttsManager.speak(msg)
                }
            }
        }
    }

    private fun runCloudOcrFallback() {
        val file = File(viewModel.uiState.value.imagePath)
        if (!file.exists()) {
            val msg = getString(R.string.ocr_missing_image)
            viewModel.onError(msg)
            ttsManager.speak(msg)
            return
        }

        val loadingMsg = getString(R.string.ocr_cloud_loading)
        viewModel.onLoadingStarted(loadingMsg)
        ttsManager.speak(loadingMsg)

        lifecycleScope.launch {
            when (val res = app.visionRepository.readTextCloud(file, currentLanguageCode())) {
                is ApiResult.Success -> {
                    val text = res.data.extractedText.trim()
                    val status = getString(R.string.ocr_ready_status, text.length)
                    viewModel.onTextExtracted(text, getString(R.string.ocr_source_cloud), status)
                    app.historyRepository.saveIfEnabled(
                        mode = "READ_TEXT_CLOUD",
                        title = getString(R.string.ocr_screen_title),
                        content = text,
                        languageCode = activeLanguageCode,
                    )
                    ttsManager.speak(text)
                }
                is ApiResult.Error -> {
                    val msg = getString(R.string.camera_upload_error, res.userMessage)
                    viewModel.onError(msg)
                    ttsManager.speak(msg)
                }
            }
        }
    }

    private fun copyExtractedText() {
        val text = viewModel.uiState.value.extractedText.trim()
        if (text.isEmpty()) return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("AccessAI OCR", text))
        val msg = getString(R.string.ocr_copied_to_clipboard)
        viewModel.onError(msg)
        ttsManager.speak(msg)
    }

    private fun currentLanguageCode(): String = activeLanguageCode

    private fun observeSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.settingsDataStore.settingsFlow.collect { settings ->
                    activeLanguageCode = settings.languageCode
                    ttsManager.setSpeechRate(settings.speechRate)
                    ttsManager.setLanguage(AccessibilityHelper.localeForCode(settings.languageCode))
                    if (settings.largeTextMode) {
                        binding.tvExtractedText.textSize = 22f
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_IMAGE_PATH = "extra_ocr_image_path"

        fun createIntent(context: Context, imagePath: String): Intent {
            return Intent(context, OcrActivity::class.java).apply {
                putExtra(EXTRA_IMAGE_PATH, imagePath)
            }
        }
    }
}
