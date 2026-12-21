package com.accessai.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsDataStoreTest {

    @Test
    fun normalizeLanguage_supportsEnglishHindiMarathiAndDefaultsOthersToEnglish() {
        assertEquals("en", SettingsDataStore.normalizeLanguage("en"))
        assertEquals("hi", SettingsDataStore.normalizeLanguage("HI"))
        assertEquals("mr", SettingsDataStore.normalizeLanguage(" mr "))
        assertEquals("en", SettingsDataStore.normalizeLanguage("fr"))
    }
}
