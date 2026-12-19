package com.teosinte.chatdeepseek.data.api

/** 余额接口的原始金额字符串，展示时保留服务端给的精度，不在浮点数中转换。 */
data class BalanceInfo(
    val currency: String,
    val totalBalance: String,
    val grantedBalance: String,
    val toppedUpBalance: String,
)

data class AccountBalance(
    val isAvailable: Boolean,
    val balanceInfos: List<BalanceInfo>,
)

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class Failure(val failure: ApiFailure) : ApiResult<Nothing>
}

sealed interface ApiFailure {
    data object Network : ApiFailure
    data object InvalidResponse : ApiFailure
    data class Http(val statusCode: Int, val serverMessage: String? = null) : ApiFailure
}
