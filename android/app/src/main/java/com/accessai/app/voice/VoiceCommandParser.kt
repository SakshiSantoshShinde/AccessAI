package com.accessai.app.voice

/**
 * Deterministic parser converting recognized speech into a [VoiceCommand].
 * Supports English plus common Hindi and Marathi command phrases.
 */
object VoiceCommandParser {

    fun parse(rawText: String?): VoiceCommand {
        val normalized = normalize(rawText)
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
                "flash on", "torch on", "light on", "turn on flash", "turn on light",
                "फ्लैश चालू", "लाइट चालू", "फ्लॅश सुरू", "टॉर्च चालू",
            ) -> VoiceCommand.FLASH_ON

            matchesAny(
                normalized,
                "flash off", "torch off", "light off", "turn off flash", "turn off light",
                "फ्लैश बंद", "लाइट बंद", "फ्लॅश बंद करा", "टॉर्च बंद",
            ) -> VoiceCommand.FLASH_OFF

            matchesAny(
                normalized,
                "call caregiver", "call emergency", "call contact", "call family",
                "emergency call", "dial caregiver",
                "केयरगिवर को कॉल", "आपातकालीन कॉल", "आपत्कालीन कॉल", "मदद कॉल", "फॅमिली कॉल",
            ) -> VoiceCommand.CALL_CAREGIVER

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
                "currency", "identify currency", "check currency", "money",
                "rupee", "rupees", "cash", "note", "notes",
                "नोट", "रुपये", "पैसे", "चलन",
            ) -> VoiceCommand.IDENTIFY_CURRENCY

            matchesAny(
                normalized,
                "smart agent", "smart assist", "agentic", "agent", "auto assist",
                "स्मार्ट एजेंट", "एजेंट", "स्मार्ट मदतनीस",
            ) -> VoiceCommand.SMART_AGENT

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

    private fun normalize(rawText: String?): String {
        if (rawText.isNullOrBlank()) return ""
        return rawText
            .lowercase()
            // Keep \p{M} (combining marks) so Devanagari matras in Hindi/Marathi are preserved.
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Detects when Android's microphone accidentally hears AccessAI's own startup command list
     * played over the speaker (multiple commands or welcome framing words in one utterance).
     */
    fun isWelcomeEcho(rawText: String?): Boolean {
        val normalized = normalize(rawText)
        if (normalized.isEmpty()) return false

        val welcomePhrases = listOf(
            "listening from start",
            "available commands",
            "available voice commands",
            "accessai",
            "access ai",
            "शुरू से सुनना",
            "सुरुवातीपासून ऐकणे",
        )
        if (welcomePhrases.any { normalized.contains(it) }) {
            return true
        }

        val commandGroupMatches = listOf(
            listOf("describe surroundings", "आसपास का वर्णन", "परिसराचे वर्णन"),
            listOf("read text", "टेक्स्ट पढ़ें", "मजकूर वाचा"),
            listOf("identify objects", "वस्तुएं पहचानें", "वस्तू ओळखा"),
            listOf("indian currency", "भारतीय नोट", "भारतीय चलन"),
            listOf("ask a question", "प्रश्न पूछें", "प्रश्न विचारा"),
            listOf("emergency call", "आपातकालीन कॉल", "आपत्कालीन कॉल"),
        ).count { aliases -> aliases.any { normalized.contains(it) } }

        return commandGroupMatches >= 2
    }

    private fun matchesAny(text: String, vararg phrases: String): Boolean {
        return phrases.any { phrase ->
            text == phrase || text.contains(phrase)
        }
    }
}
