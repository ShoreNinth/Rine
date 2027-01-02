# AGENTS.md

面向在 **Rine**（原 OenTap / 一点记）Android 仓库中工作的 AI 编码代理的指南。

## 1. 项目概述

Rine（`dev.shoreninth.rine`，原 OenTap / 一点记）是一个以本地优先的 Android 个人财务与记账应用，主要使用 Kotlin 编写。其特性包括：
- 多账本、多币种记账（支出、收入、转账、借入/借出、系统/退款/分期条目）
- 混合 UI：**Jetpack Compose + Material 3 Expressive（material3 1.5.0）** 为主（核心主流程已全面 Compose 化），仅 `extra/`、`misc/`、自动记账确认面板及少量可复用 View 保留 **Android Views / ViewBinding**
- 通过 **Room SQLite**（`xxjz.db`）进行本地持久化
- 通过 AccessibilityService、NotificationListenerService 和短信解析实现**自动记账**，配有悬浮/Activity 确认面板和草稿箱
- **语音记账**、**预算与周期循环**、**报销与预收入/预支出**、**图表/报表**，以及 **Android / MIUI 桌面小组件**
- **数据迁移**：CSV/XLS/XLSX 账单导入（微信、支付宝、XXJZ、自定义）、`.lch` ObjectBox 归档导入、导出，以及 ZIP/JSON 本地 + WebDAV 备份/恢复

## 2. 构建、工具链与命令

- **Gradle**：`9.7.1`（`gradle/wrapper/gradle-wrapper.properties`）
- **AGP**：`9.5.3` | **Kotlin**：`2.5.0` | **KSP**：`2.3.16` | **Compose Compiler**：`2.5.0`
- **JVM 目标**：Java 17
- **SDK**：`compileSdk = 37`（`minorApiLevel = 2`），`minSdk = 24`，`targetSdk = 36`
- **构建类型**：
  - `debug`：可调试、不混淆，包含 `app/src/debug/` 下的 ADB 测试接收器和导出的 Activity
  - `release`：启用 R8 混淆 + 资源压缩（`app/proguard-rules.pro`）
  - `preview`：继承 `release`（已混淆），使用 debug 密钥签名，用于在本地测试 release 行为

常用命令（Windows PowerShell 使用 `.\gradlew.bat`；Unix/macOS 使用 `./gradlew`）：

```powershell
# 运行 JVM 单元测试
.\gradlew.bat testDebugUnitTest

# 构建 debug APK
.\gradlew.bat assembleDebug

# 构建混淆后的 preview APK（debug 签名，用于验证 ProGuard/R8 规则）
.\gradlew.bat assemblePreview
```

> 注意：调用 Gradle 前请确保 `JAVA_HOME` 指向 JDK 17+。

## 3. 仓库与包结构

单模块 Android 应用（`:app`）。第一方代码位于 `app/src/main/java/dev/shoreninth/rine/` 下：

