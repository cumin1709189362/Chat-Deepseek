package com.teosinte.chatdeepseek.ui.markdown

/**
 * JLatexMath 0.2.0 自带常用数学宏，但不包含 mhchem、带星号的 AMS 环境和部分正文宏。
 * 这里只做无副作用的轻量兼容转换，不改变 $$ / $ 等分隔符，也不尝试替代完整的 LaTeX 引擎。
 */
internal object LatexCompatibility {

    private val STARRED_ENVIRONMENTS = Regex(
        """\\(begin|end)\{(align|aligned|gather|gathered|multline|eqnarray|flalign|alignat)\*}""",
    )
    private val EQUATION_ENVIRONMENT = Regex("""\\(?:begin|end)\{equation\*?\}""")
    private val LABEL = Regex("""\\label\{[^{}]*\}""")
    private val TAG = Regex("""\\tag\*?\{[^{}]*\}""")

    fun normalize(source: String): String {
        var latex = source.replace("\r\n", "\n").replace('\r', '\n').trim()
        latex = STARRED_ENVIRONMENTS.replace(latex) { "\\${it.groupValues[1]}{${it.groupValues[2]}}" }
        latex = EQUATION_ENVIRONMENT.replace(latex, "")
        // JLatexMath 提供 \fbox 与 \boldsymbol，但没有 \boxed / \bm 这两个别名。
        latex = Regex("""\\boxed(?=\{)|\\bm(?=\{)""").replace(latex) { match ->
            if (match.value == "\\boxed") "\\fbox" else "\\boldsymbol"
        }
        latex = latex.replace("\\operatorname*{", "\\operatorname{")
        latex = replaceBracedCommand(latex, "\\ce") { convertCe(it) }
        latex = replaceBracedCommand(latex, "\\pu") { convertPu(it) }
        latex = LABEL.replace(latex, "")
        latex = TAG.replace(latex, "")
        latex = latex.replace("\\nonumber", "").replace("\\notag", "")
        return latex.trim()
    }

    /**
     * 支持 mhchem 的常见课本写法：元素式、下标、电荷、离子、状态和反应箭头。
     * 复杂 mhchem（反应条件、晶格、配合物命名等）仍由错误占位安全降级。
     */
    private fun convertCe(source: String): String {
        val out = StringBuilder()
        val roman = StringBuilder()

        fun flushRoman() {
            if (roman.isNotEmpty()) {
                out.append("\\mathrm{").append(roman).append('}')
                roman.clear()
            }
        }

        var i = 0
        while (i < source.length) {
            val c = source[i]
            val next = source.getOrNull(i + 1)

            when {
                source.startsWith("<=>>", i) -> {
                    flushRoman()
                    out.append("\\rightleftharpoons ")
                    i += 4
                }

                source.startsWith("<<=>", i) -> {
                    flushRoman()
                    out.append("\\rightleftharpoons ")
                    i += 4
                }

                source.startsWith("<=>", i) -> {
                    flushRoman()
                    out.append("\\rightleftharpoons ")
                    i += 3
                }

                source.startsWith("->", i) -> {
                    flushRoman()
                    out.append("\\rightarrow ")
                    i += 2
                }

                source.startsWith("<-", i) -> {
                    flushRoman()
                    out.append("\\leftarrow ")
                    i += 2
                }

                source.startsWith("=>", i) -> {
                    flushRoman()
                    out.append("\\Rightarrow ")
                    i += 2
                }

                source.startsWith("<=", i) -> {
                    flushRoman()
                    out.append("\\Leftarrow ")
                    i += 2
                }

                c == '→' -> {
                    flushRoman()
                    out.append("\\rightarrow ")
                    i++
                }

                c == '←' -> {
                    flushRoman()
                    out.append("\\leftarrow ")
                    i++
                }

                c == '⇌' || c == '⇄' -> {
                    flushRoman()
                    out.append("\\rightleftharpoons ")
                    i++
                }

                c.isWhitespace() -> {
                    flushRoman()
                    out.append("\\ ")
                    while (i < source.length && source[i].isWhitespace()) i++
                }

                c == '+' -> {
                    val charge = isChargePosition(source, i, '+')
                    flushRoman()
                    out.append(if (charge) "^{+}" else " + ")
                    i++
                }

                c == '-' || c == '−' -> {
                    val charge = isChargePosition(source, i, '-')
                    flushRoman()
                    out.append(if (charge) "^{-}" else "-")
                    i++
                }

                c == '^' || c == '_' -> {
                    flushRoman()
                    val marker = if (c == '^') '^' else '_'
                    i++
                    if (i >= source.length) {
                        out.append(marker)
                    } else {
                        val (argument, end) = readScriptArgument(source, i)
                        out.append(marker).append('{').append(argument).append('}')
                        i = end
                    }
                }

                c.isDigit() && isSubscriptPosition(source, i) -> {
                    var end = i
                    while (end < source.length && source[end].isDigit()) end++
                    val digits = source.substring(i, end)
                    val sign = source.getOrNull(end)
                    if (sign == '+' || sign == '-' || sign == '−') {
                        // Fe3+ / O2- 这类没有 ^ 的电荷；避免把 H2O 的数字当电荷。
                        flushRoman()
                        out.append("^{").append(digits)
                            .append(if (sign == '−') '-' else sign)
                            .append('}')
                        i = end + 1
                    } else {
                        roman.append("_{").append(digits).append('}')
                        i = end
                    }
                }

                c == '\\' -> {
                    flushRoman()
                    val command = Regex("""\\[A-Za-z]+|\\.?""").find(source, i)
                    if (command != null) {
                        out.append(command.value)
                        i = command.range.last + 1
                    } else {
                        out.append(c)
                        i++
                    }
                }

                else -> {
                    roman.append(c)
                    i++
                }
            }
        }
        flushRoman()
        return out.toString().trim()
    }

