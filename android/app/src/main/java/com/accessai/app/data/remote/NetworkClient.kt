package com.accessai.app.data.remote

import com.accessai.app.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Builds OkHttp + Retrofit clients for communicating with the FastAPI backend.
 * Logging uses Level.BASIC in debug builds only so image bytes are never logged.
 */
object NetworkClient {

    @Volatile
    private var cachedBaseUrl: String? = null

    @Volatile
    private var cachedService: AccessAiApiService? = null

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return BuildConfig.DEFAULT_BACKEND_URL
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    fun getService(baseUrl: String = BuildConfig.DEFAULT_BACKEND_URL): AccessAiApiService {
        val normalized = normalizeBaseUrl(baseUrl)
        val existing = cachedService
        if (existing != null && cachedBaseUrl == normalized) {
            return existing
        }

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            // Render free-tier services can take up to ~60s on cold start.
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .apply {
                if (BuildConfig.DEBUG) {
                    val logger = HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                    }
                    addInterceptor(logger)
                }
            }
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        val service = retrofit.create(AccessAiApiService::class.java)
        cachedBaseUrl = normalized
        cachedService = service
        return service
    }
}
