package io.github.lcbasu.peek.core

/** A validated Solana public key: base58, 32 to 44 characters, decoding to exactly 32 bytes. */
@JvmInline
value class SolanaAddress private constructor(
    val value: String,
) {
    /** The mocks' short form: first four and last four characters, "7xKp…pump". */
    val short: String get() = value.take(SHORT_SIDE) + "…" + value.takeLast(SHORT_SIDE)

    override fun toString(): String = value

    companion object {
        const val MIN_LENGTH = 32
        const val MAX_LENGTH = 44
        const val PUBLIC_KEY_BYTES = 32
        private const val SHORT_SIDE = 4

        fun validate(raw: String): AddressValidation {
            val text = raw.trim()
            val badChar = text.firstOrNull { !Base58.isBase58Char(it) }
            return when {
                text.isEmpty() -> AddressValidation.Empty
                badChar != null -> AddressValidation.NotBase58(badChar)
                text.length !in MIN_LENGTH..MAX_LENGTH -> AddressValidation.WrongLength(text.length)
                Base58.decode(text)?.size != PUBLIC_KEY_BYTES -> AddressValidation.NotAPublicKey
                else -> AddressValidation.Valid(SolanaAddress(text))
            }
        }

        fun parseOrNull(raw: String): SolanaAddress? = (validate(raw) as? AddressValidation.Valid)?.address

        fun fromBytes(bytes: ByteArray): SolanaAddress {
            require(bytes.size == PUBLIC_KEY_BYTES) {
                "A Solana public key is $PUBLIC_KEY_BYTES bytes, got ${bytes.size}"
            }
            return SolanaAddress(Base58.encode(bytes))
        }
    }
}

/** Why a string is or is not a Solana address; each case maps to its own message. */
sealed interface AddressValidation {
    data class Valid(
        val address: SolanaAddress,
    ) : AddressValidation

    data object Empty : AddressValidation

    data class NotBase58(
        val character: Char,
    ) : AddressValidation

    data class WrongLength(
        val length: Int,
    ) : AddressValidation

    /** Right alphabet and length, but not 32 bytes once decoded. */
    data object NotAPublicKey : AddressValidation
}
