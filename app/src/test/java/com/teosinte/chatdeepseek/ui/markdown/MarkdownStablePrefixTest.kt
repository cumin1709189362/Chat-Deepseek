package com.teosinte.chatdeepseek.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownStablePrefixTest {

    @Test
    fun multipleParagraphs_returnLastParagraphStart() {
        val source = "第一段。\n\n第二段。"
        assertEquals(source.indexOf("第二段"), MarkdownStablePrefix.findLastBlockStart(source))
    }

    @Test
    fun singleBlock_returnsItsOwnStart() {
        assertEquals(0, MarkdownStablePrefix.findLastBlockStart("只有一个段落。"))
    }

    @Test
    fun listAcrossBlankLines_isNeverSplit() {
        assertEquals(0, MarkdownStablePrefix.findLastBlockStart("- a\n\n- b"))

        val source = "- a\n\n- b\n\n普通段落"
        assertEquals(source.indexOf("普通段落"), MarkdownStablePrefix.findLastBlockStart(source))
    }

    @Test
    fun orderedListAcrossBlankLines_isNeverSplit() {
        val listOnly = "1. one\n\n2. two"
        assertEquals(0, MarkdownStablePrefix.findLastBlockStart(listOnly))

        val withTail = "1. one\n\n2. two\n\n尾部"
        assertEquals(withTail.indexOf("尾部"), MarkdownStablePrefix.findLastBlockStart(withTail))
    }

    @Test
    fun blockquoteAcrossQuotedBlankLine_isNeverSplit() {
        assertEquals(0, MarkdownStablePrefix.findLastBlockStart("> a\n>\n> b"))

        val source = "> a\nlazy continuation\n\n尾部"
        assertEquals(source.indexOf("尾部"), MarkdownStablePrefix.findLastBlockStart(source))
    }

    @Test
    fun fencedCodeBlock_ignoresBlankLinesAndMarkersUntilClosingFence() {
        val source = "前文\n\n```kotlin\nval x = 1\n\nval y = 2\n```\n\n后文"
        assertEquals(source.indexOf("后文"), MarkdownStablePrefix.findLastBlockStart(source))
        val unclosed = "前文\n\n```\na\n\nb"
        assertEquals(unclosed.indexOf("```"), MarkdownStablePrefix.findLastBlockStart(unclosed))
    }

    @Test
    fun displayMathBlock_ignoresBlankLinesUntilClosingDelimiter() {
        val source = "前文\n\n$$\nx = 1\n\nx = 2\n$$\n\n后文"
        assertEquals(source.indexOf("后文"), MarkdownStablePrefix.findLastBlockStart(source))
        val bracket = "前文\n\n\\[\nx = 1\n\nx = 2\n\\]\n\n后文"
        assertEquals(bracket.indexOf("后文"), MarkdownStablePrefix.findLastBlockStart(bracket))
    }

    @Test
    fun headingIsIndependentBlock_soFollowingParagraphStartsTail() {
        val source = "# 标题\n正文"
        assertEquals(source.indexOf("正文"), MarkdownStablePrefix.findLastBlockStart(source))
    }

    @Test
    fun tableStaysInOneParagraphBlock() {
        val source = "前文\n\n| a | b |\n| - | - |\n| 1 | 2 |\n\n后文"
        assertEquals(source.indexOf("后文"), MarkdownStablePrefix.findLastBlockStart(source))
    }

    @Test
    fun setextUnderline_isNotMistakenForANewThematicBlock() {
        val source = "前文\n\n标题\n=====\n\n后文"
        assertEquals(source.indexOf("后文"), MarkdownStablePrefix.findLastBlockStart(source))
    }
}
