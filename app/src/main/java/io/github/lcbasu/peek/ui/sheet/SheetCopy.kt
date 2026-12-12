package io.github.lcbasu.peek.ui.sheet

import io.github.lcbasu.peek.check.NotATokenReason
import io.github.lcbasu.peek.net.ApiError

/** Sheet sentences that are not facts. One place, so tests can pin them. */
object SheetCopy {
    fun problem(error: ApiError): String =
        when (error) {
            ApiError.NotConfigured ->
                "This build of Peek has no data source. Set peek.workerUrl in local.properties and rebuild."
            ApiError.Unauthorized ->
                "CoinGecko refused Peek's key. The Worker's CG_API_KEY needs checking."
            ApiError.PlanRestricted ->
                "This check needs a CoinGecko plan Peek's key doesn't have."
            ApiError.Timeout, is ApiError.Network, is ApiError.Server ->
                "CoinGecko didn't answer. Try again in a moment."
            is ApiError.Malformed ->
                "CoinGecko sent something Peek couldn't read. Try again in a moment."
            else -> "Something went wrong. Try again in a moment."
        }

    fun unreadable(reason: Unreadable): Pair<String, String> =
        when (reason) {
            Unreadable.EMPTY ->
                "Nothing to check." to "Select a Solana token address or a \$ticker, then tap Peek."
            Unreadable.EVM_ADDRESS ->
                "That's an Ethereum-style address." to
                    "Peek checks Solana tokens. Solana addresses never start with 0x."
            Unreadable.NOTHING_FOUND ->
                "No token address in that text." to
                    "Select the address itself (32 to 44 letters and numbers) or a \$ticker."
            Unreadable.CLIPBOARD_EMPTY ->
                "Your clipboard has no address." to "Copy a Solana token address, then tap the Peek tile again."
        }

    fun notToken(reason: NotATokenReason): Pair<String, String> =
        when (reason) {
            NotATokenReason.EMPTY_ADDRESS ->
                "Nothing lives at this address." to
                    "No account exists here on Solana mainnet. Check you copied all of it."
            NotATokenReason.PROGRAM ->
                "That's a program, not a token." to "Peek checks token addresses. This one is code deployed on Solana."
            NotATokenReason.UNKNOWN_ACCOUNT ->
                "That isn't a token Peek can find." to
                    "It's not a token mint, and CoinGecko knows no pool at this address."
        }
}
