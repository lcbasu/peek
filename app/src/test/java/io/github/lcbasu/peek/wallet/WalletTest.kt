package io.github.lcbasu.peek.wallet

import io.github.lcbasu.peek.testing.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeoutException
import kotlin.random.Random

class WalletTest {
    private val wallet = Fixtures.WALLET
    private val request = SignInRequest(nonce = "mJM9Rb23WHy4BGaG", issuedAt = "2026-12-15T09:12:44Z")

    private fun siws(
        domain: String,
        address: String,
        nonce: String = request.nonce,
    ): ByteArray {
        val message =
            """
            |$domain wants you to sign in with your Solana account:
            |$address
            |
            |${SignInMessage.STATEMENT}
            |
            |URI: https://$domain
            |Version: 1
            |Chain ID: mainnet
            |Nonce: $nonce
            |Issued At: ${request.issuedAt}
            """.trimMargin()
        return message.encodeToByteArray()
    }

    @Test
    fun `a SIWS message for our domain and the signer is accepted`() {
        assertTrue(SignInMessage.isForUs(siws(SignInMessage.DOMAIN, wallet.value), wallet, request))
    }

    @Test
    fun `a signature over another attempt's nonce is refused`() {
        val replayed = siws(SignInMessage.DOMAIN, wallet.value, nonce = "OldNonce12345678")
        assertFalse(SignInMessage.isForUs(replayed, wallet, request))
    }

    @Test
    fun `a wallet that drops the nonce is refused`() {
        val message = siws(SignInMessage.DOMAIN, wallet.value).decodeToString().replace("Nonce: ${request.nonce}\n", "")
        assertFalse(SignInMessage.isForUs(message.encodeToByteArray(), wallet, request))
    }

    @Test
    fun `the nonce only counts on its own line`() {
        val message =
            siws(SignInMessage.DOMAIN, wallet.value, nonce = "x").decodeToString() + "\nX-Nonce: ${request.nonce}"
        assertFalse(SignInMessage.isForUs(message.encodeToByteArray(), wallet, request))
    }

    @Test
    fun `a new request has a fresh SIWS nonce and an ISO 8601 UTC time`() {
        val first = SignInMessage.newRequest(nowMillis = 1_797_325_964_789L, random = Random(1))
        val second = SignInMessage.newRequest(nowMillis = 1_797_325_964_789L, random = Random(2))
        assertEquals(SignInMessage.NONCE_LENGTH, first.nonce.length)
        assertTrue(first.nonce.all { it.isLetterOrDigit() })
        assertNotEquals(first.nonce, second.nonce)
        assertEquals("2026-12-15T09:12:44Z", first.issuedAt)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a short nonce is rejected before it reaches a wallet`() {
        SignInRequest(nonce = "abc", issuedAt = "2026-12-15T09:12:44Z")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a nonce with symbols is rejected before it reaches a wallet`() {
        SignInRequest(nonce = "abcd-efgh-ijkl-mn", issuedAt = "2026-12-15T09:12:44Z")
    }

    @Test
    fun `another domain or another account is refused`() {
        assertFalse(SignInMessage.isForUs(siws("evil.example", wallet.value), wallet, request))
        assertFalse(SignInMessage.isForUs(siws(SignInMessage.DOMAIN, Fixtures.MOON.value), wallet, request))
        assertFalse(SignInMessage.isForUs(ByteArray(0), wallet, request))
    }

    @Test
    fun `the statement promises read-only`() {
        assertTrue(SignInMessage.STATEMENT.contains("never ask you to send or trade"))
    }

    @Test
    fun `a dismissed wallet screen is a decline`() {
        val result = MwaSignIn.classifyFailure(CancellationException("cancelled"))
        assertEquals(SignInResult.Declined, result)
    }

    @Test
    fun `a wrapped cancel is still a decline`() {
        val result = MwaSignIn.classifyFailure(ExecutionException(CancellationException("x")))
        assertEquals(SignInResult.Declined, result)
    }

    @Test
    fun `a timeout says what to do`() {
        val result = MwaSignIn.classifyFailure(ExecutionException(TimeoutException()))
        assertTrue((result as SignInResult.Failed).message.contains("try again"))
    }

    @Test
    fun `a wallet error shows plain copy, never the adapter's developer message`() {
        // Regression: the fake wallet's "internal error" surfaced "Failed establishing local
        // association with wallet" on the Welcome screen.
        val result = MwaSignIn.classifyFailure(ExecutionException(IllegalStateException("internal error")))
        val message = (result as SignInResult.Failed).message
        assertTrue(message.contains("Try again"))
        assertFalse(message.contains("association"))
        assertFalse(message.contains("exception", ignoreCase = true))
    }

    @Test
    fun `memory session store saves, clears and remembers onboarding`() {
        val store = MemorySessionStore()
        store.save(WalletSession(wallet, "token", 1L))
        assertEquals(wallet, store.session.value?.address)
        store.clear()
        assertEquals(null, store.session.value)
        store.setOnboarded()
        assertTrue(store.onboarded.value)
    }
}
