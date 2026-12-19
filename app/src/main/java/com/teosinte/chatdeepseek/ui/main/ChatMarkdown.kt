package com.teosinte.chatdeepseek.ui.main

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.util.TypedValue
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.teosinte.chatdeepseek.R
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.SpanFactory
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tables.TableTheme
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.html.span.SubScriptSpan
import io.noties.markwon.html.span.SuperScriptSpan
import io.noties.markwon.inlineparser.BackslashInlineProcessor
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin
import io.noties.markwon.simple.ext.SimpleExtPlugin
import com.teosinte.chatdeepseek.ui.markdown.AutoLinkPlugin
import com.teosinte.chatdeepseek.ui.markdown.ChatHtmlEmptyTagReplacement
import com.teosinte.chatdeepseek.ui.markdown.DollarMathInlineProcessor
import com.teosinte.chatdeepseek.ui.markdown.FootnotePlugin
import com.teosinte.chatdeepseek.ui.markdown.HtmlCodeTagHandler
import com.teosinte.chatdeepseek.ui.markdown.HtmlImagePlaceholderHandler
import com.teosinte.chatdeepseek.ui.markdown.HtmlMarkTagHandler
import com.teosinte.chatdeepseek.ui.markdown.MarkdownHtmlCompatPlugin
import com.teosinte.chatdeepseek.ui.markdown.MarkdownImagePlaceholderPlugin
import com.teosinte.chatdeepseek.ui.markdown.MarkdownMathPlugin
import com.teosinte.chatdeepseek.ui.markdown.MarkdownStablePrefix
import com.teosinte.chatdeepseek.ui.markdown.MathBackslashInlineProcessor
import ru.noties.jlatexmath.JLatexMathAndroid
import java.io.Closeable

/**
 * AI 消息的 Markdown / LaTeX 渲染入口。用户消息仍由 Adapter 直接设置纯文本。
 *
 * 渲染库仍为 XML View + RecyclerView 服务：Markwon 生成 Spanned，TextView 绘制；
 * 未引入 Compose，也没有 WebView。
 */
class ChatMarkdownRenderer(context: Context) : Closeable {

    private val markwon: Markwon
    private val mathPlugin: MarkdownMathPlugin
    private val renderLock = Any()

    private var prefixCache: PrefixCache? = null
    private var previousStreamingMessageId: Long? = null
    private var previousStreamingText: String = ""
    private var closed = false

    init {
        val density = context.resources.displayMetrics.density

        fun dp(value: Int): Int = (value * density + 0.5f).toInt()
        fun sp(value: Float): Float = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            value,
            context.resources.displayMetrics,
        )
        fun color(id: Int): Int = ContextCompat.getColor(context, id)

        val assistantText = color(R.color.chat_assistant_text)
        val linkColor = color(R.color.chat_accent)
        val quoteBar = color(R.color.chat_markdown_quote_bar)
        val listColor = color(R.color.chat_text_secondary)
        val inlineCodeBackground = color(R.color.chat_surface_variant)
        val codeBackground = color(R.color.chat_markdown_code_background)
        val ruleColor = color(R.color.chat_markdown_rule)
        val tableBorder = color(R.color.chat_markdown_table_border)
        val tableHeader = color(R.color.chat_markdown_table_header)
        val tableRow = color(R.color.chat_markdown_table_row)
        val placeholderBackground = color(R.color.chat_surface_variant)
        val placeholderText = color(R.color.chat_text_secondary)
        val errorColor = color(R.color.chat_error)
        val markBackground = color(R.color.chat_brand_container)
        val checkMarkColor = color(R.color.chat_surface)

        mathPlugin = MarkdownMathPlugin(
            context = context,
            inlineTextSizePx = sp(17f),
            blockTextSizePx = sp(19f),
            textColor = assistantText,
            formulaBlockBackgroundColor = codeBackground,
            placeholderBackgroundColor = placeholderBackground,
            placeholderTextColor = placeholderText,
            errorTextColor = errorColor,
        )
        // 虽然 AAR 自带初始化 ContentProvider，这里显式初始化以便测试进程或禁用 provider 时也能渲染。
        JLatexMathAndroid.init(context)

