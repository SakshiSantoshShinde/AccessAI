package com.accessai.app.ui.vqa

data class VqaUiState(
    val imagePath: String = "",
    val turns: List<VqaTurn> = emptyList(),
    val statusMessage: String = "",
    val isLoading: Boolean = false,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
)
