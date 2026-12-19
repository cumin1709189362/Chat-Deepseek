package com.teosinte.chatdeepseek.ui.markdown

import org.commonmark.node.CustomBlock
import org.commonmark.node.CustomNode
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Node
import org.commonmark.node.Block
import org.commonmark.parser.block.AbstractBlockParser
import org.commonmark.parser.block.AbstractBlockParserFactory
import org.commonmark.parser.block.BlockContinue
import org.commonmark.parser.block.BlockStart
import org.commonmark.parser.block.MatchedBlockParser
import org.commonmark.parser.block.ParserState
import io.noties.markwon.inlineparser.InlineProcessor

internal enum class MathState {
    COMPLETE,
    PENDING,
    UNCLOSED,
}

/** `$...$`、`\\(...\\)`、行内 `$$...$$` 与行内 `\\[...\\]`。 */
internal class MathNode(
    val latex: String,
    val display: Boolean,
    val state: MathState,
) : CustomNode()

/** 独立成行的 `$$` / `\\[` 公式块。 */
internal class MathBlockNode(
    var latex: String,
    var state: MathState,
) : CustomBlock()

/**
 * `$...$` 使用宽松但避免货币误判的规则：
 * 开分隔符后不能是空白；闭分隔符前不能是空白，后面不能紧跟数字；单美元不跨行。
 * `$$...$$` 和 `\\begin...` 内的数学环境允许跨行。
 */
internal class DollarMathInlineProcessor(
    private val streaming: () -> Boolean,
) : InlineProcessor() {

    override fun specialCharacter(): Char = '$'

    override fun parse(): Node? {
        val start = index
        var run = 0
        while (start + run < input.length && input[start + run] == '$') run++

        if (run >= 2) {
            val close = findDollarRun(input, start + 2)
            if (close != null) {
                val latex = input.substring(start + 2, close).trim()
                if (latex.isNotEmpty()) {
                    index = close + 2
                    return MathNode(latex, display = true, state = MathState.COMPLETE)
                }
            }
            val rest = input.substring((start + 2).coerceAtMost(input.length)).trim()
            if (rest.isNotEmpty()) {
                index = input.length
                return MathNode(
                    latex = rest,
                    display = true,
                    state = if (streaming()) MathState.PENDING else MathState.UNCLOSED,
                )
            }
            return null
        }

        if (start + 1 >= input.length) return null
        if (input[start + 1].isWhitespace()) return null

        val lineEnd = input.indexOf('\n', start + 1).let { if (it < 0) input.length else it }
        var i = start + 1
        while (i < lineEnd) {
            when (input[i]) {
                '\\' -> {
                    i += 2
                    continue
                }

                '$' -> {
                    val beforeIsWhitespace = input[i - 1].isWhitespace()
                    val afterIsDigit = input.getOrNull(i + 1)?.isDigit() == true
                    if (!beforeIsWhitespace && !afterIsDigit) {
                        val latex = input.substring(start + 1, i).trim()
                        if (latex.isNotEmpty()) {
                            index = i + 1
                            return MathNode(latex, display = false, state = MathState.COMPLETE)
                        }
                    }
                }
            }
            i++
        }

        val candidate = input.substring(start + 1, lineEnd).trim()
        if (looksLikeLatex(candidate)) {
            index = lineEnd
            return MathNode(
                latex = candidate,
                display = false,
                state = if (streaming()) MathState.PENDING else MathState.UNCLOSED,
            )
        }
        // 单个 $ 可能是价格符号。找不到合法闭合并无法判断为公式时保留为普通文本。
        return null
    }

    private fun findDollarRun(source: String, from: Int): Int? {
        var i = from
        while (i + 1 < source.length) {
            if (source[i] == '\\') {
                i += 2
                continue
            }
            if (source[i] == '$' && source[i + 1] == '$') return i
            i++
        }
        return null
    }

    private fun looksLikeLatex(candidate: String): Boolean {
        if (candidate.isEmpty()) return false
        return candidate.any { it == '\\' || it == '^' || it == '_' || it == '{' || it == '}' }
    }
}

