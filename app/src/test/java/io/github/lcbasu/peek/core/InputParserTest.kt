package io.github.lcbasu.peek.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InputParserTest {
    private val mint = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
    private val usdc = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"

    private fun found(text: String): CheckTarget {
        val parsed = InputParser.parse(text)
        assertTrue("expected Found for '$text', got $parsed", parsed is ParsedInput.Found)
        return (parsed as ParsedInput.Found).target
    }

    @Test
    fun `a selected address alone is an address`() {
        assertEquals(CheckTarget.Address(SolanaAddress.parseOrNull(mint)!!), found(mint))
    }

    @Test
    fun `an address inside a chat message is found`() {
        val target = found("alpha_caller: CA $mint lfg 100x")
        assertEquals(mint, (target as CheckTarget.Address).address.value)
    }

    @Test
    fun `the first of several addresses wins`() {
        val target = found("$usdc and $mint")
        assertEquals(usdc, (target as CheckTarget.Address).address.value)
    }

    @Test
    fun `a ticker with dollar sign is a ticker, upper-cased`() {
        assertEquals(CheckTarget.Ticker("MOON"), found("\$moon next 100x"))
    }

    @Test
    fun `a lone word is read as a ticker`() {
        assertEquals(CheckTarget.Ticker("MOON"), found("MOON"))
    }

    @Test
    fun `an address beats a ticker in the same text`() {
        val target = found("\$MOON CA $mint")
        assertTrue(target is CheckTarget.Address)
    }

    @Test
    fun `dollar amounts are not tickers`() {
        assertEquals(ParsedInput.NothingToCheck, InputParser.parse("aped \$200 into it, up 100x"))
    }

    @Test
    fun `pump fun link gives a mint hint`() {
        val target = found("https://pump.fun/coin/$mint")
        assertEquals(CheckTarget.Address(SolanaAddress.parseOrNull(mint)!!, AddressHint.MINT), target)
    }

    @Test
    fun `birdeye and solscan token links give a mint hint`() {
        val birdeye = found("https://birdeye.so/token/$mint?chain=solana") as CheckTarget.Address
        val solscan = found("https://solscan.io/token/$mint") as CheckTarget.Address
        assertEquals(AddressHint.MINT, birdeye.hint)
        assertEquals(AddressHint.MINT, solscan.hint)
    }

    @Test
    fun `geckoterminal pool link gives a pool hint`() {
        val target = found("https://www.geckoterminal.com/solana/pools/$usdc")
        assertEquals(AddressHint.POOL, (target as CheckTarget.Address).hint)
    }

    @Test
    fun `lower-cased dexscreener pair is resolved by search, not guessed`() {
        val folded = "rmmky2qzmqcnqmgdzcrhvkwapgyyqxwb5hhhffvsc2a"
        assertEquals(CheckTarget.CaseFoldedAddress(folded), found("FROG/SOL https://dexscreener.com/solana/$folded"))
    }

    @Test
    fun `lower-cased dexscreener pair whose address had an L is still found`() {
        // 7FW6F9MUmWnocAbMApHMTYNcFRTovwRFMFLuKxesuJCp lower-cased: the L becomes l, not in base58.
        val folded = "7fw6f9mumwnocabmaphmtyncfrtovwrfmflukxesujcp"
        assertEquals(CheckTarget.CaseFoldedAddress(folded), found("FROG chart https://dexscreener.com/solana/$folded"))
    }

    @Test
    fun `mixed-case dexscreener pair is used as a pool`() {
        val target = found("https://dexscreener.com/solana/$usdc")
        assertEquals(CheckTarget.Address(SolanaAddress.parseOrNull(usdc)!!, AddressHint.POOL), target)
    }

    @Test
    fun `unknown link with an address in the path still works`() {
        val target = found("https://jup.ag/swap/SOL-$mint")
        // "SOL-<mint>" is one segment, so the bare-address fallback finds it.
        assertEquals(mint, (target as CheckTarget.Address).address.value)
    }

    @Test
    fun `ticker remembers addresses posted alongside it`() {
        val target = found("\$MOON is not $mint") as CheckTarget.Address
        assertEquals(mint, target.address.value)
        val ticker = InputParser.parse("\$MOON") as ParsedInput.Found
        assertEquals(emptySet<SolanaAddress>(), (ticker.target as CheckTarget.Ticker).addressesInText)
    }

    @Test
    fun `empty and blank are empty`() {
        assertEquals(ParsedInput.Empty, InputParser.parse(null))
        assertEquals(ParsedInput.Empty, InputParser.parse("  \n "))
    }

    @Test
    fun `an ethereum address is called out`() {
        assertEquals(ParsedInput.EvmAddress, InputParser.parse("0xdac17f958d2ee523a2206206994597c13d831ec7 is the CA"))
    }

    @Test
    fun `plain prose has nothing to check`() {
        assertEquals(ParsedInput.NothingToCheck, InputParser.parse("is LP actually burned? checking"))
    }

    @Test
    fun `huge share payloads are capped before parsing`() {
        val padding = "x ".repeat(InputParser.MAX_INPUT_CHARS)
        assertEquals(ParsedInput.NothingToCheck, InputParser.parse(padding + mint))
    }
}