| 包 | 职责 |
| --- | --- |
| `app` | `App`（`Application` 子类）：初始化夜间模式、全局 `WidgetConfig` 标志、`AmountTextView` 字体、缓存（`MemberNamesCache`、`LocationAddressCache`）以及到期通知 |
| `startup` | `StartupActivity`：写入默认数据库数据与币种、修复导入的账户、运行周期调度器、设置自动备份、处理应用锁（密码/手势/生物识别），然后启动 `MainActivity` |
| `main` | `MainActivity`（3 个标签页的 `ViewPager2`：首页 / 账户 / 图表 + MD3 `NavigationBar` 底部导航 + 抽屉），`HomeFragment`（`ComposeFragment`），以及 `main/entry/`（`DetailCreateActivity`、`DetailCreateFragment`、`EntryFormCompose`、分类/账户选择器） |
| `data` | `AppDatabase`（`xxjz.db`）、`DefaultData`、`Converters`、`dao/`、`entity/` 和 `repo/`（`LedgerRepository`、`EntryRepository`） |
| `core` | `Settings`（全局 `SharedPreferences`）、`AppShortcuts`、`base/`（`BaseActivity`、`XxActivity`、`XxSettingActivity`、`XxFragment`、`ComposeFragment`）、`util/`、`widget/`、`view/`、`webview/` |
| `ui` | Compose UI 系统：`GlassPage` 基础 Activity（MD3E 顶栏骨架）、`LedgerTheme`（MD3E）、`LedgerPreference`（M3 版偏好组件）、共享 Compose 组件（`LedgerUi`、`LedgerForm`、`LedgerPicker`、`LedgerSegments`、`LedgerList`、`LedgerActionSheet`、`LedgerNotice`、`EntryInputs`、`EntryCharges`、`HomeCards`、`LedgerMenu`、`ChoicePanel`、`GesturePattern` 等） |
| `detail` | 交易列表（`DetailListActivity`、`DetailListCompose`、`DetailRowCompose`）、批量控制器（`DetailBatchController`、`DetailBatchBars`）、回收站（`RecycleActivity`）、搜索（`detail/search/SearchActivity`）、格式化、可见性过滤、`detail/extra/`（退款、拆分、分期、家庭卡） |
| `account` | 账户概览（`AccountFragment`）、账户详情（`AccountDetailActivity`）、创建/编辑（`AccountEditActivity`）、类型选择、`AccountRepository` |
| `chart` | 报表（`ChartFragment`、`ChartListActivity`、`ChartListCompose`、`TrendPlot`、`ReportCards`、周期/汇总/类型选择器），使用 MPAndroidChart + Compose |
| `budget` | 预算（`BudgetActivity`、`BudgetEditActivity`、`BudgetRepository`、`BudgetCalc`）和周期循环（`CycleListActivity`、`CycleEditActivity`、`budget/cycle/`：`CycleExecutor`、`CycleSchedule`、`LegalWorkDay`） |
| `bx` | 报销（`BxActivity`、`BxConfirmActivity`、`BxRepository`）和预收入/预支出（`PreActivity`、`PreConfirmActivity`） |
| `auto` | 自动记账：`AutoAccessibilityService`、`AutoNotificationListener`、`AutoPipeline`、`AutoMapper`、`AutoConfirmHost`/`Overlay`/`Activity`、`auto/data/`、`auto/parser/`（微信、支付宝、银联、京东、淘宝、美团、拼多多、抖音、DCEP、微众银行、通用） |
| `sms` | 短信接收器（`SmsBroadcastReceiver`）、解析器、过滤器，以及路由到 `AutoPipeline` |
| `voice` | `VoiceEntryActivity`、`VoiceParser`、`VoiceMatcher` |
| `transfer` | `backup/`（`BackupManager`、`BackupWorker`、`LocalBackupStore`、`WebDavBackupStore`）、`export/`（CSV/Excel）、`import/`（`ImportEngine`、`BillParser`、`TableReader`、`CsvReader`、`SpreadsheetReader`）、`lch/`（`.lch` ObjectBox 导入器）、`webdav/` |
| `manage` | 账本、分类、子分类、标签、商家、成员以及详情操作配置的 CRUD 管理（全部已迁 `GlassPage`） |
| `setting` | 应用设置界面（全部页面已迁移 `GlassPage` + `LedgerPreference`）、隐私/锁（`PasswordActivity`、`GestureLockActivity`、`LockStore`）、`DueNotify`、`AboutActivity` |
| `scheme` | 深链接（`rine://`、兼容 `xxjz://`，经由 `SchemeEntryActivity`）、模板和快捷入口 |
| `appwidget` | 标准（`AppWidget`、`AppWidget2`）和 MIUI（`MiuiWidget`、`MiuiWidget2`）小组件、`AppWidgetRefresher`、`SystemTimeReceiver` |
| `misc` | 币种、日历视图、照片查看/裁剪（`DetailPhotoStore`、uCrop） |
| `extra` | 扩展界面（账户图表/对账/通知、保存的搜索过滤器、备注、位置、账本封面/模板、帮助 WebView） |
| `widget` | 可复用 Android View（`AmountTextView`、`KeyboardWidget`、`BudgetProgressBar`、`BookSelectSheet` 等） |

