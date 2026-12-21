package com.accessai.app.voice

/**
 * Deterministic parser converting recognized speech into a [VoiceCommand].
 * Supports English plus common Hindi and Marathi command phrases.
 *
 * Kept pure Kotlin (no Android framework references) so it is fast and unit-testable.
 */
object VoiceCommandParser {

    fun parse(rawText: String?): VoiceCommand {
        if (rawText.isNullOrBlank()) return VoiceCommand.UNKNOWN

        val normalized = rawText
            .lowercase()
            // Keep \p{M} (combining marks) so Devanagari matras in Hindi/Marathi are preserved.
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (normalized.isEmpty()) return VoiceCommand.UNKNOWN

        return when {
            matchesAny(
                normalized,
                "stop", "cancel", "quiet", "silence", "shut up", "pause",
                "रुक", "रुको", "बंद", "थांबा", "थांब",
            ) -> VoiceCommand.STOP

            matchesAny(
                normalized,
                "repeat", "say again", "again", "read again", "pardon",
                "दोहरा", "फिर से", "पुन्हा", "परत सांगा",
            ) -> VoiceCommand.REPEAT

            matchesAny(
                normalized,
                "go back", "back", "home", "exit", "close", "previous",
                "वापस", "पीछे", "मागे", "होम",
            ) -> VoiceCommand.GO_BACK

            matchesAny(
                normalized,
                "help", "commands", "what can i say", "instructions",
                "सहायता", "मदद", "मदत",
            ) -> VoiceCommand.HELP

            matchesAny(
                normalized,
                "capture", "take photo", "take a photo", "take picture",
                "take a picture", "click", "snap", "shoot", "photo",
                "कैप्चर", "फोटो", "तस्वीर", "काढा", "क्लिक",
            ) -> VoiceCommand.CAPTURE

            matchesAny(
                normalized,
                "read text", "read document", "read label", "read this",
                "scan text", "ocr", "read",
                "टेक्स्ट", "पढ़", "मजकूर", "वाचा",
            ) -> VoiceCommand.READ_TEXT

            matchesAny(
                normalized,
                "identify objects", "identify object", "find objects",
                "what objects", "detect objects", "objects", "identify",
                "वस्तु", "पहचान", "वस्तू", "ओळखा",
            ) -> VoiceCommand.IDENTIFY_OBJECTS

            matchesAny(
                normalized,
                "ask a question", "ask question", "question", "ask",
                "प्रश्न", "सवाल", "पूछ", "विचारा",
            ) -> VoiceCommand.ASK_QUESTION

            matchesAny(
                normalized,
                "describe surroundings", "describe", "surroundings",
                "what is around", "whats around", "what do you see", "scene",
                "वर्णन", "आसपास", "परिसर", "काय दिसते",
            ) -> VoiceCommand.DESCRIBE_SURROUNDINGS

            else -> VoiceCommand.UNKNOWN
        }
    }

    private fun matchesAny(text: String, vararg phrases: String): Boolean {
        return phrases.any { phrase ->
            text == phrase || text.contains(phrase)
        }
    }
}
