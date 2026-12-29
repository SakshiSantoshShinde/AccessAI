package com.accessai.app.ui.camera

/**
 * Immutable UI state for the accessible CameraX capture screen.
 */
data class CameraUiState(
    val mode: CameraMode = CameraMode.DESCRIBE_SURROUNDINGS,
    val statusText: String = "",
    val isCameraReady: Boolean = false,
    val isPermissionDenied: Boolean = false,
    val isProcessing: Boolean = false,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val isFlashOn: Boolean = false,
    val agentTraceText: String = "",
    val capturedPreviewPath: String? = null,
    val capturedWidth: Int = 0,
    val capturedHeight: Int = 0,
    val capturedSizeKb: Long = 0L,
) {
    val hasCapturedImage: Boolean
        get() = !capturedPreviewPath.isNullOrBlank()
}
