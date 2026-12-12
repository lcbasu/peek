package io.github.lcbasu.peek.history

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** History sections: "Today", "Yesterday", then "Mon 8 Dec". */
data class HistorySection(
    val title: String,
    val entries: List<HistoryEntry>,
)

data class WeekStats(
    val tokensChecked: Int,
    val authorityLive: Int,
)

object HistoryGrouping {
    private const val DAYS_PER_WEEK = 7L
    private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.US)
    private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    fun sections(
        entries: List<HistoryEntry>,
        nowMillis: Long,
        zone: ZoneId,
    ): List<HistorySection> {
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
        return entries
            .sortedByDescending { it.checkedAtMillis }
            .groupBy { LocalDate.ofInstant(Instant.ofEpochMilli(it.checkedAtMillis), zone) }
            .map { (day, items) -> HistorySection(dayTitle(day, today), items) }
    }

    fun dayTitle(
        day: LocalDate,
        today: LocalDate,
    ): String =
        when (day) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> DAY.format(day)
        }

    /** "14:22". */
    fun time(
        millis: Long,
        zone: ZoneId,
    ): String = TIME.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** "Yesterday 21:17", "Today 09:30", "Mon 8 Dec 18:02". */
    fun whenChecked(
        millis: Long,
        nowMillis: Long,
        zone: ZoneId,
    ): String {
        val day = LocalDate.ofInstant(Instant.ofEpochMilli(millis), zone)
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
        return dayTitle(day, today) + " " + time(millis, zone)
    }

    /** Tokens checked in the last seven days, and how many had a freeze or mint key live. */
    fun weekStats(
        entries: List<HistoryEntry>,
        nowMillis: Long,
    ): WeekStats {
        val since = nowMillis - DAYS_PER_WEEK * MILLIS_PER_DAY
        val week = entries.filter { it.checkedAtMillis >= since && it.verdict == HistoryVerdict.CHECKED }
        return WeekStats(week.size, week.count { it.authorityLive })
    }

    fun matches(
        entry: HistoryEntry,
        query: String,
    ): Boolean {
        val q = query.trim()
        return q.isEmpty() ||
            entry.name.contains(q, ignoreCase = true) ||
            entry.symbol.contains(q, ignoreCase = true) ||
            entry.address.startsWith(q)
    }

    private const val MILLIS_PER_DAY = 86_400_000L
}
