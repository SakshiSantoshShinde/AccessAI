package com.accessai.app.data.remote

/**
 * Explicit outcome wrapper for backend API calls so UI layers always handle both
 * success and structured failure states honestly.
 */
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>

    data class Error(
        val userMessage: String,
        val errorCode: String = "NETWORK_ERROR",
        val httpCode: Int? = null,
    ) : ApiResult<Nothing>
}
