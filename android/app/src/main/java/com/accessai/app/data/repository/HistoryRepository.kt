package com.accessai.app.data.repository

import com.accessai.app.data.local.HistoryDao
import com.accessai.app.data.local.HistoryEntity
import com.accessai.app.data.local.SettingsDataStore
import kotlinx.coroutines.flow.Flow

/**
 * Coordinates privacy-aware local text history in Room.
 * Respects the user's [SettingsDataStore] preference before saving.
 */
class HistoryRepository(
    private val historyDao: HistoryDao,
    private val settingsDataStore: SettingsDataStore,
) {

    fun observeHistory(): Flow<List<HistoryEntity>> = historyDao.observeAll()

    suspend fun saveIfEnabled(
        mode: String,
        title: String,
        content: String,
        languageCode: String,
    ) {
        if (content.isBlank()) return
        val settings = settingsDataStore.getCurrent()
        if (!settings.saveHistoryEnabled) return

        historyDao.insert(
            HistoryEntity(
                mode = mode,
                title = title,
                content = content.trim(),
                languageCode = languageCode,
            ),
        )
    }

    suspend fun deleteEntry(id: Long) {
        historyDao.deleteById(id)
    }

    suspend fun clearAll() {
        historyDao.clearAll()
    }
}
