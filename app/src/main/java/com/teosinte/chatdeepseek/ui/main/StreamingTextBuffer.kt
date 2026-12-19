package com.teosinte.chatdeepseek.ui.main

/**
 * 流式正文的节流缓冲：累计每个增量，但只在距离上次快照超过最小间隔时返回新的完整文本。
 * 结束/失败时由调用方直接取 [snapshot]，因此最后一段内容不会丢失。
 */
class StreamingTextBuffer(
    private val minIntervalNanos: Long = DEFAULT_MIN_INTERVAL_NANOS,
    private val nanoClock: () -> Long = System::nanoTime,
) {
    private val text = StringBuilder()
    private var lastEmittedNanos: Long? = null

    /** 追加增量，返回本次应提交给界面的完整文本；尚在节流窗口内则返回 null。 */
    fun append(delta: String): String? {
        if (delta.isEmpty()) return null
        text.append(delta)
        val now = nanoClock()
        val previous = lastEmittedNanos
        if (previous == null || now - previous >= minIntervalNanos) {
            lastEmittedNanos = now
            return text.toString()
        }
        return null
    }

    fun snapshot(): String = text.toString()

    companion object {
        /** 约 12.5 次/秒：足够表现逐段输出，同时避免每个 token 都重建一次 Markdown Span。 */
        const val DEFAULT_MIN_INTERVAL_MILLIS = 80L
        const val DEFAULT_MIN_INTERVAL_NANOS = DEFAULT_MIN_INTERVAL_MILLIS * 1_000_000L
    }
}
