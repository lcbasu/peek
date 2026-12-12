package io.github.lcbasu.peek.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PoolMathTest {
    @Test
    fun `selling 200 into a 9_4k pool drops the price about 8 percent`() {
        assertEquals(0.0799, PoolMath.priceDrop(9_412.0, 200.0), 0.0005)
    }

    @Test
    fun `selling 1000 into a 4_2M pool barely moves it`() {
        assertEquals(0.00095, PoolMath.priceDrop(4_206_880.0, 1_000.0), 0.00002)
    }

    @Test
    fun `492 dollars of a 9_4k pool exits at about 445`() {
        assertEquals(445.4, PoolMath.exitValue(9_412.07, 492.0), 0.1)
    }

    @Test
    fun `empty pools drop everything and return nothing`() {
        assertEquals(1.0, PoolMath.priceDrop(0.0, 10.0), 0.0)
        assertEquals(0.0, PoolMath.exitValue(0.0, 10.0), 0.0)
    }

    @Test
    fun `a zero sell moves nothing`() {
        assertEquals(0.0, PoolMath.priceDrop(9_412.0, 0.0), 0.0)
        assertEquals(0.0, PoolMath.exitValue(9_412.0, 0.0), 0.0)
    }

    @Test
    fun `exit never exceeds half the pool`() {
        assertEquals(4_706.0, PoolMath.exitValue(9_412.0, 1e12), 0.01)
    }

    @Test
    fun `reference sell scales with the pool`() {
        assertEquals(100.0, PoolMath.referenceSellUsd(1_100.0), 0.0)
        assertEquals(200.0, PoolMath.referenceSellUsd(9_412.0), 0.0)
        assertEquals(500.0, PoolMath.referenceSellUsd(25_000.0), 0.0)
        assertEquals(1_000.0, PoolMath.referenceSellUsd(4_206_880.0), 0.0)
    }
}
