package io.github.lcbasu.peek.testing

import io.github.lcbasu.peek.history.HistoryEntry
import io.github.lcbasu.peek.history.HistoryStore
import io.github.lcbasu.peek.history.withRecorded
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class MemoryHistoryStore(
    initial: List<HistoryEntry> = emptyList(),
) : HistoryStore {
    private val state = MutableStateFlow(initial)
    override val entries: StateFlow<List<HistoryEntry>> = state

    override suspend fun load() = Unit

    override suspend fun record(entry: HistoryEntry) {
        state.value = state.value.withRecorded(entry, maxEntries = 200)
    }

    override suspend fun clear() {
        state.value = emptyList()
    }
}
