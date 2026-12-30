package com.accessai.app.ui.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.accessai.app.AccessAiApp
import com.accessai.app.R
import com.accessai.app.data.remote.ApiResult
import com.accessai.app.databinding.ActivityCameraBinding
import com.accessai.app.ui.ocr.OcrActivity
import com.accessai.app.ui.vqa.VqaActivity
import com.accessai.app.util.AccessibilityHelper
import com.accessai.app.util.AudioCueHelper
import com.accessai.app.util.ImageProcessor
import com.accessai.app.util.ProcessedImage
import com.accessai.app.voice.SpeechCommandManager
import com.accessai.app.voice.TtsManager
import com.accessai.app.voice.VoiceCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Accessible CameraX screen supporting live capture, gallery Photo Picker,
 * EXIF/resize preparation, audio confirmation cues, and push-to-talk voice commands.
 *
 * Phase 2 stops honestly after preparing the image locally. Phases 3-5 connect
 * upload to FastAPI, Gemini scene descriptions, ML Kit OCR, and Visual Q&A.
 */
class CameraActivity : AppCompatActivity(), SpeechCommandManager.Listener {

    private lateinit var binding: ActivityCameraBinding
    private val viewModel: CameraViewModel by viewModels()

    private lateinit var ttsManager: TtsManager
    private lateinit var speechManager: SpeechCommandManager
    private val audioCueHelper = AudioCueHelper()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeLanguageCode = "en"
    private var activeLanguageTag = "en-US"
    private var handsFreeEnabled = true
    private var allowConcurrentGuidanceSpeech = false
    private var concurrentEchoGuardUntilMs = 0L

    private val app: AccessAiApp
        get() = application as AccessAiApp

