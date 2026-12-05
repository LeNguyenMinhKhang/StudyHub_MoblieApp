package com.doan.studyhub.core.data.local

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "SearchHistoryStore"

/**
 * Recent search queries, kept only on this device and separately for each signed-in user.
 * Stored under noBackupFilesDir so history never leaves the phone through cloud backup.
 * Without a context (unit tests, previews) every call is a no-op that returns an empty list.
 */
open class SearchHistoryStore(context: Context? = null) {
    companion object {
        const val MAX_ENTRIES = 10

        @Volatile private var instance: SearchHistoryStore? = null
        fun shared(context: Context): SearchHistoryStore = instance ?: synchronized(this) {
            instance ?: SearchHistoryStore(context.applicationContext).also { instance = it }
        }

        /** Newest first, one entry per query ignoring case, at most [MAX_ENTRIES]. */
        fun merge(current: List<String>, query: String): List<String> {
            val clean = normalize(query) ?: return current
            return (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(MAX_ENTRIES)
        }

        /** Single-line, trimmed text; blank input is not a query. */
        fun normalize(query: String): String? =
            query.replace(Regex("\\s+"), " ").trim().takeIf { it.isNotEmpty() }
    }

    private val root = context?.applicationContext?.noBackupFilesDir?.let { File(it, "search_history") }
    private val mutex = Mutex()

    open suspend fun load(userId: String): List<String> = mutex.withLock { read(userId) }

    /** Records [query] as the most recent search and returns the updated list. */
    open suspend fun add(userId: String, query: String): List<String> = mutex.withLock {
        val updated = merge(read(userId), query)
        write(userId, updated)
        updated
    }

    open suspend fun remove(userId: String, query: String): List<String> = mutex.withLock {
        val updated = read(userId).filterNot { it.equals(query, ignoreCase = true) }
        write(userId, updated)
        updated
    }

    open suspend fun clear(userId: String) = mutex.withLock {
        write(userId, emptyList())
    }

    private suspend fun read(userId: String): List<String> = withContext(Dispatchers.IO) {
        val file = file(userId) ?: return@withContext emptyList()
        try {
            if (!file.exists()) return@withContext emptyList()
            AtomicFile(file).openRead().bufferedReader(Charsets.UTF_8).use { it.readLines() }
                .mapNotNull(::normalize).distinctBy { it.lowercase() }.take(MAX_ENTRIES)
        } catch (e: Exception) {
            Log.w(TAG, "failed to read search history: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    private suspend fun write(userId: String, entries: List<String>) = withContext(Dispatchers.IO) {
        val file = file(userId) ?: return@withContext
        try {
            if (entries.isEmpty()) {
                AtomicFile(file).delete()
                return@withContext
            }
            file.parentFile?.mkdirs()
            val atomic = AtomicFile(file)
            val stream = atomic.startWrite()
            try {
                stream.write(entries.joinToString("\n").toByteArray(Charsets.UTF_8))
                atomic.finishWrite(stream)
            } catch (e: Exception) {
                atomic.failWrite(stream)
                throw e
            }
        } catch (e: Exception) {
            Log.w(TAG, "failed to save search history: ${e.javaClass.simpleName}")
        }
    }

    // User ids are UUIDs; anything else is refused so it cannot escape the history folder.
    private fun file(userId: String): File? {
        val dir = root ?: return null
        if (!userId.matches(Regex("[A-Za-z0-9-]{1,64}"))) return null
        return File(dir, "$userId.txt")
    }
}
