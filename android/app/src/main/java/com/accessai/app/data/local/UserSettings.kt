package com.accessai.app.data.local

import com.accessai.app.BuildConfig

data class UserSettings(
    val languageCode: String = "en",
    val speechRate: Float = 1.0f,
    val highContrastMode: Boolean = false,
    val largeTextMode: Boolean = false,
    val saveHistoryEnabled: Boolean = true,
    val handsFreeVoiceEnabled: Boolean = true,
    val backendBaseUrl: String = BuildConfig.DEFAULT_BACKEND_URL,
    val caregiverName: String = "",
    val caregiverPhone: String = "",
)
