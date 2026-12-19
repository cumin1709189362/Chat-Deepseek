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
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.teosinte.chatdeepseek.databinding.ActivityMainBinding
import com.teosinte.chatdeepseek.ui.main.MainEvent
import com.teosinte.chatdeepseek.ui.main.MainViewModel
import kotlinx.coroutines.launch

/**
 * 主页宿主：负责主题、布局骨架、键盘/系统栏避让，以及进入设置页和同步思考模式。
 * 对话、附件与历史仍留到后续阶段接入，不在这里伪造业务结果。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private var renderingThinking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySafeAreaAndImeInsets()
        bindUiActions()
        bindThinkingMode()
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

    private fun bindUiActions() {
        binding.historyButton.setOnClickListener {
            showPlaceholder(R.string.history_coming_soon)
        }
        binding.newChatButton.setOnClickListener {
            showPlaceholder(R.string.new_chat_coming_soon)
        }
        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.addButton.setOnClickListener {
            showPlaceholder(R.string.attachment_coming_soon)
        }
        binding.sendButton.setOnClickListener {
            showPlaceholder(R.string.chat_coming_soon)
        }

        binding.messageInput.doAfterTextChanged { text ->
            binding.sendButton.isEnabled = !text.isNullOrBlank()
        }
        binding.sendButton.isEnabled = !binding.messageInput.text.isNullOrBlank()
    }

    /** 主页 Chip 与设置页“思考模式”开关读写同一个 DataStore 值。 */
    private fun bindThinkingMode() {
        binding.deepThinkChip.setOnCheckedChangeListener { _, checked ->
            if (!renderingThinking) viewModel.setThinkingEnabled(checked)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.thinkingEnabled.collect { enabled ->
                        if (binding.deepThinkChip.isChecked != enabled) {
                            renderingThinking = true
                            binding.deepThinkChip.isChecked = enabled
                            renderingThinking = false
                        }
                    }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            MainEvent.ThinkingSaveFailed -> {
                                Toast.makeText(this@MainActivity, R.string.settings_snackbar_thinking_save_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun showPlaceholder(@StringRes messageRes: Int) {
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
    }
}
