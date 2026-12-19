# Chat Deepseek · Android 原生对话客户端

使用 **Kotlin + 传统 XML View + Material Components（Material 3 主题）+ ViewBinding + MVVM** 的 Android 对话 App。工程按阶段交付，当前完成 **阶段 A（工程初始化与基础资源）** 和 **阶段 B（设置页与 API 管理）的自动化范围**；尚未实现真正的聊天发送、流式接收、附件或会话历史。

## 当前完成范围

### 阶段 A：工程与主页面

- Android 工程可独立构建，包名 `com.teosinte.chatdeepseek`，`minSdk 31`、`targetSdk 37`、`compileSdk 37`。
- 移除工作区里与此前约定冲突的 Jetpack Compose 原型，所有界面改为 XML View；保留并重绘可用的矢量资源。
- 基础 Theme 使用 `Theme.Material3.DayNight.NoActionBar`，跟随系统深色模式选用 `values-night`，不提供 App 内手动开关。
- 已定义背景、表面、描边、主/次文字、按钮强调色、用户气泡、AI 文字、错误和遮罩等日/夜颜色。用户与 AI 的指定色值已单独设置为颜色令牌，留给阶段 C 的气泡使用。
- `MiSans-Regular.ttf` 已接入基础 Theme、TextView 样式、标题、问候语、输入框、设置页与按钮文本；当前所有界面文字都使用 Regular，不合成粗体。
- 主页面顶栏包含历史按钮、标题、新会话、设置；中部为欢迎空状态；底部输入卡片包含多行输入、深度思考 Chip、加号和发送。历史、新会话、加号、发送仍是占位提示；“深度思考”已与设置页的思考模式共用持久化状态。设置齿轮进入真正的设置页。
- “深度思考”使用 Material Filter Chip，位于输入卡片底部操作区左侧，不恢复独立搜索按钮。未选中时图标/文字为中性灰，选中时与品牌色一致；视觉高度 `36dp`、全圆角 `18dp`，从卡片左侧内收 `16dp`，透明触控区保持 `48dp` 并与右侧按钮中心对齐。
- “深度思考”未选中底板与输入卡片共用 `chat_composer_surface`（日间 `#FFFDF9`、夜间 `#1B2026`）；选中底板仍为 `chat_brand_container`（日间 `#F7E5DF`、夜间 `#302520`）。该 Chip 的专用 `materialThemeOverlay` 关闭了 `elevationOverlayEnabled`，避免继承输入卡片的 `2dp` elevation 后，Material 对等于 `colorSurface` 的未选中底色再叠加 `colorPrimary`（橙/砖红）elevation overlay；未修改全局主题、selector、圆角、边框、图标、文字和点击态。
- 输入卡片使用 `24dp` 圆角背景与 `1dp` 描边，在安全区之上保留 `20dp` 底部间距；根布局同时读取 `systemBars + displayCutout` 与 `ime` inset，底部取较大值，输入卡片避开键盘与系统栏。
- 水波纹保持有界、低透明度：顶栏图标与“+”使用 `48dp` 触控区内的 `40dp` 圆形 ripple；发送按钮限制在内部 `40dp` 圆形；深度思考 Chip 使用约 7–10% 的淡色品牌 ripple。退出淡出 `100ms`。
- API Key、提示词、开关与余额状态没有任何测试假数据。`.gitignore` 覆盖构建产物、本机配置、IDE 文件、日志与签名材料；`allowBackup=false`，并通过 `data_extraction_rules` 排除云备份与设备迁移。

### 阶段 B：设置页与 API 管理

