package com.teosinte.chatdeepseek.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatStreamParserTest {

    @Test
    fun extractData_readsDataLinesAndIgnoresSseMetadata() {
        assertEquals("""{"choices":[]}""", ChatStreamParser.extractData("""data: {"choices":[]}"""))
        assertEquals("[DONE]", ChatStreamParser.extractData("data:[DONE]"))
        assertNull(ChatStreamParser.extractData(""))
        assertNull(ChatStreamParser.extractData(": keep-alive"))
        assertNull(ChatStreamParser.extractData("event: message"))
    }

    @Test
    fun parseData_extractsContentDelta() {
        val frame = ChatStreamParser.parseData(
            """{"choices":[{"delta":{"role":"assistant","content":"你"}}]}""",
        )

        assertEquals(ChatStreamFrame.Delta(content = "你"), frame)
    }

    @Test
    fun parseData_extractsReasoningDeltaSeparately() {
        val frame = ChatStreamParser.parseData(
            """{"choices":[{"delta":{"reasoning_content":"先分析"}}]}""",
        )

        assertEquals(ChatStreamFrame.Delta(reasoningContent = "先分析"), frame)
    }

    @Test
    fun parseData_readsBothContentAndReasoningWhenPresent() {
        val frame = ChatStreamParser.parseData(
            """{"choices":[{"delta":{"content":"答案","reasoning_content":"思路"}}]}""",
        )

        assertEquals(ChatStreamFrame.Delta(content = "答案", reasoningContent = "思路"), frame)
    }

    @Test
    fun parseData_toleratesRoleOnlyUsageOnlyAndNullContentChunks() {
        assertEquals(
            ChatStreamFrame.Delta(),
            ChatStreamParser.parseData("""{"choices":[{"delta":{"role":"assistant"}}]}"""),
        )
        assertEquals(
            ChatStreamFrame.Delta(),
            ChatStreamParser.parseData("""{"choices":[],"usage":{"total_tokens":3}}"""),
        )
        assertEquals(
            ChatStreamFrame.Delta(),
            ChatStreamParser.parseData("""{"choices":[{"delta":{"content":null}}]}"""),
        )
    }

    @Test
    fun parseData_recognizesDoneMarker() {
        assertEquals(ChatStreamFrame.Done, ChatStreamParser.parseData("[DONE]"))
        assertEquals(ChatStreamFrame.Done, ChatStreamParser.parseData("  [DONE]  "))
    }

    @Test
    fun parseData_mapsInStreamErrorToFailure() {
        val frame = ChatStreamParser.parseData(
            """{"error":{"type":"api_error","message":"The model failed."},"usage":{"total_tokens":1}}""",
        )

        assertEquals(
            ChatStreamFrame.Failed(ApiFailure.StreamError("The model failed.")),
            frame,
        )
    }
}
