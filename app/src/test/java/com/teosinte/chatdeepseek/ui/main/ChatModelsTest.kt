package com.teosinte.chatdeepseek.ui.main

import com.teosinte.chatdeepseek.data.api.ApiFailure
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatModelsTest {

    @Test
    fun networkAndStreamFailures_haveDistinctUserFacingCategories() {
        assertEquals(ChatFailure.NETWORK, ApiFailure.Network.toChatFailure())
        assertEquals(ChatFailure.INVALID_RESPONSE, ApiFailure.InvalidResponse.toChatFailure())
        assertEquals(ChatFailure.INTERRUPTED, ApiFailure.StreamError("failed").toChatFailure())
    }

    @Test
    fun httpFailures_mapToSpecificChatErrors() {
        assertEquals(ChatFailure.UNAUTHORIZED, ApiFailure.Http(401).toChatFailure())
        assertEquals(ChatFailure.INSUFFICIENT_BALANCE, ApiFailure.Http(402).toChatFailure())
        assertEquals(ChatFailure.FORBIDDEN, ApiFailure.Http(403).toChatFailure())
        assertEquals(ChatFailure.NETWORK, ApiFailure.Http(408).toChatFailure())
        assertEquals(ChatFailure.RATE_LIMITED, ApiFailure.Http(429).toChatFailure())
        assertEquals(ChatFailure.SERVER_UNAVAILABLE, ApiFailure.Http(500).toChatFailure())
        assertEquals(ChatFailure.SERVER_UNAVAILABLE, ApiFailure.Http(503).toChatFailure())
        assertEquals(ChatFailure.REQUEST_REJECTED, ApiFailure.Http(400).toChatFailure())
        assertEquals(ChatFailure.REQUEST_REJECTED, ApiFailure.Http(422).toChatFailure())
        assertEquals(ChatFailure.UNKNOWN, ApiFailure.Http(418).toChatFailure())
    }
}
