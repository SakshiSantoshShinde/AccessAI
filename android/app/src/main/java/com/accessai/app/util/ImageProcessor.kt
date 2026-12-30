package com.accessai.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Result of preparing a captured or gallery image for AI analysis.
 * Stored temporarily inside cacheDir (never saved permanently to device storage by default).
 */
data class ProcessedImage(
    val file: File,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
)

/**
 * Handles EXIF orientation correction, aspect-preserving downscaling, and JPEG compression.
 * Reducing raw 5-12 MB photos to <= 1024 px dramatically cuts upload time and VLM token cost.
 */
object ImageProcessor {

    const val MAX_DIMENSION_PX = 1024
    const val JPEG_QUALITY = 80
    const val CLOUD_AI_DIMENSION_PX = 768
    const val CLOUD_AI_JPEG_QUALITY = 72
    private const val TEMP_FILE_NAME = "accessai_latest_capture.jpg"

    fun processFromFile(
        context: Context,
        sourceFile: File,
        maxDimensionPx: Int = MAX_DIMENSION_PX,
        jpegQuality: Int = JPEG_QUALITY,
    ): Result<ProcessedImage> {
        return runCatching {
            val orientation = ExifInterface(sourceFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            }
            val rawBitmap = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions)
                ?: error("Could not decode captured image.")

            try {
                writeProcessedBitmap(context, rawBitmap, orientation, maxDimensionPx, jpegQuality)
            } finally {
                rawBitmap.recycle()
            }
        }
    }

    fun processFromUri(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = MAX_DIMENSION_PX,
        jpegQuality: Int = JPEG_QUALITY,
    ): Result<ProcessedImage> {
        return runCatching {
            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: error("Could not read selected image.")

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: error("Could not decode selected image.")

            try {
                writeProcessedBitmap(context, rawBitmap, orientation, maxDimensionPx, jpegQuality)
            } finally {
                rawBitmap.recycle()
            }
        }
    }

    fun createTempCaptureFile(context: Context): File {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        return File(dir, "raw_capture_temp.jpg")
    }

    private fun writeProcessedBitmap(
        context: Context,
        source: Bitmap,
        exifOrientation: Int,
        maxDimensionPx: Int,
        jpegQuality: Int,
    ): ProcessedImage {
        val rotated = rotateBitmapIfNeeded(source, exifOrientation)
        val scaled = scaleDownIfNeeded(rotated, maxDimensionPx)
        if (rotated !== source && rotated !== scaled) {
            rotated.recycle()
        }

        val outDir = File(context.cacheDir, "captures").apply { mkdirs() }
        val outFile = File(outDir, TEMP_FILE_NAME)
        FileOutputStream(outFile).use { fos ->
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, fos)) {
                error("Failed to compress image as JPEG.")
            }
        }

        val result = ProcessedImage(
            file = outFile,
            width = scaled.width,
            height = scaled.height,
            sizeBytes = outFile.length(),
        )
        if (scaled !== source) {
            scaled.recycle()
        }
        return result
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val newWidth = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val newHeight = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, targetMax: Int): Int {
        var sample = 1
        val largest = max(width, height)
        if (largest > targetMax) {
            while ((largest / (sample * 2)) >= targetMax) {
                sample *= 2
            }
        }
        return sample
    }
}
