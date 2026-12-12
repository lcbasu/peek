package io.github.lcbasu.peek.ui.main

import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.domain.Format
import io.github.lcbasu.peek.history.HistoryEntry
import io.github.lcbasu.peek.history.HistoryGrouping
import java.time.ZoneId
import kotlin.math.abs

/** A pool depth change worth showing, and whether it shrank. */
data class PoolChange(
    val text: String,
    val shrank: Boolean,
)

object HistoryCopy {
    /** Depth changes smaller than this share are noise, not news. */
    const val MEANINGFUL_CHANGE = 0.10

    fun origin(
        entry: HistoryEntry,
        zone: ZoneId,
    ): String {
        val from =
            entry.sourceApp ?: when (entry.source) {
                CheckSource.TEXT_MENU -> "the text menu"
                CheckSource.SHARE -> "Share"
                CheckSource.TILE -> "Quick Settings"
                CheckSource.HOME -> "Home"
                CheckSource.CHECK_TAB -> "Check"
                CheckSource.HISTORY -> "History"
                CheckSource.SAMPLE -> "the sample"
            }
        return "from $from · ${HistoryGrouping.time(entry.checkedAtMillis, zone)}"
    }

    fun poolChange(entry: HistoryEntry): PoolChange? {
        val before = entry.previousReserveUsd ?: return null
        val now = entry.reserveUsd ?: return null
        if (before <= 0.0 || abs(now - before) / before < MEANINGFUL_CHANGE) return null
        val text = "Re-checked now: pool ${Format.usdCompact(before)} → ${Format.usdCompact(now)}"
        return PoolChange(text, shrank = now < before)
    }

    /** "Moon Cat · MOON", or just "PIPE" when the name is the symbol. */
    fun title(entry: HistoryEntry): String =
        if (entry.name.equals(entry.symbol, ignoreCase = true)) entry.symbol else "${entry.name} · ${entry.symbol}"
}
