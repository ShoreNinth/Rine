# Rine（原 OenTap / 一点记）MD3E 化 & 跨平台演进 Roadmap

本路线图面向从零起步的改造过程，目标分两步走：
1. **视觉与交互统一**：移除设计语言类第三方 UI 依赖，重构为纯 **Material 3 Expressive (MD3E)** Compose 应用。
2. **架构解耦与跨平台**：逐步拆出 **纯 Kotlin 内核（Core）+ 平台外壳（Shell）**，为后续移植 Windows / macOS（KMP + Compose Multiplatform）铺平道路。

> **推进原则**：小步快跑、每阶段都保持 App 可编译可运行（`.\gradlew.bat testDebugUnitTest` 与 `.\gradlew.bat assembleDebug` 通过），不一次性推倒重来。

```mermaid
flowchart LR
    P0["Phase 0\n改名换包与基线准备"] --> P1["Phase 1\n剥离 Miuix 与液态玻璃\n(纯 MD3E 基础层)"]
    P1 --> P2["Phase 2\n替换老旧第三方 View\n(调整局部交互)"]
    P2 --> P3["Phase 3\nXML 页面迁往 Compose\n(消灭跨平台障碍)"]
    P3 --> P4["Phase 4\n拆分 Core 内核模块\n(去 Android 化)"]
    P4 --> P5["Phase 5\n接入 Windows / macOS\n(Compose Multiplatform)"]
```

---

## Phase 0：改名换包、基线准备与边界确认

**目标**：先完成新品牌标识（应用名与包名）替换，确保本地能顺畅构建和测试，并定好依赖去留边界。

### 0.1 更换应用名与包名（彻底重构）
> 目标标识：
> - 新应用名：`Rine`（原：`一点记` / `OenTap`）
> - 新包名（`applicationId` / `namespace` / Kotlin 包路径）：`dev.shoreninth.rine`（原：`com.oentap.ledger`）
> - 新深链接 Scheme：`rine://`（原：`oentap://`，保留 `xxjz://` 兼容）

- [x] 修改 `app/build.gradle.kts` 中的 `applicationId` 与 `namespace`，以及 `settings.gradle.kts` 中的 `rootProject.name`。
- [x] 更新默认及多语言 `strings.xml`（`values`、`values-zh`、`values-zh-rCN`、`values-zh-rHK`、`values-zh-rTW`）中的 `app_name`。
- [x] 将代码包路径从 `com.oentap.ledger` 迁移至 `dev.shoreninth.rine`（含 `main`、`debug`、`test`），并同步更新：
  - `app/proguard-rules.pro` 中的所有 `-keep` 规则
  - `app/src/main/AndroidManifest.xml` 与 `app/src/debug/AndroidManifest.xml` 中的组件类名、广播 Action、深链接 Scheme
  - 检查 `FileProvider` authority 与硬编码包名字符串；保留 `SelectToSpeakService.kt` 独立包名
  - 同步更新 `AGENTS.md` 中的包名与应用名描述

### 0.2 构建基线与依赖边界
- [x] **跑通本地构建**：配置 JDK 17+，在仓库根目录验证以下命令均成功（已验证 `testDebugUnitTest`、`assembleDebug`、`assemblePreview` 均通过）：
  - `.\gradlew.bat testDebugUnitTest`
  - `.\gradlew.bat assembleDebug`
  - `.\gradlew.bat assemblePreview`（验证 R8 混淆构建）
- [x] **引入 MD3E 依赖**：在 `app/build.gradle.kts` 中引入支持 Expressive API 的 `androidx.compose.material3` 及 `material-icons-extended`（`material3:1.5.0` + `material-icons-extended:1.7.8`，与现有 `foundation:1.13.0` 对齐）。
- [x] **确认依赖去留边界**（已落档到 `AGENTS.md` 的「依赖边界（MD3E 演进，Phase 0 决策）」）：
  - **计划移除（设计语言 / 老旧 UI）**：`miuix-*`、`kyant0:backdrop`、`kyant0:shapes`、`yanzhenjie`（侧滑列表）、`loper7`（日期滚轮）、`rd`（指示器）、`haibin`（日历）、`andrognito`（手势锁）。
  - **建议暂留（功能型库）**：`MPAndroidChart`（报表图表）、`Glide`（图片加载）、`uCrop`（图片裁剪）——官方 MD3E 不提供这类控件，等 Phase 4/5 跨平台时再考虑换 KMP 方案（如 Coil 3、Compose Canvas 图表）。

