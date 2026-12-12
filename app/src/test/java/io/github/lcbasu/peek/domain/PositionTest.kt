package io.github.lcbasu.peek.domain

import io.github.lcbasu.peek.testing.SampleReports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PositionTest {
    @Test
    fun `1_2M MOON is 492 on paper and about 445 on exit`() {
        val position = Position.of(1_200_000.0, SampleReports.moon)!!
        assertEquals(492.0, position.worthUsd, 0.01)
        assertEquals(445.4, position.exitUsd!!, 0.1)
        assertEquals("pool too thin: −$47", position.exitNote)
    }

    @Test
    fun `a small holding in a deep pool exits close to its worth`() {
        val position = Position.of(1_500.0, SampleReports.kite)!!
        assertEquals("close to its worth", position.exitNote)
    }

    @Test
    fun `no price or no balance means no position`() {
        assertNull(Position.of(0.0, SampleReports.moon))
        assertNull(Position.of(10.0, SampleReports.moon.copy(pool = null)))
    }
}