    private var imageCapture: ImageCapture? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var pendingVoiceStartRunnable: Runnable? = null

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            val message = getString(R.string.camera_permission_denied)
            viewModel.onPermissionDenied(message)
            audioCueHelper.playError()
            ttsManager.speak(message)
        }
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            beginPushToTalk()
        } else {
            val message = getString(R.string.voice_permission_denied)
            viewModel.updateStatus(message)
            audioCueHelper.playError()
            ttsManager.speak(message)
        }
    }

    private val galleryPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) {
            val message = getString(R.string.gallery_cancelled)
            viewModel.updateStatus(message)
            ttsManager.speak(message)
            return@registerForActivityResult
        }
        processSelectedImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityCameraBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val mode = CameraMode.fromName(intent.getStringExtra(CameraMode.EXTRA_MODE))
        viewModel.setMode(mode)
        binding.tvCameraTitle.text = getString(mode.titleRes)

        ttsManager = TtsManager(this) { speaking, paused ->
            viewModel.onSpeechStateChanged(speaking, paused)
            if (speaking) {
                if (!allowConcurrentGuidanceSpeech) {
                    speechManager.pauseForExternalEvent()
                }
            } else {
                val wasGuidanceSpeech = allowConcurrentGuidanceSpeech
                if (wasGuidanceSpeech) {
                    allowConcurrentGuidanceSpeech = false
                    concurrentEchoGuardUntilMs = System.currentTimeMillis() + 1_000L
                }
                if (!paused && handsFreeEnabled && hasMicPermission() &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    speechManager.resumeIfContinuous(if (wasGuidanceSpeech) 80L else 120L)
                }
            }
        }
        speechManager = SpeechCommandManager(this, this)

        applyWindowInsets()
        setupListeners()
        observeUiState()
        observeSettings()
        ensureCameraPermissionAndStart()
    }

    override fun onResume() {
        super.onResume()
        if (handsFreeEnabled && hasMicPermission()) {
            speechManager.setContinuousMode(true, activeLanguageTag)
            if (!ttsManager.isSpeakingNow() && !ttsManager.isPausedNow()) {
                speechManager.resumeIfContinuous(0L)
            }
        }
    }

    override fun onPause() {
        speechManager.pauseForExternalEvent()
        super.onPause()
    }

    override fun onStop() {
        pendingVoiceStartRunnable?.let { mainHandler.removeCallbacks(it) }
        speechManager.stopListening()
        super.onStop()
    }

    override fun onDestroy() {
        pendingVoiceStartRunnable?.let { mainHandler.removeCallbacks(it) }
        cameraProvider?.unbindAll()
        speechManager.destroy()
        ttsManager.shutdown()
        super.onDestroy()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootCamera) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.topBar.updatePadding(top = systemBars.top + 12)
            binding.controlsContainer.updatePadding(bottom = systemBars.bottom + 16)
            insets
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            ttsManager.stop()
            finish()
        }

        binding.btnCapture.setOnClickListener {
            if (viewModel.uiState.value.hasCapturedImage) {
                resetToLiveCamera()
            } else {
                capturePhoto()
            }
        }

        binding.btnUploadBackend.setOnClickListener {
            uploadCapturedImageToBackend()
        }

        binding.btnAskFollowUp.setOnClickListener {
            val path = viewModel.uiState.value.capturedPreviewPath ?: return@setOnClickListener
            ttsManager.stop()
            startActivity(
                VqaActivity.createIntent(
                    context = this,
                    imagePath = path,
                    initialContext = viewModel.uiState.value.statusText,
                ),
            )
        }

        binding.btnGallery.setOnClickListener {
            ttsManager.stop()
            galleryPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }

        binding.btnFlash.setOnClickListener {
            setFlashEnabled(!viewModel.uiState.value.isFlashOn)
        }

        binding.btnCameraVoice.setOnClickListener {
            if (viewModel.uiState.value.isListening) {
                speechManager.stopListening()
            } else {
                requestMicAndListen()
            }
        }

        binding.btnCameraRepeat.setOnClickListener {
            if (ttsManager.hasLastMessage()) {
                ttsManager.repeat()
            } else {
                ttsManager.speak(viewModel.uiState.value.statusText)
            }
        }

        binding.btnCameraPauseResume.setOnClickListener {
            if (ttsManager.isPausedNow()) {
                ttsManager.resume()
            } else {
                ttsManager.pause()
            }
        }

        binding.btnCameraStop.setOnClickListener {
            ttsManager.stop()
            speechManager.stopListening()
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    binding.tvCameraStatus.text = state.statusText
                    binding.progressCapture.visibility = if (state.isProcessing) View.VISIBLE else View.GONE
                    binding.tvPermissionHint.visibility = if (state.isPermissionDenied && !state.hasCapturedImage) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }

                    if (state.hasCapturedImage) {
                        binding.previewView.visibility = View.GONE
                        binding.ivCapturedPreview.visibility = View.VISIBLE
                        binding.tvCaptureMeta.visibility = View.VISIBLE
                        binding.btnUploadBackend.visibility = View.VISIBLE
                        binding.btnUploadBackend.isEnabled = !state.isProcessing
                        binding.btnAskFollowUp.visibility = View.VISIBLE
                        binding.btnAskFollowUp.isEnabled = !state.isProcessing
                        binding.tvCaptureMeta.text = getString(
                            R.string.camera_capture_meta,
                            state.capturedWidth,
                            state.capturedHeight,
                            state.capturedSizeKb,
                        )
                        binding.btnCapture.text = getString(R.string.action_retake)
                        binding.btnCapture.contentDescription = getString(R.string.desc_retake_image)
                        state.capturedPreviewPath?.let { path ->
                            val previewBitmap = BitmapFactory.decodeFile(path)
                            binding.ivCapturedPreview.setImageBitmap(previewBitmap)
                        }
                    } else {
                        binding.previewView.visibility = if (state.isPermissionDenied) View.GONE else View.VISIBLE
                        binding.ivCapturedPreview.visibility = View.GONE
                        binding.ivCapturedPreview.setImageDrawable(null)
                        binding.tvCaptureMeta.visibility = View.GONE
                        binding.btnUploadBackend.visibility = View.GONE
                        binding.btnAskFollowUp.visibility = View.GONE
                        binding.btnCapture.text = getString(R.string.action_capture_image)
                        binding.btnCapture.contentDescription = getString(R.string.desc_capture_image)
                    }

                    binding.btnFlash.text = if (state.isFlashOn) {
                        getString(R.string.action_flash_on)
                    } else {
                        getString(R.string.action_flash_off)
                    }
                    binding.tvAgentTrace.visibility = if (state.agentTraceText.isNotBlank()) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                    binding.tvAgentTrace.text = state.agentTraceText

                    binding.btnCapture.isEnabled = !state.isProcessing && (state.hasCapturedImage || state.isCameraReady)
                    binding.btnCameraVoice.text = if (state.isListening) {
                        getString(R.string.action_listening)
                    } else {
                        getString(R.string.action_voice_short)
                    }

                    binding.btnCameraPauseResume.text = if (state.isPaused) {
                        getString(R.string.action_resume)
                    } else {
                        getString(R.string.action_pause)
                    }
                    binding.btnCameraPauseResume.contentDescription = binding.btnCameraPauseResume.text
                }
            }
        }
    }

    private fun ensureCameraPermissionAndStart() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            startCamera()
        } else {
            val rationale = getString(R.string.camera_permission_rationale)
            viewModel.updateStatus(rationale)
            ttsManager.speak(rationale)
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = binding.previewView.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                imageCapture = capture

                provider.unbindAll()
                boundCamera = provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    capture,
                )
                viewModel.onFlashChanged(false)

                val readyMessage = getString(
                    R.string.camera_ready_prompt,
                    getString(viewModel.uiState.value.mode.titleRes),
                )
                viewModel.onCameraReady(readyMessage)
                speakConcurrentGuidance(readyMessage)
            }.onFailure { err ->
                val message = getString(R.string.camera_start_failed, err.localizedMessage ?: "unknown error")
                viewModel.onPermissionDenied(message)
                audioCueHelper.playError()
                ttsManager.speak(message)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun capturePhoto() {
        val capture = imageCapture ?: run {
            val message = getString(R.string.camera_not_ready)
            viewModel.updateStatus(message)
            ttsManager.speak(message)
            return
        }

        val processingMsg = getString(R.string.camera_processing)
        viewModel.onProcessingStarted(processingMsg)
        ttsManager.stop()

        val rawFile = ImageProcessor.createTempCaptureFile(this)
        val outputOptions = ImageCapture.OutputFileOptions.Builder(rawFile).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    audioCueHelper.playCaptureSuccess()
                    val (targetDim, targetQuality) = imageTargetForMode(viewModel.uiState.value.mode)
                    lifecycleScope.launch {
                        val result = withContext(Dispatchers.IO) {
                            ImageProcessor.processFromFile(
                                context = this@CameraActivity,
                                sourceFile = rawFile,
                                maxDimensionPx = targetDim,
                                jpegQuality = targetQuality,
                            ).also {
                                rawFile.delete()
                            }
                        }
                        handleProcessedImage(result)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    rawFile.delete()
                    val msg = getString(
                        R.string.camera_capture_failed,
                        exception.localizedMessage ?: "unknown error",
                    )
                    viewModel.onProcessingFailed(msg)
                    audioCueHelper.playError()
                    ttsManager.speak(msg)
                }
            },
        )
    }

    private fun processSelectedImage(uri: android.net.Uri) {
        viewModel.onProcessingStarted(getString(R.string.camera_processing))
        val (targetDim, targetQuality) = imageTargetForMode(viewModel.uiState.value.mode)
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImageProcessor.processFromUri(
                    context = this@CameraActivity,
                    uri = uri,
                    maxDimensionPx = targetDim,
                    jpegQuality = targetQuality,
                )
            }
            if (result.isSuccess) {
                audioCueHelper.playCaptureSuccess()
            } else {
                audioCueHelper.playError()
            }
            handleProcessedImage(result)
        }
    }

    private fun handleProcessedImage(result: Result<ProcessedImage>) {
        result.onSuccess { processed ->
            val mode = viewModel.uiState.value.mode
            val confirmation = getString(R.string.camera_uploading)
            viewModel.onImagePrepared(
                previewPath = processed.file.absolutePath,
                width = processed.width,
                height = processed.height,
                sizeBytes = processed.sizeBytes,
                confirmationMessage = confirmation,
            )
            when (mode) {
                CameraMode.READ_TEXT -> {
                    ttsManager.stop()
                    startActivity(OcrActivity.createIntent(this, processed.file.absolutePath))
                }
                CameraMode.ASK_QUESTION -> {
                    ttsManager.stop()
                    startActivity(VqaActivity.createIntent(this, processed.file.absolutePath))
                }
                CameraMode.DESCRIBE_SURROUNDINGS,
                CameraMode.IDENTIFY_OBJECTS,
                CameraMode.SMART_AGENT,
                CameraMode.IDENTIFY_CURRENCY,
                -> uploadCapturedImageToBackend()
            }
        }.onFailure { err ->
            val msg = getString(R.string.camera_capture_failed, err.localizedMessage ?: "unknown error")
            viewModel.onProcessingFailed(msg)
            audioCueHelper.playError()
            ttsManager.speak(msg)
        }
    }

    private fun resetToLiveCamera() {
        val message = getString(
            R.string.camera_ready_prompt,
            getString(viewModel.uiState.value.mode.titleRes),
        )
        viewModel.clearCapturedImage(message)
        ttsManager.speak(message)
    }

    private fun currentLanguageCode(): String = activeLanguageCode

    private fun observeSettings() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.settingsDataStore.settingsFlow.collect { settings ->
                    activeLanguageCode = settings.languageCode
                    val locale = AccessibilityHelper.localeForCode(settings.languageCode)
                    activeLanguageTag = locale.toLanguageTag()
                    ttsManager.setSpeechRate(settings.speechRate)
                    ttsManager.setLanguage(locale)
                    handsFreeEnabled = settings.handsFreeVoiceEnabled
                    speechManager.setContinuousMode(
                        enabled = handsFreeEnabled && hasMicPermission(),
                        languageTag = activeLanguageTag,
                    )
                    if (!handsFreeEnabled) {
                        speechManager.pauseForExternalEvent()
                    } else if (!ttsManager.isSpeakingNow() && !ttsManager.isPausedNow() &&
                        hasMicPermission() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) {
                        speechManager.resumeIfContinuous(80L)
                    }
                }
            }
        }
    }

    private fun imageTargetForMode(mode: CameraMode): Pair<Int, Int> {
        return if (mode == CameraMode.READ_TEXT) {
            ImageProcessor.MAX_DIMENSION_PX to ImageProcessor.JPEG_QUALITY
        } else {
            ImageProcessor.CLOUD_AI_DIMENSION_PX to ImageProcessor.CLOUD_AI_JPEG_QUALITY
        }
    }

    private fun uploadCapturedImageToBackend() {
        val state = viewModel.uiState.value
        val path = state.capturedPreviewPath ?: return
        val file = File(path)
        if (!file.exists()) {
            val msg = getString(R.string.camera_capture_failed, "image file no longer in cache")
            viewModel.onProcessingFailed(msg)
            ttsManager.speak(msg)
            return
        }

        val uploadingMsg = getString(R.string.camera_uploading)
        val language = currentLanguageCode()
        viewModel.onProcessingStarted(uploadingMsg)

        lifecycleScope.launch {
            val outcomeMessage = when (state.mode) {
                CameraMode.DESCRIBE_SURROUNDINGS -> when (
                    val res = app.visionRepository.describeImage(file, language)
                ) {
                    is ApiResult.Success -> {
                        app.historyRepository.saveIfEnabled(
                            mode = state.mode.name,
                            title = getString(state.mode.titleRes),
                            content = res.data.description,
                            languageCode = language,
                        )
                        getString(R.string.camera_upload_success, res.data.description)
                    }
                    is ApiResult.Error -> getString(R.string.camera_upload_error, res.userMessage)
                }
                CameraMode.IDENTIFY_OBJECTS -> when (
                    val res = app.visionRepository.identifyObjects(file, language)
                ) {
                    is ApiResult.Success -> {
                        val details = res.data.objects.take(6).joinToString(separator = "; ") { obj ->
                            "${obj.name} (${obj.approximatePosition})"
                        }
                        val spoken = if (details.isNotBlank()) {
                            "${res.data.summary} Visible objects: $details."
                        } else {
                            res.data.summary
                        }
                        app.historyRepository.saveIfEnabled(
                            mode = state.mode.name,
                            title = getString(state.mode.titleRes),
                            content = spoken,
                            languageCode = language,
                        )
                        getString(R.string.camera_upload_success, spoken)
                    }
                    is ApiResult.Error -> getString(R.string.camera_upload_error, res.userMessage)
                }
                CameraMode.READ_TEXT -> when (
                    val res = app.visionRepository.readTextCloud(file, language)
                ) {
                    is ApiResult.Success -> {
                        app.historyRepository.saveIfEnabled(
                            mode = state.mode.name,
                            title = getString(state.mode.titleRes),
                            content = res.data.extractedText,
                            languageCode = language,
                        )
                        getString(R.string.camera_upload_success, res.data.extractedText)
                    }
                    is ApiResult.Error -> getString(R.string.camera_upload_error, res.userMessage)
                }
                CameraMode.ASK_QUESTION -> when (
                    val res = app.visionRepository.askAboutImage(
                        imageFile = file,
                        question = "What is clearly visible in this image? Describe the main subject and key details.",
                        language = language,
                    )
                ) {
                    is ApiResult.Success -> {
                        app.historyRepository.saveIfEnabled(
                            mode = state.mode.name,
                            title = getString(state.mode.titleRes),
                            content = res.data.answer,
                            languageCode = language,
                        )
                        getString(R.string.camera_upload_success, res.data.answer)
                    }
                    is ApiResult.Error -> getString(R.string.camera_upload_error, res.userMessage)
                }
                CameraMode.IDENTIFY_CURRENCY -> when (
                    val res = app.visionRepository.identifyCurrency(file, language)
                ) {
                    is ApiResult.Success -> {
                        app.historyRepository.saveIfEnabled(
                            mode = state.mode.name,
                            title = getString(state.mode.titleRes),
                            content = res.data.summary,
                            languageCode = language,
                        )
                        getString(R.string.camera_upload_success, res.data.summary)
                    }
                    is ApiResult.Error -> getString(R.string.camera_upload_error, res.userMessage)
                }
                CameraMode.SMART_AGENT -> when (
                    val res = app.visionRepository.agenticAssist(
                        imageFile = file,
                        language = language,
                    )
                ) {
                    is ApiResult.Success -> {
                        val trace = res.data.agentSteps.joinToString(separator = "\n") { step ->
                            "Step ${step.stepNumber}: ${step.toolName} — ${step.summary} (${step.durationMs}ms)"
                        }
                        viewModel.onAgentTraceReady(trace)
                        app.historyRepository.saveIfEnabled(
                            mode = state.mode.name,
                            title = getString(state.mode.titleRes),
                            content = res.data.finalAnswer,
                            languageCode = language,
                        )
                        getString(R.string.camera_upload_success, res.data.finalAnswer)
                    }
                    is ApiResult.Error -> getString(R.string.camera_upload_error, res.userMessage)
                }
            }
            val isSuccessResult = outcomeMessage.isNotBlank() &&
                !outcomeMessage.startsWith("Could not complete analysis") &&
                !outcomeMessage.startsWith("विश्लेषण")
            viewModel.onProcessingFailed(outcomeMessage)
            if (isSuccessResult) {
                speakConcurrentGuidance(getString(R.string.camera_result_commands_hint, outcomeMessage))
            } else {
                ttsManager.speak(outcomeMessage)
            }
        }
    }

    private fun speakConcurrentGuidance(message: String) {
        allowConcurrentGuidanceSpeech = true
        concurrentEchoGuardUntilMs = System.currentTimeMillis() + 15_000L
        ttsManager.speak(message)
        if (handsFreeEnabled && hasMicPermission() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            speechManager.resumeIfContinuous(0L)
        }
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMicAndListen() {
        if (hasMicPermission()) {
            beginPushToTalk()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun beginPushToTalk() {
        ttsManager.stop()
        audioCueHelper.playListeningStart()
        viewModel.updateStatus(getString(R.string.voice_listening_status))

        pendingVoiceStartRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            speechManager.startListening(activeLanguageTag)
        }
        pendingVoiceStartRunnable = runnable
        mainHandler.postDelayed(runnable, 100L)
    }

    override fun onListeningStarted() {
        viewModel.onListeningChanged(true)
    }

    override fun onListeningEnded() {
        viewModel.onListeningChanged(false)
    }

    override fun onListeningError(userMessage: String) {
        if (allowConcurrentGuidanceSpeech) {
            speechManager.resumeIfContinuous(120L)
            return
        }
        viewModel.updateStatus(userMessage)
        audioCueHelper.playError()
        ttsManager.speak(userMessage)
    }

    override fun onCommandRecognized(command: VoiceCommand, rawText: String) {
        if ((allowConcurrentGuidanceSpeech || System.currentTimeMillis() <= concurrentEchoGuardUntilMs) &&
            com.accessai.app.voice.VoiceCommandParser.isWelcomeEcho(rawText)
        ) {
            speechManager.resumeIfContinuous(80L)
            return
        }
        if (allowConcurrentGuidanceSpeech) {
            allowConcurrentGuidanceSpeech = false
            ttsManager.stop()
        }
        when (command) {
            VoiceCommand.CAPTURE -> {
                if (viewModel.uiState.value.hasCapturedImage) {
                    resetToLiveCamera()
                } else {
                    capturePhoto()
                }
            }
            VoiceCommand.RETAKE -> resetToLiveCamera()
            VoiceCommand.OPEN_GALLERY -> {
                ttsManager.stop()
                galleryPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }
            VoiceCommand.REPEAT -> ttsManager.repeat()
            VoiceCommand.STOP -> {
                ttsManager.stop()
                viewModel.updateStatus(getString(R.string.voice_stopped))
            }
            VoiceCommand.GO_BACK -> finish()
            VoiceCommand.HELP -> {
                val helpMsg = getString(R.string.camera_voice_help)
                viewModel.updateStatus(helpMsg)
                speakConcurrentGuidance(helpMsg)
            }
            VoiceCommand.DESCRIBE_SURROUNDINGS -> switchMode(CameraMode.DESCRIBE_SURROUNDINGS)
            VoiceCommand.READ_TEXT -> switchMode(CameraMode.READ_TEXT)
            VoiceCommand.IDENTIFY_OBJECTS -> switchMode(CameraMode.IDENTIFY_OBJECTS)
            VoiceCommand.ASK_QUESTION -> {
                val capturedPath = viewModel.uiState.value.capturedPreviewPath
                if (!capturedPath.isNullOrBlank()) {
                    ttsManager.stop()
                    startActivity(
                        VqaActivity.createIntent(
                            context = this,
                            imagePath = capturedPath,
                            initialContext = viewModel.uiState.value.statusText,
                        ),
                    )
                } else {
                    switchMode(CameraMode.ASK_QUESTION)
                }
            }
            VoiceCommand.SMART_AGENT -> switchMode(CameraMode.SMART_AGENT)
            VoiceCommand.IDENTIFY_CURRENCY -> switchMode(CameraMode.IDENTIFY_CURRENCY)
            VoiceCommand.FLASH_ON -> setFlashEnabled(true)
            VoiceCommand.FLASH_OFF -> setFlashEnabled(false)
            VoiceCommand.CALL_CAREGIVER -> {
                val msg = getString(R.string.camera_go_back_to_call)
                viewModel.updateStatus(msg)
                ttsManager.speak(msg)
            }
            else -> {
                val msg = getString(R.string.voice_unknown_command, rawText)
                viewModel.updateStatus(msg)
                ttsManager.speak(msg)
            }
        }
    }

    private fun setFlashEnabled(enabled: Boolean) {
        val cam = boundCamera
        if (cam == null || !cam.cameraInfo.hasFlashUnit()) {
            val msg = getString(R.string.flash_unavailable)
            viewModel.updateStatus(msg)
            ttsManager.speak(msg)
            return
        }
        cam.cameraControl.enableTorch(enabled)
        viewModel.onFlashChanged(enabled)
        val msg = getString(if (enabled) R.string.flash_turned_on else R.string.flash_turned_off)
        viewModel.updateStatus(msg)
        ttsManager.speak(msg)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val state = viewModel.uiState.value
            if (!state.hasCapturedImage && state.isCameraReady && !state.isProcessing) {
                capturePhoto()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun switchMode(mode: CameraMode) {
        viewModel.setMode(mode)
        binding.tvCameraTitle.text = getString(mode.titleRes)
        val msg = getString(R.string.camera_ready_prompt, getString(mode.titleRes))
        viewModel.updateStatus(msg)
        ttsManager.speak(msg)
    }

    companion object {
        fun createIntent(context: Context, mode: CameraMode): Intent {
            return Intent(context, CameraActivity::class.java).apply {
                putExtra(CameraMode.EXTRA_MODE, mode.name)
            }
        }
    }
}