### 特殊与第三方 vendored 目录

- `app/src/main/java/com/google/android/accessibility/selecttospeak/SelectToSpeakService.kt`：`AutoAccessibilityService` 的薄子类，在 `AndroidManifest.xml` 中注册为无障碍服务。不要重命名或移动其包名，除非同时更新 manifest 和无障碍配置。
- 位于 `app/src/main/java/com/` 下的 **第三方 vendored 源码**（`hjq`、`thegrizzlylabs`；其余 6 个旧 UI 库 `andrognito`、`haibin`、`loper7`、`ogaclejapan`、`rd`、`yanzhenjie` 已在 Phase 2 删除）：视为只读的 vendored 库；除非修复具体 bug，否则避免编辑。
- `app/src/main/assets/`：CSV 导入模板（`import.csv`、`import_template.csv`）和离线 HTML 帮助文档（`support/`）。
- `app/src/debug/`：仅 debug 的 `AndroidManifest.xml` 和 ADB 广播测试接收器。
- `app/src/test/`：JUnit 4 单元测试和测试夹具（`resources/ledger.lch`）。

## 4. 架构与关键约定

### 数据层（`data/`）
- **Room 数据库（`AppDatabase`）**：数据库名为 `xxjz.db`，当前为 **版本 6**，带有显式迁移（`MIGRATION_2_3`、`MIGRATION_3_4`、`MIGRATION_4_5`、`MIGRATION_5_6`）。仅 v1 允许破坏性迁移。
  - **规则**：任何实体/schema 变更都必须递增数据库版本，添加非破坏性 `Migration`，并且——如果该表存放用户数据——将其接入 `BackupSnapshot` 和 `BackupManager`。
- **`DetailEntity` 不变量**：
  - `amount` 以**元**为单位（`Double`）；`time` 为 epoch 毫秒（`Long`）。
  - 删除为**软删除**（`isDelete = true`），以便条目可从回收站恢复。
  - `detailType`：`0 = TYPE_SPEEDING`（支出），`1 = TYPE_INCOME`，`2 = TYPE_TRANSFER`，`3 = TYPE_BORROW`，`4 = TYPE_SYSTEM`。
  - 默认账本兼容性：旧记录可能使用 `bookId = 0L`，而新建的默认账本使用 `1L`（参见 `EntryRepository.kt` 中的 `bookIdMatches`）。
- **账户余额是派生值**：不要独立于明细手动编辑 `AccountEntity.balance`。在插入/更新/删除 `DetailEntity` 后，调用 `LedgerRepository.recomputeAccountBalance(accountId)`（当 `account2Id > 0L` 时也调用）以及 `AppWidgetRefresher.refresh()`。
- **响应式刷新**：`MainActivity` 观察 `AppDatabase.invalidationTracker.createFlow("detail")`，以对处于 resumed 状态的 `XxFragment` 调用 `onShow()`，并监听 `BackupManager.ACTION_DATA_RESTORED`，在恢复后 `recreate()`。

### UI 层（Compose + XML 混合）
- **Compose 页面与 Fragment**：
  - Activity 优先继承 `GlassPage`（`ui/GlassPage.kt`，类名沿用历史名称）；需要自定义外壳或特殊结构的可继承 `BaseActivity` + `ComposeView`（注意：自定义顶栏需显式加 `statusBarsPadding()`，动态创建的 `ViewPager`/`ViewPager2` 必须设置非 `NO_ID` 的 View ID，如 `R.id.viewpager`）。
  - 纯 Compose Fragment 继承 `ComposeFragment`（`core/base/ComposeFragment.kt`），保留 `XxFragment` 的 `onShow`/`onHide`/`onBackPressed` 契约；在 `ComposeView.apply` 内调用子类内容时必须显式写 `this@ComposeFragment.Content()`，避免遮蔽到 `ComposeView.Content()` 造成无限递归。
  - `LedgerTheme` 提供 MD3E 主题：`MaterialExpressiveTheme` + `MotionScheme.expressive()` + `dynamicLight/DarkColorScheme`（SDK < 31 回退 `lightColorScheme()`/`darkColorScheme()`），并在 `GlassPage.onCreate` 中 `enableEdgeToEdge()`。
  - `Page(title, actions, bottomBar) { ... }`：`LargeFlexibleTopAppBar` + `exitUntilCollapsedScrollBehavior` + `nestedScroll`，内容 lambda 为 `LazyListScope`，顶部栏随内容折叠。
  - `ListPage(title, actions) { ... }`：用于由内部容器自己处理滚动的页面，使用固定小 `TopAppBar`，内容 lambda 为 `ColumnScope`。
