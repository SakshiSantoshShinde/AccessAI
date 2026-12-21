package com.accessai.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [HistoryEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AccessAiDatabase : RoomDatabase() {

    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var instance: AccessAiDatabase? = null

        fun getInstance(context: Context): AccessAiDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AccessAiDatabase::class.java,
                    "accessai_history.db",
                ).build().also { instance = it }
            }
        }
    }
}
