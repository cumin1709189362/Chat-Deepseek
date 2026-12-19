# Chat Deepseek · Android 原生对话客户端

使用 **Kotlin + 传统 XML View + Material Components（Material 3 主题）+ ViewBinding + MVVM** 的 Android 对话 App。工程按阶段交付，当前完成 **阶段 A（工程初始化与基础资源）**、**阶段 B（设置页与 API 管理）** 和 **阶段 C（基础对话与流式问答）的自动化范围**；尚未实现附件或跨进程/多会话的持久化历史。

## 当前完成范围

### 阶段 A：工程与主页面

- Android 工程可独立构建，包名 `com.teosinte.chatdeepseek`，`minSdk 31`、`targetSdk 37`、`compileSdk 37`。
- 移除工作区里与此前约定冲突的 Jetpack Compose 原型，所有界面改为 XML View；保留并重绘可用的矢量资源。
- 基础 Theme 使用 `Theme.Material3.DayNight.NoActionBar`，跟随系统深色模式选用 `values-night`，不提供 App 内手动开关。
- 已定义背景、表面、描边、主/次文字、按钮强调色、用户气泡、AI 文字、错误和遮罩等日/夜颜色。用户与 AI 的指定色值已单独设置为颜色令牌，并已在阶段 C 的消息布局中使用。
- `MiSans-Regular.ttf` 已接入基础 Theme、TextView 样式、标题、问候语、输入框、设置页与按钮文本；当前所有界面文字都使用 Regular，不合成粗体。
- 主页面顶栏包含历史按钮、标题、新会话、设置；中部为欢迎空状态与消息列表；底部输入卡片包含多行输入、深度思考 Chip、加号和发送。历史、新会话、加号仍是占位提示；发送按钮已接入阶段 C 的真实流式对话；“深度思考”与设置页的思考模式共用持久化状态。设置齿轮进入真正的设置页。
- “深度思考”使用 Material Filter Chip，位于输入卡片底部操作区左侧，不恢复独立搜索按钮。未选中时图标/文字为中性灰，选中时与品牌色一致；视觉高度 `36dp`、全圆角 `18dp`，从卡片左侧内收 `16dp`，透明触控区保持 `48dp` 并与右侧按钮中心对齐。
- “深度思考”未选中底板与输入卡片共用 `chat_composer_surface`（日间 `#FFFDF9`、夜间 `#1B2026`）；选中底板仍为 `chat_brand_container`（日间 `#F7E5DF`、夜间 `#302520`）。该 Chip 的专用 `materialThemeOverlay` 关闭了 `elevationOverlayEnabled`，避免继承输入卡片的 `2dp` elevation 后，Material 对等于 `colorSurface` 的未选中底色再叠加 `colorPrimary`（橙/砖红）elevation overlay；未修改全局主题、selector、圆角、边框、图标、文字和点击态。
- 输入卡片使用 `24dp` 圆角背景与 `1dp` 描边，在安全区之上保留 `20dp` 底部间距；根布局同时读取 `systemBars + displayCutout` 与 `ime` inset，底部取较大值，输入卡片避开键盘与系统栏。
- 水波纹保持有界、低透明度：顶栏图标与“+”使用 `48dp` 触控区内的 `40dp` 圆形 ripple；发送按钮限制在内部 `40dp` 圆形；深度思考 Chip 使用约 7–10% 的淡色品牌 ripple。退出淡出 `100ms`。
- 没有任何测试假数据。`.gitignore` 覆盖构建产物、本机配置、IDE 文件、日志与签名材料；`allowBackup=false`，并通过 `data_extraction_rules` 排除云备份与设备迁移。

### 阶段 B：设置页与 API 管理

