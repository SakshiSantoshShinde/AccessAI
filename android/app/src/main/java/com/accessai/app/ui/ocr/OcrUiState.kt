package com.accessai.app.ui.ocr

import com.accessai.app.ocr.OcrScriptMode

data class OcrUiState(
    val imagePath: String = "",
    val scriptMode: OcrScriptMode = OcrScriptMode.AUTO,
    val extractedText: String = "",
    val summaryText: String = "",
    val sourceLabel: String = "",
    val statusMessage: String = "",
    val isLoading: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
) {
    val hasText: Boolean
        get() = extractedText.isNotBlank()
}
