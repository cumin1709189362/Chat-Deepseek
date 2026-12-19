package com.teosinte.chatdeepseek.ui.main

import android.content.Context
import androidx.core.content.ContextCompat
import com.teosinte.chatdeepseek.R
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.core.MarkwonTheme

/**
 * Markwon 仅用于 AI 文本的 Markdown 解析与 Span 生成；用户气泡继续直接设置纯文本。
 * 颜色从当前 Activity 的日/夜资源读取，因此系统切换深色模式重建 Activity 后会同步更新。
 */
object ChatMarkdown {

    fun create(context: Context): Markwon {
        val linkColor = ContextCompat.getColor(context, R.color.chat_accent)
        val quoteColor = ContextCompat.getColor(context, R.color.chat_deep_think_unselected)
        val listColor = ContextCompat.getColor(context, R.color.chat_text_secondary)
        val assistantText = ContextCompat.getColor(context, R.color.chat_assistant_text)
        val codeBackground = ContextCompat.getColor(context, R.color.chat_surface_variant)
        val outline = ContextCompat.getColor(context, R.color.chat_outline)

        return Markwon.builder(context)
            .usePlugin(object : AbstractMarkwonPlugin() {
                override fun configureTheme(builder: MarkwonTheme.Builder) {
                    builder
                        .linkColor(linkColor)
                        .isLinkUnderlined(true)
                        .blockQuoteColor(quoteColor)
                        .listItemColor(listColor)
                        .codeTextColor(assistantText)
                        .codeBlockTextColor(assistantText)
                        .codeBackgroundColor(codeBackground)
                        .codeBlockBackgroundColor(codeBackground)
                        .thematicBreakColor(outline)
                }
            })
            .build()
    }
}
