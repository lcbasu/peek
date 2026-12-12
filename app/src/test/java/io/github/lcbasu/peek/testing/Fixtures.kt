package io.github.lcbasu.peek.testing

import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.data.coingecko.PeekJson
import kotlinx.serialization.decodeFromString

/** Byte-exact API responses under src/test/resources/fixtures, and the sample addresses they use. */
object Fixtures {
    fun read(path: String): String =
        requireNotNull(javaClass.classLoader?.getResource("fixtures/$path")) { "missing fixture $path" }.readText()

    inline fun <reified T> coinGecko(name: String): T = PeekJson.decodeFromString<T>(read("coingecko/$name"))

    fun address(value: String): SolanaAddress = requireNotNull(SolanaAddress.parseOrNull(value)) { "bad sample $value" }

    val MOON = address("7xKpVktaS8Mrnxy3cSUydcMViYCkHjDS23pDZH9Rpump")
    val KITE = address("AbT9GUPfMcU3QdHUTWynZCa2Qn9zpMzHjoBdhm3ALxLz")
    val FROG = address("Fdzx2Y334eHhLeqTunsfi1h4sGGdhdjsQQnh4HDcdZsd")
    val MOON_BASE = address("BHPJje5RNmVFAvpSaXqpnjtSocqBNL4aaHA9UMG5TjHn")
    val MOONSHOT = address("DFaMSeKyYUqCEuTVVHdg5iaJDPugjjQEvwA2vyAsdnte")
    val WALLET = address("6oBoNwR8PYw3FekNrxYYKaGCjzBq2fFfcNxxD4cNAjo5")
    val SOL_MINT = address("So11111111111111111111111111111111111111112")
    const val MOON_POOL = "6eB1XTGANeVyhRUbRgC6jcy34ujTGauuWNksbZSFzUu8"
    const val FROG_POOL = "7FW6F9MUmWnocAbMApHMTYNcFRTovwRFMFLuKxesuJCp"
    const val KITE_POOL = "Dvz9evHokb4ryuRLN8G7JZdjF2aTyYcJG8yXnagGGs7c"

    /** 2026-12-15T09:12:44Z, the moment in the mocks' sign-in message. */
    const val NOW_MILLIS = 1_797_325_964_000L
}
