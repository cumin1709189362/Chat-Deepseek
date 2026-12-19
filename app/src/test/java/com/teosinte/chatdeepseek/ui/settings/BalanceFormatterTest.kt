package com.teosinte.chatdeepseek.ui.settings

import com.teosinte.chatdeepseek.data.api.AccountBalance
import com.teosinte.chatdeepseek.data.api.BalanceInfo
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class BalanceFormatterTest {

    @Test
    fun displayText_formatsKnownCurrenciesAndKeepsServerPrecision() {
        val balance = AccountBalance(
            isAvailable = true,
            balanceInfos = listOf(
                BalanceInfo("CNY", "110.00", "10.00", "100.00"),
                BalanceInfo("USD", "0.125", "0.00", "0.125"),
                BalanceInfo("EUR", "3.50", "0.00", "3.50"),
            ),
        )

        assertEquals("¥110.00  ·  $0.125  ·  EUR 3.50", BalanceFormatter.displayText(balance))
    }

    @Test
    fun displayText_returnsEmptyForNoBalanceInfo() {
        assertEquals("", BalanceFormatter.displayText(AccountBalance(true, emptyList())))
    }

    @Test
    fun formatUpdatedAt_usesSecondsTodayAndDateOnEarlierDays() {
        val zone = ZoneOffset.UTC
        val now = ZonedDateTime.of(2026, 12, 19, 12, 0, 0, 0, zone)
        val earlierToday = ZonedDateTime.of(2026, 12, 19, 11, 59, 58, 0, zone)
        val yesterday = ZonedDateTime.of(2026, 12, 18, 23, 5, 0, 0, zone)

        assertEquals(
            "11:59:58",
            BalanceFormatter.formatUpdatedAt(earlierToday.toInstant().toEpochMilli(), now.toInstant().toEpochMilli(), zone),
        )
        assertEquals(
            "12-18 23:05",
            BalanceFormatter.formatUpdatedAt(yesterday.toInstant().toEpochMilli(), now.toInstant().toEpochMilli(), zone),
        )
    }
}
