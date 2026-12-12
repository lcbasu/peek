package io.github.lcbasu.peek.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Base58Test {
    @Test
    fun `system program decodes to 32 zero bytes`() {
        assertArrayEquals(ByteArray(32), Base58.decode("11111111111111111111111111111111"))
    }

    @Test
    fun `known vector round-trips`() {
        val bytes = "Hello World!".toByteArray()
        assertEquals("2NEpo7TZRRrLZSi2U", Base58.encode(bytes))
        assertArrayEquals(bytes, Base58.decode("2NEpo7TZRRrLZSi2U"))
    }

    @Test
    fun `leading zero bytes become leading ones and back`() {
        val bytes = byteArrayOf(0, 0, 1, 2, 3)
        val encoded = Base58.encode(bytes)
        assertEquals("11Ldp", encoded)
        assertArrayEquals(bytes, Base58.decode(encoded))
    }

    @Test
    fun `real mint round-trips to 32 bytes`() {
        val mint = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
        val bytes = Base58.decode(mint)!!
        assertEquals(32, bytes.size)
        assertEquals(mint, Base58.encode(bytes))
    }

    @Test
    fun `characters outside the alphabet are rejected`() {
        listOf("0", "O", "I", "l", "abc+", "é").forEach { assertNull(it, Base58.decode(it)) }
    }

    @Test
    fun `empty input decodes to empty bytes`() {
        assertArrayEquals(ByteArray(0), Base58.decode(""))
        assertEquals("", Base58.encode(ByteArray(0)))
    }
}