---

## Phase 1：剥离 Miuix 与液态玻璃 → 纯 Compose MD3E 基础层

**目标**：视觉上最快变成纯 MD3E，几乎不改动核心业务逻辑。

- [ ] **替换主题与页面骨架**：
  - 在 `ui/LedgerUi.kt` 中将 `LedgerTheme` 从 `MiuixTheme` 切换为 MD3E `MaterialExpressiveTheme`（接入动态取色 `dynamicColor` 与深浅色）。
  - 重写 `ui/GlassPage.kt`，用 MD3 `TopAppBar` / `LargeFlexibleTopAppBar` + `exitUntilCollapsedScrollBehavior` 替代 `GlassTopAppBar` 与 `LayerBackdrop`。
- [ ] **替换共享 Compose 组件（`ui/` 目录）**：
  - 依次替换 `LedgerForm`、`LedgerActionSheet`、`LedgerList`、`LedgerMenu`、`LedgerNotice`、`LedgerPicker`、`LedgerSegments`、`HomeCards`、`ChoicePanel`、`EntryCharges`、`EntryInputs`。
- [ ] **替换主页底部导航栏**：
  - 在 `main/MainActivity.kt` 中将 `GlassBottomTabs` 替换为 MD3E 风格的 **Floating Toolbar** 或标准 `NavigationBar`（交互从“拖动玻璃药丸”调整为点击切换 + `ViewPager2` 滑动）。
  - 替换封面卡片 `BalanceCard` 的毛玻璃层为普通渐变遮罩卡片。
- [ ] **清理依赖**：
  - 清理剩余引用 `top.yukonga.miuix` 的业务页面（共约 42 个 `.kt` 文件）。
  - 删除 `ui/glass/` 目录，并从 `app/build.gradle.kts` 移除 `miuix-*` 与 `kyant0:*`。

**阶段验收**：无 Miuix / Kyant 依赖，App 编译通过，主页/设置/表单页深浅色与字体缩放正常。

---

## Phase 2：移除老旧第三方 View（调整局部交互）

**目标**：清理 `app/src/main/java/com/` 下的 vendored 第三方 UI 源码，统一交互规范。

- [ ] **替换日期滚轮与指示器**：
  - 4 处 `loper7` XML 布局 → 改为 MD3 `DatePickerDialog` / `TimePicker`。
  - 1 处 `rd` 指示器 → 改为原生或 Compose 指示器。
- [ ] **重构 13 处 `yanzhenjie.SwipeRecyclerView`**：
  - 将“左滑拉出编辑/删除按钮”统一调整为更符合 MD3 规范的 **右侧三点菜单 / 长按弹出 BottomSheet**。
  - 涉及拖拽排序的列表改用原生 `ItemTouchHelper`（或在迁移到 Compose 时用 Compose 列表排序）。
- [ ] **处理 2 个特殊页面（需做产品决策）**：
  - **手势密码锁（`andrognito.PatternLockView`）**：二选一 —— 用 Compose `Canvas` 自写九宫格，或直接移除手势锁，仅保留数字密码 + 生物识别。
  - **日历账单页（`haibin.CalendarView`）**：用 Compose `LazyVerticalGrid` + `HorizontalPager` 重写带收支数据的月视图日历（可简化掉周/月折叠手势），并同步清理 `app/proguard-rules.pro` 中 `haibin` 相关规则。
- [ ] **清理 vendored 源码**：删除不再引用的 `andrognito`、`haibin`、`loper7`、`ogaclejapan`、`rd`、`yanzhenjie` 目录。

**阶段验收**：`assemblePreview`（R8 混淆版）打包通过，核心列表操作与日历/锁屏无回归崩溃。

---

## Phase 3：XML 页面分批迁往 Compose（为跨平台扫清障碍）

**目标**：逐步消灭无法在桌面端运行的 XML/ViewBinding 页面，同时引入响应式布局思维。

