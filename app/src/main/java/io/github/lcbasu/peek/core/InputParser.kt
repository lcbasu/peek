package io.github.lcbasu.peek.core

import java.net.URI

/** The outcome of reading selected, shared or copied text. */
sealed interface ParsedInput {
    data class Found(
        val target: CheckTarget,
    ) : ParsedInput

    data object Empty : ParsedInput

    /** An Ethereum-style 0x address: say so instead of "nothing found". */
    data object EvmAddress : ParsedInput

    data object NothingToCheck : ParsedInput
}

/**
 * Finds the one thing to check in free text from another app. Precedence, first match wins:
 * a known link, a bare Solana address, a $ticker, a lone word that looks like a ticker.
 */
object InputParser {
    /** Share payloads can be whole web pages; nothing useful sits past this. */
    const val MAX_INPUT_CHARS = 4_000
    private const val MAX_TICKER_LENGTH = 10

    private val URL = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val BARE_ADDRESS =
        Regex("""(?<![1-9A-HJ-NP-Za-km-z])[1-9A-HJ-NP-Za-km-z]{32,44}(?![1-9A-HJ-NP-Za-km-z])""")
    private val DOLLAR_TICKER =
        Regex("""(?<![A-Za-z0-9$])\$([A-Za-z][A-Za-z0-9]{0,${MAX_TICKER_LENGTH - 1}})(?![A-Za-z0-9])""")
    private val LONE_TICKER = Regex("""^\$?([A-Za-z][A-Za-z0-9]{1,${MAX_TICKER_LENGTH - 1}})$""")
    private val EVM_ADDRESS = Regex("""\b0x[0-9a-fA-F]{40}\b""")

    // Lower-casing base58 turns L into l, which base58 itself lacks: a folded address may use all of a-z.
    private val CASE_FOLDED = Regex("""^[1-9a-z]{32,44}$""")

    fun parse(raw: String?): ParsedInput {
        val text = raw.orEmpty().take(MAX_INPUT_CHARS).trim()
        if (text.isEmpty()) return ParsedInput.Empty
        val target =
            fromLinks(text)
                ?: addressesIn(text).firstOrNull()?.let { CheckTarget.Address(it) }
                ?: tickerIn(text)
        return when {
            target != null -> ParsedInput.Found(target)
            EVM_ADDRESS.containsMatchIn(text) -> ParsedInput.EvmAddress
            else -> ParsedInput.NothingToCheck
        }
    }

    /** Every valid Solana address in [text], in order, without duplicates. */
    fun addressesIn(text: String): List<SolanaAddress> =
        BARE_ADDRESS
            .findAll(text)
            .mapNotNull { SolanaAddress.parseOrNull(it.value) }
            .distinct()
            .toList()

    private fun tickerIn(text: String): CheckTarget? {
        val symbol =
            DOLLAR_TICKER.find(text)?.groupValues?.get(1)
                ?: LONE_TICKER.find(text)?.groupValues?.get(1)
                ?: return null
        return CheckTarget.Ticker(symbol.uppercase(), addressesIn(text).toSet())
    }

    private fun fromLinks(text: String): CheckTarget? =
        URL
            .findAll(text)
            .firstNotNullOfOrNull { fromLink(it.value) }

    /** Reads an address out of a DexScreener, GeckoTerminal, pump.fun, Birdeye, Solscan or other link. */
    fun fromLink(link: String): CheckTarget? {
        val uri = runCatching { URI(link.trimEnd('.', ',', ')', ']')) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        val hint = hintFor(host, segments)
        val candidate =
            when (hint) {
                AddressHint.UNKNOWN -> segments.lastOrNull { SolanaAddress.parseOrNull(it) != null }
                else -> segments.lastOrNull()
            } ?: return null
        val address = SolanaAddress.parseOrNull(candidate)
        return when {
            host == DEXSCREENER && CASE_FOLDED.matches(candidate) -> CheckTarget.CaseFoldedAddress(candidate)
            address != null -> CheckTarget.Address(address, hint)
            else -> null
        }
    }

    private fun hintFor(
        host: String,
        segments: List<String>,
    ): AddressHint =
        when {
            host == DEXSCREENER && segments.firstOrNull() == SOLANA -> AddressHint.POOL
            host == GECKOTERMINAL && segments.contains("pools") -> AddressHint.POOL
            host == PUMP_FUN -> AddressHint.MINT
            host in MINT_PAGE_HOSTS && segments.firstOrNull() == "token" -> AddressHint.MINT
            else -> AddressHint.UNKNOWN
        }

    private const val SOLANA = "solana"
    private const val DEXSCREENER = "dexscreener.com"
    private const val GECKOTERMINAL = "geckoterminal.com"
    private const val PUMP_FUN = "pump.fun"
    private val MINT_PAGE_HOSTS = setOf("birdeye.so", "solscan.io", "solana.fm")
}
