package com.accessai.app.ui.home

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * ViewModel for the Home Screen.
 * Manages accessible status, voice listening state, and TTS playback state
 * independently of the Activity lifecycle.
 */
class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun onActionSelected(action: HomeAction) {
        _uiState.update { current ->
            current.copy(
                statusMessageRes = action.statusMessageRes,
                customStatusText = null,
                lastSelectedAction = action,
                announcementCounter = current.announcementCounter + 1,
            )
        }
    }

    fun showCustomStatus(text: String) {
        _uiState.update { current ->
            current.copy(
                customStatusText = text,
                announcementCounter = current.announcementCounter + 1,
            )
        }
    }

    fun onListeningChanged(listening: Boolean) {
        _uiState.update { it.copy(isListening = listening) }
    }

    fun onSpeechStateChanged(speaking: Boolean, paused: Boolean) {
        _uiState.update { it.copy(isSpeaking = speaking, isPaused = paused) }
    }
}
