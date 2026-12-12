package io.github.lcbasu.peek.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lcbasu.peek.history.HistoryEntry
import io.github.lcbasu.peek.history.HistoryGrouping
import io.github.lcbasu.peek.history.HistorySection
import io.github.lcbasu.peek.history.HistoryStore
import io.github.lcbasu.peek.net.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

data class HistoryUi(
    val query: String = "",
    val sections: List<HistorySection> = emptyList(),
    val isEmpty: Boolean = true,
)

/** Mock 27: past checks grouped by day, searchable; tapping one re-checks it. */
class HistoryViewModel(
    private val history: HistoryStore,
    private val clock: Clock,
    private val zone: ZoneId,
) : ViewModel() {
    private val query = MutableStateFlow("")

    val ui: StateFlow<HistoryUi> =
        combine(history.entries, query) { entries, q ->
            val matching = entries.filter { HistoryGrouping.matches(it, q) }
            HistoryUi(q, HistoryGrouping.sections(matching, clock.nowMillis(), zone), entries.isEmpty())
        }.stateIn(viewModelScope, SharingStarted.Eagerly, HistoryUi())

    init {
        viewModelScope.launch { history.load() }
    }

    fun search(text: String) {
        query.value = text
    }

    fun clear() {
        viewModelScope.launch { history.clear() }
    }

    /** "from Telegram · 14:22". */
    fun origin(entry: HistoryEntry): String = HistoryCopy.origin(entry, zone)

    /** "Re-checked now: pool $31k → $12k" when the pool moved since the previous check. */
    fun change(entry: HistoryEntry): PoolChange? = HistoryCopy.poolChange(entry)
}
