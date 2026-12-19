package com.teosinte.chatdeepseek.ui.markdown

internal data class FenceSpec(val character: Char, val length: Int)

private val FENCE_OPEN = Regex("""^( {0,3})(`{3,}|~{3,})(.*)$""")
private val FENCE_CLOSE = Regex("""^ {0,3}(`{3,}|~{3,})[ \t]*$""")

/** 仅识别 CommonMark 顶层语法所需的围栏开始行；info string 中的反引号不构成合法反引号围栏。 */
internal fun parseFenceOpening(line: String): FenceSpec? {
    val match = FENCE_OPEN.matchEntire(line.trimEnd('\r')) ?: return null
    val run = match.groupValues[2]
    val info = match.groupValues[3]
    if (run[0] == '`' && info.contains('`')) return null
    return FenceSpec(run[0], run.length)
}

internal fun isFenceClosing(line: String, spec: FenceSpec): Boolean {
    val match = FENCE_CLOSE.matchEntire(line.trimEnd('\r')) ?: return false
    val run = match.groupValues[1]
    return run[0] == spec.character && run.length >= spec.length
}

internal fun leadingSpaces(line: String): Int {
    var count = 0
    var i = 0
    while (i < line.length) {
        when (line[i]) {
            ' ' -> count++
            '\t' -> count += 4
            else -> return count
        }
        i++
    }
    return count
}

/** 删除最多 [max] 列的行首缩进，用于脚注定义的续行。 */
internal fun stripIndent(line: String, max: Int = 4): String {
    var removed = 0
    var i = 0
    while (i < line.length && removed < max) {
        when (line[i]) {
            ' ' -> {
                removed++
                i++
            }

            '\t' -> {
                removed += 4
                i++
            }

            else -> break
        }
    }
    return line.substring(i)
}
