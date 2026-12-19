package com.teosinte.chatdeepseek.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamingTextBufferTest {

    private var nowNanos = 0L
    private val buffer = StreamingTextBuffer(
        minIntervalNanos = 80_000_000L,
        nanoClock = { nowNanos },
    )

    @Test
    fun firstDelta_isEmittedImmediately() {
        assertEquals("## 雪", buffer.append("## 雪"))
    }

    @Test
    fun deltasInsideWindow_areAccumulatedButNotEmitted() {
        assertEquals("你", buffer.append("你"))

        nowNanos = 10_000_000L
        assertNull(buffer.append("好"))
        nowNanos = 79_000_000L
        assertNull(buffer.append("！"))

        assertEquals("你好！", buffer.snapshot())
    }

    @Test
    fun afterWindow_nextEmissionContainsEveryAccumulatedDelta() {
        buffer.append("A")
        nowNanos = 10_000_000L
        assertNull(buffer.append("B"))
        nowNanos = 40_000_000L
        assertNull(buffer.append("C"))
        nowNanos = 80_000_000L

        assertEquals("ABCD", buffer.append("D"))
    }

    @Test
    fun emptyDelta_isIgnoredAndFinalSnapshotAlwaysContainsLastText() {
        assertNull(buffer.append(""))
        assertEquals("", buffer.snapshot())

        assertEquals("第一段", buffer.append("第一段"))
        nowNanos = 1_000_000L
        assertNull(buffer.append("第二段"))
        assertEquals("第一段第二段", buffer.snapshot())
    }
}