/**
 * 替代 Markwon 默认的反斜杠处理器：优先识别 \\(...\\) 与 \\[...\\]，
 * 未配对时仍按 CommonMark 转义处理（例如转义的括号），避免把普通 Markdown 拖入公式。
 *
 * 注意：独立成行的 `\\[` 已由块解析器处理；这里的 `\\[` 是行内公式。
 */
internal class MathBackslashInlineProcessor : InlineProcessor() {

    override fun specialCharacter(): Char = '\\'

    override fun parse(): Node? {
        if (input.startsWith("\\(", index)) {
            val close = input.indexOf("\\)", index + 2)
            if (close >= 0) {
                val latex = input.substring(index + 2, close).trim()
                if (latex.isNotEmpty()) {
                    index = close + 2
                    return MathNode(latex, display = false, state = MathState.COMPLETE)
                }
            }
        }
        if (input.startsWith("\\[", index)) {
            val close = input.indexOf("\\]", index + 2)
            if (close >= 0) {
                val latex = input.substring(index + 2, close).trim()
                if (latex.isNotEmpty()) {
                    index = close + 2
                    return MathNode(latex, display = true, state = MathState.COMPLETE)
                }
            }
        }

        index++
        return when {
            peek() == '\n' -> {
                index++
                HardLineBreak()
            }

            index < input.length && ESCAPABLE.indexOf(input[index]) >= 0 -> {
                val node = text(input, index, index + 1)
                index++
                node
            }

            else -> text("\\")
        }
    }

    private companion object {
        const val ESCAPABLE = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"
    }
}

internal class MathBlockParserFactory(
    private val streaming: () -> Boolean,
) : AbstractBlockParserFactory() {

    override fun tryStart(state: ParserState, matchedBlockParser: MatchedBlockParser): BlockStart? {
        if (state.indent >= 4) return null

        val next = state.nextNonSpaceIndex
        val line = state.line
        val end = line.length

        var cursor = next
        while (cursor < end && line[cursor] == '$') cursor++
        val dollarCount = cursor - next
        if (dollarCount >= 2 && (cursor until end).all { line[it] == ' ' || line[it] == '\t' }) {
            return BlockStart.of(MathBlockParser(dollarCount, bracket = false, streaming))
                .atIndex(end + 1)
        }

        if (line.subSequence(next, end).trim().toString() == "\\[") {
            return BlockStart.of(MathBlockParser(0, bracket = true, streaming))
                .atIndex(end + 1)
        }
        // commonmark 0.13 用 null 表示没有块启动（BlockStart.none() 的 Java 注解与实现不一致）。
        return null
    }
}

private class MathBlockParser(
    private val dollarCount: Int,
    private val bracket: Boolean,
    private val streaming: () -> Boolean,
) : AbstractBlockParser() {

    private val block = MathBlockNode("", MathState.UNCLOSED)
    private val builder = StringBuilder()
    private var closed = false
    private val closingLine = if (bracket) "\\]" else "$".repeat(dollarCount)

    override fun getBlock(): Block = block

    override fun tryContinue(state: ParserState): BlockContinue {
        if (state.indent < 4) {
            val next = state.nextNonSpaceIndex
            val line = state.line
            if (line.subSequence(next, line.length).trim().toString() == closingLine) {
                closed = true
                return BlockContinue.finished()
            }
        }
        return BlockContinue.atIndex(state.index)
    }

    override fun addLine(line: CharSequence) {
        builder.append(line).append('\n')
    }

    override fun closeBlock() {
        block.latex = builder.toString()
        block.state = when {
            closed -> MathState.COMPLETE
            streaming() -> MathState.PENDING
            else -> MathState.UNCLOSED
        }
    }
}
