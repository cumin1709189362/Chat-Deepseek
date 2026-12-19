package com.teosinte.chatdeepseek.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.teosinte.chatdeepseek.ChatDeepseekApplication
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 主页只管理已进入阶段 B 的跨页面状态：思考模式与设置页共用同一持久化来源。 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as ChatDeepseekApplication).settingsRepository

    private val _thinkingEnabled = MutableStateFlow(false)
    val thinkingEnabled = _thinkingEnabled.asStateFlow()

    private val _events = MutableSharedFlow<MainEvent>(extraBufferCapacity = 2)
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.settings
                .map { it.thinkingEnabled }
                .distinctUntilChanged()
                .collect { _thinkingEnabled.value = it }
        }
    }

    /** 先更新 Chip 的选中态，再写入 DataStore；写入失败时回滚，避免界面显示未保存的模式。 */
    fun setThinkingEnabled(enabled: Boolean) {
        val previous = _thinkingEnabled.value
        if (previous == enabled) return
        _thinkingEnabled.value = enabled
        viewModelScope.launch {
            try {
                repository.setThinkingEnabled(enabled)
            } catch (_: Exception) {
                _thinkingEnabled.compareAndSet(enabled, previous)
                _events.tryEmit(MainEvent.ThinkingSaveFailed)
            }
        }
    }
}

sealed interface MainEvent {
    data object ThinkingSaveFailed : MainEvent
}
