package io.github.lcbasu.peek.wallet

import io.github.lcbasu.peek.testing.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeoutException

class WalletTest {
    private val wallet = Fixtures.WALLET

    private fun siws(
        domain: String,
        address: String,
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
            |Nonce: mJM9Rb23WHy4BGaG
            |Issued At: 2026-12-15T09:12:44Z
            """.trimMargin()
        return message.encodeToByteArray()
    }

    @Test
    fun `a SIWS message for our domain and the signer is accepted`() {
        assertTrue(SignInMessage.isForUs(siws(SignInMessage.DOMAIN, wallet.value), wallet))
    }

    @Test
    fun `another domain or another account is refused`() {
        assertFalse(SignInMessage.isForUs(siws("evil.example", wallet.value), wallet))
        assertFalse(SignInMessage.isForUs(siws(SignInMessage.DOMAIN, Fixtures.MOON.value), wallet))
        assertFalse(SignInMessage.isForUs(ByteArray(0), wallet))
    }

    @Test
    fun `the statement promises read-only`() {
        assertTrue(SignInMessage.STATEMENT.contains("never ask you to send or trade"))
    }

    @Test
    fun `a dismissed wallet screen is a decline`() {
        val result = MwaSignIn.classifyFailure(CancellationException("cancelled"), "Request was cancelled")
        assertEquals(SignInResult.Declined, result)
    }

    @Test
    fun `a wrapped cancel is still a decline`() {
        val result = MwaSignIn.classifyFailure(ExecutionException(CancellationException("x")), "Execution exception")
        assertEquals(SignInResult.Declined, result)
    }

    @Test
    fun `a timeout says what to do`() {
        val result = MwaSignIn.classifyFailure(ExecutionException(TimeoutException()), "Timed out")
        assertTrue((result as SignInResult.Failed).message.contains("try again"))
    }

    @Test
    fun `anything else keeps the wallet's message`() {
        val result = MwaSignIn.classifyFailure(IllegalStateException("boom"), "IO error while sending operation")
        assertEquals(SignInResult.Failed("IO error while sending operation"), result)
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