- 设置入口是主页右上角齿轮；`SettingsActivity` 使用 XML View、ViewBinding、`SettingsViewModel` 与 `StateFlow`，不依赖 Compose。
- **余额置顶卡片**：进入设置页立即查询；页面停留在前台时每 `60s` 自动刷新；点击整张余额卡片立即刷新，失败后点击即重试。状态包括未设置 Key、加载中、已有余额/后台刷新中、失败重试，以及无可用余额提示。展示 `total_balance`；多币种按 CNY → `¥`、USD → `$`、其他显示币种代码，金额保持接口返回的字符串，不经过浮点数。
- **API Key**：密码输入框默认遮罩，可切换显示；保存时去掉首尾空白，只接受可见 ASCII，不强制 `sk-` 前缀。保存后立即用该 Key 请求余额；也可清除本地 Key，清除前有确认对话框。“仅保存在本机”指不发送到除 DeepSeek 接口以外的位置；Key 随 `Authorization: Bearer` 头发送到官方 `https://api.deepseek.com` 接口。
- **API Key 存储**：Key 不写入 DataStore、不写日志，也不进入版本控制。使用 Android Keystore 中不可导出的 AES-256-GCM 密钥加密，应用私有 SharedPreferences 只保存密文与随机 nonce；清除时同时删除密文和 Keystore 别名。备份与设备迁移已在 Manifest 中关闭/排除。
- **默认提示词**：多行输入，显式点击“保存提示词”后写入 Preferences DataStore；保存前去掉首尾空白，“有未保存的修改/已保存”状态可见。内置默认提示词为“公式仅用基础 LaTeX，避免 `\ce`等冷门或复杂写法”。数据存储中尚未保存、保存为空或仅空白时自动使用该内置默认值；保存非空自定义内容后原样作为每次 Chat Completions 请求的首条 `system` 消息，不追加或覆盖内置规则。
- **网络搜索模式**：默认开启，切换后立即保存；Chat Completions 请求开启时在 `tools` 中声明 `{"type":"deepseek_web_search"}`，关闭时不声明该工具。
- **思考模式**：默认关闭，切换后立即保存；主页“深度思考” Chip 与设置页开关同步。开启时对外请求参数为 `reasoning_effort: "low"`，关闭时为 `reasoning_effort: "none"`。**官方接口没有 `off` 这个合法值**，因此 `off` 仅作为界面语义，网络值映射为 `none`。默认值、映射与模型名 `deepseek-flash` 集中在 `AppSettings`。
- **对话选项布局**：卡片内只保留“网络搜索”“思考模式”两行标题与右侧开关；每行最小高度 `48dp` 并垂直居中，卡片内部上下 padding 为 `4dp`，分隔线不再带上下留白。原来的两段说明文字及对应字符串资源已删除，开关状态、颜色与保存逻辑未改。
- 设置页与主页采用同一进程级 `SettingsRepository`、`DeepSeekApi`；页面重新进入或旋转时，提示词和 Key 草稿由 ViewModel 保留，尚未保存的输入不会被服务端旧值覆盖。
- 阶段 B 实际调用的是官方余额接口，用来验证 Key 与刷新余额；`POST /chat/completions`、SSE 流式解析、System Prompt 注入和搜索/思考参数随请求发出的能力在阶段 C 已接入，仍没有用真实 Key 消耗 Token 做自动化测试。

### 阶段 C：基础对话与流式问答