- 设置入口是主页右上角齿轮；`SettingsActivity` 使用 XML View、ViewBinding、`SettingsViewModel` 与 `StateFlow`，不依赖 Compose。
- **余额置顶卡片**：进入设置页立即查询；页面停留在前台时每 `60s` 自动刷新；点击整张余额卡片立即刷新，失败后点击即重试。状态包括未设置 Key、加载中、已有余额/后台刷新中、失败重试，以及无可用余额提示。展示 `total_balance`；多币种按 CNY → `¥`、USD → `$`、其他显示币种代码，金额保持接口返回的字符串，不经过浮点数。
- **API Key**：密码输入框默认遮罩，可切换显示；保存时去掉首尾空白，只接受可见 ASCII，不强制 `sk-` 前缀。保存后立即用该 Key 请求余额；也可清除本地 Key，清除前有确认对话框。“仅保存在本机”指不发送到除 DeepSeek 接口以外的位置；Key 随 `Authorization: Bearer` 头发送到官方 `https://api.deepseek.com` 接口。
- **API Key 存储**：Key 不写入 DataStore、不写日志，也不进入版本控制。使用 Android Keystore 中不可导出的 AES-256-GCM 密钥加密，应用私有 SharedPreferences 只保存密文与随机 nonce；清除时同时删除密文和 Keystore 别名。备份与设备迁移已在 Manifest 中关闭/排除。
- **默认提示词**：多行输入，显式点击“保存提示词”后写入 Preferences DataStore；作为后续对话的 System Prompt，保存前去掉首尾空白。“有未保存的修改/已保存”状态可见。当前不会发送到任何接口，阶段 C 才会进入请求。
- **网络搜索模式**：默认开启，切换后立即保存；在未来的 Chat Completions 请求中开启表示在 `tools` 中声明 `{"type":"deepseek_web_search"}`，关闭表示不声明该工具。
- **思考模式**：默认关闭，切换后立即保存；主页“深度思考” Chip 与设置页开关同步。开启时对外请求参数为 `reasoning_effort: "low"`，关闭时为 `reasoning_effort: "none"`。**官方接口没有 `off` 这个合法值**，因此 `off` 仅作为界面语义，网络值映射为 `none`。默认值、映射与模型名 `deepseek-flash` 集中在 `AppSettings`。
- **对话选项布局**：卡片内只保留“网络搜索”“思考模式”两行标题与右侧开关；每行最小高度 `48dp` 并垂直居中，卡片内部上下 padding 为 `4dp`，分隔线不再带上下留白。原来的两段说明文字及对应字符串资源已删除，开关状态、颜色与保存逻辑未改。
- 设置页与主页采用同一进程级 `SettingsRepository`、`DeepSeekApi`；页面重新进入或旋转时，提示词和 Key 草稿由 ViewModel 保留，尚未保存的输入不会被服务端旧值覆盖。
- **阶段边界**：阶段 B 实际调用的是官方余额接口，用来验证 Key 与刷新余额；真正的 `POST /chat/completions` 对话发送、SSE 流式解析、System Prompt 注入和搜索/思考参数随请求发出要等阶段 C 接入。目前没有聊天界面，也没有用真实 Key 消耗 Token 做测试。

