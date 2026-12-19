package com.teosinte.chatdeepseek

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.teosinte.chatdeepseek.databinding.ActivityMainBinding
import com.teosinte.chatdeepseek.ui.main.ChatFailure
import com.teosinte.chatdeepseek.ui.main.ChatMarkdown
import com.teosinte.chatdeepseek.ui.main.ChatMessage
import com.teosinte.chatdeepseek.ui.main.ChatMessageAdapter
import com.teosinte.chatdeepseek.ui.main.MainEvent
import com.teosinte.chatdeepseek.ui.main.MainUiState
import com.teosinte.chatdeepseek.ui.main.MainViewModel
import com.teosinte.chatdeepseek.ui.main.StreamingContentUpdate
import com.teosinte.chatdeepseek.ui.main.messageRes
import kotlinx.coroutines.launch

/**
 * 主页宿主：负责主题、系统栏/IME 避让、消息列表与输入控件的 View 绑定；
 * 对话状态和流式请求由 [MainViewModel] 管理。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private lateinit var chatAdapter: ChatMessageAdapter
    private var renderingThinking = false
    private var renderingDraft = false
    private var lastSubmittedMessages: List<ChatMessage>? = null
    private var isNearBottom = true
    private var scrollScheduled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySafeAreaAndImeInsets()
        setupMessageList()
        bindUiActions()
        bindThinkingMode()
        observeViewModel()
    }

    /**
     * 背景延伸至系统栏与键盘下方，内容则避开状态栏、刘海、导航栏和输入法。
     * 底部同时存在导航栏和 IME inset 时取较大值，避免两者叠加造成双倍留白。
     */
    private fun applySafeAreaAndImeInsets() {
        val root = binding.root
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, windowInsets ->
            val safeDrawing = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())

            view.updatePadding(
                left = safeDrawing.left,
                top = safeDrawing.top,
                right = safeDrawing.right,
                bottom = maxOf(safeDrawing.bottom, ime.bottom),
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun setupMessageList() {
        chatAdapter = ChatMessageAdapter(
            markdownRenderer = ChatMarkdown.create(this),
            onAssistantContentHeightChanged = {
                if (isNearBottom) scheduleScrollToBottom()
            },
        )
        binding.messageList.layoutManager = LinearLayoutManager(this)
        binding.messageList.adapter = chatAdapter
        // 流式只刷新最后一条的 payload；关闭 ItemAnimator 避免整项交叉淡入或位移动画。
        binding.messageList.itemAnimator = null
        binding.messageList.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (dx != 0 || dy != 0) {
                    setNearBottom(!recyclerView.canScrollVertically(1))
                }
            }

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    setNearBottom(!recyclerView.canScrollVertically(1))
                }
            }
        })
        // 输入框随多行草稿增高或键盘出现时，列表视口会变化；仅当仍处于跟随状态才贴底。
        binding.messageList.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            val viewportChanged = (right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)
            if (viewportChanged && isNearBottom) scheduleScrollToBottom()
        }
    }

    private fun bindUiActions() {
        binding.historyButton.setOnClickListener {
            showPlaceholder(R.string.history_coming_soon)
        }
        binding.newChatButton.setOnClickListener {
            showPlaceholder(R.string.new_chat_coming_soon)
        }
        binding.settingsButton.setOnClickListener {
            openSettings()
        }
        binding.addButton.setOnClickListener {
            showPlaceholder(R.string.attachment_coming_soon)
        }
        binding.sendButton.setOnClickListener {
            viewModel.sendMessage()
        }
        binding.scrollToBottomButton.setOnClickListener {
            // 这是用户的显式操作，恢复跟随并立即滚回最新消息。
            setNearBottom(true)
            if (chatAdapter.itemCount > 0) {
                binding.messageList.scrollToPosition(chatAdapter.itemCount - 1)
            }
            scheduleScrollToBottom()
        }

        binding.messageInput.doAfterTextChanged { text ->
            if (!renderingDraft) viewModel.onDraftChanged(text?.toString().orEmpty())
        }
        binding.sendButton.isEnabled = false
    }

    /** 主页 Chip 与设置页“思考模式”开关读写同一个 DataStore 值。 */
    private fun bindThinkingMode() {
        binding.deepThinkChip.setOnCheckedChangeListener { _, checked ->
            if (!renderingThinking) viewModel.setThinkingEnabled(checked)
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::renderChatState) }
                launch { viewModel.streamingUpdates.collect(::handleStreamingUpdate) }
                launch { viewModel.thinkingEnabled.collect(::renderThinkingMode) }
                launch { viewModel.events.collect(::handleEvent) }
            }
        }
    }

    private fun renderChatState(state: MainUiState) {
        if (binding.messageInput.text.toString() != state.draft) {
            renderingDraft = true
            binding.messageInput.setText(state.draft)
            binding.messageInput.setSelection(state.draft.length)
            renderingDraft = false
        }
        binding.sendButton.isEnabled = state.draft.isNotBlank() && !state.isStreaming
        binding.welcomeContainer.isVisible = state.messages.isEmpty()

        if (state.messages !== lastSubmittedMessages) {
            val previousMessages = lastSubmittedMessages
            val hasNewMessages = previousMessages == null || state.messages.size > previousMessages.size
            lastSubmittedMessages = state.messages
            if (hasNewMessages) {
                // 首次进入/恢复，或用户主动发送新消息时，回到最新位置。
                isNearBottom = true
            }
            chatAdapter.submitMessages(state.messages)
            if (hasNewMessages && state.messages.isNotEmpty()) {
                binding.messageList.scrollToPosition(chatAdapter.itemCount - 1)
            }
            if (isNearBottom) {
                scheduleScrollToBottom()
            }
            updateScrollAffordance()
        }
    }

    private fun handleStreamingUpdate(update: StreamingContentUpdate) {
        if (chatAdapter.updateStreamingContent(update.messageId, update.content)) {
            if (isNearBottom) scheduleScrollToBottom()
        }
    }

    private fun renderThinkingMode(enabled: Boolean) {
        if (binding.deepThinkChip.isChecked != enabled) {
            renderingThinking = true
            binding.deepThinkChip.isChecked = enabled
            renderingThinking = false
        }
    }

    private fun setNearBottom(value: Boolean) {
        isNearBottom = value
        updateScrollAffordance()
    }

    private fun updateScrollAffordance() {
        binding.scrollToBottomButton.isVisible = !isNearBottom && chatAdapter.itemCount > 0
    }

    /**
     * 跟随滚动按动画帧合并；若本次回调发生在内容重新布局之前，则顺延到下一帧，
     * scrollBy 会自然夹紧到列表底部，不重建任何 TextView 或整份消息列表。
     */
    private fun scheduleScrollToBottom() {
        if (!isNearBottom || scrollScheduled || chatAdapter.itemCount == 0) return
        scrollScheduled = true
        val list = binding.messageList
        list.postOnAnimation {
            scrollScheduled = false
            if (!isNearBottom || chatAdapter.itemCount == 0) return@postOnAnimation
            if (list.isLayoutRequested) {
                // 新内容尚未完成测量/布局，下一帧再取当前总高度并滚动。
                scheduleScrollToBottom()
                return@postOnAnimation
            }
            list.scrollBy(0, list.computeVerticalScrollRange())
        }
    }

    private fun handleEvent(event: MainEvent) {
        when (event) {
            MainEvent.ThinkingSaveFailed -> {
                Toast.makeText(this, R.string.settings_snackbar_thinking_save_failed, Toast.LENGTH_SHORT).show()
            }

            MainEvent.ApiKeyRequired -> {
                Snackbar.make(binding.root, R.string.chat_need_api_key, Snackbar.LENGTH_LONG)
                    .setAction(R.string.chat_go_to_settings) { openSettings() }
                    .show()
            }

            MainEvent.SettingsReadFailed -> {
                Snackbar.make(binding.root, R.string.chat_settings_read_failed, Snackbar.LENGTH_LONG).show()
            }

            is MainEvent.ChatFailed -> showChatFailure(event.failure)
        }
    }

    private fun showChatFailure(failure: ChatFailure) {
        Snackbar.make(binding.root, failure.messageRes(), Snackbar.LENGTH_LONG).show()
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun onDestroy() {
        if (::chatAdapter.isInitialized) chatAdapter.close()
        super.onDestroy()
    }

    private fun showPlaceholder(@StringRes messageRes: Int) {
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
    }
}