- 主页面 `messageList` 使用 RecyclerView + 自定义 `ChatMessageAdapter`（DiffUtil + 单条 payload），消息列表为空时仍显示原欢迎层；发送后切换到消息列表。消息、输入草稿与生成状态保存在 `MainViewModel`：旋转屏幕可保留，进程被系统回收或退出 App 后会丢失（阶段 E 再引入 Room）。
- **用户消息**：靠右显示为气泡，宽度随内容自适应并受最大宽度限制；使用 `bg_user_message_bubble.xml`，只有填充与 `18dp` 圆角、无描边。底板色为日间 `chat_user_bubble_background` `#F7E5DF`、夜间 `#1E3A5F`；文字为日间 `chat_user_bubble_text` `#D97757`、夜间 `#E6F0FF`。
- **AI 输出**：靠左显示，背景完全透明、无描边；文字使用日间 `chat_assistant_text` `#1F1F1F`、夜间 `#E8E8E8`，`16sp` MiSans Regular。生成中或失败时使用次要色/错误色显示简短状态，不改变正常回答文字颜色。
- **发送流程**：输入按非空校验后发送并清空输入框；如果未保存 API Key，会恢复未发送的草稿并通过 Snackbar 提供“去设置”入口。发送时先追加用户消息和 AI 占位项，再连接真实接口；回答期间发送按钮禁用（仍可继续输入下一条草稿），回答失败或结束即恢复。当前没有停止生成按钮、没有自动重试。
- **请求映射**：`POST https://api.deepseek.com/chat/completions`，`model: "deepseek-flash"`、`stream: true`。思考模式开启时 `reasoning_effort: "low"`，关闭时为 `"none"`（界面语义仍是 off，接口没有 off 值）。搜索开启时声明 `deepseek_web_search` 工具。默认提示词留空时使用内置 LaTeX 约束，自定义提示词原样使用；解析后的内容作为首条 system 消息，后续轮次按顺序携带之前的用户消息与已完成回答。
- **工具与历史的特殊字段**：按照官方思考模式文档，携带 `tools` 时，若历史 assistant 曾返回 `reasoning_content`，请求会原样回传该字段；未开启思考的历史轮次没有该字段则不写。思考增量不显示思维链正文，只在内部累计以供历史回传；界面只渲染最终 `content`。
- **Markdown 与 LaTeX 渲染**：AI 文本仍由 Markwon 生成 `Spanned`、`TextView` 绘制（XML View + RecyclerView，无 Compose、无 WebView），用户消息始终直接设置纯文本。在 Markwon 4.6.2 core 上补齐 `html`、`ext-tables`、`ext-tasklist`、`ext-strikethrough`、`inline-parser`、`simple-ext`；数学公式使用 **JLaTeXMath Android 0.2.0**（Markwon `ext-latex` 的底层引擎），由自研 `MarkdownMathPlugin` 支持 `$...$`、`\(...\)`、`$$...$$`、`\[...\]` 及独立公式块，覆盖分式、根号、求和/积分、极限/导数、级数、矩阵/行列式、cases、aligned、希腊字母和上下标。`\ce{}`/`\pu{}` 支持常见课本写法（元素式、下标、电荷、状态、反应箭头），`\boxed`、`\bm`、带星号的 align/gather 环境和 `equation` 包装会在渲染前做轻量兼容转换。
- **Markdown 扩展**：H1–H6 使用六档字号（H4–H6 也大于等于正文，不再被压到正文以下）；加粗/斜体/粗斜体、`~~删除线~~`、HTML `<u>/<ins>`、`~下标~`/`^上标^` 与 `<sub>/<sup>`、嵌套有序/无序列表、任务列表复选框、多级引用及引用内混合内容、行内/围栏/缩进代码块、GFM 表格（表头、对齐、单元格内行内格式）、行内/带标题/标准自动/裸 URL/邮箱链接、分隔线、脚注定义与上标引用、常见 HTML（`br`、`u`、`s`、`sub/sup`、`code/kbd/pre`、`mark`、`a`、图片）均已接入。链接使用强调色并带下划线，由 Markwon 的链接解析器交给系统 `ACTION_VIEW`；裸链接使用 AndroidX `LinkifyCompat` 识别，并由自研 `AutoLinkPlugin` 裁掉句末中英文标点（如“user@example.org。”不再把“。”算进邮件地址）。代码块/公式块/表格使用独立日/夜语义色，代码为 `Typeface.MONOSPACE`、`14sp`、自动换行策略。
- **图片与 HTML 降级**：图片不发起网络请求，Markdown 与 HTML `<img>` 都显示为可点击的 `［图片：alt］` 占位；`details/summary` 以“▸ 摘要 + 展开正文”呈现，不冒充交互折叠；无法识别的 HTML 标签只丢弃标签并保留文字，不执行脚本、不加载 iframe。
- **流式增量与节流**：SSE 仍从 `response.body.source().readUtf8Line()` 逐行读取，解析 `choices[0].delta.content`。`StreamingTextBuffer` 约每 `80ms`（12.5 次/秒）最多发布一次完整快照到单槽 `SharedFlow`（`DROP_OLDEST`），完成/失败时立即提交最终快照。流式阶段不改写 `MainUiState.messages`，只通过 `StreamingContentUpdate` 更新最后一条 AI 消息。`ChatMarkdownRenderer` 另外按**顶层块**缓存已闭合前缀（标题、段落、列表、代码块、公式块、表格各自为块），每次只重新解析正在增长的最后一个块；不会切进列表、引用、未闭合围栏/公式内部。存在脚注、链接引用定义或 details 等跨块语法时自动退回整段渲染。
- **公式缓存与未闭合容错**：公式结果按源码缓存，已完成公式在之后的流式快照中直接复用，不重新异步计算；新公式只计算一次。未闭合公式在流式期间显示“公式生成中…”，终稿仍不闭合显示“公式未闭合”，解析失败显示“公式无法渲染”，均不把公式源码混入正文，也不崩溃。公式在后台线程由 JLaTeXMath 解析，不阻塞输入与滚动。Markwon 配置 `fallbackToRawInputWhenEmpty(false)`，半截标记（如单独的 `**`、空列表项）不会被原始 Markdown 回填。
- **局部刷新与滚动**：`updateStreamingContent` 只修改最后一条 AI item，并用 `notifyItemChanged(index, PAYLOAD_STREAMING_CONTENT)` 触发该条绑定，不调用 `notifyDataSetChanged()`，也不对每个 token 做列表 Diff。整份列表只在发送、完成/失败、配置变化恢复时用 `DiffUtil` 同步；完成/失败后迟到的流式快照会被忽略。
- **自动跟随与回到底部**：ItemAnimator 保持关闭；滚动用 `postOnAnimation` 按帧合并，若 RecyclerView 尚未完成布局则顺延一帧再 `scrollBy` 到底部，不重复设置整段文本。仅在 `isNearBottom` 为真时跟随；用户上滑后 `onScrolled` 关闭跟随，流式 token 不再把视口拉回，并显示“回到底部”按钮，点击后恢复跟随并滚到最新消息。键盘/输入框改变视口，或公式异步就绪、表格重新测量导致 AI 文本高度变化时，只要仍处于跟随状态都会重新贴底。
- **已知限制（Markdown/LaTeX）**：不做代码语法高亮与语言标签；单 TextView 中代码块选择自动换行，不提供横向滚动；窄屏上多列宽表会换行。图片仅占位，不下载、不缓存、不缩放；`details` 非交互；HTML 不支持完整 `<table>` 结构、表单、iframe、`style/class`。JLaTeXMath 不支持 TikZ、图片、任意 LaTeX 宏包、完整 mhchem 条件/配合物命名，也不保证 `\text{中文}` 的字形（内置字体不含 CJK 时显示缺字）；脚注不支持点击跳转；JLaTeXMath 无法解析的公式显示错误占位并在 `Logcat` 中记录原因。
- **流式错误处理**：HTTP 非 2xx 读取官方错误体；HTTP 200 之后流内 `error` 会作为 `ApiFailure.StreamError` 显示“回答生成中断”；缺少 `[DONE]`、JSON 异常或畸形数据按无效响应处理。部分内容已经输出时保留并标注错误，没有内容时只显示错误；401、402、403、429、5xx 与网络错误有对应中文提示。
- **取消与超时**：离开主页导致 ViewModel 清理时会取消 OkHttp `Call`。流式客户端关闭 `readTimeout` 与整次 `callTimeout`，以适应思考/搜索期间的长时间停顿；余额请求仍保持原超时。当前不持久化或展示 `server_tool_calls`、搜索引用、用量和思考正文。
- **本阶段仍为占位**：历史会话列表（E）、新会话切换（E）、附件（D）、跨进程恢复消息（E）。未做真实 Key 的端到端费用型测试和真机/模拟器目视验证。

