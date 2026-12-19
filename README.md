# Chat Deepseek · Android 原生对话客户端

使用 **Kotlin + 传统 XML View + Material Components（Material 3 主题）+ ViewBinding** 的 Android 对话 App。工程按阶段交付，当前完成 **阶段 A：工程初始化与基础资源**；尚未接入任何模型或账户接口。

## 当前完成范围

- Android 工程可独立构建，包名 `com.teosinte.chatdeepseek`，`minSdk 31`、`targetSdk 37`、`compileSdk 37`。
- 移除工作区里与此前约定冲突的 Jetpack Compose 原型，所有界面改为 XML View；保留并重绘了可用的矢量资源。
- 基础 Theme 使用 `Theme.Material3.DayNight.NoActionBar`，后台切换系统深色模式时自动选用 `values-night` 资源，不提供 App 内手动开关。
- 已定义背景、表面、描边、主/次文字、按钮强调色、用户气泡、AI 文字、错误和遮罩等日/夜颜色。用户与 AI 的指定色值已单独设置为颜色令牌，阶段 C 的气泡会直接引用。
- `MiSans-Regular.ttf` 已接入基础 Theme、TextView 样式、标题、问候语、输入框和按钮文本；当前所有界面文字都使用 Regular，不合成粗体。
- 主页面骨架包含：左上历史按钮、标题、右上“新会话”和“设置”按钮、中部欢迎空状态、底部输入卡片（多行输入、“深度思考”按钮、加号、发送）。历史、新会话、设置、加号与发送在阶段 A **只显示占位提示**；“深度思考”按钮可点击切换选中态，但暂不读取为接口参数。
- “深度思考”使用 Material Filter Chip，放在输入卡片底部操作区左侧，不恢复独立搜索按钮。未选中时图标/文字为中性灰（日间 `#6F6F6F`、夜间 `#B4BCC8`）；选中时图标/文字/描边与大鲸鱼图标使用同一个 `chat_brand` 令牌（日间 `#D97757`），底色使用对应的浅砖红容器色，并可在日/夜间自动切换。
- “深度思考”按钮不再贴住卡片边缘：视觉高度缩小到 `36dp`、使用 `18dp` 全圆角胶囊造型，并从卡片左侧内收 `16dp`；底边因触控区 6dp 内缩与布局 `8dp` 外边距合计内收 `14dp`。Chip 的透明触控区仍扩展到 `48dp`，并通过 `ensureMinTouchTargetSize` 保持可点面积；视觉中心与右侧 48dp 加号、发送按钮中心对齐。输入卡片使用 `bg_composer_card.xml` 的 `24dp` 圆角背景描边，内收后的两层轮廓互不重叠。
- 键盘/系统栏适配已按 View 体系实现：`enableEdgeToEdge()` 负责铺满窗口；根布局同时读取 `systemBars + displayCutout` 与 `ime` inset，底部取两者较大值，输入卡片在安全区之上再保留 `20dp` 底部间距，比阶段 A 首次交付上移 `8dp`。输入框灰色提示文字在 48dp 最小高度内垂直居中，支持最多 6 行，达到上限后内部滚动。
- 按钮水波纹收敛为有界、低透明度反馈：顶栏历史/新会话/设置与“+”使用 `bg_icon_button_ripple.xml`，只在 `48dp` 触控区内的居中 `40dp` 圆形范围显示约 7–8% 的中性色 ripple，不再使用 `selectableItemBackgroundBorderless`；发送按钮同样限制在内部 `40dp` 圆形并使用强调色上的约 7–8% 高光；深度思考 Chip 使用约 7–10% 的品牌色 ripple。各 ripple 的退出淡出为 `100ms`。
- `.gitignore` 已覆盖构建产物、Gradle/Kotlin 缓存、本机配置、IDE 文件、日志与签名材料。`allowBackup` 已关闭，并通过 `data_extraction_rules` 排除云备份与设备迁移，为后续 Key 与历史数据保留隐私默认值。

