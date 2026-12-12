package io.github.lcbasu.peek.history

import io.github.lcbasu.peek.check.CheckOutcome
import io.github.lcbasu.peek.check.TickerOption
import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.domain.RiskAssessor
import io.github.lcbasu.peek.domain.Severity
import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.SampleReports
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneId

class HistoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val zone = ZoneId.of("UTC")
    private val hour = 3_600_000L

    private fun entry(
        address: String,
        at: Long = Fixtures.NOW_MILLIS,
        reserve: Double? = 1_000.0,
        authorityLive: Boolean = false,
    ) = HistoryEntry(
        address = address,
        name = "Token $address",
        symbol = address.take(4).uppercase(),
        source = CheckSource.TEXT_MENU,
        sourceApp = "Telegram",
        checkedAtMillis = at,
        verdict = HistoryVerdict.CHECKED,
        reserveUsd = reserve,
        authorityLive = authorityLive,
    )

    @Test
    fun `a ready check becomes an entry with flags and pool depth`() {
        val report = SampleReports.moon
        val outcome = CheckOutcome.Ready(report, RiskAssessor.assess(report), 900)
        val entry = HistoryEntry.from(outcome, CheckSource.TEXT_MENU, "Telegram", Fixtures.NOW_MILLIS)!!
        assertEquals("MOON", entry.symbol)
        assertEquals(5, entry.flagCount)
        assertEquals(Severity.STOP, entry.severity)
        assertEquals(9_412.07, entry.reserveUsd!!, 0.001)
        assertTrue(entry.authorityLive)
    }

    @Test
    fun `not indexed is remembered, pick lists are not`() {
        val notIndexed = HistoryEntry.from(CheckOutcome.NotIndexed(Fixtures.MOON), CheckSource.TILE, null, 0)!!
        assertEquals(HistoryVerdict.NOT_INDEXED, notIndexed.verdict)
        val pick = CheckOutcome.PickToken("MOON", emptyList<TickerOption>())
        assertNull(HistoryEntry.from(pick, CheckSource.TILE, null, 0))
    }

    @Test
    fun `re-checking a token replaces it and keeps the old pool depth`() {
        val first = listOf(entry("a", reserve = 31_000.0), entry("b"))
        val merged = first.withRecorded(entry("a", reserve = 12_000.0), maxEntries = 10)
        assertEquals(listOf("a", "b"), merged.map { it.address })
        assertEquals(31_000.0, merged.first().previousReserveUsd!!, 0.0)
        assertEquals(12_000.0, merged.first().reserveUsd!!, 0.0)
    }

    @Test
    fun `history is capped, newest kept`() {
        val many = (1..5).fold(emptyList<HistoryEntry>()) { list, i -> list.withRecorded(entry("t$i"), maxEntries = 3) }
        assertEquals(listOf("t5", "t4", "t3"), many.map { it.address })
    }

    @Test
    fun `file store survives a restart`() =
        runTest {
            val file = File(folder.root, FileHistoryStore.FILE_NAME)
            val dispatcher = StandardTestDispatcher(testScheduler)
            FileHistoryStore(file, dispatcher).record(entry("a"))
            val reopened = FileHistoryStore(file, dispatcher)
            reopened.load()
            assertEquals(listOf("a"), reopened.entries.value.map { it.address })
            assertEquals("a", reopened.latestFor("a")?.address)
        }

    @Test
    fun `a corrupt file is set aside, not fatal`() =
        runTest {
            val file = File(folder.root, FileHistoryStore.FILE_NAME).apply { writeText("{not json") }
            val store = FileHistoryStore(file, StandardTestDispatcher(testScheduler))
            store.load()
            assertTrue(store.entries.value.isEmpty())
            assertTrue(File(folder.root, FileHistoryStore.FILE_NAME + ".corrupt").exists())
            store.record(entry("a"))
            assertEquals(1, store.entries.value.size)
        }

    @Test
    fun `clear empties memory and disk`() =
        runTest {
            val file = File(folder.root, FileHistoryStore.FILE_NAME)
            val store = FileHistoryStore(file, StandardTestDispatcher(testScheduler))
            store.record(entry("a"))
            store.clear()
            val reopened = FileHistoryStore(file, StandardTestDispatcher(testScheduler))
            reopened.load()
            assertTrue(reopened.entries.value.isEmpty())
        }

    @Test
    fun `sections read today, yesterday, then dates`() {
        val now = Fixtures.NOW_MILLIS
        val entries = listOf(entry("a", now - hour), entry("b", now - 20 * hour), entry("c", now - 4 * 24 * hour))
        val titles = HistoryGrouping.sections(entries, now, zone).map { it.title }
        assertEquals(listOf("Today", "Yesterday", "Fri 11 Dec"), titles)
    }

    @Test
    fun `when-checked reads like the offline sheet`() {
        val now = Fixtures.NOW_MILLIS
        val lastNight = now - (11 * hour + 55 * 60_000 + 44_000)
        assertEquals("Yesterday 21:17", HistoryGrouping.whenChecked(lastNight, now, zone))
    }

    @Test
    fun `week stats count tokens and live keys`() {
        val now = Fixtures.NOW_MILLIS
        val entries =
            listOf(
                entry("a", now, authorityLive = true),
                entry("b", now - 2 * 24 * hour),
                entry("c", now - 8 * 24 * hour, authorityLive = true),
            )
        assertEquals(WeekStats(tokensChecked = 2, authorityLive = 1), HistoryGrouping.weekStats(entries, now))
    }

    @Test
    fun `search matches name, symbol or address prefix`() {
        val e = entry("7xKpVktaS8Mrnxy3cSUydcMViYCkHjDS23pDZH9Rpump")
        assertTrue(HistoryGrouping.matches(e, "7xKp"))
        assertTrue(HistoryGrouping.matches(e, "token"))
        assertTrue(HistoryGrouping.matches(e, ""))
        assertEquals(false, HistoryGrouping.matches(e, "frog"))
    }
}
