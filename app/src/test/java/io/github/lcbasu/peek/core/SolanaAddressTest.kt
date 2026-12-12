package io.github.lcbasu.peek.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SolanaAddressTest {
    @Test
    fun `valid mint and wallet addresses pass`() {
        listOf(
            "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3",
            "So11111111111111111111111111111111111111112",
            "11111111111111111111111111111111",
            "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v",
        ).forEach { raw ->
            val result = SolanaAddress.validate(raw)
            assertTrue("$raw should be valid, was $result", result is AddressValidation.Valid)
        }
    }

    @Test
    fun `surrounding whitespace is trimmed`() {
        assertEquals(
            "So11111111111111111111111111111111111111112",
            SolanaAddress.parseOrNull("  So11111111111111111111111111111111111111112\n")?.value,
        )
    }

    @Test
    fun `empty input says empty`() {
        assertEquals(AddressValidation.Empty, SolanaAddress.validate("   "))
    }

    @Test
    fun `a non-base58 character is named`() {
        assertEquals(
            AddressValidation.NotBase58('0'),
            SolanaAddress.validate("0xKpVktaS8Mrnxy3cSUydcMViYCkHjDS23pDZH9Rpump"),
        )
    }

    @Test
    fun `too short and too long are rejected with the length`() {
        assertEquals(AddressValidation.WrongLength(31), SolanaAddress.validate("1".repeat(31)))
        assertEquals(AddressValidation.WrongLength(45), SolanaAddress.validate("2".repeat(45)))
    }

    @Test
    fun `right length but not 32 bytes is not a public key`() {
        // 44 'z' decodes to 33 bytes.
        assertEquals(AddressValidation.NotAPublicKey, SolanaAddress.validate("z".repeat(44)))
    }

    @Test
    fun `short form matches the mocks`() {
        assertEquals("SKRb…ZhW3", SolanaAddress.parseOrNull("SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3")!!.short)
    }

    @Test
    fun `fromBytes round-trips and rejects wrong sizes`() {
        val address = SolanaAddress.fromBytes(ByteArray(32))
        assertEquals("11111111111111111111111111111111", address.value)
        val error = runCatching { SolanaAddress.fromBytes(ByteArray(31)) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `parseOrNull is null for garbage`() {
        assertNull(SolanaAddress.parseOrNull("hello world"))
    }
}
