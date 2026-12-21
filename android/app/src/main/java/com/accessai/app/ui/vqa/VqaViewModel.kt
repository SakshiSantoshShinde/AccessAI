package com.accessai.app.ui.vqa

import androidx.lifecycle.ViewModel
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class VqaViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(VqaUiState())
    val uiState: StateFlow<VqaUiState> = _uiState.asStateFlow()

    fun setImagePath(path: String) {
        _uiState.update { it.copy(imagePath = path) }
    }

    fun setStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun onLoadingStarted(message: String) {
        _uiState.update { it.copy(isLoading = true, statusMessage = message) }
    }

    fun onTurnAnswered(question: String, answer: String, statusMessage: String) {
        _uiState.update { current ->
            current.copy(
                isLoading = false,
                turns = current.turns + VqaTurn(question = question, answer = answer),
                statusMessage = statusMessage,
            )
        }
    }

    fun onError(message: String) {
        _uiState.update { it.copy(isLoading = false, statusMessage = message) }
    }

    fun onListeningChanged(listening: Boolean) {
        _uiState.update { it.copy(isListening = listening) }
    }

    fun onSpeechStateChanged(speaking: Boolean, paused: Boolean) {
        _uiState.update { it.copy(isSpeaking = speaking, isPaused = paused) }
    }

    fun buildHistoryJson(maxTurns: Int = 6): String {
        val recent = _uiState.value.turns.takeLast(maxTurns)
        return gson.toJson(recent)
    }

    fun clearConversation(message: String) {
        _uiState.update { it.copy(turns = emptyList(), isLoading = false, statusMessage = message) }
    }

    companion object {
        private val gson = Gson()
    }
}
