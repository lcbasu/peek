package io.github.lcbasu.peek.data.solana

import io.github.lcbasu.peek.core.SolanaAddress
import io.github.lcbasu.peek.data.coingecko.PeekJson
import io.github.lcbasu.peek.net.ApiError
import io.github.lcbasu.peek.net.ApiException
import io.github.lcbasu.peek.net.HttpExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Solana JSON-RPC reads over [HttpExecutor] (timeouts, retries). Read methods only. */
class SolanaRpcClient(
    private val endpoint: String,
    private val http: HttpExecutor,
) : ChainReader {
    override suspend fun accountKind(address: SolanaAddress): AccountKind {
        val result =
            call(
                "getAccountInfo",
                buildJsonArray {
                    add(address.value)
                    add(jsonParsed())
                },
            )
        val account = (result as? JsonObject)?.get("value") as? JsonObject ?: return AccountKind.Missing
        val owner = account.string("owner")
        return when {
            account.bool("executable") -> AccountKind.Program
            owner == SYSTEM_PROGRAM -> AccountKind.Wallet
            owner in TOKEN_PROGRAMS -> tokenProgramKind(account) ?: AccountKind.ProgramOwned(owner.orEmpty())
            else -> AccountKind.ProgramOwned(owner.orEmpty())
        }
    }

    override suspend fun holdings(owner: SolanaAddress): Holdings =
        coroutineScope {
            val sol = async { lamports(owner) / LAMPORTS_PER_SOL }
            val tokens = TOKEN_PROGRAMS.map { program -> async { tokenAccounts(owner, "programId", program) } }
            val merged =
                tokens
                    .awaitAll()
                    .flatten()
                    .filter { it.amount > 0.0 }
                    .groupBy { it.mint }
                    .map { (mint, parts) -> TokenBalance(mint, parts.sumOf { it.amount }, parts.first().decimals) }
            Holdings(sol.await(), merged)
        }

    override suspend fun tokenBalance(
        owner: SolanaAddress,
        mint: SolanaAddress,
    ): Double = tokenAccounts(owner, "mint", mint.value).filter { it.mint == mint }.sumOf { it.amount }

    override suspend fun genesisTokenMints(owner: SolanaAddress): List<SolanaAddress> {
        val candidates =
            tokenAccounts(owner, "programId", TOKEN_2022_PROGRAM)
                .filter { it.decimals == 0 && it.amount == 1.0 }
                .map { it.mint }
                .take(MAX_MULTIPLE_ACCOUNTS)
        if (candidates.isEmpty()) return emptyList()
        val result =
            call(
                "getMultipleAccounts",
                buildJsonArray {
                    add(buildJsonArray { candidates.forEach { add(it.value) } })
                    add(jsonParsed())
                },
            )
        val accounts = ((result as? JsonObject)?.get("value") as? JsonArray).orEmpty()
        return candidates.zip(accounts).mapNotNull { (mint, account) -> mint.takeIf { isGenesisMember(account) } }
    }

    private fun isGenesisMember(account: JsonElement): Boolean {
        val extensions = (account as? JsonObject)?.path("data", "parsed", "info")?.get("extensions") as? JsonArray
        return extensions.orEmpty().any { extension ->
            val obj = extension as? JsonObject
            obj?.string("extension") == "tokenGroupMember" &&
                (obj["state"] as? JsonObject)?.string("group") == SEEKER_GENESIS_GROUP
        }
    }

    private fun tokenProgramKind(account: JsonObject): AccountKind? {
        val parsed = account.path("data", "parsed") ?: return null
        return when (parsed.string("type")) {
            "mint" -> AccountKind.Mint
            "account" ->
                (parsed["info"] as? JsonObject)
                    ?.string("mint")
                    ?.let { SolanaAddress.parseOrNull(it) }
                    ?.let { AccountKind.TokenAccount(it) }
            else -> null
        }
    }

    private suspend fun lamports(owner: SolanaAddress): Double {
        val result = call("getBalance", buildJsonArray { add(owner.value) })
        val value = ((result as? JsonObject)?.get("value") as? JsonPrimitive)?.longOrNull
        return value?.toDouble() ?: throw ApiException(ApiError.Malformed("getBalance without a value"))
    }

    private suspend fun tokenAccounts(
        owner: SolanaAddress,
        filterKey: String,
        filterValue: String,
    ): List<TokenBalance> {
        val result =
            call(
                "getTokenAccountsByOwner",
                buildJsonArray {
                    add(owner.value)
                    add(buildJsonObject { put(filterKey, filterValue) })
                    add(jsonParsed())
                },
            )
        val accounts = ((result as? JsonObject)?.get("value") as? JsonArray).orEmpty()
        return accounts.mapNotNull { entry ->
            val info = (entry as? JsonObject)?.path("account", "data", "parsed", "info") ?: return@mapNotNull null
            val mint = info.string("mint")?.let { SolanaAddress.parseOrNull(it) } ?: return@mapNotNull null
            val amount = info["tokenAmount"] as? JsonObject ?: return@mapNotNull null
            TokenBalance(
                mint = mint,
                amount = amount.string("uiAmountString")?.toDoubleOrNull() ?: 0.0,
                decimals = (amount["decimals"] as? JsonPrimitive)?.intOrNull ?: 0,
            )
        }
    }

    private suspend fun call(
        method: String,
        params: JsonArray,
    ): JsonElement {
        val payload =
            buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", method)
                put("params", params)
            }
        val request =
            Request
                .Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody(JSON))
                .build()
        val body = http.execute(request).body
        val root =
            runCatching { PeekJson.parseToJsonElement(body) as? JsonObject }.getOrNull()
                ?: throw ApiException(ApiError.Malformed("$method: not a JSON-RPC response"))
        (root["error"] as? JsonObject)?.let { throw ApiException(rpcError(method, it)) }
        return root["result"] ?: throw ApiException(ApiError.Malformed("$method: no result"))
    }

    private fun rpcError(
        method: String,
        error: JsonObject,
    ): ApiError {
        val code = (error["code"] as? JsonPrimitive)?.intOrNull
        return if (code != null && code in RATE_LIMIT_CODES) {
            ApiError.RateLimited(ApiError.DEFAULT_RETRY_AFTER_SECONDS)
        } else {
            ApiError.Malformed("$method: RPC error $code ${error.string("message").orEmpty()}")
        }
    }

    private fun jsonParsed(): JsonObject =
        buildJsonObject {
            put("encoding", "jsonParsed")
            put("commitment", "confirmed")
        }

    companion object {
        const val SYSTEM_PROGRAM = "11111111111111111111111111111111"
        const val TOKEN_PROGRAM = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
        const val TOKEN_2022_PROGRAM = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"
        val TOKEN_PROGRAMS = listOf(TOKEN_PROGRAM, TOKEN_2022_PROGRAM)

        /** Seeker Genesis Token group (docs.solanamobile.com, Seeker Genesis Token, Key Addresses). */
        const val SEEKER_GENESIS_GROUP = "GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te"

        /** getMultipleAccounts accepts at most 100 keys. */
        const val MAX_MULTIPLE_ACCOUNTS = 100
        const val LAMPORTS_PER_SOL = 1_000_000_000.0

        /** Rate-limit codes some RPC providers return inside a 200. */
        private val RATE_LIMIT_CODES = setOf(429, -32429)
        private val JSON = "application/json".toMediaType()
    }
}

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.content == "true"

/** Walks nested objects; null as soon as one step is missing or not an object. */
private fun JsonObject.path(vararg keys: String): JsonObject? =
    keys.fold<String, JsonObject?>(this) { current, key -> current?.get(key) as? JsonObject }
