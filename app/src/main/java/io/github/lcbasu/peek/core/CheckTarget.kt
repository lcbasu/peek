package io.github.lcbasu.peek.core

/** What the user asked Peek to check, after reading the text they sent. */
sealed interface CheckTarget {
    /** An address whose kind (mint, wallet, pool, token account) is found on chain. */
    data class Address(
        val address: SolanaAddress,
        val hint: AddressHint = AddressHint.UNKNOWN,
    ) : CheckTarget

    /**
     * An address that reached us lower-cased (DexScreener links do this). Base58 is case-sensitive,
     * so it is resolved by CoinGecko's case-insensitive pool search.
     */
    data class CaseFoldedAddress(
        val folded: String,
    ) : CheckTarget

    /** A $ticker. Tickers are not unique, so this always leads to a pick list when several match. */
    data class Ticker(
        val symbol: String,
        val addressesInText: Set<SolanaAddress> = emptySet(),
    ) : CheckTarget
}

/** What the source (a link) says the address is. A hint, never trusted over the chain. */
enum class AddressHint { UNKNOWN, MINT, POOL }

/** Where a check came from; shown in History as "from Telegram". */
enum class CheckSource { TEXT_MENU, SHARE, TILE, HOME, CHECK_TAB, HISTORY, SAMPLE }
