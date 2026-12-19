package com.teosinte.chatdeepseek.data.api

import org.json.JSONException
import org.json.JSONObject

/**
 * DeepSeek 响应解析。字段名来自官方文档的 `GET /user/balance` 响应结构；
 * 金额保持字符串形式，避免货币金额经过 Double 后丢失精度。
 */
object DeepSeekJson {

    @Throws(JSONException::class)
    fun parseBalance(raw: String): AccountBalance {
        val root = JSONObject(raw)
        val infosJson = root.getJSONArray("balance_infos")
        val infos = buildList {
            for (index in 0 until infosJson.length()) {
                val item = infosJson.getJSONObject(index)
                add(
                    BalanceInfo(
                        currency = item.getString("currency"),
                        totalBalance = item.getString("total_balance"),
                        grantedBalance = item.optString("granted_balance", "0"),
                        toppedUpBalance = item.optString("topped_up_balance", "0"),
                    ),
                )
            }
        }
        return AccountBalance(
            isAvailable = root.getBoolean("is_available"),
            balanceInfos = infos,
        )
    }

    /** 官方的错误体为 `{"error":{"message": ...}}`；无法解析时返回 null，由调用方按状态码分类。 */
    fun parseErrorMessage(raw: String): String? {
        return try {
            JSONObject(raw)
                .optJSONObject("error")
                ?.optString("message")
                ?.takeIf { it.isNotBlank() }
        } catch (_: JSONException) {
            null
        }
    }
}