- **Compose 状态与 Strong Skipping 陷阱（Kotlin 2.5 默认启用）**：
  - 不要把页面列表/表单字段声明为普通 `var` 再仅在外层用死变量 `val t = tick` 驱动刷新——Strong Skipping 会按 `this` 缓存 `LazyColumn` / `Page` / `item` lambda，导致数据更新后界面完全跳过不重组。页面可变状态应使用 `mutableStateOf` / `mutableDoubleStateOf` / `mutableStateListOf`，若确需 `tick` 驱动可变实体，必须在消费它的 lambda / 组件参数中显式读取。
  - 在 `@Composable` 内声明临时状态（如拖拽下标/偏移）必须包裹 `remember { ... }`；`pointerInput` 内避免捕获会过期的列表 `index`，应按稳定 ID 动态查找或用 `rememberUpdatedState`。
- **共享 Compose 组件约定**：
  - 偏好类组件统一用 `ui/LedgerPreference.kt`：`LedgerCard`、`SmallTitle`、`BasicComponent`、`ArrowPreference`、`SwitchPreference`、`WindowDropdownPreference`。
  - 分段选择统一用 `LedgerSegments`（`ui/LedgerSegments.kt`）：胶囊指示块 + `selectable(Role.Tab)`。
  - 明细行与批量操作复用 `detail/DetailRowCompose.kt`、`detail/DetailListCompose.kt` 与 `detail/DetailBatchController.kt`。
  - 弹窗：Compose 内用 M3 `ModalBottomSheet`（需 `@OptIn(ExperimentalMaterial3Api::class)`）/ `AlertDialog`；`Context` 扩展 `showLedgerMessage` / `confirmWithOption` 用 `MaterialAlertDialogBuilder`。
  - 颜色：用 `MaterialTheme.colorScheme`。M3 `Text` 默认取 `LocalContentColor`，迁移后的 `Text` 建议显式传 `color = colors.onSurface` / `onSurfaceVariant`。
  - 底部导航：`MainActivity` 的 `NavigationBar` 传 `windowInsets = WindowInsets(0, 0, 0, 0)` 避免双倍底部留白；加号为 64dp 圆形 `Surface` + `combinedClickable`（保留点击/长按）。
  - 由 XML 页面内嵌 Compose 时继续用 `View.ledgerContent { ... }`（`ui/LedgerUi.kt`），它内部已包 `LedgerTheme`。
- **剩余 XML/ViewBinding 页面**继承 `BaseActivity`、`XxActivity`、`XxSettingActivity` 或 `XxFragment<VB>`。
  - `BaseActivity` 中的生命周期顺序：`initTheme` → `initContentView` → `initStatusBar` → `initView` → `initActionBar`。
  - **Insets 陷阱**：`XxActivity` 和 `XxSettingActivity` 已在 `AppBarLayout` 上设置 `fitsSystemWindows="true"`，不要给内部内容容器添加重复的顶部状态栏 padding；而纯 `BaseActivity` + `ComposeView` 则需自行处理 `statusBarsPadding()` / `navigationBarsPadding()`。
- **字体缩放**：每个 `Activity`（包括 `GlassPage`、`BaseActivity`、`MainActivity`、`StartupActivity`）都用 `FontScaleHelper.wrap(newBase)` 包装 `attachBaseContext`。
- **署名**：`NOTICE` 与 `LICENSE` 请保留。

