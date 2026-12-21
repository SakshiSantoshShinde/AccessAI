package com.accessai.app.util

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * Centralizes TalkBack detection, app-wide locale switching, high-contrast theme mode,
 * and Locale mapping for English, Hindi, and Marathi.
 */
object AccessibilityHelper {

    fun isTalkBackActive(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        return manager.isEnabled && manager.isTouchExplorationEnabled
    }

    fun applyAppLanguage(languageCode: String) {
        val tag = when (languageCode.lowercase(Locale.ROOT)) {
            "hi" -> "hi"
            "mr" -> "mr"
            else -> "en"
        }
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    fun applyHighContrastMode(enabled: Boolean) {
        val mode = if (enabled) {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun localeForCode(languageCode: String): Locale {
        return when (languageCode.lowercase(Locale.ROOT)) {
            "hi" -> Locale.forLanguageTag("hi-IN")
            "mr" -> Locale.forLanguageTag("mr-IN")
            else -> Locale.US
        }
    }
}
