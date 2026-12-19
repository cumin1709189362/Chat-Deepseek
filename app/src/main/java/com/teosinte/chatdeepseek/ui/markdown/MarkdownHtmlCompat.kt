package com.teosinte.chatdeepseek.ui.markdown

import android.content.Context
import android.text.style.BackgroundColorSpan
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.MarkwonVisitor
import io.noties.markwon.RenderProps
import io.noties.markwon.SpannableBuilder
import io.noties.markwon.core.CoreProps
import io.noties.markwon.core.spans.CodeBlockSpan
import io.noties.markwon.core.spans.CodeSpan
import io.noties.markwon.html.HtmlEmptyTagReplacement
import io.noties.markwon.html.HtmlTag
import io.noties.markwon.html.MarkwonHtmlRenderer
import io.noties.markwon.html.TagHandler
import io.noties.markwon.html.tag.SimpleTagHandler
import org.commonmark.node.Image
import org.commonmark.node.Link

/**
 * HtmlPlugin 已自带 b/strong、i/em、u/ins、s/del、sub/sup、a、blockquote、ul/ol/li 和 h1-h6。
 * 这里补上 code/kbd/pre/mark、图片占位，以及 details/summary 的非交互降级。
 */
internal class MarkdownHtmlCompatPlugin : AbstractMarkwonPlugin() {

    private val detailsOpen = Regex("""(?is)<details(?:\s[^>]*)?>""")
    private val detailsClose = Regex("""(?is)</details\s*>""")
    private val summaryOpen = Regex("""(?is)<summary(?:\s[^>]*)?>""")
    private val summaryClose = Regex("""(?is)</summary\s*>""")

    override fun processMarkdown(markdown: String): String {
        if (!markdown.contains("<details", ignoreCase = true) &&
            !markdown.contains("</details", ignoreCase = true) &&
            !markdown.contains("<summary", ignoreCase = true)
        ) {
            return markdown
        }
        // TextView 内的单条 Spanned 不能安全地实现动态显隐；折叠块以“▸ 摘要 + 展开正文”呈现，
        // 不留下原始 HTML 标签，也不会伪造可点击但无效果的交互。
        return markdown
            .replace(detailsOpen, "\n\n")
            .replace(detailsClose, "\n\n")
            .replace(summaryOpen, "\n\n**▸ ")
            .replace(summaryClose, "**\n\n")
    }
}

internal class ChatHtmlEmptyTagReplacement(
    private val context: Context,
) : HtmlEmptyTagReplacement() {

    override fun replace(tag: HtmlTag): String? {
        if (tag.name() == "img") {
            val alt = tag.attributes()["alt"]?.trim().orEmpty()
            val label = if (alt.isEmpty()) {
                context.getString(com.teosinte.chatdeepseek.R.string.markdown_image_placeholder)
            } else {
                context.getString(com.teosinte.chatdeepseek.R.string.markdown_image_with_alt, alt)
            }
            return "［$label］"
        }
        return super.replace(tag)
    }
}

internal class HtmlImagePlaceholderHandler : TagHandler() {
    override fun handle(
        visitor: MarkwonVisitor,
        renderer: MarkwonHtmlRenderer,
        tag: HtmlTag,
    ) {
        val destination = tag.attributes()["src"]?.trim().orEmpty()
        if (destination.isEmpty()) return
        val configuration = visitor.configuration()
        val factory = configuration.spansFactory().get(Link::class.java) ?: return
        CoreProps.LINK_DESTINATION.set(visitor.renderProps(), destination)
        SpannableBuilder.setSpans(
            visitor.builder(),
            factory.getSpans(configuration, visitor.renderProps()),
            tag.start(),
            tag.end(),
        )
    }

    override fun supportedTags(): MutableCollection<String> = mutableListOf("img")
}

internal class HtmlCodeTagHandler(
    private val block: Boolean,
) : SimpleTagHandler() {

    override fun getSpans(
        configuration: MarkwonConfiguration,
        renderProps: RenderProps,
        tag: HtmlTag,
    ): Any = if (block) CodeBlockSpan(configuration.theme()) else CodeSpan(configuration.theme())

    override fun supportedTags(): MutableCollection<String> =
        if (block) mutableListOf("pre") else mutableListOf("code", "kbd", "samp")
}

internal class HtmlMarkTagHandler(
    private val highlightColor: Int,
) : SimpleTagHandler() {

    override fun getSpans(
        configuration: MarkwonConfiguration,
        renderProps: RenderProps,
        tag: HtmlTag,
    ): Any = BackgroundColorSpan(highlightColor)

    override fun supportedTags(): MutableCollection<String> = mutableListOf("mark")
}

internal class MarkdownImagePlaceholderPlugin(
    context: Context,
) : AbstractMarkwonPlugin() {

    private val imageLabel = context.getString(com.teosinte.chatdeepseek.R.string.markdown_image_placeholder)
    private val withAlt = context.getString(com.teosinte.chatdeepseek.R.string.markdown_image_with_alt)

    override fun configureVisitor(builder: MarkwonVisitor.Builder) {
        builder.on(Image::class.java, object : MarkwonVisitor.NodeVisitor<Image> {
            override fun visit(visitor: MarkwonVisitor, image: Image) {
                val start = visitor.length()
                if (image.firstChild == null) {
                    visitor.builder().append("［").append(imageLabel).append('］')
                } else {
                    val prefix = withAlt.substringBefore("%1\$s", withAlt)
                    val suffix = withAlt.substringAfter("%1\$s", "")
                    visitor.builder().append('［').append(prefix)
                    visitor.visitChildren(image)
                    visitor.builder().append(suffix).append('］')
                }

                val destination = image.destination?.trim().orEmpty()
                if (destination.isEmpty()) return
                val configuration = visitor.configuration()
                val factory = configuration.spansFactory().get(Link::class.java) ?: return
                CoreProps.LINK_DESTINATION.set(visitor.renderProps(), destination)
                SpannableBuilder.setSpans(
                    visitor.builder(),
                    factory.getSpans(configuration, visitor.renderProps()),
                    start,
                    visitor.length(),
                )
            }
        })
    }
}
