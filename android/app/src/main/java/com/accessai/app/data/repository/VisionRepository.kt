package com.accessai.app.data.repository

import com.accessai.app.BuildConfig
import com.accessai.app.data.remote.AccessAiApiService
import com.accessai.app.data.remote.AgentAssistResponseDto
import com.accessai.app.data.remote.ApiResult
import com.accessai.app.data.remote.AskResponseDto
import com.accessai.app.data.remote.CurrencyResponseDto
import com.accessai.app.data.remote.DescribeResponseDto
import com.accessai.app.data.remote.ErrorResponseDto
import com.accessai.app.data.remote.HealthResponseDto
import com.accessai.app.data.remote.NetworkClient
import com.accessai.app.data.remote.ObjectsResponseDto
import com.accessai.app.data.remote.OcrResponseDto
import com.accessai.app.data.remote.SummarizeRequestDto
import com.accessai.app.data.remote.SummarizeResponseDto
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Coordinates image uploads and structured error mapping between Android UI and FastAPI.
 */
class VisionRepository(
    private val baseUrlProvider: () -> String = { BuildConfig.DEFAULT_BACKEND_URL },
    private val apiProvider: (() -> AccessAiApiService)? = null,
) {

    private fun api(): AccessAiApiService {
        return apiProvider?.invoke() ?: NetworkClient.getService(baseUrlProvider())
    }

    suspend fun checkHealth(): ApiResult<HealthResponseDto> = safeCall {
        api().healthCheck()
    }

    suspend fun describeImage(
        imageFile: File,
        language: String = "en",
    ): ApiResult<DescribeResponseDto> = safeCall {
        api().describeImage(
            image = imageFile.toImagePart(),
            language = language.toPlainPart(),
        )
    }

    suspend fun identifyObjects(
        imageFile: File,
        language: String = "en",
    ): ApiResult<ObjectsResponseDto> = safeCall {
        api().identifyObjects(
            image = imageFile.toImagePart(),
            language = language.toPlainPart(),
        )
    }

    suspend fun askAboutImage(
        imageFile: File,
        question: String,
        historyJson: String = "[]",
        language: String = "en",
    ): ApiResult<AskResponseDto> = safeCall {
        api().askAboutImage(
            image = imageFile.toImagePart(),
            question = question.toPlainPart(),
            historyJson = historyJson.toPlainPart(),
            language = language.toPlainPart(),
        )
    }

    suspend fun readTextCloud(
        imageFile: File,
        language: String = "en",
    ): ApiResult<OcrResponseDto> = safeCall {
        api().readTextCloud(
            image = imageFile.toImagePart(),
            language = language.toPlainPart(),
        )
    }

    suspend fun summarizeText(
        text: String,
        language: String = "en",
    ): ApiResult<SummarizeResponseDto> = safeCall {
        api().summarizeText(SummarizeRequestDto(text = text, language = language))
    }

    suspend fun identifyCurrency(
        imageFile: File,
        language: String = "en",
    ): ApiResult<CurrencyResponseDto> = safeCall {
        api().identifyCurrency(
            image = imageFile.toImagePart(),
            language = language.toPlainPart(),
        )
    }

    suspend fun agenticAssist(
        imageFile: File,
        goal: String = "Inspect image quality first, then read labels, identify currency, or describe key objects.",
        language: String = "en",
    ): ApiResult<AgentAssistResponseDto> = safeCall {
        api().agenticAssist(
            image = imageFile.toImagePart(),
            goal = goal.toPlainPart(),
            language = language.toPlainPart(),
        )
    }

    private suspend fun <T> safeCall(block: suspend () -> Response<T>): ApiResult<T> {
        return try {
            val response = block()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    ApiResult.Success(body)
                } else {
                    ApiResult.Error(
                        userMessage = "The server returned an empty response.",
                        errorCode = "EMPTY_RESPONSE",
                        httpCode = response.code(),
                    )
                }
            } else {
                val rawError = response.errorBody()?.string()
                parseErrorBody(response.code(), rawError)
            }
        } catch (_: SocketTimeoutException) {
            ApiResult.Error(
                userMessage = "The server took too long to respond. If using Render free tier, it may be waking up. Please try again.",
                errorCode = "TIMEOUT",
            )
        } catch (_: IOException) {
            ApiResult.Error(
                userMessage = "Could not connect to the AccessAI backend. Check your internet connection and verify the server is running.",
                errorCode = "NETWORK_UNAVAILABLE",
            )
        } catch (ex: Exception) {
            ApiResult.Error(
                userMessage = ex.localizedMessage ?: "Unexpected network error occurred.",
                errorCode = "UNKNOWN_ERROR",
            )
        }
    }

    private fun File.toImagePart(): MultipartBody.Part {
        val body = asRequestBody("image/jpeg".toMediaType())
        return MultipartBody.Part.createFormData("image", name, body)
    }

    private fun String.toPlainPart() = toRequestBody("text/plain".toMediaType())

    companion object {
        private val gson = Gson()

        fun parseErrorBody(httpCode: Int, rawBody: String?): ApiResult.Error {
            val parsed = runCatching {
                if (rawBody.isNullOrBlank()) null else gson.fromJson(rawBody, ErrorResponseDto::class.java)
            }.getOrNull()

            if (parsed != null && !parsed.detail.isNullOrBlank()) {
                return ApiResult.Error(
                    userMessage = parsed.detail,
                    errorCode = parsed.errorCode ?: "HTTP_$httpCode",
                    httpCode = httpCode,
                )
            }

            val fallbackMessage = when (httpCode) {
                400 -> "The request or image could not be processed."
                413 -> "The image file is too large for upload."
                429 -> "AI usage limit reached. Please wait a moment and try again."
                503 -> "The AI service is not configured or temporarily unavailable."
                else -> "Server error ($httpCode). Please try again later."
            }
            return ApiResult.Error(
                userMessage = fallbackMessage,
                errorCode = "HTTP_$httpCode",
                httpCode = httpCode,
            )
        }
    }
}
