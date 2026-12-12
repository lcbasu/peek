package io.github.lcbasu.peek.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun `compact dollars match the mocks`() {
        assertEquals("$9.4k", Format.usdCompact(9_412.0))
        assertEquals("$4.2M", Format.usdCompact(4_206_880.0))
        assertEquals("$212k", Format.usdCompact(212_000.0))
        assertEquals("$1.1k", Format.usdCompact(1_100.0))
        assertEquals("$492", Format.usdCompact(492.0))
        assertEquals("$1.3B", Format.usdCompact(1_300_000_000.0))
        assertEquals("$4.50", Format.usdCompact(4.5))
        assertEquals("−$47", Format.usdCompact(-46.6))
    }

    @Test
    fun `whole dollars group thousands`() {
        assertEquals("$7,994", Format.usdWhole(7_994.2))
        assertEquals("$200", Format.usdWhole(200.0))
    }

    @Test
    fun `prices keep three significant digits under a dollar`() {
        assertEquals("$0.000410", Format.price(0.00041))
        assertEquals("$0.0180", Format.price(0.018))
        assertEquals("$205.0", Format.price(205.0))
        assertEquals("$1,234", Format.price(1_234.4))
        assertEquals("$0", Format.price(0.0))
    }

    @Test
    fun `changes carry a sign and a real minus`() {
        assertEquals("−12.4%", Format.change(-12.4))
        assertEquals("+2.1%", Format.change(2.1))
    }

    @Test
    fun `fractions read as percents`() {
        assertEquals("8%", Format.percentOf(0.0799))
        assertEquals("0.1%", Format.percentOf(0.00095))
        assertEquals("<0.1%", Format.percentOf(0.0001))
        assertEquals("over 99%", Format.percentOf(0.999))
    }

    @Test
    fun `quantities read like the mocks`() {
        assertEquals("1.2M", Format.quantity(1_200_000.0))
        assertEquals("2.1M", Format.quantity(2_100_000.0))
        assertEquals("18,400", Format.quantity(18_400.0))
        assertEquals("1,500", Format.quantity(1_500.0))
        assertEquals("24.9", Format.quantity(24.9))
    }

    @Test
    fun `ages read like the mocks`() {
        val minute = 60_000L
        val hour = 60 * minute
        val day = 24 * hour
        assertEquals("41 min", Format.age(41 * minute))
        assertEquals("3 h", Format.age(3 * hour + 5 * minute))
        assertEquals("2 d", Format.age(2 * day + hour))
        assertEquals("4 mo", Format.age(125 * day))
        assertEquals("2 y 3 mo", Format.age(834 * day))
        assertEquals("1 y", Format.age(365 * day))
    }

    @Test
    fun `short ages and seconds`() {
        assertEquals("41 s", Format.shortAge(41_400))
        assertEquals("3 min", Format.shortAge(185_000))
        assertEquals("0.9 s", Format.seconds(912))
    }
}
