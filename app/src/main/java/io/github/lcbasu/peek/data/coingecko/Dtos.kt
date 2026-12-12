package io.github.lcbasu.peek.data.coingecko

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

// Wire shapes of CoinGecko's onchain (GeckoTerminal) endpoints, as documented at
// docs.coingecko.com/reference. Decimal numbers arrive as strings, so they are JsonPrimitive and
// read through [decimal]; everything optional is nullable so one missing field never fails a check.

/** Shared decoder: unknown fields ignored, nulls tolerated. */
val PeekJson: Json =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

/** A JSON number or numeric string as Double; null for null, "", or non-numbers. */
fun JsonPrimitive?.decimal(): Double? = this?.content?.toDoubleOrNull()

/** GET /onchain/networks/{network}/tokens/{address}/info */
@Serializable
data class TokenInfoResponse(
    val data: TokenInfoData,
)

@Serializable
data class TokenInfoData(
    val id: String,
    val attributes: TokenInfoAttributes,
)

@Serializable
data class TokenInfoAttributes(
    val address: String,
    val name: String? = null,
    val symbol: String? = null,
    val decimals: Int? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("gt_score") val gtScore: Double? = null,
    val holders: HoldersDto? = null,
    /** "yes", "no", an authority address, or null when unknown. */
    @SerialName("mint_authority") val mintAuthority: String? = null,
    @SerialName("freeze_authority") val freezeAuthority: String? = null,
    /** true, false, or the string "unknown". */
    @SerialName("is_honeypot") val isHoneypot: JsonElement? = null,
    @SerialName("developer_address") val developerAddress: String? = null,
    @SerialName("developer_holding_percentage") val developerHoldingPercentage: JsonPrimitive? = null,
)

@Serializable
data class HoldersDto(
    val count: Long? = null,
    /** Keys vary by chain: "top_10", "11_20", "21_40", "rest" on Solana today. */
    @SerialName("distribution_percentage") val distributionPercentage: Map<String, JsonPrimitive> = emptyMap(),
    @SerialName("last_updated") val lastUpdated: String? = null,
)

/** GET /onchain/networks/{network}/tokens/{address}/pools and /onchain/search/pools */
@Serializable
data class PoolListResponse(
    val data: List<PoolDto> = emptyList(),
    val included: List<IncludedDto> = emptyList(),
)

/** GET /onchain/networks/{network}/pools/{address} */
@Serializable
data class PoolResponse(
    val data: PoolDto,
    val included: List<IncludedDto> = emptyList(),
)

@Serializable
data class PoolDto(
    val id: String,
    val attributes: PoolAttributes,
    val relationships: PoolRelationships? = null,
)

@Serializable
data class PoolAttributes(
    val address: String,
    val name: String? = null,
    @SerialName("base_token_price_usd") val baseTokenPriceUsd: JsonPrimitive? = null,
    @SerialName("quote_token_price_usd") val quoteTokenPriceUsd: JsonPrimitive? = null,
    /** Price of the token the pools were listed for (token pools endpoint only). */
    @SerialName("token_price_usd") val tokenPriceUsd: JsonPrimitive? = null,
    @SerialName("pool_created_at") val poolCreatedAt: String? = null,
    @SerialName("reserve_in_usd") val reserveInUsd: JsonPrimitive? = null,
    @SerialName("price_change_percentage") val priceChangePercentage: Map<String, JsonPrimitive> = emptyMap(),
    val transactions: Map<String, TxCountsDto> = emptyMap(),
    @SerialName("volume_usd") val volumeUsd: Map<String, JsonPrimitive> = emptyMap(),
)

@Serializable
data class TxCountsDto(
    val buys: Long = 0,
    val sells: Long = 0,
)

@Serializable
data class PoolRelationships(
    @SerialName("base_token") val baseToken: RelationshipDto? = null,
    @SerialName("quote_token") val quoteToken: RelationshipDto? = null,
    val dex: RelationshipDto? = null,
)

@Serializable
data class RelationshipDto(
    val data: RelationshipRef? = null,
)

@Serializable
data class RelationshipRef(
    val id: String,
    val type: String? = null,
)

@Serializable
data class IncludedDto(
    val id: String,
    val type: String,
    val attributes: IncludedAttributes = IncludedAttributes(),
)

@Serializable
data class IncludedAttributes(
    val address: String? = null,
    val name: String? = null,
    val symbol: String? = null,
    val decimals: Int? = null,
    @SerialName("image_url") val imageUrl: String? = null,
)

/** GET /onchain/networks/{network}/tokens/{address}/top_holders (Analyst plan and above) */
@Serializable
data class TopHoldersResponse(
    val data: TopHoldersData,
)

@Serializable
data class TopHoldersData(
    val attributes: TopHoldersAttributes,
)

@Serializable
data class TopHoldersAttributes(
    val holders: List<HolderDto> = emptyList(),
    @SerialName("last_updated_at") val lastUpdatedAt: String? = null,
)

@Serializable
data class HolderDto(
    val rank: Int,
    val address: String,
    val label: String? = null,
    val amount: JsonPrimitive? = null,
    val percentage: JsonPrimitive? = null,
    val value: JsonPrimitive? = null,
)

/** GET /onchain/networks/{network}/pools/{pool}/trades */
@Serializable
data class TradesResponse(
    val data: List<TradeDto> = emptyList(),
)

@Serializable
data class TradeDto(
    val attributes: TradeAttributes,
)

@Serializable
data class TradeAttributes(
    @SerialName("block_timestamp") val blockTimestamp: String,
    /** "buy" or "sell", relative to the token passed as `token`. */
    val kind: String,
    @SerialName("volume_in_usd") val volumeInUsd: JsonPrimitive? = null,
)

/** GET /onchain/networks/{network}/pools/{pool}/ohlcv/{timeframe} */
@Serializable
data class OhlcvResponse(
    val data: OhlcvData,
)

@Serializable
data class OhlcvData(
    val attributes: OhlcvAttributes,
)

@Serializable
data class OhlcvAttributes(
    /** [timestamp, open, high, low, close, volume], newest first. */
    @SerialName("ohlcv_list") val ohlcvList: List<List<Double>> = emptyList(),
)

/** GET /onchain/simple/networks/{network}/token_price/{addresses} */
@Serializable
data class SimplePriceResponse(
    val data: SimplePriceData,
)

@Serializable
data class SimplePriceData(
    val attributes: SimplePriceAttributes,
)

@Serializable
data class SimplePriceAttributes(
    @SerialName("token_prices") val tokenPrices: Map<String, JsonPrimitive?> = emptyMap(),
    @SerialName("h24_price_change_percentage") val h24PriceChange: Map<String, JsonPrimitive?> = emptyMap(),
)