完整的键盘避让、深色外观、字体渲染和输入交互仍需在真机/模拟器上目视验证；阶段 A 的自动化验证范围见下文。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 | Kotlin（由 AGP 9.5 内置 Kotlin 支持编译） |
| UI | XML View、ConstraintLayout、RecyclerView、Material Components |
| 绑定 | ViewBinding（`viewBinding = true`） |
| 主题 | Material 3 DayNight + `values` / `values-night` 资源 |
| 构建 | Gradle 9.6.0、AGP 9.5.0、JDK 17 字节码（本机用 Android Studio 自带 JDK 25 验证） |

Room、DataStore/SharedPreferences、OkHttp/SSE、ViewModel/StateFlow 会分别在设置、余额、对话、历史和附件阶段接入；阶段 A 不添加未使用的网络或持久化实现，更不会猜测 `deepseek-flash` 的请求字段。

## 目录

```text
app/src/main/
├─ java/com/teosinte/chatdeepseek/MainActivity.kt
├─ res/layout/activity_main.xml
├─ res/values/          # 日间颜色、Theme、尺寸、样式、字符串
├─ res/values-night/    # 夜间颜色与系统栏外观
├─ res/color/           # 状态色 selector
├─ res/drawable/        # 按钮背景、矢量图标与临时启动图标
├─ res/font/misans_regular.ttf
└─ res/xml/data_extraction_rules.xml
design-assets/fonts/MiSans-Light.ttf  # 保留原始 Light 字体，暂不打包、不使用
```

### 字体约定

- Android `res/font` **只接受小写字母、数字和下划线**。已把你放好的 `MiSans-Regular.ttf` 重命名为 `misans_regular.ttf`，内容未改动；`MiSans-Light.ttf` 同样因为命名规则移出资源目录，原文件保留在 `design-assets/fonts/`，当前 APK 不包含它。
- 以后新增字重时命名示例：`misans_medium.ttf`、`misans_bold.ttf`，并同步更新 `res/values/styles.xml`、`themes.xml` 与阶段说明。
- 仓库内未发现字体许可证文件；对外发布前需要确认 MiSans 的授权与再分发要求。

### 图标来源

- `ic_settings.xml`、`ic_add.xml`、`ic_send.xml` 使用 Material Icons 的 `settings`、`add`、`arrow_upward` 路径（Apache 2.0），落地为本地 VectorDrawable。
- `ic_menu_minimal.xml`、`ic_new_chat.xml`、`ic_deepseek_whale.xml` 沿用工作区原有矢量资源，已把菜单/新会话图标改为中性路径并统一由主题 tint 着色。
- 启动图标为阶段 A 临时自绘图形，后续可替换为正式品牌图标。

## 构建与检查

在项目根目录执行（`JAVA_HOME` 指向本机可用的 JDK；当前环境为 Android Studio 自带 JBR）：

```powershell
$env:JAVA_HOME = 'D:\Android_Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:lintDebug --console=plain
```

调试 APK：`app/build/outputs/apk/debug/app-debug.apk`。

`app/src/androidTest` 已准备控件、字体与日/夜色值检查，但阶段 A **没有执行设备测试**：当前环境缺少 Android Emulator hypervisor 驱动，且已按你的要求停止无头模拟器验证。后续如需执行：

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

必须由你明确指定可用真机/模拟器后再运行，不自动启动无头模拟器。

## 阶段状态

| 阶段 | 状态 | 说明 |
| --- | --- | --- |
| A 工程初始化与基础资源 | 已完成（自动化范围） | 主题、色板、字体、入口骨架、IME/安全区逻辑、构建与 Lint |
| B 设置页与 API 管理 | 未开始 | 需先确认接口地址、鉴权、余额接口与错误协议 |
| C 基础对话与流式问答 | 未开始 | 需确认请求字段、SSE、思考/搜索参数、错误格式 |
| D 附件功能 | 未开始 | 需确认模型是否接受图片/文件及上传或 OCR 方案 |
| E 多会话与历史侧边栏 | 未开始 | Room 会在该阶段引入 |
| F 深色模式全量审计 | 未开始 | 当前基础日/夜已就绪，全部页面完成后做完整穿行 |
| G 承接模型提问 | 未开始 | 需确认正式交互协议，先设计后实现 |
