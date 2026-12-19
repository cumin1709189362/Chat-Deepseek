package com.teosinte.chatdeepseek.data.api

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONException

/**
 * DeepSeek 官方接口客户端：余额查询与 Chat Completions SSE 流式对话。
 * 不安装会输出请求头的日志拦截器。
 */
class DeepSeekApi(
    private val client: OkHttpClient = defaultClient(),
    private val baseUrl: HttpUrl = DEFAULT_BASE_URL,
) {
    /** 流式回答可能长时间没有新字节（思考/搜索），因此移除读超时与整次调用超时。 */
    private val streamingClient: OkHttpClient = client.newBuilder()
        .readTimeout(0, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .build()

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

    /**
     * 调用 `POST /chat/completions`，按 SSE 逐帧返回文本增量与思考增量。
     * 异常关闭或取消会取消底层 OkHttp Call；缺少 `[DONE]` 或流内 `error` 会抛出
     * [ChatApiException]，由 ViewModel 转换为可见错误。
     */
    fun streamChat(apiKey: String, requestJson: String): Flow<ChatStreamFrame> = flow {
        val request = Request.Builder()
            .url(baseUrl.resolve("chat/completions")!!)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "text/event-stream")
            .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val call = streamingClient.newCall(request)
        val cancellationHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val rawError = response.body?.string().orEmpty()
                    throw ChatApiException(
                        ApiFailure.Http(
                            statusCode = response.code,
                            serverMessage = DeepSeekJson.parseErrorMessage(rawError),
                        ),
                    )
                }
                val source = response.body?.source()
                    ?: throw ChatApiException(ApiFailure.InvalidResponse)
                var receivedDone = false
                while (currentCoroutineContext().isActive) {
                    val line = source.readUtf8Line() ?: break
                    val data = ChatStreamParser.extractData(line) ?: continue
                    when (val frame = ChatStreamParser.parseData(data)) {
                        is ChatStreamFrame.Delta -> emit(frame)
                        ChatStreamFrame.Done -> {
                            receivedDone = true
                            break
                        }

                        is ChatStreamFrame.Failed -> throw ChatApiException(frame.failure)
                    }
                }
                if (!receivedDone) throw ChatApiException(ApiFailure.InvalidResponse)
            }
        } catch (error: ChatApiException) {
            throw error
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            throw ChatApiException(ApiFailure.Network)
        } catch (_: JSONException) {
            throw ChatApiException(ApiFailure.InvalidResponse)
        } finally {
            cancellationHandle.dispose()
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        val DEFAULT_BASE_URL: HttpUrl = "https://api.deepseek.com/".toHttpUrl()
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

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

class ChatApiException(val failure: ApiFailure) : Exception()
