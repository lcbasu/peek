package io.github.lcbasu.peek.wallet

import io.github.lcbasu.peek.core.SolanaAddress
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.random.Random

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

/**
 * One Sign In With Solana request. Every field a wallet shows is set, so the wallet screen reads
 * "URI: https://peek-sol.pages.dev", not "null"; the nonce ties the signature to this attempt.
 */
data class SignInRequest(
    val nonce: String,
    val issuedAt: String,
) {
    init {
        require(nonce.length >= SignInMessage.NONCE_LENGTH && nonce.all { it in SignInMessage.NONCE_ALPHABET }) {
            "A SIWS nonce is at least ${SignInMessage.NONCE_LENGTH} letters and digits."
        }
    }
}

/** The Sign In With Solana text Peek asks the wallet to sign. Message only: no transaction, no fee. */
object SignInMessage {
    const val DOMAIN = "peek-sol.pages.dev"
    const val URI = "https://$DOMAIN"
    const val APP_NAME = "Peek"
    const val ICON = "favicon.ico"
    const val STATEMENT = "Sign in to Peek. Read-only: Peek will never ask you to send or trade."
    const val VERSION = "1"
    const val CHAIN_ID = "mainnet"

    /** SIWS asks for at least 8 alphanumerics; 16 from SecureRandom is ~95 bits. */
    const val NONCE_LENGTH = 16
    const val NONCE_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"

    /** A fresh request: a random nonce and the current time, to the second, in ISO 8601 UTC. */
    fun newRequest(
        nowMillis: Long,
        random: Random,
    ): SignInRequest =
        SignInRequest(
            nonce = String(CharArray(NONCE_LENGTH) { NONCE_ALPHABET[random.nextInt(NONCE_ALPHABET.length)] }),
            issuedAt = Instant.ofEpochMilli(nowMillis).truncatedTo(ChronoUnit.SECONDS).toString(),
        )

    /**
     * The signed bytes must be a SIWS message for our domain, the signing address and this
     * request's nonce; anything else (a wallet bug, a replayed signature, a different request)
     * is refused rather than trusted.
     */
    fun isForUs(
        signedMessage: ByteArray,
        address: SolanaAddress,
        request: SignInRequest,
    ): Boolean {
        val lines = signedMessage.decodeToString().lines()
        return lines.getOrNull(0) == "$DOMAIN wants you to sign in with your Solana account:" &&
            lines.getOrNull(1) == address.value &&
            "Nonce: ${request.nonce}" in lines
    }
}
