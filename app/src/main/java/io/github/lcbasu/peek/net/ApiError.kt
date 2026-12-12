package io.github.lcbasu.peek.net

import okhttp3.Headers
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException

/** Every way a remote call can fail, each with its own screen or message. */
sealed interface ApiError {
    /** Worth retrying after a short backoff. */
    val isTransient: Boolean get() = false

    /** No network: DNS fails or the route is down. */
    data object Offline : ApiError

    data object Timeout : ApiError {
        override val isTransient = true
    }

    /** Reset connections and other I/O failures that a retry often clears. */
    data class Network(
        val detail: String,
    ) : ApiError {
        override val isTransient = true
    }

    /** HTTP 429. Never retried in a loop: the caller waits [retryAfterSeconds] and says so. */
    data class RateLimited(
        val retryAfterSeconds: Long,
    ) : ApiError

    data object NotFound : ApiError

    /** 401: the key (in the Worker or local.properties) is missing or wrong. */
    data object Unauthorized : ApiError

    /** 403 or CoinGecko error 10005: the endpoint is not on this plan. */
    data object PlanRestricted : ApiError

    data class BadRequest(
        val status: Int,
    ) : ApiError

    data class Server(
        val status: Int,
    ) : ApiError {
        override val isTransient = true
    }

    /** The body did not have the shape we parse. */
    data class Malformed(
        val detail: String,
    ) : ApiError

    /** The app was built without a data source (no Worker URL and no debug key). */
    data object NotConfigured : ApiError

    companion object {
        /** Used when a 429 carries no Retry-After header. */
        const val DEFAULT_RETRY_AFTER_SECONDS = 30L
        private const val MAX_RETRY_AFTER_SECONDS = 300L

        private const val HTTP_BAD_REQUEST = 400
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_REQUEST_TIMEOUT = 408
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_SERVER_ERROR = 500

        /** Maps a non-2xx response; null for success codes. */
        fun fromStatus(
            status: Int,
            headers: Headers,
        ): ApiError? =
            when {
                status < HTTP_BAD_REQUEST -> null
                status == HTTP_UNAUTHORIZED -> Unauthorized
                status == HTTP_FORBIDDEN -> PlanRestricted
                status == HTTP_NOT_FOUND -> NotFound
                status == HTTP_REQUEST_TIMEOUT -> Timeout
                status == HTTP_TOO_MANY_REQUESTS -> RateLimited(retryAfterSeconds(headers["Retry-After"]))
                status >= HTTP_SERVER_ERROR -> Server(status)
                else -> BadRequest(status)
            }

        fun fromIo(e: IOException): ApiError =
            when (e) {
                is UnknownHostException, is NoRouteToHostException, is ConnectException -> Offline
                is InterruptedIOException -> Timeout
                else -> Network(e.message ?: e.javaClass.simpleName)
            }

        /** Retry-After in delta-seconds, clamped; HTTP dates and garbage fall back to the default. */
        fun retryAfterSeconds(header: String?): Long =
            header
                ?.trim()
                ?.toLongOrNull()
                ?.coerceIn(1, MAX_RETRY_AFTER_SECONDS)
                ?: DEFAULT_RETRY_AFTER_SECONDS
    }
}

/** Carries an [ApiError] through coroutine code; caught at the repository boundary. */
class ApiException(
    val error: ApiError,
    cause: Throwable? = null,
) : Exception(error.toString(), cause) {
    private companion object {
        private const val serialVersionUID = 1L
    }
}