### 依赖边界（MD3E 演进）

目标：UI 统一在 **Material 3 Expressive（Compose）** 体系下维护，不再引入设计语言类三方库。

- **MD3E 基础依赖**：
  - `androidx.compose.material3:material3:1.5.0`（含 `MaterialExpressiveTheme`、`MotionScheme`、`MaterialShapes` 等 Expressive API），与 `foundation:1.13.0` 对齐；**不要**升到 `1.6.0-alpha*`。
  - `androidx.compose.material:material-icons-extended:1.7.8`。
- **已移除（不要再引入）**：
  - `top.yukonga.miuix.*`、`io.github.kyant0:backdrop`、`io.github.kyant0:shapes`
  - `com.yanzhenjie`、`com.loper7`、`com.rd`、`com.haibin`、`com.andrognito`、`com.ogaclejapan`
- **保留的功能型库**：
  - `MPAndroidChart`（报表图表）、`Glide`（图片加载）、`uCrop`（图片裁剪），以及 Room、WorkManager、OkHttp、Gson、zip4j、simple-xml、jxl 等。
- **兼容约束**：备份格式标识 `rine-backup`、备份扩展名 `.rinebak`、`xxjz://` 深链接、`bookId = 0L/1L` 等历史标识属于兼容契约，不要随意修改。

### 当前状态与工作重心（2027-01-02，Phase 0–3 已完成，进入 Android 真机试用打磨期）

- **Phase 0–3 已完成并通过验证**：改名换包、MD3E 基础层重构、老旧 vendored View 清理，以及全部核心业务模块（`setting/`、`manage/`、`budget/`、`bx/`、`account/`、`detail/`、`chart/`、`main/`）的 Compose 迁移均已完成，`testDebugUnitTest`、`assembleDebug`、`assemblePreview`（含 R8 混淆与资源压缩）全部通过。
- **跨平台迁移已暂停**：`roadmap.md` 中的 Phase 4（`:core` 内核拆分）与 Phase 5（`:desktopApp`）已暂停。**新会话只需聚焦 Android 端真机问题修复、UI/交互打磨与局部优化**；不要为了 KMP/桌面端提前拆分模块或替换功能型库，除非用户明确重新开启该目标。
- **构建环境**：JDK 17 + Android SDK（`platforms;android-37.2`、`build-tools;37.0.0`、`platform-tools`、`cmdline-tools;latest`）。`gradle.properties` 默认 `-Xmx6g -XX:MaxMetaspaceSize=3g`，内存受限环境可临时调低或加 `--no-daemon`。
- **UI 约束**：不要重新引入已移除库；新增或重构的 Compose 页面一律使用 `LedgerTheme`/`GlassPage`/`ComposeFragment`/`LedgerPreference`/`LedgerSegments` 这套 MD3E 组件。

### 自动记账（`auto/`、`sms/`、`voice/`）
- 所有自动条目来源（无障碍、通知监听、短信）都汇聚到 `AutoPipeline.submit(...)`。
- `AutoPipeline` 使用 `Mutex`（`submissionLock`）串行化提交，对最近 **60 秒**内的自动条目去重（`DUPLICATE_TIME_MS`），并路由到 `AutoConfirmHost`（悬浮窗或透明 `AutoConfirmActivity`）、直接保存或 `auto_draft`。
- `auto/parser/` 中的支付页面解析器是纯 Kotlin，并由单元测试覆盖（`PaymentParserTest`、`WechatParserTest`）。保持解析器逻辑与 Android framework API 解耦，以便其仍可在 JVM 上测试。

### 备份、恢复与导入（`transfer/`）
- `BackupManager` 将 `data.json`（用 Gson 序列化的 `BackupSnapshot`）+ `photo/` 文件打包为 ZIP 归档，同时保持对读取旧版 v1/v2 纯 JSON 备份的向后兼容。
- 本地备份同时支持直接 `File` 路径和 Storage Access Framework（SAF / `DocumentFile`）流。
- `UCropActivity` 在 `app/src/main/AndroidManifest.xml` 中显式声明，因为 uCrop 资源是手动复制的；请保持该声明不变。

