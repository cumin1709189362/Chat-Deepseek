package com.teosinte.chatdeepseek.ui.markdown

import android.text.SpannableStringBuilder
import android.text.style.URLSpan
import android.text.util.Linkify
import androidx.core.text.util.LinkifyCompat
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonPlugin
import io.noties.markwon.MarkwonVisitor
import io.noties.markwon.RenderProps
import io.noties.markwon.SpanFactory
import io.noties.markwon.SpannableBuilder
import io.noties.markwon.core.CorePlugin
import io.noties.markwon.core.CoreProps
import org.commonmark.node.Link

/**
 * Markwon 官方 linkify 插件直接采用 Android Linkify 的 URLSpan 范围，不裁剪中文句末标点：
 * `裸邮箱 user@example.org。` 会被链接成 `mailto:user@example.org。`。
 *
 * 这里复用同一个 AndroidX LinkifyCompat 识别器，但在写入 Markwon LinkSpan 前裁剪句末标点：
 * - 中英文句号、逗号、分号、问号、叹号、顿号、省略号与中文右括号；
 * - 仅当括号不配对时才去掉末尾的 ) / ] / }（保留 Wikipedia 等合法 URL）。
 *
 * 只处理 Markwon 的 Text 节点，因此围栏代码、行内代码中的 URL 不会被自动链接。
 */
internal class AutoLinkPlugin : AbstractMarkwonPlugin() {

    override fun configure(registry: MarkwonPlugin.Registry) {
        registry.require(CorePlugin::class.java, object : MarkwonPlugin.Action<CorePlugin> {
            override fun apply(corePlugin: CorePlugin) {
                corePlugin.addOnTextAddedListener(object : CorePlugin.OnTextAddedListener {
                    override fun onTextAdded(visitor: MarkwonVisitor, text: String, start: Int) {
                        val spanFactory: SpanFactory =
                            visitor.configuration().spansFactory().get(Link::class.java) ?: return
                        val detected = SpannableStringBuilder(text)
                        val added = LinkifyCompat.addLinks(
                            detected,
                            Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES,
                        )
                        if (!added) return

                        val renderProps: RenderProps = visitor.renderProps()
                        val builder: SpannableBuilder = visitor.builder()
                        val spans = detected.getSpans(0, detected.length, URLSpan::class.java)
                        for (span in spans) {
                            val spanStart = detected.getSpanStart(span)
                            val spanEnd = detected.getSpanEnd(span)
                            if (spanStart < 0 || spanEnd <= spanStart) continue

                            var trimmedEnd = spanEnd
                            while (trimmedEnd > spanStart && shouldTrimTrailing(detected, spanStart, trimmedEnd)) {
                                trimmedEnd--
                            }
                            if (trimmedEnd <= spanStart) continue

                            val suffix = detected.substring(trimmedEnd, spanEnd)
                            var destination = span.url
                            if (suffix.isNotEmpty() && destination.endsWith(suffix)) {
                                destination = destination.dropLast(suffix.length)
                            }
                            destination = destination.trimEnd()
                            if (destination.isEmpty()) continue

                            CoreProps.LINK_DESTINATION.set(renderProps, destination)
                            SpannableBuilder.setSpans(
                                builder,
                                spanFactory.getSpans(visitor.configuration(), renderProps),
                                start + spanStart,
                                start + trimmedEnd,
                            )
                        }
                    }
                })
            }
        })
    }

    private fun shouldTrimTrailing(text: CharSequence, start: Int, end: Int): Boolean {
        val last = text[end - 1]
        if (last in ALWAYS_TRAILING) return true
        val opening = when (last) {
            ')' -> '('
            ']' -> '['
            '}' -> '{'
            else -> return false
        }
        var balance = 0
        for (i in start until end) {
            when (text[i]) {
                opening -> balance++
                last -> balance--
            }
        }
        return balance < 0
    }

    private companion object {
        const val ALWAYS_TRAILING = ".,;:!?。，；：！？、…）】》」』"
    }
}
