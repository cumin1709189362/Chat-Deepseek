package com.teosinte.chatdeepseek.ui.settings

import com.teosinte.chatdeepseek.data.api.AccountBalance
import com.teosinte.chatdeepseek.data.api.BalanceInfo
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 保留接口返回的金额字符串，只负责添加对应的货币标识与分隔。 */
object BalanceFormatter {
    fun displayText(balance: AccountBalance): String {
        if (balance.balanceInfos.isEmpty()) return ""
        return balance.balanceInfos.joinToString(separator = "  ·  ") { formatAmount(it) }
    }

    fun formatAmount(info: BalanceInfo): String {
        val code = info.currency.uppercase(Locale.ROOT)
        val prefix = when (code) {
            "CNY" -> "¥"
            "USD" -> "$"
            else -> "$code "
        }
        return prefix + info.totalBalance
    }

    fun formatUpdatedAt(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val instant = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val pattern = if (instant.toLocalDate() == now.toLocalDate()) "HH:mm:ss" else "MM-dd HH:mm"
        return DateTimeFormatter.ofPattern(pattern, Locale.ROOT).format(instant)
    }
}