        val inlineParserPlugin = MarkwonInlineParserPlugin.create { builder ->
            // 默认 BackslashInlineProcessor 会先消费 `\(`/`\[` 的转义，需要换成能识别数学分隔符的版本。
            builder.excludeInlineProcessor(BackslashInlineProcessor::class.java)
            builder.addInlineProcessor(MathBackslashInlineProcessor())
            builder.addInlineProcessor(DollarMathInlineProcessor { mathPlugin.isStreaming })
        }

        val tableTheme = TableTheme.emptyBuilder()
            .tableCellPadding(dp(7))
            .tableBorderColor(tableBorder)
            .tableBorderWidth(dp(1))
            .tableHeaderRowBackgroundColor(tableHeader)
            .tableOddRowBackgroundColor(tableRow)
            .tableEvenRowBackgroundColor(0)
            .build()

        val htmlPlugin = HtmlPlugin.create { plugin ->
            plugin.allowNonClosedTags(true)
            plugin.emptyTagReplacement(ChatHtmlEmptyTagReplacement(context))
            plugin.addHandler(HtmlImagePlaceholderHandler())
            plugin.addHandler(HtmlCodeTagHandler(block = false))
            plugin.addHandler(HtmlCodeTagHandler(block = true))
            plugin.addHandler(HtmlMarkTagHandler(markBackground))
        }

        val simpleExt = SimpleExtPlugin.create { plugin ->
            plugin.addExtension(
                1,
                '^',
                SpanFactory { _, _ -> SuperScriptSpan() },
            )
            plugin.addExtension(
                1,
                '~',
                SpanFactory { _, _ -> SubScriptSpan() },
            )
        }

        val stylePlugin = object : AbstractMarkwonPlugin() {
            override fun configureTheme(builder: MarkwonTheme.Builder) {
                builder
                    .linkColor(linkColor)
                    .isLinkUnderlined(true)
                    .blockMargin(dp(20))
                    .blockQuoteWidth(dp(3))
                    .blockQuoteColor(quoteBar)
                    .listItemColor(listColor)
                    .bulletListItemStrokeWidth(dp(2))
                    .codeTextColor(assistantText)
                    .codeBlockTextColor(assistantText)
                    .codeBackgroundColor(inlineCodeBackground)
                    .codeBlockBackgroundColor(codeBackground)
                    .codeBlockMargin(dp(14))
                    .codeTypeface(Typeface.MONOSPACE)
                    .codeBlockTypeface(Typeface.MONOSPACE)
                    .codeTextSize(sp(14f).toInt())
                    .codeBlockTextSize(sp(14f).toInt())
                    // H4/H5/H6 默认会小于正文，这里让六级标题都大于等于正文并保持明显递减。
                    .headingTextSizeMultipliers(floatArrayOf(1.9f, 1.68f, 1.46f, 1.28f, 1.14f, 1.02f))
                    .headingBreakHeight(dp(1))
                    .headingBreakColor(ruleColor)
                    .thematicBreakColor(ruleColor)
                    .thematicBreakHeight(dp(1))
            }
        }

