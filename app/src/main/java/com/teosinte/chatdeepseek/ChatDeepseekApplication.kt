package com.teosinte.chatdeepseek

import android.app.Application
import com.teosinte.chatdeepseek.data.api.DeepSeekApi
import com.teosinte.chatdeepseek.data.settings.SettingsRepository

/**
 * 应用级依赖的最小宿主：设置与网络客户端在整个进程内复用，
 * 避免 MainActivity 与 SettingsActivity 各自持有不同副本。
 */
class ChatDeepseekApplication : Application() {

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(applicationContext)
    }

    val deepSeekApi: DeepSeekApi by lazy {
        DeepSeekApi()
    }
}
