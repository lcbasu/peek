package io.github.lcbasu.peek.net

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

/** A 2xx response, read fully. */
data class HttpResponse(
    val status: Int,
    val body: String,
    val headers: Headers,
)

/**
 * Runs requests with timeouts and retries transient failures with backoff. Every non-2xx becomes
 * an [ApiException]; callers never see a raw status code.
 */
class HttpExecutor(
    private val client: OkHttpClient,
    private val retry: RetryPolicy = RetryPolicy(),
    private val random: Random = Random.Default,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun execute(request: Request): HttpResponse {
        var attempt = 1
        while (true) {
            val error =
                try {
                    val response = fetch(request)
                    ApiError.fromStatus(response.status, response.headers) ?: return response
                } catch (e: IOException) {
                    ApiError.fromIo(e)
                }
            if (!retry.shouldRetry(error, attempt)) throw ApiException(error)
            sleep(retry.delayMillis(attempt, random))
            attempt++
        }
    }

    private suspend fun fetch(request: Request): HttpResponse =
        withContext(io) {
            val call = client.newCall(request)
            val cancelHandle =
                coroutineContext[Job]?.invokeOnCompletion { cause ->
                    if (cause is CancellationException) call.cancel()
                }
            try {
                call.execute().use { HttpResponse(it.code, it.body.string(), it.headers) }
            } finally {
                cancelHandle?.dispose()
            }
        }

    companion object {
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(5)
        val READ_TIMEOUT: Duration = Duration.ofSeconds(8)

        /** Whole call, retries excluded: a sheet that hangs longer than this has failed the user. */
        val CALL_TIMEOUT: Duration = Duration.ofSeconds(12)

        fun defaultClient(): OkHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(CONNECT_TIMEOUT)
                .readTimeout(READ_TIMEOUT)
                .callTimeout(CALL_TIMEOUT)
                .retryOnConnectionFailure(true)
                .build()
    }
}
