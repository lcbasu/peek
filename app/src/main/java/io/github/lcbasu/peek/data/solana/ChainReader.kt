package io.github.lcbasu.peek.data.solana

import io.github.lcbasu.peek.core.SolanaAddress

/** What an address is on chain; decides between a check, "that's a wallet" and a pool lookup. */
sealed interface AccountKind {
    /** No account at this address (never funded, or closed). */
    data object Missing : AccountKind

    /** Owned by the System Program: a person's wallet. */
    data object Wallet : AccountKind

    /** An SPL Token or Token-2022 mint: a token Peek can check. */
    data object Mint : AccountKind

    /** A token account; the check goes to its [mint]. */
    data class TokenAccount(
        val mint: SolanaAddress,
    ) : AccountKind

    /** A deployed program. */
    data object Program : AccountKind

    /** Owned by another program: usually a DEX pool, resolved through CoinGecko. */
    data class ProgramOwned(
        val owner: String,
    ) : AccountKind
}

data class TokenBalance(
    val mint: SolanaAddress,
    val amount: Double,
    val decimals: Int,
)

data class Holdings(
    val sol: Double,
    val tokens: List<TokenBalance>,
)

/** Read-only Solana access. Nothing here can sign or send. */
interface ChainReader {
    suspend fun accountKind(address: SolanaAddress): AccountKind

    /** Native SOL plus every non-zero SPL and Token-2022 balance, merged per mint. */
    suspend fun holdings(owner: SolanaAddress): Holdings

    /** How much of [mint] the [owner] holds, across all its token accounts. */
    suspend fun tokenBalance(
        owner: SolanaAddress,
        mint: SolanaAddress,
    ): Double

    /** Mints of the Seeker Genesis Tokens [owner] holds; empty when none. */
    suspend fun genesisTokenMints(owner: SolanaAddress): List<SolanaAddress>
}
