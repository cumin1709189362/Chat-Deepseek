package com.teosinte.chatdeepseek.ui.markdown

import android.content.Context
import io.noties.markwon.AbstractMarkwonPlugin

/**
 * CommonMark/Markwon 4.6.2 没有脚注扩展。这里在不触碰代码块/行内代码的前提下：
 * 1. 提取 `[^label]: ...` 定义（支持两格以上缩进的续行与空行）；
 * 2. 将正文中的 `[^label]` 换成 `<sup>n</sup>`（由 HTML 插件渲染）；
 * 3. 在文档末尾生成“脚注”区，定义内容仍走完整 Markdown/LaTeX 渲染。
 *
 * 脚注引用不提供弹窗跳转；编号与脚注区在同一消息内即可对应。
 */
internal class FootnotePlugin(context: Context) : AbstractMarkwonPlugin() {

    private val title = context.getString(com.teosinte.chatdeepseek.R.string.markdown_footnote_title)

    override fun processMarkdown(markdown: String): String = transform(markdown, title)

    companion object {
        private val DEFINITION = Regex("""^\[\^([^\]]+)\]:[ \t]*(.*)$""")

        internal fun transform(source: String, title: String = "脚注"): String {
            val normalized = source.replace("\r\n", "\n").replace('\r', '\n')
            val lines = normalized.split('\n')
            val definitions = LinkedHashMap<String, String>()
            val kept = ArrayList<String>(lines.size)
            var fence: FenceSpec? = null
            var i = 0

            while (i < lines.size) {
                val line = lines[i]
                val activeFence = fence
                if (activeFence != null) {
                    kept.add(line)
                    if (isFenceClosing(line, activeFence)) fence = null
                    i++
                    continue
                }
                val opening = parseFenceOpening(line)
                if (opening != null) {
                    fence = opening
                    kept.add(line)
                    i++
                    continue
                }

                val match = DEFINITION.matchEntire(line)
                val label = match?.groupValues?.get(1)?.trim().orEmpty()
                if (match == null || label.isEmpty()) {
                    kept.add(line)
                    i++
                    continue
                }

                val body = StringBuilder(match.groupValues[2].trimStart())
                var j = i + 1
                var pendingBlankLines = 0
                while (j < lines.size) {
                    val next = lines[j]
                    if (next.isBlank()) {
                        pendingBlankLines++
                        j++
                        continue
                    }
                    if (next.startsWith("  ") || next.startsWith("\t")) {
                        repeat(pendingBlankLines) { body.append('\n') }
                        pendingBlankLines = 0
                        body.append('\n').append(stripIndent(next))
                        j++
                        continue
                    }
                    break
                }
                definitions[label] = body.toString().trim()
                // 定义行本身从正文移除；它可能是正文中的最后一行，保留一个空行避免相邻块粘连。
                if (pendingBlankLines > 0) kept.add("")
                kept.add("")
                i = j
            }

            if (definitions.isEmpty()) return source

            val numbers = LinkedHashMap<String, Int>()
            val order = ArrayList<String>()

            fun numberOf(candidate: String): Int? {
                if (!definitions.containsKey(candidate)) return null
                return numbers.getOrPut(candidate) {
                    order.add(candidate)
                    order.size
                }
            }

            val replaced = ArrayList<String>(kept.size)
            fence = null
            for (line in kept) {
                val activeFence = fence
                if (activeFence != null) {
                    replaced.add(line)
                    if (isFenceClosing(line, activeFence)) fence = null
                    continue
                }
                val opening = parseFenceOpening(line)
                if (opening != null) {
                    fence = opening
                    replaced.add(line)
                    continue
                }
                replaced.add(replaceReferences(line) { numberOf(it) })
            }

            // 未被引用的定义也保留在脚注区，编号排在已引用项之后。
            for (label in definitions.keys) {
                if (label !in numbers) numberOf(label)
            }

            val footnoteItems = order.mapNotNull { label ->
                val content = definitions[label] ?: return@mapNotNull null
                val renderedContent = content.split('\n').joinToString("\n") { line ->
                    replaceReferences(line) { numberOf(it) }
                }
                "**${numbers.getValue(label)}.** $renderedContent"
            }.joinToString("\n\n")

            val body = replaced.joinToString("\n").trimEnd()
            return buildString {
                if (body.isNotEmpty()) {
                    append(body)
                    append("\n\n---\n\n")
                }
                append("**").append(title).append("**\n\n")
                append(footnoteItems)
            }
        }

        private fun replaceReferences(line: String, numberFor: (String) -> Int?): String {
            val out = StringBuilder(line.length)
            var i = 0
            while (i < line.length) {
                val c = line[i]
                if (c == '`') {
                    var runEnd = i
                    while (runEnd < line.length && line[runEnd] == '`') runEnd++
                    val run = line.substring(i, runEnd)
                    val close = findBacktickClose(line, runEnd, run)
                    if (close < 0) {
                        out.append(run)
                        i = runEnd
                    } else {
                        out.append(line, i, close + run.length)
                        i = close + run.length
                    }
                    continue
                }
                if (c == '\\') {
                    val end = (i + 2).coerceAtMost(line.length)
                    out.append(line, i, end)
                    i = end
                    continue
                }
                if (c == '[' && line.getOrNull(i + 1) == '^') {
                    val close = line.indexOf(']', i + 2)
                    if (close > i + 2) {
                        val label = line.substring(i + 2, close).trim()
                        val number = numberFor(label)
                        if (number != null) {
                            out.append("<sup>").append(number).append("</sup>")
                            i = close + 1
                            continue
                        }
                    }
                }
                out.append(c)
                i++
            }
            return out.toString()
        }

        private fun findBacktickClose(line: String, from: Int, run: String): Int {
            var i = from
            while (i < line.length) {
                if (line[i] != '`') {
                    i++
                    continue
                }
                var end = i
                while (end < line.length && line[end] == '`') end++
                if (end - i == run.length) return i
                i = end
            }
            return -1
        }
    }
}
