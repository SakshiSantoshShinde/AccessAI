package com.accessai.app.ui.camera

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * ViewModel for [CameraActivity].
 * Tracks camera readiness, capture preview metadata, voice state, and accessible status text.
 */
class CameraViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    fun setMode(mode: CameraMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun updateStatus(message: String) {
        _uiState.update { it.copy(statusText = message) }
    }

    fun onCameraReady(readyMessage: String) {
        _uiState.update {
            it.copy(
                isCameraReady = true,
                isPermissionDenied = false,
                statusText = readyMessage,
            )
        }
    }

    fun onPermissionDenied(message: String) {
        _uiState.update {
            it.copy(
                isCameraReady = false,
                isPermissionDenied = true,
                statusText = message,
            )
        }
    }

    fun onProcessingStarted(message: String) {
        _uiState.update {
            it.copy(
                isProcessing = true,
                statusText = message,
            )
        }
    }

    fun onImagePrepared(
        previewPath: String,
        width: Int,
        height: Int,
        sizeBytes: Long,
        confirmationMessage: String,
    ) {
        val sizeKb = ((sizeBytes + 1023L) / 1024L).coerceAtLeast(1L)
        _uiState.update {
            it.copy(
                isProcessing = false,
                capturedPreviewPath = previewPath,
                capturedWidth = width,
                capturedHeight = height,
                capturedSizeKb = sizeKb,
                statusText = confirmationMessage,
            )
        }
    }

    fun onProcessingFailed(message: String) {
        _uiState.update {
            it.copy(
                isProcessing = false,
                statusText = message,
            )
        }
    }

    fun clearCapturedImage(readyMessage: String) {
        _uiState.update {
            it.copy(
                capturedPreviewPath = null,
                capturedWidth = 0,
                capturedHeight = 0,
                capturedSizeKb = 0L,
                agentTraceText = "",
                isProcessing = false,
                statusText = readyMessage,
            )
        }
    }

    fun onAgentTraceReady(trace: String) {
        _uiState.update { it.copy(agentTraceText = trace) }
    }

    fun onFlashChanged(enabled: Boolean) {
        _uiState.update { it.copy(isFlashOn = enabled) }
    }

    fun onListeningChanged(listening: Boolean) {
        _uiState.update { it.copy(isListening = listening) }
    }

    fun onSpeechStateChanged(speaking: Boolean, paused: Boolean) {
        _uiState.update { it.copy(isSpeaking = speaking, isPaused = paused) }
    }
}
