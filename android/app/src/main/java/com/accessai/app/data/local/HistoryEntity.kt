package com.accessai.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Stores text-only history entries (descriptions, OCR text, Q&A answers).
 * Original camera photos are intentionally NOT saved by default for user privacy.
 */
@Entity(tableName = "history_entries")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mode: String,
    val title: String,
    val content: String,
    val languageCode: String,
    val timestampMillis: Long = System.currentTimeMillis(),
)
