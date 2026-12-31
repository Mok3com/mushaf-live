package com.quranmushaf.core.database

import com.quranmushaf.core.model.PersistedAppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Atomic JSON file persistence for user preferences and last playback position/track.
 */
class JsonFileAppStateStore(
    private val file: File,
) : AppStateStore {

    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    override suspend fun load(): PersistedAppState = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!file.exists()) return@withLock PersistedAppState()
            runCatching {
                json.decodeFromString<PersistedAppState>(file.readText())
            }.getOrDefault(PersistedAppState())
        }
    }

    override suspend fun save(state: PersistedAppState): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json.encodeToString(state))
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            }
            Unit
        }
    }
}
