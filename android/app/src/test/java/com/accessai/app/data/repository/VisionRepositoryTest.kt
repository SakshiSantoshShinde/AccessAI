package com.accessai.app.data.repository

import com.accessai.app.data.remote.NetworkClient
import org.junit.Assert.assertEquals
import org.junit.Test

class VisionRepositoryTest {

    @Test
    fun normalizeBaseUrl_addsTrailingSlashAndHandlesBlank() {
        assertEquals("https://my-accessai.onrender.com/", NetworkClient.normalizeBaseUrl("https://my-accessai.onrender.com"))
        assertEquals("https://accessai.onrender.com/", NetworkClient.normalizeBaseUrl("https://accessai.onrender.com/"))
        assertEquals("https://accessai-sakshi-backend.onrender.com/", NetworkClient.normalizeBaseUrl("   "))
    }

    @Test
    fun parseErrorBody_extractsStructuredFastApiError() {
        val json = """{"detail":"AI provider not configured","error_code":"AI_NOT_CONFIGURED"}"""
        val error = VisionRepository.parseErrorBody(503, json)

        assertEquals(503, error.httpCode)
        assertEquals("AI_NOT_CONFIGURED", error.errorCode)
        assertEquals("AI provider not configured", error.userMessage)
    }

    @Test
    fun parseErrorBody_fallsBackCleanlyForNonJsonOrEmptyBody() {
        val rateLimited = VisionRepository.parseErrorBody(429, "Too Many Requests")
        assertEquals(429, rateLimited.httpCode)
        assertEquals("HTTP_429", rateLimited.errorCode)
        assertEquals("AI usage limit reached. Please wait a moment and try again.", rateLimited.userMessage)

        val empty503 = VisionRepository.parseErrorBody(503, null)
        assertEquals("The AI service is not configured or temporarily unavailable.", empty503.userMessage)
    }
}
