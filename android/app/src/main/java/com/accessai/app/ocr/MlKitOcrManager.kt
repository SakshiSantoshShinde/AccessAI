package com.accessai.app.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class OcrScriptMode {
    AUTO,
    LATIN,
    DEVANAGARI,
}

/**
 * Runs Google ML Kit Text Recognition v2 completely on-device (works offline).
 * Supports both Latin (English) and Devanagari (Hindi / Marathi) scripts.
 */
class MlKitOcrManager {

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val devanagariRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    suspend fun extractText(
        context: Context,
        imageFile: File,
        mode: OcrScriptMode = OcrScriptMode.AUTO,
    ): Result<String> {
        return runCatching {
            val inputImage = InputImage.fromFilePath(context, Uri.fromFile(imageFile))
            when (mode) {
                OcrScriptMode.LATIN -> recognize(latinRecognizer, inputImage).trim()
                OcrScriptMode.DEVANAGARI -> recognize(devanagariRecognizer, inputImage).trim()
                OcrScriptMode.AUTO -> {
                    val latin = recognize(latinRecognizer, inputImage)
                    val devanagari = recognize(devanagariRecognizer, inputImage)
                    chooseBestOcrText(latin, devanagari)
                }
            }
        }
    }

    private suspend fun recognize(recognizer: TextRecognizer, image: InputImage): String {
        return suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    if (continuation.isActive) {
                        continuation.resume(visionText.text ?: "")
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(error)
                    }
                }
        }
    }

    fun close() {
        runCatching { latinRecognizer.close() }
        runCatching { devanagariRecognizer.close() }
    }

    companion object {
        /**
         * Selects the cleaner result between Latin and Devanagari ML Kit passes.
         * Never guesses or rewrites characters—only chooses based on real script presence.
         */
        fun chooseBestOcrText(latinRaw: String, devanagariRaw: String): String {
            val latin = latinRaw.trim()
            val devanagari = devanagariRaw.trim()

            if (latin.isEmpty() && devanagari.isEmpty()) return ""
            if (latin.isEmpty()) return devanagari
            if (devanagari.isEmpty()) return latin

            val devanagariChars = devanagari.count { it in '\u0900'..'\u097F' }
            val latinLettersInLatin = latin.count { it in 'a'..'z' || it in 'A'..'Z' }
            val latinLettersInDevanagari = devanagari.count { it in 'a'..'z' || it in 'A'..'Z' }

            // If the Devanagari model clearly detected meaningful Devanagari script (Hindi/Marathi),
            // prefer its reading (it also handles embedded English words in v2).
            if (devanagariChars >= 4 && devanagariChars >= latinLettersInDevanagari / 2) {
                return devanagari
            }
            // Otherwise if pure Latin is stronger, keep the crisp Latin extraction.
            if (latinLettersInLatin >= devanagariChars) {
                return latin
            }
            return devanagari
        }
    }
}
