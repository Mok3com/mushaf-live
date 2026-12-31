package com.quranmushaf.core.database

import com.quranmushaf.core.model.AlignmentResult
import com.quranmushaf.core.model.FileHash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Persistent JSON-backed alignment cache keyed by audio file SHA-256 hash.
 * Prevents re-running Whisper ASR when the user replays a previously analyzed file.
 */
class JsonFileAlignmentCacheStore(
    private val cacheDirectory: File,
) : AlignmentCacheStore {
    private val json: Json = Json { ignoreUnknownKeys = true }

    override suspend fun get(fileHash: FileHash): AlignmentResult? = withContext(Dispatchers.IO) {
        val file = cacheFile(fileHash)
        if (!file.exists()) return@withContext null
        runCatching { json.decodeFromString<AlignmentResult>(file.readText()) }.getOrNull()
    }

    override suspend fun put(result: AlignmentResult) = withContext(Dispatchers.IO) {
        if (!cacheDirectory.exists()) cacheDirectory.mkdirs()
        cacheFile(result.fileHash).writeText(json.encodeToString(result))
    }

    private fun cacheFile(fileHash: FileHash): File =
        File(cacheDirectory, "${fileHash.value}.json")
}

object FileHashCalculator {
    suspend fun sha256(file: File): FileHash = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(8_192)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        val hex = digest.digest().joinToString(separator = "") { byte ->
            "%02x".format(byte)
        }
        FileHash(hex)
    }
}
