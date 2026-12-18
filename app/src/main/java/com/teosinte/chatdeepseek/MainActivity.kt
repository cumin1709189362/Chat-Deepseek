package com.teosinte.chatdeepseek

import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import com.teosinte.chatdeepseek.databinding.ActivityMainBinding

/**
 * 阶段 A 的 View 体系宿主：只负责主题、布局骨架、键盘/系统栏避让和占位反馈。
 * 对话、设置、附件与历史分别留到后续阶段接入，不在这里伪造业务结果。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySafeAreaAndImeInsets()
        bindStageAPlaceholders()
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

    private fun bindStageAPlaceholders() {
        binding.historyButton.setOnClickListener {
            showPlaceholder(R.string.history_coming_soon)
        }
        binding.newChatButton.setOnClickListener {
            showPlaceholder(R.string.new_chat_coming_soon)
        }
        binding.settingsButton.setOnClickListener {
            showPlaceholder(R.string.settings_coming_soon)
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

    private fun showPlaceholder(@StringRes messageRes: Int) {
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
    }
}
