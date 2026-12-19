package com.teosinte.chatdeepseek.data.api

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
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
}
