package io.github.lcbasu.peek.testing

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/** Answers JSON-RPC calls from fixtures, by method and (optionally) a substring of the request. */
class FakeRpc : Interceptor {
    private data class Route(
        val method: String,
        val contains: String?,
        val fixture: String,
        val status: Int,
    )

    private val routes = mutableListOf<Route>()
    val calls = mutableListOf<String>()

    fun on(
        method: String,
        fixture: String,
        whenBodyContains: String? = null,
        status: Int = 200,
    ) {
        routes += Route(method, whenBodyContains, fixture, status)
    }

    fun client(): OkHttpClient = OkHttpClient.Builder().addInterceptor(this).build()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
        val method = METHOD.find(body)?.groupValues?.get(1).orEmpty()
        calls += method
        val route = routes.lastOrNull { it.method == method && (it.contains == null || body.contains(it.contains)) }
        val text = route?.let { Fixtures.read("rpc/${it.fixture}") } ?: """{"error":"no route for $method"}"""
        return Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(route?.status ?: NOT_FOUND)
            .message("fake")
            .body(text.toResponseBody(JSON))
            .build()
    }

    private companion object {
        val METHOD = Regex(""""method":"([^"]+)"""")
        val JSON = "application/json".toMediaType()
        const val NOT_FOUND = 404
    }
}
