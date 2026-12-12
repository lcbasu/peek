package io.github.lcbasu.peek.data.solana

import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.HttpExecutor
import io.github.lcbasu.peek.net.RetryPolicy
import io.github.lcbasu.peek.testing.FakeRpc
import io.github.lcbasu.peek.testing.Fixtures
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SolanaRpcClientTest {
    private val rpc = FakeRpc()
    private val client =
        SolanaRpcClient("https://rpc.invalid/", HttpExecutor(rpc.client(), RetryPolicy(maxAttempts = 1), sleep = {}))

    private suspend fun kindFor(fixture: String): AccountKind {
        rpc.on("getAccountInfo", fixture)
        return client.accountKind(Fixtures.MOON)
    }

    @Test
    fun `system-owned account is a wallet`() =
        runTest {
            assertEquals(AccountKind.Wallet, kindFor("account_wallet.json"))
        }

    @Test
    fun `token-program mint is a mint`() =
        runTest {
            assertEquals(AccountKind.Mint, kindFor("account_mint.json"))
        }

    @Test
    fun `token account points at its mint`() =
        runTest {
            assertEquals(AccountKind.TokenAccount(Fixtures.MOON), kindFor("account_token_account.json"))
        }

    @Test
    fun `null value means nothing lives there`() =
        runTest {
            assertEquals(AccountKind.Missing, kindFor("account_missing.json"))
        }

    @Test
    fun `program-owned account is handed to the pool lookup`() =
        runTest {
            assertEquals(
                AccountKind.ProgramOwned("CPMMoo8L3F4NbTegBCKVNunggL7H1ZpdTHKxQB5qKP1C"),
                kindFor("account_pool.json"),
            )
        }

    @Test
    fun `executable account is a program`() =
        runTest {
            assertEquals(AccountKind.Program, kindFor("account_program.json"))
        }

    @Test
    fun `holdings merge accounts per mint, drop zeros, and add SOL`() =
        runTest {
            rpc.on("getBalance", "balance.json")
            rpc.on(
                "getTokenAccountsByOwner",
                "token_accounts_spl.json",
                whenBodyContains = SolanaRpcClient.TOKEN_PROGRAM,
            )
            rpc.on(
                "getTokenAccountsByOwner",
                "token_accounts_empty.json",
                whenBodyContains = SolanaRpcClient.TOKEN_2022_PROGRAM,
            )
            val holdings = client.holdings(Fixtures.WALLET)
            assertEquals(24.9, holdings.sol, 1e-9)
            val byMint = holdings.tokens.associate { it.mint.value to it.amount }
            assertEquals(1_200_000.0, byMint.getValue(Fixtures.MOON.value), 0.0)
            assertEquals(18_400.0, byMint.getValue("SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"), 0.0)
            assertEquals(2, holdings.tokens.size)
        }

    @Test
    fun `token balance sums every account of that mint only`() =
        runTest {
            rpc.on("getTokenAccountsByOwner", "token_accounts_spl.json")
            assertEquals(1_200_000.0, client.tokenBalance(Fixtures.WALLET, Fixtures.MOON), 0.0)
        }

    @Test
    fun `genesis token is found by its group membership only`() =
        runTest {
            rpc.on("getTokenAccountsByOwner", "token_accounts_2022.json")
            rpc.on("getMultipleAccounts", "multiple_accounts_sgt.json")
            val mints = client.genesisTokenMints(Fixtures.WALLET)
            assertEquals(listOf("HAecaWRJzwwuEYMd29CHzyHYKhpYvkRSjQzyNHjepsrw"), mints.map { it.value })
        }

    @Test
    fun `no token-2022 NFTs means no genesis lookup at all`() =
        runTest {
            rpc.on("getTokenAccountsByOwner", "token_accounts_empty.json")
            assertTrue(client.genesisTokenMints(Fixtures.WALLET).isEmpty())
            assertEquals(listOf("getTokenAccountsByOwner"), rpc.calls)
        }

    @Test
    fun `json-rpc errors are explicit`() =
        runTest {
            rpc.on("getAccountInfo", "rpc_error.json")
            val error =
                try {
                    client.accountKind(Fixtures.MOON)
                    error("expected an ApiException")
                } catch (e: ApiException) {
                    e.error
                }
            assertTrue(error is ApiError.Malformed)
        }

    @Test
    fun `rpc rate limits inside a 200 become RateLimited`() =
        runTest {
            rpc.on("getAccountInfo", "rpc_rate_limited.json")
            val error =
                try {
                    client.accountKind(Fixtures.MOON)
                    error("expected an ApiException")
                } catch (e: ApiException) {
                    e.error
                }
            assertEquals(ApiError.RateLimited(ApiError.DEFAULT_RETRY_AFTER_SECONDS), error)
        }
}
