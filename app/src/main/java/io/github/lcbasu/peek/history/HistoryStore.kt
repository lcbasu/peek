package io.github.lcbasu.peek.history

import io.github.lcbasu.peek.data.coingecko.PeekJson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.IOException

/** Past checks, newest first. Local only; nothing is ever uploaded. */
interface HistoryStore {
    val entries: StateFlow<List<HistoryEntry>>

    /** Loads from disk once; later calls are no-ops. */
    suspend fun load()

    /** Adds [entry], replacing an older check of the same token and keeping its pool depth. */
    suspend fun record(entry: HistoryEntry)

    suspend fun clear()

    fun latestFor(address: String): HistoryEntry? = entries.value.firstOrNull { it.address == address }
}

/** Merge rule shared by every store: one entry per token, newest first, capped. */
fun List<HistoryEntry>.withRecorded(
    entry: HistoryEntry,
    maxEntries: Int,
): List<HistoryEntry> {
    val previous = firstOrNull { it.address == entry.address }
    val merged = entry.copy(previousReserveUsd = previous?.reserveUsd ?: entry.previousReserveUsd)
    return (listOf(merged) + filterNot { it.address == entry.address }).take(maxEntries)
}

/**
 * JSON file in app-private storage, written atomically (temp file, then rename) so a crash
 * mid-write never loses history. A corrupt file is set aside, not fatal.
 */
class FileHistoryStore(
    private val file: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val maxEntries: Int = MAX_ENTRIES,
) : HistoryStore {
    private val state = MutableStateFlow<List<HistoryEntry>>(emptyList())
    override val entries: StateFlow<List<HistoryEntry>> = state.asStateFlow()
    private val mutex = Mutex()
    private var loaded = false

    override suspend fun load() {
        mutex.withLock { ensureLoaded() }
    }

    override suspend fun record(entry: HistoryEntry) {
        mutex.withLock {
            ensureLoaded()
            state.value = state.value.withRecorded(entry, maxEntries)
            persist(state.value)
        }
    }

    override suspend fun clear() {
        mutex.withLock {
            loaded = true
            state.value = emptyList()
            persist(emptyList())
        }
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        state.value = withContext(io) { read() }
        loaded = true
    }

    private fun read(): List<HistoryEntry> {
        if (!file.exists()) return emptyList()
        return try {
            PeekJson.decodeFromString(SERIALIZER, file.readText())
        } catch (ignored: SerializationException) {
            setAside()
            emptyList()
        } catch (ignored: IllegalArgumentException) {
            setAside()
            emptyList()
        }
    }

    private fun setAside() {
        file.renameTo(File(file.parentFile, file.name + CORRUPT_SUFFIX))
    }

    private suspend fun persist(list: List<HistoryEntry>) =
        withContext(io) {
            val temp = File(file.parentFile, file.name + TEMP_SUFFIX)
            temp.writeText(PeekJson.encodeToString(SERIALIZER, list))
            if (!temp.renameTo(file)) {
                throw IOException("Could not save history to ${file.path}")
            }
        }

    companion object {
        const val MAX_ENTRIES = 200
        const val FILE_NAME = "history.json"
        private const val TEMP_SUFFIX = ".tmp"
        private const val CORRUPT_SUFFIX = ".corrupt"
        private val SERIALIZER = ListSerializer(HistoryEntry.serializer())
    }
}
