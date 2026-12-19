package com.teosinte.chatdeepseek.ui.settings

/**
 * API Key 会放进 HTTP Authorization 头，因此只接受可见 ASCII 字符。
 * 不强制 `sk-` 前缀：官方文档没有把该前缀声明为校验规则。
 */
object ApiKeyInputValidator {
    fun validate(raw: String): ApiKeyInputError? {
        val key = raw.trim()
        return when {
            key.isEmpty() -> ApiKeyInputError.BLANK
            key.any { it.code !in 0x21..0x7E } -> ApiKeyInputError.INVALID_CHARACTERS
            else -> null
        }
    }
}