接口依据为 2026-12-19 查阅的 DeepSeek 官方文档：余额接口 [`GET /user/balance`](https://api-docs.deepseek.com/zh-cn/api/get-user-balance/)、[Chat Completions](https://api-docs.deepseek.com/zh-cn/api/create-chat-completion/)、[思考模式](https://api-docs.deepseek.com/zh-cn/guides/thinking_mode/)、[联网工具](https://api-docs.deepseek.com/zh-cn/guides/web_tools/)。官方接口可能更新，接入真实 Key 前请再次核对。

尚未用真实 API Key 在真机或模拟器上验证余额、Keystore、网络切换与日/夜外观；自动化验证范围见下文。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 | Kotlin（由 AGP 9.5 内置 Kotlin 支持编译） |
| UI | XML View、ConstraintLayout、RecyclerView、Material Components |
| 绑定 | ViewBinding（`viewBinding = true`） |
| 主题 | Material 3 DayNight + `values` / `values-night` 资源 |
| 状态 | AndroidX ViewModel、Kotlin Coroutines、StateFlow / SharedFlow |
| 存储 | Preferences DataStore（非敏感设置）；Android Keystore + AES-256-GCM（API Key） |
| 网络 | OkHttp 5.5.1；目前只有非流式余额接口，SSE 在阶段 C 接入 |
| 构建 | Gradle 9.6.0、AGP 9.5.0、JDK 17 字节码（本机用 Android Studio 自带 JDK 25 验证） |

## 目录

```text
app/src/main/java/com/teosinte/chatdeepseek/
├─ ChatDeepseekApplication.kt   # 进程级仓库与 API 客户端
├─ MainActivity.kt              # 主页、输入卡片、设置入口、Chip 同步
├─ SettingsActivity.kt          # 设置页只绑定状态与用户操作
├─ data/
│  ├─ api/                      # 余额响应模型、解析、OkHttp 客户端
│  └─ settings/                 # AppSettings、DataStore 仓库、Keystore 加密存储
└─ ui/
   ├─ main/MainViewModel.kt
   └─ settings/                 # SettingsViewModel、UiState、余额/输入校验
app/src/main/res/
├─ layout/activity_main.xml
├─ layout/activity_settings.xml
├─ values/                      # 日间颜色、Theme、尺寸、样式、字符串
├─ values-night/                # 夜间颜色与系统栏外观
├─ color/                       # 状态色、按钮、输入框描边 selector
├─ drawable/                    # 按钮/余额卡片背景、矢量图标、临时启动图标
├─ font/misans_regular.ttf
└─ xml/data_extraction_rules.xml
app/src/test/                   # JVM 单元测试（解析、HTTP、参数映射、格式化、校验）
app/src/androidTest/            # 阶段 A 控件/颜色检查；只编译，未执行
design-assets/fonts/MiSans-Light.ttf  # 保留原始 Light 字体，暂不打包、不使用
```

### 字体约定

- Android `res/font` **只接受小写字母、数字和下划线**。已把 `MiSans-Regular.ttf` 重命名为 `misans_regular.ttf`，内容未改动；`MiSans-Light.ttf` 保留在 `design-assets/fonts/`，当前 APK 不包含它。
- 以后新增字重时命名示例：`misans_medium.ttf`、`misans_bold.ttf`，并同步更新样式与阶段说明。
- 仓库内未发现字体许可证文件；对外发布前需要确认 MiSans 的授权与再分发要求。

### 图标来源

- `ic_settings.xml`、`ic_add.xml`、`ic_send.xml`、`ic_arrow_back.xml` 使用 Material Icons 的对应路径（Apache 2.0），落地为本地 VectorDrawable。
- `ic_menu_minimal.xml`、`ic_new_chat.xml`、`ic_deepseek_whale.xml` 沿用工作区原有矢量资源，已把菜单/新会话图标改为中性路径并统一由主题 tint 着色。
- 启动图标为阶段 A 临时自绘图形，后续可替换为正式品牌图标。

## 构建与检查

在项目根目录执行（`JAVA_HOME` 指向本机可用的 JDK；当前环境为 Android Studio 自带 JBR）：

```powershell
$env:JAVA_HOME = 'D:\Android_Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest --console=plain
```

调试 APK：`app/build/outputs/apk/debug/app-debug.apk`。

- JVM 单元测试覆盖：余额响应解析、余额错误响应映射、MockWebServer 校验 `GET /user/balance` 与 `Authorization`、禁止携带认证头跟随重定向、思考/搜索/模型映射、金额与时间格式化、API Key 输入校验。
- `app/src/androidTest` 目前只编译，**未执行设备测试**。当前环境缺少 Android Emulator hypervisor 驱动，且按用户要求不自动启动无头模拟器。需要在真机/模拟器执行时：
  ```powershell
  .\gradlew.bat :app:connectedDebugAndroidTest
  ```
- 自动化检查不能证明真实账户余额可查、Keystore 在具体设备上可用或视觉细节符合预期；这些需要可用设备与真实 Key 的手动验证。

## 阶段状态

| 阶段 | 状态 | 说明 |
| --- | --- | --- |
| A 工程初始化与基础资源 | 已完成（自动化范围） | 主题、色板、字体、入口骨架、IME/安全区、构建与 Lint |
| B 设置页与 API 管理 | 已完成（自动化范围，待真实 Key/设备验证） | Key 加密保存、默认提示词、搜索/思考开关、真实余额查询与自动刷新状态 |
| C 基础对话与流式问答 | 未开始 | 将接入 `/chat/completions` 与 SSE；协议参数已核对，尚未实现聊天发送 |
| D 附件功能 | 未开始 | 需确认图片/文件处理与上传范围 |
| E 多会话与历史侧边栏 | 未开始 | 在该阶段引入 Room |
| F 深色模式全量审计 | 未开始 | 基础日/夜与设置页资源已就绪，全部页面完成后做完整穿行 |
| G 承接模型提问 | 未开始 | 需确认正式交互协议，先设计后实现 |
