package com.teosinte.chatdeepseek.data.api

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException

/**
 * DeepSeek 官方接口的最小客户端。当前只提供已确认的余额接口；
 * 保留尚未配置的 Base URL 时也不会在日志中打印 Authorization。
 */
class DeepSeekApi(
    private val client: OkHttpClient = defaultClient(),
    private val baseUrl: HttpUrl = DEFAULT_BASE_URL,
) {
    suspend fun fetchBalance(apiKey: String): ApiResult<AccountBalance> {
        val request = Request.Builder()
            .url(baseUrl.resolve("user/balance")!!)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .get()
            .build()

        return when (val result = execute(request)) {
            is ApiResult.Success -> try {
                ApiResult.Success(DeepSeekJson.parseBalance(result.value))
            } catch (_: JSONException) {
                ApiResult.Failure(ApiFailure.InvalidResponse)
            }

            is ApiResult.Failure -> result
        }
    }

    private suspend fun execute(request: Request): ApiResult<String> =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resume(ApiResult.Failure(ApiFailure.Network))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use { bodyResponse ->
                            val body = bodyResponse.body?.string().orEmpty()
                            if (bodyResponse.isSuccessful) {
                                ApiResult.Success(body)
                            } else {
                                ApiResult.Failure(
                                    ApiFailure.Http(
                                        statusCode = bodyResponse.code,
                                        serverMessage = DeepSeekJson.parseErrorMessage(body),
                                    ),
                                )
                            }
                        }
                    } catch (_: IOException) {
                        ApiResult.Failure(ApiFailure.Network)
                    }

                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }
            })
        }

    companion object {
        val DEFAULT_BASE_URL: HttpUrl = "https://api.deepseek.com/".toHttpUrl()

        /**
         * 不启用跨域重定向，避免认证头跟随跳转；也不安装任何会输出请求头的日志拦截器。
         */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .build()
    }
}