### ProGuard / R8（`app/proguard-rules.pro`）
Release 和 `preview` 构建启用 R8（`isMinifyEnabled = true`，`isShrinkResources = true`）。`app/proguard-rules.pro` 显式保留：
- `R$drawable` 字段（运行时按名称查找图标）
- `Activity` 类名和 `ListenableWorker` 子类
- 所有 Gson 序列化的数据类（`data.entity.**`、`BackupSnapshot`、`ExportConfig`、`ImportBatch`、`AutoSourceConfig`、`ParserModel`、`DetailFilter`、`SchemeModel`、`SmsRecord` 等）
- `com.thegrizzlylabs.sardineandroid.model.**`（Simple XML 反射）

**规则**：每当你新增或重命名 Gson 序列化模型、Room 实体、`ListenableWorker` 或 XML 实例化的自定义 View 时，都要相应更新 `app/proguard-rules.pro`。

## 5. 测试与调试验证

### JVM 单元测试（`app/src/test/java/dev/shoreninth/rine/`）
- `auto/parser/PaymentParserTest.kt` — 支付宝、银联、京东、淘宝、美团、拼多多、抖音、DCEP、微众银行页面解析器
- `auto/parser/WechatParserTest.kt` — 微信支付与通知解析器
- `core/util/LunarCalendarTest.kt` — 农历换算、节气公式与手势锁图案编码
- `core/util/UpdateCheckerTest.kt` — 版本比较 / 更新检查逻辑
- `transfer/import/ImportAccountTest.kt` — 账单导入账户映射与解析
- `transfer/lch/LchArchiveTest.kt` — `.lch` 归档读取器（使用 `app/src/test/resources/ledger.lch`）

对解析器、导入器、日期/周期/预算计算或纯领域逻辑的任何变更，都应添加 JUnit 4 测试。

### Debug ADB 验证钩子（`app/src/debug/`）
在 `debug` 构建中，若干接收器和 Activity 被导出，以便在模拟器/设备上无需手动 UI 操作即可测试：
- 自动记账与短信：`dev.shoreninth.rine.action.TEST_AUTO_CONFIRM`、`TEST_AUTO_DUMP`、`TEST_SMS`（`AutoConfirmTestReceiver`）
- 账单导入：`dev.shoreninth.rine.action.TEST_IMPORT`（`ImportTestReceiver`）
- 备份与恢复：`dev.shoreninth.rine.action.TEST_BACKUP`、`TEST_RESTORE`（`BackupTestReceiver`）
- 语音记账：`dev.shoreninth.rine.action.TEST_VOICE`（`VoiceTestReceiver`）
- 报销：`dev.shoreninth.rine.action.TEST_BX_SAVE`、`TEST_BX_SETTLE`（`BxTestReceiver`）
- 小组件：`dev.shoreninth.rine.action.TEST_WIDGET`、`TEST_WIDGET_TAP`、`TEST_WIDGET_RENDER`（`WidgetDumpReceiver`）

## 6. Agent 工作指南

- **语言与风格**：遵循 `kotlin.code.style=official`。面向用户的字符串和领域注释主要使用简体中文；请匹配周围文件的语言和风格。
- **向后兼容**：保留 `xxjz://` 深链接、`bookId = 0L / 1L` 默认账本匹配、旧版 JSON 备份恢复以及 `.lch` 导入兼容性。
- **范围纪律**：不要编辑 vendored 第三方 Java 包（`com.hjq.*`、`com.thegrizzlylabs.*` 等），除非任务明确针对它们。
- **验证**：逻辑变更后运行 `testDebugUnitTest`；在涉及 Gson 模型、Worker 或反射 View 时，检查 `assemblePreview`（或 `proguard-rules.pro`）。
- **对话与审查语言**：所有回复、代码审查总结、修复建议及计划说明一律使用简体中文（代码标识符、文件路径、命令和必要的专有名词保持英文），除非用户要求使用其他语言。