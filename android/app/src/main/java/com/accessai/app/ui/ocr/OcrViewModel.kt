package com.accessai.app.ui.ocr

import androidx.lifecycle.ViewModel
import com.accessai.app.ocr.OcrScriptMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class OcrViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(OcrUiState())
    val uiState: StateFlow<OcrUiState> = _uiState.asStateFlow()

    fun setImagePath(path: String) {
        _uiState.update { it.copy(imagePath = path) }
    }

    fun setScriptMode(mode: OcrScriptMode) {
        _uiState.update { it.copy(scriptMode = mode) }
    }

    fun onLoadingStarted(message: String) {
        _uiState.update { it.copy(isLoading = true, statusMessage = message) }
    }

    fun onTextExtracted(text: String, sourceLabel: String, statusMessage: String) {
        _uiState.update {
            it.copy(
                isLoading = false,
                extractedText = text,
                summaryText = "",
                sourceLabel = sourceLabel,
                statusMessage = statusMessage,
            )
        }
    }

    fun onSummaryReady(summary: String, statusMessage: String) {
        _uiState.update {
            it.copy(
                isLoading = false,
                summaryText = summary,
                statusMessage = statusMessage,
            )
        }
    }

    fun onError(message: String) {
        _uiState.update { it.copy(isLoading = false, statusMessage = message) }
    }

    fun onSpeechStateChanged(speaking: Boolean, paused: Boolean) {
        _uiState.update { it.copy(isSpeaking = speaking, isPaused = paused) }
    }
}
