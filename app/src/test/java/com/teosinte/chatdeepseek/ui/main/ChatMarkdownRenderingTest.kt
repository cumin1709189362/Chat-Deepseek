package com.teosinte.chatdeepseek.ui.main

import android.content.Context
import android.graphics.Color
import android.os.Looper
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.text.style.UnderlineSpan
import android.widget.TextView
import io.noties.markwon.core.spans.BlockQuoteSpan
import io.noties.markwon.core.spans.BulletListItemSpan
import io.noties.markwon.core.spans.CodeBlockSpan
import io.noties.markwon.core.spans.CodeSpan
import io.noties.markwon.core.spans.HeadingSpan
import io.noties.markwon.core.spans.LinkSpan
import io.noties.markwon.core.spans.OrderedListItemSpan
import io.noties.markwon.core.spans.ThematicBreakSpan
import io.noties.markwon.ext.tables.TableRowSpan
import io.noties.markwon.ext.tables.TableSpan
import io.noties.markwon.ext.tasklist.TaskListSpan
import io.noties.markwon.html.span.SubScriptSpan
import io.noties.markwon.html.span.SuperScriptSpan
import io.noties.markwon.image.AsyncDrawableSpan
import com.teosinte.chatdeepseek.ui.markdown.LatexCompatibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import ru.noties.jlatexmath.JLatexMathAndroid
import ru.noties.jlatexmath.JLatexMathDrawable

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChatMarkdownRenderingTest {

    private fun context(): Context = RuntimeEnvironment.getApplication()

    private fun fixture(): String =
        checkNotNull(javaClass.getResourceAsStream("/markdown-latex-regression.md"))
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

    @Test
    fun comprehensiveFixture_rendersExtendedMarkdownMarkersAsSpans() {
        val renderer = ChatMarkdown.create(context())
        try {
            val rendered = renderer.render(messageId = 1L, markdown = fixture(), streaming = false)
            val text = rendered.toString()
            val length = rendered.length

            val headingLevels = rendered.getSpans(0, length, HeadingSpan::class.java)
                .map { it.level }
                .toSet()
            assertEquals(setOf(1, 2, 3, 4, 5, 6), headingLevels)

            assertTrue(rendered.getSpans(0, length, StrikethroughSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, UnderlineSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, SubScriptSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, SuperScriptSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, BulletListItemSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, OrderedListItemSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, BlockQuoteSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, CodeBlockSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, CodeSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, ThematicBreakSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, TableSpan::class.java).isNotEmpty())
            assertTrue(rendered.getSpans(0, length, TableRowSpan::class.java).isNotEmpty())

            val tasks = rendered.getSpans(0, length, TaskListSpan::class.java)
            assertEquals(3, tasks.size)
            assertEquals(setOf(true, false), tasks.map { it.isDone }.toSet())
            assertEquals(2, tasks.count { it.isDone })

            val links = rendered.getSpans(0, length, LinkSpan::class.java).map { it.link }
            assertTrue(links.any { it == "https://example.com" })
            assertTrue(links.any { it == "https://example.org/a?b=1&c=2" })
            assertTrue(links.any { it == "mailto:someone@example.com" })
            assertTrue(links.any { it == "https://example.com/autolink" })
            assertTrue(links.any { it == "https://example.net/path" })
            assertTrue("links=$links", links.any { it == "mailto:user@example.org" })

            // 公式全部以 ReplacementSpan 显示，正文中不应留下 TeX/Markdown 分隔符或命令。
            assertTrue(rendered.getSpans(0, length, AsyncDrawableSpan::class.java).size >= 15)
            assertFalse(text.contains("$$"))
            assertFalse(text.contains("\\frac"))
            assertFalse(text.contains("\\begin"))
            assertFalse(text.contains("\\ce{"))
            assertFalse(text.contains("\\boxed"))
            assertFalse(text.contains("\\mathrm"))
            assertFalse(text.contains("# H1"))
            assertFalse(text.contains("## 数学公式"))
            assertFalse(text.contains("**粗体**"))
            assertFalse(text.contains("| :---"))
            assertFalse(text.contains("[^note]"))
            assertFalse(text.contains("<details>"))
            assertFalse(text.contains("<summary"))
            assertFalse(text.contains("<strong>"))
            assertFalse(text.contains("```python"))

            assertTrue(text.contains("H1 一级标题"))
            assertTrue(text.contains("H6 六级标题"))
            assertTrue(text.contains("alpha = beta ` gamma"))
            assertTrue(text.contains("print(\"**不解析**\")"))
            assertTrue(text.contains("def fib(n):"))
            assertTrue(text.contains("console.log(\"**不解析**\", message);"))
            assertTrue(text.contains("\$not_math\$"))
            assertTrue(text.contains("［图片：示例图片］"))
            assertTrue(text.contains("［图片：HTML图片］"))
            assertTrue(text.contains("脚注定义支持"))
            assertTrue(text.contains("公式脚注："))
            assertTrue(text.contains("▸ 折叠摘要（非交互展开）"))
            assertTrue(text.contains("这里是被展开的折叠正文，支持 Markdown。"))
            assertTrue(text.contains("高亮"))
            assertTrue(text.contains("htmlCode()"))
            assertTrue(text.contains("换行后内容"))
        } finally {
            renderer.close()
        }
    }

    @Test
    fun streamingPrefixes_matchFullRenderVisibleTextAndSpanKinds() {
        val markdown = buildString {
            append("# 标题\n\n")
            append("第一段含 **粗体**、`code` 与 [链接](https://example.com)。\n\n")
            append("- 项一\n- 项二\n\n")
            append("> 引用一\n>\n> 引用二\n\n")
            append("```kotlin\nval x = 1\n\nval y = 2\n```\n\n")
            append("| A | B |\n| :- | -: |\n| 1 | `x` |\n\n")
            append("**最后一段**继续增长。")
        }
        val streamingRenderer = ChatMarkdown.create(context())
        val fullRenderer = ChatMarkdown.create(context())
        try {
            for (end in 1..markdown.length) {
                val prefix = markdown.substring(0, end)
                val incremental = streamingRenderer.render(messageId = 9L, markdown = prefix, streaming = true)
                val full = fullRenderer.render(messageId = 9L, markdown = prefix, streaming = false)
                // 空列表项/未闭合块可能让整段渲染在末尾留下空行；行尾空白的差异不是可见内容差异。
                assertEquals(
                    "visible text at prefix length $end",
                    full.toString().trimEnd(),
                    incremental.toString().trimEnd(),
                )
                assertEquals(
                    "span kinds at prefix length $end",
                    spanKindCounts(full),
                    spanKindCounts(incremental),
                )
            }
        } finally {
            streamingRenderer.close()
            fullRenderer.close()
        }
    }

    @Test
    fun unclosedFenceAndFormula_doNotCrashOrLeakFormulaSourceIntoVisibleText() {
        val renderer = ChatMarkdown.create(context())
        try {
            val source = "说明\n\n$$\n\\frac{1}{2} + \\sqrt{x}"
            val streaming = renderer.render(11L, source, streaming = true)
            val text = streaming.toString()
            assertTrue(text.contains("说明"))
            assertTrue(text.contains("公式生成中…"))
            assertFalse(text.contains("\\frac"))
            assertFalse(text.contains("\\sqrt"))
            assertTrue(streaming.getSpans(0, streaming.length, AsyncDrawableSpan::class.java).isEmpty())

            val finalText = renderer.render(11L, source, streaming = false).toString()
            assertTrue(finalText.contains("公式未闭合"))
            assertFalse(finalText.contains("\\frac"))

            val fence = "代码\n\n```python\nprint(1)\n"
            val fenceStreaming = renderer.render(12L, fence, streaming = true).toString()
            assertTrue(fenceStreaming.contains("print(1)"))
            assertFalse(fenceStreaming.contains("```"))
            val fenceFinal = renderer.render(12L, fence, streaming = false).toString()
            assertTrue(fenceFinal.contains("print(1)"))
            assertFalse(fenceFinal.contains("```"))
        } finally {
            renderer.close()
        }
    }

    @Test
    fun jlatexMathEngine_buildsRequiredFormulaFamiliesWithBundledFonts() {
        JLatexMathAndroid.init(context())
        val formulas = listOf(
            "\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}",
            "\\sum_{k=1}^{n} k = \\frac{n(n+1)}{2}",
            "\\int_0^\\infty e^{-x^2}\\,dx = \\frac{\\sqrt{\\pi}}{2}",
            "\\begin{pmatrix}a & b \\\\ c & d\\end{pmatrix}",
            "\\begin{vmatrix}a & b \\\\ c & d\\end{vmatrix}=ad-bc",
            "f(n)=\\begin{cases}n/2, & n\\text{ even}\\\\3n+1, & n\\text{ odd}\\end{cases}",
            "\\lim_{x\\to0}\\frac{\\sin x}{x}=1,\\qquad \\frac{d}{dx}\\sin x=\\cos x",
            "\\sum_{k=0}^{\\infty}\\frac{x^k}{k!}=e^x",
            "\\begin{aligned}f(x)&=(x+1)^2\\\\&=x^2+2x+1\\end{aligned}",
            "\\ce{Fe3+ + 3OH- -> Fe(OH)3}",
            "\\ce{CO2 + H2O <=> H2CO3}",
            "\\boxed{\\oint_C \\mathbf{F}\\cdot d\\mathbf{r}}",
            "\\alpha+\\beta=\\gamma,\\quad \\lambda>0,\\quad \\hbar=\\frac{h}{2\\pi}",
        )
        for (formula in formulas) {
            val normalized = LatexCompatibility.normalize(formula)
            val drawable = JLatexMathDrawable.builder(normalized)
                .textSize(48f)
                .color(Color.BLACK)
                .build()
            assertTrue("no width for $formula", drawable.intrinsicWidth > 0)
            assertTrue("no height for $formula", drawable.intrinsicHeight > 0)
        }
    }

    @Test
    fun textViewPipeline_replacesFormulaPlaceholderWithAsyncResult() {
        val renderer = ChatMarkdown.create(context())
        try {
            val textView = TextView(context())
            val rendered = renderer.render(21L, "公式：\$\\frac{1}{2}\$。", streaming = false)
            renderer.setParsedMarkdown(textView, rendered)

            val displayed = textView.text as Spanned
            val spans = displayed.getSpans(
                0,
                displayed.length,
                AsyncDrawableSpan::class.java,
            )
            assertEquals(1, spans.size)
            val drawable = spans[0].drawable
            val deadline = System.nanoTime() + 10_000_000_000L
            while (System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                if (drawable.result?.javaClass?.simpleName == "MathResultDrawable") break
                Thread.sleep(10)
            }
            // 成功结果使用 MathResultDrawable；MathLabelDrawable 表示仍在占位或已降级为错误。
            assertEquals("MathResultDrawable", drawable.result?.javaClass?.simpleName)
            assertTrue(drawable.bounds.width() > 0)
            assertTrue(drawable.bounds.height() > 0)
        } finally {
            renderer.close()
        }
    }

    private fun spanKindCounts(spanned: Spanned): Map<String, Int> {
        if (spanned.isEmpty()) return emptyMap()
        return spanned.getSpans(0, spanned.length, Any::class.java)
            .groupingBy { it.javaClass.simpleName }
            .eachCount()
            .toSortedMap()
    }
}
