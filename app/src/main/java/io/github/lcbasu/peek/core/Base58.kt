package io.github.lcbasu.peek.core

import java.math.BigInteger

/** Bitcoin-alphabet base58, the encoding of every Solana address. */
object Base58 {
    private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private val RADIX: BigInteger = BigInteger.valueOf(ALPHABET.length.toLong())

    /** True when [c] is one of the 58 characters (no 0, O, I or l). */
    fun isBase58Char(c: Char): Boolean = ALPHABET.indexOf(c) >= 0

    /** Decodes [input], or null when it contains a character outside the alphabet. */
    fun decode(input: String): ByteArray? {
        var value = BigInteger.ZERO
        for (c in input) {
            val digit = ALPHABET.indexOf(c)
            if (digit < 0) return null
            value = value.multiply(RADIX).add(BigInteger.valueOf(digit.toLong()))
        }
        val leadingZeros = input.takeWhile { it == ALPHABET[0] }.length
        return ByteArray(leadingZeros) + magnitude(value)
    }

    fun encode(bytes: ByteArray): String {
        val leadingZeros = bytes.takeWhile { it == 0.toByte() }.size
        var value = BigInteger(1, bytes)
        val out = StringBuilder()
        while (value.signum() > 0) {
            val (quotient, remainder) = value.divideAndRemainder(RADIX)
            out.append(ALPHABET[remainder.toInt()])
            value = quotient
        }
        repeat(leadingZeros) { out.append(ALPHABET[0]) }
        return out.reverse().toString()
    }

    /** Unsigned big-endian bytes of [value], without BigInteger's sign byte. */
    private fun magnitude(value: BigInteger): ByteArray {
        if (value.signum() == 0) return ByteArray(0)
        val raw = value.toByteArray()
        return if (raw.size > 1 && raw[0] == 0.toByte()) raw.copyOfRange(1, raw.size) else raw
    }
}
