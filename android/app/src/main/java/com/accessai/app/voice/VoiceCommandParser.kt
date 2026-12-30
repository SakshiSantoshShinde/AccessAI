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
                "open history", "history", "saved history", "show history",
                "इतिहास",
            ) -> VoiceCommand.OPEN_HISTORY

            matchesAny(
                normalized,
                "open settings", "settings", "preferences",
                "सेटिंग", "सेटिंग्स", "सेटिंग्ज",
            ) -> VoiceCommand.OPEN_SETTINGS

            matchesAny(
                normalized,
                "retake", "take another", "re capture", "recapture", "reset camera",
                "फिर से लें", "पुन्हा काढा",
            ) -> VoiceCommand.RETAKE

            matchesAny(
                normalized,
                "gallery", "open gallery", "choose photo", "select photo",
                "गैलरी", "गॅलरी",
            ) -> VoiceCommand.OPEN_GALLERY

            matchesAny(
                normalized,
                "summarize", "summary", "summarize text", "short summary",
                "सारांश",
            ) -> VoiceCommand.SUMMARIZE

            matchesAny(
                normalized,
                "cloud ocr", "cloud text", "cloud fallback",
                "क्लाउड",
            ) -> VoiceCommand.CLOUD_OCR

            matchesAny(
                normalized,
                "copy text", "copy",
                "कॉपी",
            ) -> VoiceCommand.COPY_TEXT

            matchesAny(
                normalized,
                "read latest", "read recent", "read first", "read last",
                "ताज़ा पढ़ें", "नवीनतम वाचा", "ऐका",
            ) -> VoiceCommand.READ_LATEST

            matchesAny(
                normalized,
                "filter scenes", "only scenes", "scenes",
                "दृश्य", "दृश्ये",
            ) -> VoiceCommand.FILTER_SCENES

            matchesAny(
                normalized,
                "filter text", "only text",
                "केवल टेक्स्ट", "फक्त मजकूर",
            ) -> VoiceCommand.FILTER_TEXT

            matchesAny(
                normalized,
                "filter all", "show all", "all entries",
                "सभी", "सर्व",
            ) -> VoiceCommand.FILTER_ALL

            matchesAny(
                normalized,
                "clear all", "clear conversation", "clear chat", "clear history", "clear",
                "साफ़ करें", "साफ करा", "सारा हटाएं", "सर्व हटवा",
            ) -> VoiceCommand.CLEAR

            matchesAny(
                normalized,
                "english", "set english",
                "अंग्रेज़ी", "इंग्रजी",
            ) -> VoiceCommand.SET_ENGLISH

            matchesAny(
                normalized,
                "hindi", "set hindi",
                "हिंदी",
            ) -> VoiceCommand.SET_HINDI

            matchesAny(
                normalized,
                "marathi", "set marathi",
                "मराठी",
            ) -> VoiceCommand.SET_MARATHI

            matchesAny(
                normalized,
                "faster", "speak faster", "speed up", "increase speed",
                "तेज़", "वेगवान",
            ) -> VoiceCommand.RATE_FASTER

            matchesAny(
                normalized,
                "slower", "speak slower", "slow down", "decrease speed",
                "धीमा", "हळू",
            ) -> VoiceCommand.RATE_SLOWER

            matchesAny(
                normalized,
                "test voice", "sample voice",
                "आवाज़ जांचें", "आवाज तपासा",
            ) -> VoiceCommand.TEST_VOICE

            matchesAny(
                normalized,
                "high contrast", "dark mode", "contrast",
                "कॉन्ट्रास्ट", "डार्क मोड",
            ) -> VoiceCommand.TOGGLE_HIGH_CONTRAST

            matchesAny(
                normalized,
                "test server", "test connection", "check server",
                "सर्वर जांचें", "सर्व्हर तपासा",
            ) -> VoiceCommand.TEST_SERVER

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
            "welcome to accessai",
            "accessai",
            "access ai",
            "camera ready",
            "scanning text",
            "history opened",
            "settings opened",
            "ask any question",
            "आपका स्वागत है",
            "आपले स्वागत आहे",
            "उपलब्ध कमांड",
            "तयार आहे",
            "तैयार है",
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
            listOf("capture", "कैप्चर", "कॅप्चर"),
            listOf("flash on", "flash off", "फ्लैश चालू", "फ्लॅश सुरू"),
            listOf("summarize", "cloud ocr", "copy text", "सारांश", "क्लाउड"),
            listOf("read latest", "filter scenes", "clear all", "ताज़ा पढ़ें", "नवीनतम वाचा"),
            listOf("test server", "high contrast", "faster", "slower"),
            listOf("go back", "repeat", "stop", "वापस", "मागे"),
        ).count { aliases -> aliases.any { normalized.contains(it) } }

        return commandGroupMatches >= 2
    }

    private fun matchesAny(text: String, vararg phrases: String): Boolean {
        return phrases.any { phrase ->
            text == phrase || text.contains(phrase)
        }
    }
}
