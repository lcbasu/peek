package io.github.lcbasu.peek.wallet

import io.github.lcbasu.peek.core.SolanaAddress

/** A signed-in wallet. Peek only ever reads with it; it never asks it to sign a transaction. */
data class WalletSession(
    val address: SolanaAddress,
    val authToken: String,
    val signedInAtMillis: Long,
    val hasGenesisToken: Boolean = false,
)

sealed interface SignInResult {
    data class Success(
        val session: WalletSession,
    ) : SignInResult

    /** The user cancelled or rejected in the wallet. Peek keeps working, holdings stay hidden. */
    data object Declined : SignInResult

    /** No Mobile Wallet Adapter wallet is installed. */
    data object NoWallet : SignInResult

    data class Failed(
        val message: String,
    ) : SignInResult
}

/** One sign-in attempt. The activity provides the real one; tests pass a lambda. */
fun interface WalletSignIn {
    suspend fun signIn(): SignInResult
}

/** The Sign In With Solana text Peek asks the wallet to sign. Message only: no transaction, no fee. */
object SignInMessage {
    const val DOMAIN = "peek-sol.pages.dev"
    const val URI = "https://$DOMAIN"
    const val APP_NAME = "Peek"
    const val ICON = "favicon.ico"
    const val STATEMENT = "Sign in to Peek. Read-only: Peek will never ask you to send or trade."

    /**
     * The signed bytes must be a SIWS message for our domain and the signing address; anything
     * else (a wallet bug, a different request) is refused rather than trusted.
     */
    fun isForUs(
        signedMessage: ByteArray,
        address: SolanaAddress,
    ): Boolean {
        val text = signedMessage.decodeToString()
        val lines = text.lines()
        return lines.getOrNull(0) == "$DOMAIN wants you to sign in with your Solana account:" &&
            lines.getOrNull(1) == address.value
    }
}
