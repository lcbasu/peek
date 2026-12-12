package io.github.lcbasu.peek.ui.main

import io.github.lcbasu.peek.core.CheckSource
import io.github.lcbasu.peek.history.HistoryEntry
import io.github.lcbasu.peek.history.HistoryVerdict
import io.github.lcbasu.peek.net.FakeClock
import io.github.lcbasu.peek.testing.Fixtures
import io.github.lcbasu.peek.testing.MainDispatcherRule
import io.github.lcbasu.peek.testing.MemoryHistoryStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId

class HistoryViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val zone = ZoneId.of("UTC")

    private fun entry(
        symbol: String,
        at: Long,
        source: CheckSource = CheckSource.TEXT_MENU,
        app: String? = "Telegram",
    ) = HistoryEntry(
        address = "addr-$symbol",
        name = "$symbol Coin",
        symbol = symbol,
        source = source,
        sourceApp = app,
        checkedAtMillis = at,
        verdict = HistoryVerdict.CHECKED,
    )

    @Test
    fun `entries group by day and search narrows them`() =
        runTest {
            val now = Fixtures.NOW_MILLIS
            val store = MemoryHistoryStore(listOf(entry("MOON", now - 1_000), entry("FROG", now - 86_400_000)))
            val vm = HistoryViewModel(store, FakeClock(now), zone)
            assertEquals(listOf("Today", "Yesterday"), vm.ui.value.sections.map { it.title })
            vm.search("frog")
            assertEquals(listOf("FROG"), vm.ui.value.sections.flatMap { it.entries }.map { it.symbol })
            vm.clear()
            assertTrue(vm.ui.value.isEmpty)
        }

    @Test
    fun `origin names the app, or the way in when the app is unknown`() {
        val at = Fixtures.NOW_MILLIS
        assertEquals("from Telegram · 09:12", HistoryCopy.origin(entry("MOON", at), zone))
        val fromTile = entry("MOON", at, CheckSource.TILE, app = null)
        assertEquals("from Quick Settings · 09:12", HistoryCopy.origin(fromTile, zone))
    }

    @Test
    fun `a pool that shrank since the last check is called out`() {
        val change = HistoryCopy.poolChange(entry("FROG", 0).copy(previousReserveUsd = 31_000.0, reserveUsd = 12_000.0))
        assertEquals(PoolChange("Re-checked now: pool $31k → $12k", shrank = true), change)
    }

    @Test
    fun `small moves and first checks are not news`() {
        assertNull(HistoryCopy.poolChange(entry("FROG", 0).copy(previousReserveUsd = 10_000.0, reserveUsd = 10_500.0)))
        assertNull(HistoryCopy.poolChange(entry("FROG", 0).copy(reserveUsd = 10_500.0)))
    }

    @Test
    fun `title drops a name that repeats the symbol`() {
        assertEquals("MOON Coin · MOON", HistoryCopy.title(entry("MOON", 0)))
        assertEquals("PIPE", HistoryCopy.title(entry("PIPE", 0).copy(name = "pipe")))
    }
}