    private fun isSubscriptPosition(source: String, index: Int): Boolean {
        if (index == 0) return false
        val previous = source[index - 1]
        return previous.isLetter() || previous == ')' || previous == ']'
    }

    private fun isChargePosition(source: String, index: Int, sign: Char): Boolean {
        if (index == 0) return false
        val previous = source[index - 1]
        if (!previous.isLetter() && previous != ')' && previous != ']') return false
        // 紧贴原子/基团且后面是空白、结尾或右括号时才是电荷；"H2+O2" 中的 + 仍是反应加号。
        val next = source.getOrNull(index + 1)
        return next == null || next.isWhitespace() || next == ')' || next == ']' || next == ',' || next == ';'
    }

    private fun readScriptArgument(source: String, start: Int): Pair<String, Int> {
        if (start >= source.length) return "" to start
        if (source[start] == '{') {
            val close = findMatchingBrace(source, start) ?: return source.substring(start + 1) to source.length
            return source.substring(start + 1, close) to (close + 1)
        }
        var end = start
        if (source[end].isDigit()) {
            while (end < source.length && source[end].isDigit()) end++
            if (end < source.length && (source[end] == '+' || source[end] == '-' || source[end] == '−')) {
                end++
            }
        } else {
            if (source[end] == '+' || source[end] == '-' || source[end] == '−') end++
            else end++
        }
        return source.substring(start, end) to end
    }

    private fun convertPu(source: String): String {
        // 保留单位里已经写好的 LaTeX（例如 \frac{kJ}{mol}），只把普通纯文本包进直立字体。
        if (source.contains('\\')) return source.trim()
        val escaped = buildString {
            for (c in source.trim()) {
                when (c) {
                    ' ' -> append("\\ ")
                    '%', '#', '&', '_' -> append('\\').append(c)
                    else -> append(c)
                }
            }
        }
        return "\\mathrm{$escaped}"
    }

    private fun replaceBracedCommand(source: String, command: String, transform: (String) -> String): String {
        if (!source.contains(command)) return source
        val out = StringBuilder(source.length)
        var cursor = 0
        while (cursor < source.length) {
            val index = source.indexOf(command, cursor)
            if (index < 0) {
                out.append(source, cursor, source.length)
                break
            }
            val brace = index + command.length
            if (brace >= source.length || source[brace] != '{' || (index > 0 && source[index - 1] == '\\')) {
                out.append(source, cursor, brace)
                cursor = brace
                continue
            }
            val close = findMatchingBrace(source, brace)
            if (close == null) {
                out.append(source, cursor, source.length)
                break
            }
            out.append(source, cursor, index)
            out.append(transform(source.substring(brace + 1, close)))
            cursor = close + 1
        }
        return out.toString()
    }

    /** 返回与 [openBrace] 配对的右花括号下标；忽略反斜杠转义的括号。 */
    private fun findMatchingBrace(source: String, openBrace: Int): Int? {
        var depth = 0
        var i = openBrace
        while (i < source.length) {
            when (source[i]) {
                '\\' -> {
                    i += 2
                    continue
                }

                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return null
    }
}
