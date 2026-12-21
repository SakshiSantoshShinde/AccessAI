package com.accessai.app.data.remote

import com.google.gson.annotations.SerializedName

data class HealthResponseDto(
    val status: String,
    val service: String,
    val version: String,
    val environment: String,
    @SerializedName("ai_provider") val aiProvider: String,
    @SerializedName("ai_configured") val aiConfigured: Boolean,
    val phase: String,
)

data class ImageMetaDto(
    @SerializedName("original_width") val originalWidth: Int,
    @SerializedName("original_height") val originalHeight: Int,
    @SerializedName("processed_width") val processedWidth: Int,
    @SerializedName("processed_height") val processedHeight: Int,
    @SerializedName("processed_size_bytes") val processedSizeBytes: Long,
    @SerializedName("content_type") val contentType: String,
)

data class DescribeResponseDto(
    val description: String,
    val language: String,
    val provider: String,
    val model: String,
    @SerializedName("latency_ms") val latencyMs: Int,
    @SerializedName("image_meta") val imageMeta: ImageMetaDto,
)

data class DetectedObjectDto(
    val name: String,
    @SerializedName("approximate_position") val approximatePosition: String,
    @SerializedName("confidence_note") val confidenceNote: String,
)

data class ObjectsResponseDto(
    val summary: String,
    val objects: List<DetectedObjectDto>,
    val language: String,
    val provider: String,
    val model: String,
    @SerializedName("latency_ms") val latencyMs: Int,
    @SerializedName("image_meta") val imageMeta: ImageMetaDto,
)

data class AskResponseDto(
    val question: String,
    val answer: String,
    val language: String,
    val provider: String,
    val model: String,
    @SerializedName("latency_ms") val latencyMs: Int,
    @SerializedName("image_meta") val imageMeta: ImageMetaDto,
)

data class OcrResponseDto(
    @SerializedName("extracted_text") val extractedText: String,
    val language: String,
    val provider: String,
    val model: String,
    @SerializedName("latency_ms") val latencyMs: Int,
    @SerializedName("image_meta") val imageMeta: ImageMetaDto,
)

data class SummarizeRequestDto(
    val text: String,
    val language: String = "en",
)

data class SummarizeResponseDto(
    val summary: String,
    val language: String,
    val provider: String,
    val model: String,
    @SerializedName("latency_ms") val latencyMs: Int,
)

data class ErrorResponseDto(
    val detail: String,
    @SerializedName("error_code") val errorCode: String,
)
