package com.teosinte.chatdeepseek.data.api

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekJsonTest {

    @Test
    fun parseBalance_readsOfficialResponseShapeWithoutConvertingAmountsToFloat() {
        val balance = DeepSeekJson.parseBalance(
            """
            {
              "is_available": true,
              "balance_infos": [
                {
                  "currency": "CNY",
                  "total_balance": "110.00",
                  "granted_balance": "10.00",
                  "topped_up_balance": "100.00"
                },
                {
                  "currency": "USD",
                  "total_balance": "5.25",
                  "granted_balance": "0.00",
                  "topped_up_balance": "5.25"
                }
              ]
            }
            """.trimIndent(),
        )

        assertTrue(balance.isAvailable)
        assertEquals(2, balance.balanceInfos.size)
        assertEquals(
            BalanceInfo(
                currency = "CNY",
                totalBalance = "110.00",
                grantedBalance = "10.00",
                toppedUpBalance = "100.00",
            ),
            balance.balanceInfos[0],
        )
        assertEquals("5.25", balance.balanceInfos[1].totalBalance)
    }

    @Test
    fun parseBalance_keepsUnavailableAccountAndEmptyBallanceList() {
        val balance = DeepSeekJson.parseBalance(
            """{"is_available":false,"balance_infos":[]}""",
        )

        assertFalse(balance.isAvailable)
        assertTrue(balance.balanceInfos.isEmpty())
    }

    @Test
    fun parseBalance_optionalGrantAmountsDefaultToZero() {
        val balance = DeepSeekJson.parseBalance(
            """{"is_available":true,"balance_infos":[{"currency":"CNY","total_balance":"1.00"}]}""",
        )

        assertEquals("0", balance.balanceInfos.single().grantedBalance)
        assertEquals("0", balance.balanceInfos.single().toppedUpBalance)
    }

    @Test(expected = JSONException::class)
    fun parseBalance_rejectsResponseWithoutRequiredBalanceArray() {
        DeepSeekJson.parseBalance("""{"is_available":true}""")
    }

    @Test
    fun parseErrorMessage_readsNestedMessageAndToleratesNonJson() {
        assertEquals(
            "Authentication Fails",
            DeepSeekJson.parseErrorMessage(
                """{"error":{"message":"Authentication Fails","type":"authentication_error"}}""",
            ),
        )
        assertNull(DeepSeekJson.parseErrorMessage("not-json"))
        assertNull(DeepSeekJson.parseErrorMessage("""{"error":{"message":""}}"""))
    }
}
