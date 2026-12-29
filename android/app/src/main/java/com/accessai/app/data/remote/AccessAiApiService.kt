package com.accessai.app.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

/**
 * Retrofit contract matching the FastAPI backend endpoints 1-to-1.
 */
interface AccessAiApiService {

    @GET("api/health")
    suspend fun healthCheck(): Response<HealthResponseDto>

    @Multipart
    @POST("api/visual/describe")
    suspend fun describeImage(
        @Part image: MultipartBody.Part,
        @Part("language") language: RequestBody,
    ): Response<DescribeResponseDto>

    @Multipart
    @POST("api/visual/objects")
    suspend fun identifyObjects(
        @Part image: MultipartBody.Part,
        @Part("language") language: RequestBody,
    ): Response<ObjectsResponseDto>

    @Multipart
    @POST("api/visual/ask")
    suspend fun askAboutImage(
        @Part image: MultipartBody.Part,
        @Part("question") question: RequestBody,
        @Part("history") historyJson: RequestBody,
        @Part("language") language: RequestBody,
    ): Response<AskResponseDto>

    @Multipart
    @POST("api/ocr/read")
    suspend fun readTextCloud(
        @Part image: MultipartBody.Part,
        @Part("language") language: RequestBody,
    ): Response<OcrResponseDto>

    @POST("api/ocr/summarize")
    suspend fun summarizeText(
        @Body request: SummarizeRequestDto,
    ): Response<SummarizeResponseDto>

    @Multipart
    @POST("api/visual/currency")
    suspend fun identifyCurrency(
        @Part image: MultipartBody.Part,
        @Part("language") language: RequestBody,
    ): Response<CurrencyResponseDto>

    @Multipart
    @POST("api/agent/assist")
    suspend fun agenticAssist(
        @Part image: MultipartBody.Part,
        @Part("goal") goal: RequestBody,
        @Part("language") language: RequestBody,
    ): Response<AgentAssistResponseDto>
}
