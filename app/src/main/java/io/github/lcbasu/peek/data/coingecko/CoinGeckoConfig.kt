package io.github.lcbasu.peek.data.coingecko

/**
 * Where CoinGecko data comes from. Release builds point [baseUrl] at the Peek Worker, which adds
 * the key; [keyHeader] and [apiKey] are set only in debug builds that call CoinGecko directly.
 */
data class CoinGeckoConfig(
    val baseUrl: String,
    val keyHeader: String = "",
    val apiKey: String = "",
) {
    val isConfigured: Boolean get() = baseUrl.isNotBlank()

    /** Never print a key, even in logs or crash reports. */
    override fun toString(): String {
        val key = if (apiKey.isBlank()) "none" else "set"
        return "CoinGeckoConfig(baseUrl=$baseUrl, keyHeader=$keyHeader, apiKey=$key)"
    }

    companion object {
        const val DEMO_KEY_HEADER = "x-cg-demo-api-key"
        const val PRO_KEY_HEADER = "x-cg-pro-api-key"
    }
}