        markwon = Markwon.builder(context)
            // 流式中间态（例如只有 "-" 或未闭合的 "**"）可能渲染为空。保持为空，
            // 不要用原始 Markdown 回填；否则前缀/尾部独立渲染时会产生与整段渲染不同的文本。
            .fallbackToRawInputWhenEmpty(false)
            .usePlugin(FootnotePlugin(context))
            .usePlugin(MarkdownHtmlCompatPlugin())
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(simpleExt)
            .usePlugin(AutoLinkPlugin())
            .usePlugin(htmlPlugin)
            .usePlugin(TablePlugin.create(tableTheme))
            .usePlugin(TaskListPlugin.create(linkColor, listColor, checkMarkColor))
            .usePlugin(MarkdownImagePlaceholderPlugin(context))
            .usePlugin(inlineParserPlugin)
            .usePlugin(mathPlugin)
            .usePlugin(stylePlugin)
            .build()
    }

    /**
     * @param messageId 用于隔离不同 AI 消息的流式前缀缓存
     * @param streaming 为 true 时按顶层块复用已完成前缀；false 时做一次完整终稿渲染并清空缓存
     */
    fun render(messageId: Long, markdown: String, streaming: Boolean): Spanned =
        synchronized(renderLock) {
            check(!closed) { "ChatMarkdownRenderer is closed" }
            mathPlugin.isStreaming = streaming

            if (!streaming) {
                resetStreamingState()
                return markwon.toMarkdown(markdown)
            }

            val appendOnly = previousStreamingMessageId == messageId && markdown.startsWith(previousStreamingText)
            if (!appendOnly) prefixCache = null
            previousStreamingMessageId = messageId
            previousStreamingText = markdown

            if (!canIncrementallyRender(markdown)) {
                prefixCache = null
                return markwon.toMarkdown(markdown)
            }

            val boundary = MarkdownStablePrefix.findLastBlockStart(markdown)
            var cache = prefixCache
            if (cache != null &&
                (cache.messageId != messageId || cache.raw.length > boundary || !markdown.startsWith(cache.raw))
            ) {
                cache = null
            }

            if (cache == null) {
                if (boundary > 0) {
                    val raw = markdown.substring(0, boundary)
                    cache = PrefixCache(
                        messageId = messageId,
                        raw = raw,
                        spanned = markwon.toMarkdown(stripLeadingBlankLines(raw)),
                    )
                }
            } else if (boundary > cache.raw.length) {
                val newRaw = markdown.substring(0, boundary)
                val segment = markwon.toMarkdown(
                    stripLeadingBlankLines(markdown.substring(cache.raw.length, boundary)),
                )
                cache = PrefixCache(messageId, newRaw, joinBlocks(cache.spanned, segment))
            }
            prefixCache = cache

            val tailRaw = markdown.substring(boundary)
            val tail = if (tailRaw.isBlank()) {
                null
            } else {
                markwon.toMarkdown(stripLeadingBlankLines(tailRaw))
            }

            when {
                cache == null -> markwon.toMarkdown(markdown)
                tail == null -> cache.spanned
                else -> joinBlocks(cache.spanned, tail)
            }
        }

    /** 应用已渲染 Spanned，同时执行各 Markwon 插件的 before/afterSetText（表格异步修正、公式加载等）。 */
    fun setParsedMarkdown(textView: TextView, rendered: Spanned) {
        markwon.setParsedMarkdown(textView, rendered)
    }

    override fun close() {
        synchronized(renderLock) {
            if (closed) return
            closed = true
            resetStreamingState()
            mathPlugin.close()
        }
    }

    private fun resetStreamingState() {
        prefixCache = null
        previousStreamingMessageId = null
        previousStreamingText = ""
    }

    private data class PrefixCache(
        val messageId: Long,
        val raw: String,
        val spanned: Spanned,
    )

    private fun canIncrementallyRender(markdown: String): Boolean {
        // 链接/脚注定义可能被后面的块引用，脚注编号依赖整篇文档；details 处理跨块。
        if (markdown.contains("]:")) return false
        if (markdown.contains("[^")) return false
        if (markdown.contains("<details", ignoreCase = true) ||
            markdown.contains("<summary", ignoreCase = true)
        ) {
            return false
        }
        return true
    }

    private fun stripLeadingBlankLines(raw: String): String {
        var position = 0
        while (position < raw.length) {
            val newline = raw.indexOf('\n', position)
            val end = if (newline < 0) raw.length else newline
            if (raw.substring(position, end).isNotBlank()) return raw.substring(position)
            if (newline < 0) return ""
            position = newline + 1
        }
        return ""
    }

    /**
     * 独立渲染的顶层块拼接时，用一个空行归一化块间距。Markwon 不会在文档末尾输出块间空行，
     * 因此先去掉前缀末尾换行，再补 `\n\n`，避免出现多余空白或块粘连。
     */
    private fun joinBlocks(prefix: Spanned, suffix: Spanned): Spanned {
        if (prefix.isEmpty()) return suffix
        if (suffix.isEmpty()) return prefix
        val builder = SpannableStringBuilder(prefix)
        var end = builder.length
        while (end > 0 && (builder[end - 1] == '\n' || builder[end - 1] == '\r')) end--
        if (end < builder.length) builder.delete(end, builder.length)
        if (builder.isNotEmpty()) builder.append("\n\n")
        builder.append(suffix)
        return builder
    }
}

object ChatMarkdown {
    fun create(context: Context): ChatMarkdownRenderer = ChatMarkdownRenderer(context)
}
