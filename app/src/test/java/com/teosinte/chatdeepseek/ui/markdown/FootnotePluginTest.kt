package com.teosinte.chatdeepseek.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FootnotePluginTest {

    @Test
    fun referenceAndDefinitions_becomeSuperscriptAndFootnoteSection() {
        val source = "正文[^note]与[^b]。\n\n[^note]: 第一脚注，含 \$x^2\$。\n[^b]: 第二脚注。\n    续行。"
        val output = FootnotePlugin.transform(source)

        assertTrue(output.contains("正文<sup>1</sup>与<sup>2</sup>。"))
        assertTrue(output.contains("**脚注**"))
        assertTrue(output.contains("**1.** 第一脚注，含 \$x^2\$。"))
        assertTrue(output.contains("**2.** 第二脚注。\n续行。"))
        assertFalse(output.contains("[^note]"))
        assertFalse(output.contains("[^b]"))
    }

    @Test
    fun unreferencedDefinition_isStillDisplayedWithItsOwnNumber() {
        val output = FootnotePlugin.transform("正文[^used]。\n\n[^used]: used\n[^unused]: unused")
        assertTrue(output.contains("正文<sup>1</sup>。"))
        assertTrue(output.contains("**1.** used"))
        assertTrue(output.contains("**2.** unused"))
    }

    @Test
    fun unknownReference_isLeftIntactAndMissingDefinitionDoesNotBreakLayout() {
        val output = FootnotePlugin.transform("只有未知引用[^missing]和一个定义。\n\n[^note]: 内容")
        assertTrue(output.contains("[^missing]"))
        assertTrue(output.contains("和"))
        assertTrue(output.contains("**脚注**"))
    }

    @Test
    fun inlineCodeAndEscapedReference_areNeverRewritten() {
        val source = "`[^note]` 与 \\[^note] 与 [^note]。\n\n[^note]: note"
        val output = FootnotePlugin.transform(source)
        assertTrue(output.contains("`[^note]` 与 \\[^note] 与 <sup>1</sup>。"))
    }

    @Test
    fun definitionInsideFencedCode_isNotExtracted() {
        val source = "```text\n[^note]: code\n```\n\n正文"
        assertEquals(source, FootnotePlugin.transform(source))
    }

    @Test
    fun noDefinitions_returnsSourceExactly() {
        val source = "普通正文 [^note] 与 **Markdown**"
        assertEquals(source, FootnotePlugin.transform(source))
    }

    @Test
    fun definitionContentCanContainMarkdownAndReferenceAnotherFootnote() {
        val source = "正文[^a]。\n\n[^a]: 见[^b]与 **粗体**。\n[^b]: 另一个 footnote"
        val output = FootnotePlugin.transform(source)
        assertTrue(output.contains("正文<sup>1</sup>。"))
        assertTrue(output.contains("**1.** 见<sup>2</sup>与 **粗体**。"))
        assertTrue(output.contains("**2.** 另一个 footnote"))
    }
}
