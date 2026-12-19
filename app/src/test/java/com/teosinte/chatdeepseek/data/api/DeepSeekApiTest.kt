package com.teosinte.chatdeepseek.data.api

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DeepSeekApiTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun api(): DeepSeekApi = DeepSeekApi(
        client = DeepSeekApi.defaultClient(),
        baseUrl = server.url("/"),
    )

    @Test
    fun fetchBalance_usesGetUserBalanceWithBearerKeyAndParsesSuccess() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """{"is_available":true,"balance_infos":[{"currency":"CNY","total_balance":"12.34","granted_balance":"0.00","topped_up_balance":"12.34"}]}""",
                ),
        )

        val result = api().fetchBalance("sk-unit-test")

        assertTrue(result is ApiResult.Success)
        val balance = (result as ApiResult.Success).value
        assertEquals("12.34", balance.balanceInfos.single().totalBalance)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/user/balance", request.path)
        assertEquals("Bearer sk-unit-test", request.getHeader("Authorization"))
        assertEquals("application/json", request.getHeader("Accept"))
    }

    @Test
    fun fetchBalance_mapsUnauthorizedResponseToHttpFailureWithoutThrowing() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"error":{"message":"Authentication Fails","type":"authentication_error"}}"""),
        )

        val result = api().fetchBalance("sk-invalid")

        val failure = (result as ApiResult.Failure).failure as ApiFailure.Http
        assertEquals(401, failure.statusCode)
        assertEquals("Authentication Fails", failure.serverMessage)
    }

    @Test
    fun fetchBalance_mapsMalformedSuccessfulBodyToInvalidResponse() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"unexpected":true}"""),
        )

        val result = api().fetchBalance("sk-unit-test")

        assertEquals(ApiFailure.InvalidResponse, (result as ApiResult.Failure).failure)
    }

    @Test
    fun fetchBalance_doesNotFollowRedirectWithAuthorization() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", "https://example.com/redirected"),
        )

        val result = api().fetchBalance("sk-unit-test")

        val failure = (result as ApiResult.Failure).failure as ApiFailure.Http
        assertEquals(302, failure.statusCode)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun streamChat_postsSseRequestAndEmitsIncrementalDeltasInOrder() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    """
                    : keep-alive

                    data: {"choices":[{"delta":{"role":"assistant","reasoning_content":"先"}}]}

                    data: {"choices":[{"delta":{"content":"你"}}]}

                    data: {"choices":[{"delta":{"content":"好"}}]}

                    data: [DONE]

                    """.trimIndent(),
                ),
        )

        val frames = api().streamChat("sk-stream-test", """{"stream":true}""").toList()

        assertEquals(
            listOf(
                ChatStreamFrame.Delta(reasoningContent = "先"),
                ChatStreamFrame.Delta(content = "你"),
                ChatStreamFrame.Delta(content = "好"),
            ),
            frames,
        )
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/chat/completions", request.path)
        assertEquals("Bearer sk-stream-test", request.getHeader("Authorization"))
        assertEquals("text/event-stream", request.getHeader("Accept"))
        assertTrue(request.getHeader("Content-Type").orEmpty().startsWith("application/json"))
        assertEquals("""{"stream":true}""", request.body.readUtf8())
    }

    @Test
    fun streamChat_mapsSseErrorChunkAfterHttp200ToStreamError() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(
                    """
                    data: {"error":{"message":"The model failed to finish."},"usage":{"total_tokens":1}}

                    """.trimIndent(),
                ),
        )

        val thrown = runCatching {
            api().streamChat("sk-stream-test", "{}").toList()
        }.exceptionOrNull() as ChatApiException

        assertEquals(ApiFailure.StreamError("The model failed to finish."), thrown.failure)
    }

    @Test
    fun streamChat_mapsUnfinishedStreamToInvalidResponse() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody("""data: {"choices":[{"delta":{"content":"半截"}}]}"""),
        )

        val thrown = runCatching {
            api().streamChat("sk-stream-test", "{}").toList()
        }.exceptionOrNull() as ChatApiException

        assertEquals(ApiFailure.InvalidResponse, thrown.failure)
    }

    @Test
    fun streamChat_mapsHttpErrorBodyToHttpFailure() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(402)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"error":{"message":"Insufficient Balance"}}"""),
        )

        val thrown = runCatching {
            api().streamChat("sk-stream-test", "{}").toList()
        }.exceptionOrNull() as ChatApiException

        val failure = thrown.failure as ApiFailure.Http
        assertEquals(402, failure.statusCode)
        assertEquals("Insufficient Balance", failure.serverMessage)
    }

    @Test
    fun streamChat_doesNotRequestRedirectsOrSendAuthorizationToAnotherHost() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", "https://example.com/redirected"),
        )

        val exception = runCatching {
            api().streamChat("sk-stream-test", "{}").toList()
        }.exceptionOrNull()
        val failure = (exception as ChatApiException).failure as ApiFailure.Http

        assertEquals(302, failure.statusCode)
        assertFalse(server.takeRequest().path!!.startsWith("https://"))
        assertEquals(1, server.requestCount)
    }
}
