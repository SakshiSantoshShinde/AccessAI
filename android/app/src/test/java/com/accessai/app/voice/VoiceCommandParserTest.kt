package com.accessai.app.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun parsesAllEnglishCommands() {
        assertEquals(VoiceCommand.DESCRIBE_SURROUNDINGS, VoiceCommandParser.parse("Describe surroundings"))
        assertEquals(VoiceCommand.CAPTURE, VoiceCommandParser.parse("Capture"))
        assertEquals(VoiceCommand.CAPTURE, VoiceCommandParser.parse("please take a photo"))
        assertEquals(VoiceCommand.READ_TEXT, VoiceCommandParser.parse("Read text"))
        assertEquals(VoiceCommand.IDENTIFY_OBJECTS, VoiceCommandParser.parse("Identify objects!"))
        assertEquals(VoiceCommand.ASK_QUESTION, VoiceCommandParser.parse("Ask a question"))
        assertEquals(VoiceCommand.REPEAT, VoiceCommandParser.parse("Repeat"))
        assertEquals(VoiceCommand.STOP, VoiceCommandParser.parse("Stop"))
        assertEquals(VoiceCommand.HELP, VoiceCommandParser.parse("Help"))
        assertEquals(VoiceCommand.GO_BACK, VoiceCommandParser.parse("Go back"))
        assertEquals(VoiceCommand.SMART_AGENT, VoiceCommandParser.parse("Smart agent"))
        assertEquals(VoiceCommand.IDENTIFY_CURRENCY, VoiceCommandParser.parse("Identify currency"))
        assertEquals(VoiceCommand.FLASH_ON, VoiceCommandParser.parse("Flash on"))
        assertEquals(VoiceCommand.FLASH_OFF, VoiceCommandParser.parse("Flash off"))
        assertEquals(VoiceCommand.CALL_CAREGIVER, VoiceCommandParser.parse("Call caregiver"))
    }

    @Test
    fun parsesCommonHindiAndMarathiPhrases() {
        assertEquals(VoiceCommand.STOP, VoiceCommandParser.parse("रुको"))
        assertEquals(VoiceCommand.STOP, VoiceCommandParser.parse("थांबा"))
        assertEquals(VoiceCommand.REPEAT, VoiceCommandParser.parse("पुन्हा सांगा"))
        assertEquals(VoiceCommand.READ_TEXT, VoiceCommandParser.parse("टेक्स्ट पढ़ें"))
        assertEquals(VoiceCommand.READ_TEXT, VoiceCommandParser.parse("मजकूर वाचा"))
        assertEquals(VoiceCommand.CAPTURE, VoiceCommandParser.parse("फोटो काढा"))
        assertEquals(VoiceCommand.HELP, VoiceCommandParser.parse("मदद"))
        assertEquals(VoiceCommand.IDENTIFY_CURRENCY, VoiceCommandParser.parse("Indian currency"))
        assertEquals(VoiceCommand.CALL_CAREGIVER, VoiceCommandParser.parse("आपत्कालीन कॉल"))
        assertEquals(VoiceCommand.OPEN_HISTORY, VoiceCommandParser.parse("History"))
        assertEquals(VoiceCommand.OPEN_SETTINGS, VoiceCommandParser.parse("Open settings"))
        assertEquals(VoiceCommand.SUMMARIZE, VoiceCommandParser.parse("Summarize"))
        assertEquals(VoiceCommand.CLOUD_OCR, VoiceCommandParser.parse("Cloud OCR"))
        assertEquals(VoiceCommand.READ_LATEST, VoiceCommandParser.parse("Read latest"))
        assertEquals(VoiceCommand.TEST_SERVER, VoiceCommandParser.parse("Test server"))
    }

    @Test
    fun returnsUnknownForBlankOrUnmatchedSpeech() {
        assertEquals(VoiceCommand.UNKNOWN, VoiceCommandParser.parse(null))
        assertEquals(VoiceCommand.UNKNOWN, VoiceCommandParser.parse("   "))
        assertEquals(VoiceCommand.UNKNOWN, VoiceCommandParser.parse("play some jazz music"))
    }

    @Test
    fun sentenceSplitterHandlesEnglishAndDevanagariPunctuation() {
        val parts = TtsManager.splitIntoSentences("Welcome to AccessAI. कृपया प्रतीक्षा करा। Ready now!")
        assertEquals(3, parts.size)
        assertEquals("Welcome to AccessAI.", parts[0])
        assertEquals("कृपया प्रतीक्षा करा।", parts[1])
        assertEquals("Ready now!", parts[2])
    }

    @Test
    fun detectsWelcomeEchoWithoutBlockingSingleCommands() {
        assertEquals(
            true,
            VoiceCommandParser.isWelcomeEcho("Listening from start say describe surroundings read text"),
        )
        assertEquals(
            true,
            VoiceCommandParser.isWelcomeEcho("Identify objects Indian currency ask a question"),
        )
        assertEquals(false, VoiceCommandParser.isWelcomeEcho("Read text"))
        assertEquals(false, VoiceCommandParser.isWelcomeEcho("Describe surroundings"))
    }
}
