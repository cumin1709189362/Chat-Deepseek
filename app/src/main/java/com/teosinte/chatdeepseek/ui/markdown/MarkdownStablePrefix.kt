package com.teosinte.chatdeepseek.ui.markdown

/**
 * 为流式 Markdown 找出最后一个顶层块的起点。此前的块已经闭合，可以缓存其 Spanned；
 * 只有最后一个块随着 token 增长需要重新解析。这里刻意采取保守策略：
 * 列表、引用、未闭合围栏/公式只让边界提前，不会切进这些结构内部。
 *
 * 为避免链接引用定义跨块失效、脚注编号变化等跨块依赖，调用方在文档包含这些语法时
 * 应放弃增量复用，整段渲染。
 */
internal object MarkdownStablePrefix {

    private enum class Kind { NONE, PARAGRAPH, HEADING, THEMATIC, FENCE, MATH, INDENTED_CODE, BLOCKQUOTE, LIST }

    private val ATX_HEADING = Regex("""^ {0,3}#{1,6}(?:[ \t]+|$)""")
    private val BLOCKQUOTE = Regex("""^ {0,3}>""")
    private val LIST_MARKER = Regex("""^( {0,3})(?:[*+-]|\d{1,9}[.)])(?:[ \t]+|$)""")
    private val THEMATIC = Regex("""^ {0,3}(?:(?:\*[ \t]*){3,}|(?:-[ \t]*){3,}|(?:_[ \t]*){3,})$""")
    private val SETEXT_UNDERLINE = Regex("""^ {0,3}(?:=+|-+)[ \t]*$""")

    private fun mathBlockClosing(line: String): String? {
        val trimmed = line.trim()
        if (trimmed == "\\[") return "\\]"
        if (trimmed.length >= 2 && trimmed.all { it == '$' }) return trimmed
        return null
    }

    fun findLastBlockStart(text: String): Int {
        if (text.isEmpty()) return 0

        var currentStart = -1
        var kind = Kind.NONE
        var fence: FenceSpec? = null
        var mathClosing = ""
        var listBaseIndent = 0
        var listBlankSeen = false

        fun startNewBlock(start: Int, line: String) {
            currentStart = start
            val fenceOpening = parseFenceOpening(line)
            val mathOpening = mathBlockClosing(line)
            kind = when {
                fenceOpening != null -> {
                    fence = fenceOpening
                    Kind.FENCE
                }

                mathOpening != null -> {
                    mathClosing = mathOpening
                    Kind.MATH
                }

                ATX_HEADING.containsMatchIn(line) -> Kind.HEADING
                THEMATIC.matches(line.trimEnd('\r')) -> Kind.THEMATIC
                BLOCKQUOTE.containsMatchIn(line) -> Kind.BLOCKQUOTE
                LIST_MARKER.containsMatchIn(line.trimEnd('\r')) -> {
                    listBaseIndent = leadingSpaces(line)
                    listBlankSeen = false
                    Kind.LIST
                }

                leadingSpaces(line) >= 4 -> Kind.INDENTED_CODE
                else -> Kind.PARAGRAPH
            }
        }

        fun interruptsParagraph(line: String): Boolean {
            if (parseFenceOpening(line) != null) return true
            if (mathBlockClosing(line) != null) return true
            if (ATX_HEADING.containsMatchIn(line)) return true
            if (BLOCKQUOTE.containsMatchIn(line)) return true
            if (LIST_MARKER.containsMatchIn(line.trimEnd('\r'))) return true
            // `---` / `===` 紧跟在段落后面是 setext 标题下划线，不是新的主题分隔块。
            if (SETEXT_UNDERLINE.matches(line.trimEnd('\r'))) return false
            return THEMATIC.matches(line.trimEnd('\r'))
        }

        var position = 0
        while (position < text.length) {
            val newline = text.indexOf('\n', position)
            val lineEnd = if (newline < 0) text.length else newline
            val line = text.substring(position, lineEnd).trimEnd('\r')
            val blank = line.isBlank()
            val lineStart = position
            position = if (newline < 0) text.length else newline + 1

            if (blank) {
                when (kind) {
                    Kind.PARAGRAPH, Kind.HEADING, Kind.THEMATIC, Kind.BLOCKQUOTE -> kind = Kind.NONE
                    Kind.LIST -> listBlankSeen = true
                    Kind.NONE, Kind.FENCE, Kind.MATH, Kind.INDENTED_CODE -> Unit
                }
                continue
            }

            when (kind) {
                Kind.NONE -> startNewBlock(lineStart, line)

                Kind.FENCE -> {
                    val active = fence
                    if (active != null && isFenceClosing(line, active)) {
                        fence = null
                        kind = Kind.NONE
                    }
                }

                Kind.MATH -> {
                    if (line.trim() == mathClosing) {
                        mathClosing = ""
                        kind = Kind.NONE
                    }
                }

                Kind.INDENTED_CODE -> {
                    if (leadingSpaces(line) < 4) startNewBlock(lineStart, line)
                }

                Kind.BLOCKQUOTE -> {
                    // 引用块内的普通行可能是 lazy continuation；在下一个空行前不切割最安全。
                }

                Kind.LIST -> {
                    val indent = leadingSpaces(line)
                    val anotherMarker = LIST_MARKER.containsMatchIn(line)
                    val continues = !listBlankSeen || indent > listBaseIndent || anotherMarker
                    if (!continues) {
                        listBlankSeen = false
                        startNewBlock(lineStart, line)
                    }
                }

                Kind.PARAGRAPH -> {
                    if (interruptsParagraph(line)) startNewBlock(lineStart, line)
                }

                Kind.HEADING, Kind.THEMATIC -> startNewBlock(lineStart, line)
            }
        }

        return if (currentStart < 0) 0 else currentStart
    }
}