接口依据为 2026-12-19 查阅的 DeepSeek 官方文档：余额接口 [`GET /user/balance`](https://api-docs.deepseek.com/zh-cn/api/get-user-balance/)、[Chat Completions](https://api-docs.deepseek.com/zh-cn/api/create-chat-completion/)、[思考模式](https://api-docs.deepseek.com/zh-cn/guides/thinking_mode/)、[联网工具](https://api-docs.deepseek.com/zh-cn/guides/web_tools/)。官方接口可能更新，接入真实 Key 前请再次核对。

尚未用真实 API Key 在真机或模拟器上验证余额、聊天流式回答、Keystore、网络切换与日/夜外观；自动化验证范围见下文。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 | Kotlin（由 AGP 9.5 内置 Kotlin 支持编译） |
| UI | XML View、ConstraintLayout、RecyclerView、Material Components |
| 绑定 | ViewBinding（`viewBinding = true`） |
| 主题 | Material 3 DayNight + `values` / `values-night` 资源 |
| 状态 | AndroidX ViewModel、Kotlin Coroutines、StateFlow / SharedFlow |
| Markdown / 数学 | Markwon 4.6.2（core、html、tables、tasklist、strikethrough、inline-parser、simple-ext）+ AndroidX LinkifyCompat + JLaTeXMath Android 0.2.0；仅用于 AI 消息 |
| 存储 | Preferences DataStore（非敏感设置）；Android Keystore + AES-256-GCM（API Key） |
| 网络 | OkHttp 5.5.1；余额 GET 与 Chat Completions SSE |
| 构建 | Gradle 9.6.0、AGP 9.5.0、JDK 17 字节码（本机用 Android Studio 自带 JDK 25 验证） |

## 目录

```text
app/src/main/java/com/teosinte/chatdeepseek/
├─ ChatDeepseekApplication.kt   # 进程级仓库与 API 客户端
├─ MainActivity.kt              # 主页、消息列表绑定、输入卡片、Chip 同步
├─ SettingsActivity.kt          # 设置页只绑定状态与用户操作
├─ data/
│  ├─ api/                      # 余额与 Chat 请求构造、SSE 解析、OkHttp 客户端
│  └─ settings/                 # AppSettings、DataStore 仓库、Keystore 加密存储
└─ ui/
   ├─ main/                     # MainViewModel、ChatMessageAdapter、ChatMarkdown 渲染入口、StreamingTextBuffer
   ├─ markdown/                 # 数学插件与缓存、脚注、HTML 兼容、顶层块切分、LaTeX 兼容转换
   └─ settings/                 # SettingsViewModel、UiState、余额/输入校验
app/src/main/res/
├─ layout/activity_main.xml
├─ layout/activity_settings.xml
├─ layout/item_message_user.xml
├─ layout/item_message_assistant.xml
├─ values/                      # 日间颜色、Theme、尺寸、样式、字符串
├─ values-night/                # 夜间颜色与系统栏外观
├─ color/                       # 状态色、按钮、输入框描边 selector
├─ drawable/                    # 用户气泡、按钮/余额卡片背景、矢量图标、临时启动图标
├─ font/misans_regular.ttf
└─ xml/data_extraction_rules.xml
app/src/test/                   # JVM 单元测试 + Robolectric 渲染测试（请求、SSE、HTTP、参数映射、Markdown/LaTeX、增量渲染）
app/src/androidTest/            # 阶段 A/B 控件与颜色检查；只编译，未执行
docs/markdown-latex-regression.md  # 综合 Markdown / LaTeX 手工回归文本（同时作为 Robolectric 测试资源）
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

- JVM 单元测试覆盖：余额响应解析、余额错误响应映射、MockWebServer 校验 `GET /user/balance` 与 `Authorization`、禁止携带认证头跟随重定向、Chat 请求 JSON 与思考/搜索/System Prompt/历史 `reasoning_content` 映射、SSE 增量与 `[DONE]`/流内错误解析、流式请求方法/路径/认证头/响应顺序、流式文本 80ms 节流窗口内累计与窗口后完整快照、金额与时间格式化、API Key 输入校验；另有 LaTeX 兼容转换、脚注提取/编号、顶层块切分与公式/代码块容错测试。
- **Robolectric（JVM，不是设备/模拟器）渲染测试**：直接读取 `docs/markdown-latex-regression.md`，检查 H1–H6、粗体/斜体/删除线/下划线、上下标、嵌套/任务列表、嵌套引用、代码块、表格、链接、图片占位、分隔线、脚注、HTML、行内/块级公式等均生成对应 Span，且常规路径不残留 `##`、`**`、`$$`、表格竖线或公式命令；逐个前缀比较“流式增量渲染”与“整段渲染”的可见文本和 Span 类型；并对分式、根号、求和/积分、矩阵/行列式、cases、aligned、极限/导数、级数、`\ce`、`\boxed` 等逐一调用 JLaTeXMath 构建 Drawable，验证内置字体和公式族可解析；最后把含公式的 Spanned 交给 `TextView`，等待异步任务将占位 Drawable 替换为实际的 `MathResultDrawable`。当前合计 **72 项**（43 项既有 + 24 项纯 JVM 新测试 + 5 项 Robolectric 测试）。
- `app/src/androidTest` 目前只编译，**未执行设备测试**。当前环境缺少 Android Emulator hypervisor 驱动，且按用户要求不自动启动无头模拟器。需要在真机/模拟器执行时：
  ```powershell
  .\gradlew.bat :app:connectedDebugAndroidTest
  ```
- 自动化检查不能证明真实账户余额可查、真实 SSE 回答可用、Keystore 在具体设备上可用，也不能替代真机上的字形/公式基线、表格列宽、点击区域和长文本滚动观感的目视验收；Robolectric 只能验证 Span 结构与 JVM 下的公式构建。
- **建议的真机验证**：把 `docs/markdown-latex-regression.md` 作为一条用户消息发送（或让模型按该文本原样输出），依次检查日/夜模式下 H1–H6 字号、引用线、代码块/公式块背景、表格线、链接颜色与脚注区；确认公式已变成排版而非 `$`/`\frac`/`\begin` 源码，脚注显示为上标数字并在末尾列出。长回答流式期间应只看到当前段增长而不是整条消息逐 token 重排；公式在闭合前显示占位，闭合且渲染完成后替换为排版且不反复闪烁。保持底部时应平滑跟随；上滑后不再拉回并出现“回到底部”，点击后回到最新内容并继续跟随；公式就绪使高度变化、键盘打开/关闭或输入框多行增高时也应保持贴底。再检查链接/邮箱点击交给系统浏览器、图片占位可点击、`details` 显示为“▸ 摘要 + 展开正文”。开启/关闭思考模式、切换搜索时重复一遍。

## 阶段状态

| 阶段 | 状态 | 说明 |
| --- | --- | --- |
| A 工程初始化与基础资源 | 已完成（自动化范围） | 主题、色板、字体、入口骨架、IME/安全区、构建与 Lint |
| B 设置页与 API 管理 | 已完成（自动化范围，待真实 Key/设备验证） | Key 加密保存、默认提示词、搜索/思考开关、真实余额查询与自动刷新状态 |
| C 基础对话与流式问答 | 已完成（自动化范围，待真实 Key/设备验证） | 主页双角色消息、用户右侧气泡、AI 左侧 Markdown/LaTeX 渲染、多轮历史、SSE 增量更新、流式错误状态与贴底跟随 |
| D 附件功能 | 未开始 | 需确认图片/文件处理与上传范围 |
| E 多会话与历史侧边栏 | 未开始 | 在该阶段引入 Room |
| F 深色模式全量审计 | 未开始 | 基础日/夜与设置页资源已就绪，全部页面完成后做完整穿行 |
| G 承接模型提问 | 未开始 | 需确认正式交互协议，先设计后实现 |
