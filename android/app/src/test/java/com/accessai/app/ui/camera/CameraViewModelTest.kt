package com.accessai.app.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraViewModelTest {

    @Test
    fun modeSelectionAndImagePreparationUpdateStateCleanly() {
        val vm = CameraViewModel()
        vm.setMode(CameraMode.READ_TEXT)
        assertEquals(CameraMode.READ_TEXT, vm.uiState.value.mode)

        vm.onCameraReady("Camera ready")
        assertTrue(vm.uiState.value.isCameraReady)
        assertFalse(vm.uiState.value.isPermissionDenied)

        vm.onProcessingStarted("Processing...")
        assertTrue(vm.uiState.value.isProcessing)

        vm.onImagePrepared(
            previewPath = "/tmp/test.jpg",
            width = 768,
            height = 1024,
            sizeBytes = 2048L,
            confirmationMessage = "Prepared",
        )
        val state = vm.uiState.value
        assertFalse(state.isProcessing)
        assertTrue(state.hasCapturedImage)
        assertEquals(768, state.capturedWidth)
        assertEquals(1024, state.capturedHeight)
        assertEquals(2L, state.capturedSizeKb)

        vm.clearCapturedImage("Ready again")
        assertFalse(vm.uiState.value.hasCapturedImage)
        assertNull(vm.uiState.value.capturedPreviewPath)
        assertEquals("Ready again", vm.uiState.value.statusText)
    }

    @Test
    fun permissionDenialClearsCameraReadiness() {
        val vm = CameraViewModel()
        vm.onCameraReady("Ready")
        vm.onPermissionDenied("Denied")

        assertFalse(vm.uiState.value.isCameraReady)
        assertTrue(vm.uiState.value.isPermissionDenied)
        assertEquals("Denied", vm.uiState.value.statusText)
    }
}
