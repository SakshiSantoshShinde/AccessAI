package com.accessai.app

import android.app.Application
import com.accessai.app.data.local.AccessAiDatabase
import com.accessai.app.data.local.SettingsDataStore
import com.accessai.app.data.repository.HistoryRepository
import com.accessai.app.data.repository.VisionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application entry point providing shared DataStore, Room History, and VisionRepository.
 */
class AccessAiApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var settingsDataStore: SettingsDataStore
        private set

    lateinit var historyRepository: HistoryRepository
        private set

    lateinit var visionRepository: VisionRepository
        private set

    @Volatile
    var currentBackendUrl: String = BuildConfig.DEFAULT_BACKEND_URL
        private set

    override fun onCreate() {
        super.onCreate()
        settingsDataStore = SettingsDataStore(this)
        val db = AccessAiDatabase.getInstance(this)
        historyRepository = HistoryRepository(db.historyDao(), settingsDataStore)
        visionRepository = VisionRepository(baseUrlProvider = { currentBackendUrl })

        appScope.launch {
            var warmedUp = false
            settingsDataStore.settingsFlow.collect { settings ->
                currentBackendUrl = settings.backendBaseUrl
                if (!warmedUp) {
                    warmedUp = true
                    // Silently wake Render free-tier server at app launch so first photo is fast.
                    launch { visionRepository.checkHealth() }
                }
            }
        }
    }
}