按“从简单到复杂”的顺序分批迁移（每迁完一个包就删除对应的 XML 和 RecyclerView Adapter）：
1. **第一批（静态/表单为主）**：`setting/`（设置页）、`manage/`（分类/标签/商家/成员/账本管理）。
2. **第二批（列表与卡片）**：`budget/`（预算与周期）、`bx/`（报销与预收支）、`account/`（账户页与详情）。
3. **第三批（核心高频页）**：`detail/`（明细列表、搜索、回收站）、`chart/`（报表页）、`main/`（`HomeFragment` 与记一笔 `DetailCreateFragment`）。

- [ ] **布局适配习惯**：在迁移 Compose 页面时，避免写死固定宽度或仅限竖屏的排版，预留 `WindowSizeClass`（紧凑屏 / 展开屏）扩展点。

**阶段验收**：核心主流程（看账、记账、查账户、看报表、设置）全部由纯 Compose MD3E 驱动。

---

## Phase 4：拆出「内核 + 外壳」架构（去 Android 化）

**目标**：在项目内建立独立的多平台内核模块 `:core`，确保业务逻辑与 Android 解耦。

- [ ] **新建 `:core` 模块**（纯 Kotlin / KMP，禁止任何 `android.*` import）。
- [ ] **第一批迁入（纯计算与解析，零改动或极少改动）**：
  - `auto/parser/`（支付页面解析器）、`voice/VoiceParser`、`budget/BudgetCalc`、`budget/cycle/CycleSchedule`、`transfer/import/BillParser`、日期与金额格式化工具。
- [ ] **第二批迁入（数据层与仓储）**：
  - 抽象平台接口：`SettingsStore`（替代直接读 `SharedPreferences`）、`FileStore`（替代 `File`/SAF）、`AppLogger`（替代 `android.util.Log`）。
  - 将 Room 数据库（`AppDatabase`，Room 2.8+ 已支持 KMP）与 `LedgerRepository`、`EntryRepository` 迁入 `:core`。
  - 逐步用 KMP 友好库（如 `kotlinx.serialization`、Ktor、Okio）替换仅 JVM/Android 的网络与序列化实现（或通过接口隔离）。
- [ ] **明确收拢 `:androidApp` 外壳专属能力**：
  - 无障碍自动记账（`SelectToSpeakService` / `AutoAccessibilityService`）、通知监听、短信接收、悬浮确认窗、Android/MIUI 桌面小组件、生物识别。

**阶段验收**：`:core` 模块零 `android.*` 依赖，所有领域单测可在纯 JVM 环境下独立通过。

---

## Phase 5：接入 Windows / macOS 桌面外壳（Compose Multiplatform）

**目标**：复用 `:core` 和共享 Compose MD3E UI，产出桌面端应用。

- [ ] **新增 `:desktopApp` 模块**（Compose Multiplatform Desktop / JVM Target）。
- [ ] **实现桌面端平台接口**：
  - 本地数据目录（Windows `%APPDATA%` / macOS `~/Library/Application Support`）、系统原生文件选择对话框、配置存储。
- [ ] **桌面端 UI 与交互适配**：
  - 导航栏自适应：窄屏显示底部 `NavigationBar` / Floating Toolbar，宽屏切换为左侧 `NavigationRail` 或常驻侧边栏。
  - 主明细/账户/设置页在大屏下采用“左侧列表 + 右侧详情”双栏布局。
  - 补齐桌面交互：窗口尺寸记忆、键盘快捷键（如 `Ctrl/Cmd + N` 快速记账、`Ctrl/Cmd + F` 搜索）、鼠标右键菜单。
  - 通过能力开关隐藏桌面端不适用的入口（无障碍自动记账、短信记账、桌面小组件等）。
- [ ] **打包分发**：配置 Compose Desktop 原生打包（Windows `.msi` / `.exe`、macOS `.dmg`）。

---

## 新手执行建议

| 阶段 | 建议投入重点 | 预期收获 |
| --- | --- | --- |
| **Phase 0 → 1** | 优先完成 | 完成改名换包并立刻看到纯 MD3E 效果，熟悉 Compose 主题与组件体系 |
| **Phase 2 → 3** | 边用边改，按模块逐个推进 | 彻底掌握 Compose 状态管理与列表交互，消除 XML 历史包袱 |
| **Phase 4 → 5** | Android 版稳定后再启动 | 顺理成章切入 KMP 与桌面端，避免前期被多平台配置劝退 |
