package com.accessai.app.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class MlKitOcrSelectorTest {

    @Test
    fun selectsEnglishWhenDevanagariIsEmptyOrNoise() {
        val selected = MlKitOcrManager.chooseBestOcrText(
            latinRaw = "AccessAI Notice: Library closes at 6 PM.",
            devanagariRaw = "AccessAI Notice: Library closes at 6 PM.",
        )
        assertEquals("AccessAI Notice: Library closes at 6 PM.", selected)
    }

    @Test
    fun selectsDevanagariWhenHindiOrMarathiTextIsPresent() {
        val selected = MlKitOcrManager.chooseBestOcrText(
            latinRaw = "aa aa aa",
            devanagariRaw = "कृपया शांतता राखा।",
        )
        assertEquals("कृपया शांतता राखा।", selected)
    }

    @Test
    fun returnsEmptyWhenBothRecognizersFindNothing() {
        assertEquals("", MlKitOcrManager.chooseBestOcrText("   ", ""))
    }
}
