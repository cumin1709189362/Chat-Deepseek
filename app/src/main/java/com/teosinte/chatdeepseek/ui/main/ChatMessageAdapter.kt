package com.teosinte.chatdeepseek.ui.main

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.text.Spanned
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.teosinte.chatdeepseek.R
import com.teosinte.chatdeepseek.databinding.ItemMessageAssistantBinding
import com.teosinte.chatdeepseek.databinding.ItemMessageUserBinding
import com.teosinte.chatdeepseek.data.api.ChatRole
import io.noties.markwon.ext.tables.TableAwareMovementMethod
import java.io.Closeable

/**
 * 消息列表适配器。整份消息只在发送、完成或旋转恢复时做一次 DiffUtil；
 * 流式阶段通过 [updateStreamingContent] 只刷新最后一条 AI 消息的 payload。
 */
class ChatMessageAdapter(
    private val markdownRenderer: ChatMarkdownRenderer,
    private val onAssistantContentHeightChanged: () -> Unit = {},
) : RecyclerView.Adapter<RecyclerView.ViewHolder>(), Closeable {

    private val items = mutableListOf<ChatMessage>()

    init {
        setHasStableIds(true)
    }

    override fun getItemCount(): Int = items.size

    override fun getItemId(position: Int): Long = items[position].id

    override fun getItemViewType(position: Int): Int = when (items[position].role) {
        ChatRole.USER -> VIEW_TYPE_USER
        ChatRole.ASSISTANT -> VIEW_TYPE_ASSISTANT
    }

    /** 用于结构性变更（新增消息、完成/失败、恢复界面）；不用于每个流式 token。 */
    fun submitMessages(messages: List<ChatMessage>) {
        if (messages == items) return
        val old = items.toList()
        val new = messages.toList()
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = old.size
            override fun getNewListSize(): Int = new.size
            override fun areItemsTheSame(oldPosition: Int, newPosition: Int): Boolean =
                old[oldPosition].id == new[newPosition].id

            override fun areContentsTheSame(oldPosition: Int, newPosition: Int): Boolean =
                old[oldPosition] == new[newPosition]
        }, false)

        items.clear()
        items.addAll(new)
        diff.dispatchUpdatesTo(this)
    }

    /**
     * 仅修改指定 AI 消息的内容并通知单条 payload，不提交新列表、不调用 notifyDataSetChanged。
     * 若完成/失败状态已先到达，则忽略迟到的流式快照，避免旧内容覆盖最终答案。
     */
    fun updateStreamingContent(messageId: Long, content: String): Boolean {
        val index = items.indexOfFirst { it.id == messageId }
        if (index < 0) return false
        val current = items[index]
        if (current.role != ChatRole.ASSISTANT ||
            current.status != ChatMessageStatus.STREAMING ||
            current.content == content
        ) {
            return false
        }
        items[index] = current.copy(content = content)
        notifyItemChanged(index, PAYLOAD_STREAMING_CONTENT)
        return true
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_USER -> UserMessageHolder(
                ItemMessageUserBinding.inflate(inflater, parent, false),
            )

            else -> AssistantMessageHolder(
                ItemMessageAssistantBinding.inflate(inflater, parent, false),
                markdownRenderer,
                onAssistantContentHeightChanged,
            )
        }
    }

    override fun close() {
        markdownRenderer.close()
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        bind(holder, items[position])
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: MutableList<Any>,
    ) {
        // payload 分支仍只针对当前 item 做局部绑定；不需要整表 diff 或 notifyDataSetChanged。
        bind(holder, items[position])
    }

    private fun bind(holder: RecyclerView.ViewHolder, message: ChatMessage) {
        when (holder) {
            is UserMessageHolder -> holder.bind(message)
            is AssistantMessageHolder -> holder.bind(message)
        }
    }

    private class UserMessageHolder(
        private val binding: ItemMessageUserBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(message: ChatMessage) {
            // 用户消息保持纯文本，不解析 Markdown 语法。
            binding.userMessageText.text = message.content
        }
    }

    private class AssistantMessageHolder(
        private val binding: ItemMessageAssistantBinding,
        private val markdownRenderer: ChatMarkdownRenderer,
        private val onContentHeightChanged: () -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            // 表格单元格里的链接需要专用 MovementMethod；普通链接仍由 Markwon 的 LinkSpan 交给系统打开。
            binding.assistantMessageText.movementMethod = TableAwareMovementMethod.create()
            binding.assistantMessageText.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop) onContentHeightChanged()
            }
        }

        fun bind(message: ChatMessage) {
            val context = binding.root.context
            val hasContent = message.content.isNotEmpty()
            val placeholder = when {
                hasContent -> null
                message.status == ChatMessageStatus.STREAMING -> context.getString(
                    if (message.usedThinking) R.string.chat_thinking else R.string.chat_answering,
                )

                message.status == ChatMessageStatus.COMPLETE -> context.getString(R.string.chat_empty_response)
                else -> null
            }

            if (hasContent) {
                // 先设置基础文字颜色，再让 Markwon 只覆盖链接、代码等需要强调的 Span。
                binding.assistantMessageText.setTextColor(
                    ContextCompat.getColor(context, R.color.chat_assistant_text),
                )
                binding.assistantMessageText.visibility = View.VISIBLE
                val rendered: Spanned = try {
                    markdownRenderer.render(
                        messageId = message.id,
                        markdown = message.content,
                        streaming = message.status == ChatMessageStatus.STREAMING,
                    )
                } catch (t: Throwable) {
                    // 单个异常公式/畸形扩展不能拖垮对话页；保留完整纯文本作为最后的安全网。
                    android.util.Log.w("ChatMarkdown", "Markdown rendering failed; falling back to plain text", t)
                    android.text.SpannableStringBuilder(message.content)
                }
                markdownRenderer.setParsedMarkdown(binding.assistantMessageText, rendered)
            } else {
                val shownText = placeholder.orEmpty()
                binding.assistantMessageText.text = shownText
                binding.assistantMessageText.visibility = if (shownText.isNotEmpty()) View.VISIBLE else View.GONE
                binding.assistantMessageText.setTextColor(
                    ContextCompat.getColor(context, R.color.chat_text_secondary),
                )
            }

            val failure = message.failure
            if (failure != null) {
                binding.assistantErrorText.setText(failure.messageRes())
                binding.assistantErrorText.visibility = View.VISIBLE
            } else {
                binding.assistantErrorText.visibility = View.GONE
            }
        }
    }

    private companion object {
        const val VIEW_TYPE_USER = 1
        const val VIEW_TYPE_ASSISTANT = 2
        const val PAYLOAD_STREAMING_CONTENT = "streaming_content"
    }
}
