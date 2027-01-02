# Rine（原 OenTap / 一点记）Android MD3E 演进 Roadmap

> **当前状态（2027-01-01）**：**Phase 0–2 已完成并通过验证**，目前进入 **Android 平台试用与打磨期**。
> **跨平台迁移（Phase 4 / Phase 5）已暂停**；近期只聚焦 Android 端试用中发现的问题修复、UI/交互不协调处打磨，以及必要的局部改进。新会话无需为多平台/KMP 提前做架构拆分或兼容约束，待后续明确重启时再推进。

本路线图记录已完成改造及后续备选方向：
1. **视觉与交互统一（已完成基础层与旧库清理）**：移除设计语言类第三方 UI 依赖，重构为 **Material 3 Expressive (MD3E)** Compose 基础层，并在 Android 端持续打磨体验。
2. **架构解耦与跨平台（已暂停）**：后续如需移植 Windows / macOS，再启动 **纯 Kotlin 内核（Core）+ 平台外壳（Shell）**。

> **推进原则**：小步快跑、每阶段都保持 App 可编译可运行（`.\gradlew.bat testDebugUnitTest` 与 `.\gradlew.bat assembleDebug` 通过），不一次性推倒重来。

```mermaid
flowchart LR
    P0["Phase 0\n改名换包与基线准备\n(已完成)"] --> P1["Phase 1\n剥离 Miuix 与液态玻璃\n(已完成)"]
    P1 --> P2["Phase 2\n替换老旧第三方 View\n(已完成)"]
    P2 --> TRIAL["当前：Android 试用与打磨\n修 Bug / 调体验 / 消除不协调"]
    TRIAL -. "按需重启" .-> P3["Phase 3\nXML 页面迁往 Compose\n(暂缓)"]
    P3 -. "已暂停" .-> P4["Phase 4\n拆分 Core 内核模块\n(已暂停)"]
    P4 -. "已暂停" .-> P5["Phase 5\n接入 Windows / macOS\n(已暂停)"]
```

---

## Phase 0：改名换包、基线准备与边界确认

**目标**：先完成新品牌标识（应用名与包名）替换，确保本地能顺畅构建和测试，并定好依赖去留边界。

### 0.1 更换应用名与包名（彻底重构）
> 目标标识：
> - 新应用名：`Rine`（原：`一点记` / `OenTap`）
> - 新包名（`applicationId` / `namespace` / Kotlin 包路径）：`dev.shoreninth.rine`
> - 新深链接 Scheme：`rine://`（保留 `xxjz://` 兼容）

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
  - **计划移除（设计语言 / 老旧 UI）**：`miuix-*`、`kyant0:backdrop`、`kyant0:shapes`、`yanzhenjie`（侧滑列表）、`loper7`（日期滚轮）、`rd`（指示器）、`haibin`（日历）、`andrognito`（手势锁）。（其中 `miuix-*` 与 `kyant0:*` 已在 Phase 1 移除）
  - **建议暂留（功能型库）**：`MPAndroidChart`（报表图表）、`Glide`（图片加载）、`uCrop`（图片裁剪）——官方 MD3E 不提供这类控件，等 Phase 4/5 跨平台时再考虑换 KMP 方案（如 Coil 3、Compose Canvas 图表）。

---

## Phase 1：剥离 Miuix 与液态玻璃 → 纯 Compose MD3E 基础层

**目标**：视觉上最快变成纯 MD3E，几乎不改动核心业务逻辑。

- [x] **替换主题与页面骨架**（已迁至 MD3E 并通过构建验证）：
  - 在 `ui/LedgerUi.kt` 中将 `LedgerTheme` 从 `MiuixTheme` 切换为 MD3E `MaterialExpressiveTheme`（接入动态取色 `Settings.dynamicTheme` 与深浅色；过渡期的 `MiuixTheme` 兼容桥已随 miuix 清理删除）。
  - 重写 `ui/GlassPage.kt`，用 MD3 `TopAppBar` / `LargeFlexibleTopAppBar` + `exitUntilCollapsedScrollBehavior` 替代 `GlassTopAppBar` 与 `LayerBackdrop`（`Page` 内容 lambda 去掉 `Backdrop?` 参数，并同步应用 `DynamicColors`）。
- [x] **替换共享 Compose 组件（`ui/` 目录）**（已迁至 MD3E 并通过构建验证；另新增 `ui/LedgerPreference.kt` 提供 MD3 版 `LedgerCard`/`SmallTitle`/`BasicComponent`/`ArrowPreference`/`SwitchPreference`/`WindowDropdownPreference` 供业务页替换，`GlassIconButton` 已全部换为 M3 `IconButton`；`LedgerSegments` 已对外开放并替代 `GlassSegmentedTabRow`）：
  - 依次替换 `LedgerForm`、`LedgerActionSheet`、`LedgerList`、`LedgerMenu`、`LedgerNotice`、`LedgerPicker`、`LedgerSegments`、`HomeCards`、`ChoicePanel`、`EntryCharges`、`EntryInputs`。
- [x] **替换主页底部导航栏**（已迁至 MD3 并通过构建验证）：
  - 在 `main/MainActivity.kt` 中将 `GlassBottomTabs` 替换为 MD3 `NavigationBar`，加号按钮由 `GlassButton` 改为 MD3 `Surface` 圆形按钮（保留点击/长按与三种位置设置，去掉 Kyant backdrop）。
  - 替换封面卡片 `BalanceCard` 的毛玻璃层为普通渐变遮罩卡片。
- [x] **清理依赖**（已清零并通过构建验证）：
  - 全仓 `top.yukonga.miuix` / `com.kyant` 引用已清零（业务页面全三层迁移完成，`ui/LedgerUi.kt` 的 `MiuixTheme` 兼容桥已删除）。第一层 12 个：`SearchFilterSelectActivity`、`ReportCards`、`AccountBankSelectActivity`、`DetailDatePickerDialog`、`EntryAccounts`、`BudgetCards`、`MemberEditActivity`、`BookSelectSheet`、`BookTemplateActivity`、`BookCoverActivity`、`AccountCard`、`TagColorDialog`；第二层 18 个：`SettingActivity`、`BookSettingActivity`、`AboutActivity`、`ManageActivity`、`ManageEditActivity`、`CategoryEditActivity`、`BookEditActivity`、`TagEditActivity`、`CurrencyEditActivity`、`CalendarCard`、`AutoSettingActivity`、`AutoConfigActivity`、`ImportContent`、`ImportAccountActivity`、`LchImportActivity`、`LedgerHelpActivity`、`AccountTypeSelectActivity`、`InstallmentDetailActivity`；第三层 4 个：`AccountReportCards`（`LedgerSegments` + `LedgerCard`）、`AccountChartActivity`（M3 `ModalBottomSheet`）、`ChartControls`（普通底栏替代 Kyant backdrop）、`TransferTabsActivity`（M3 `PrimaryTabRow`）。
  - 已从 `app/build.gradle.kts` 移除 `miuix-*`（glass/preference/icons-symbol）与 `kyant0:backdrop`/`shapes` 依赖，并删除 `AndroidManifest.xml` 的 `tools:overrideLibrary="top.yukonga.miuix.kmp.blur"`；`ui/glass/` 目录已删除。

**阶段验收**：无 Miuix / Kyant 依赖，App 编译通过，主页/设置/表单页深浅色与字体缩放正常。

### Phase 1 交付快照与审查/测试指南（2027-01-01）

> **状态**：已完成换行符清理、代码审查修复，且本地已验证 `testDebugUnitTest`、`assembleDebug`、`assemblePreview`（含 R8 混淆）全部通过，待真机/模拟器手测回归后提交（基线 commit 为 `2e05038 test: phase 0 passed`）。

#### 改动清单（相对 `2e05038`）

- **主题与骨架（3 个文件）**
  - `ui/LedgerUi.kt`：`LedgerTheme` 改为 `MaterialExpressiveTheme` + `MotionScheme.expressive()` + 动态取色（SDK < 31 回退静态 `light/darkColorScheme`）；删除过渡期 `MiuixTheme` 兼容桥；`Text`/`Icon`/`DropdownMenu` 等换 M3；`BalanceCard` 毛玻璃改普通渐变遮罩。
  - `ui/GlassPage.kt`：重写为 MD3E 骨架 —— `Page` 用 `LargeFlexibleTopAppBar` + `exitUntilCollapsedScrollBehavior` + `nestedScroll`（`LazyListScope`）；`ListPage` 用固定 `TopAppBar`（`ColumnScope`）；`Page` 内容 lambda 去掉 `Backdrop?` 参数；返回键用 `R.drawable.ot_back`。
  - `main/MainActivity.kt`：`GlassBottomTabs` → M3 `NavigationBar`（`windowInsets = WindowInsets(0,0,0,0)`，保留 tab 顺序/选中逻辑与 28dp 圆角）；`GlassButton` → 64dp 圆形 `Surface` + `combinedClickable`（保留点击/长按与三种加号位置）。
- **共享 Compose 组件（12 个文件）**
  - 新增 `ui/LedgerPreference.kt`：`LedgerCard`、`SmallTitle`、`BasicComponent`、`ArrowPreference`、`SwitchPreference`、`WindowDropdownPreference`（参数名对齐 Miuix，内部 M3）。
  - 重写 `LedgerSegments`（改为 public 胶囊分段，替代 `GlassSegmentedTabRow`）、`LedgerNotice`（横幅 + `MaterialAlertDialogBuilder` 版 `showLedgerMessage`/`confirmWithOption`）、`LedgerPicker`（新增私有 `LedgerNumberPicker` 替代 Miuix `NumberPicker`，`showLedgerPicker` 仍用 `BottomSheetDialog`）、`EntryInputs`、`LedgerForm`、`LedgerActionSheet`、`HomeCards`、`LedgerList`、`LedgerMenu`、`ChoicePanel`。
  - `GlassIconButton` 全部（6 处）换 M3 `IconButton`。
- **业务页面（34 个，全三层完成）**
  - 第一层 12 个：`extra/SearchFilterSelectActivity`、`chart/ReportCards`、`extra/AccountBankSelectActivity`、`detail/DetailDatePickerDialog`、`main/entry/EntryAccounts`、`budget/BudgetCards`、`manage/MemberEditActivity`、`widget/BookSelectSheet`、`extra/BookTemplateActivity`、`extra/BookCoverActivity`、`account/AccountCard`、`manage/TagColorDialog`。
  - 第二层 18 个：`setting/SettingActivity`、`setting/BookSettingActivity`、`setting/AboutActivity`、`manage/ManageActivity`、`manage/ManageEditActivity`、`manage/CategoryEditActivity`、`manage/BookEditActivity`、`manage/TagEditActivity`、`misc/CurrencyEditActivity`、`misc/CalendarCard`、`auto/AutoSettingActivity`、`auto/AutoConfigActivity`、`transfer/import/ImportContent`、`transfer/import/ImportAccountActivity`、`transfer/lch/LchImportActivity`、`extra/LedgerHelpActivity`、`account/AccountTypeSelectActivity`、`detail/extra/InstallmentDetailActivity`。
  - 第三层 4 个（特殊容器）：`extra/AccountReportCards`（`LedgerSegments` + `LedgerCard`，`return@LedgerCard`）、`extra/AccountChartActivity`（`WindowBottomSheet` → M3 `ModalBottomSheet`，带 `@OptIn(ExperimentalMaterial3Api::class)`）、`chart/ChartControls`（去 Kyant backdrop，底栏改 `shadow(8.dp)+clip+surfaceContainer`，`md_theme_background` → `colorScheme.background`，`body1` → `typography.bodyLarge`）、`transfer/TransferTabsActivity`（Miuix `TabRow` → M3 `PrimaryTabRow` + `Tab`）。
- **删除与依赖清理**
  - 删除 `ui/glass/GlassBottomTabs.kt`、`GlassButton.kt`、`GlassDragUtils.kt`（`ui/glass/` 目录已不存在）。
  - `app/build.gradle.kts`：移除 `miuix-glass`、`miuix-preference`、`miuix-icons-symbol`（`miuixVersion` 变量一并删）、`io.github.kyant0:backdrop`、`io.github.kyant0:shapes`；保留 `material3:1.5.0`、`foundation:1.13.0`、`material-icons-extended:1.7.8`。
  - `app/src/main/AndroidManifest.xml`：删除 `<uses-sdk tools:overrideLibrary="top.yukonga.miuix.kmp.blur" />` 与 `xmlns:tools`。
- **文档**：`AGENTS.md` 依赖边界/UI 约定/署名同步；`roadmap.md` Phase 1 全部勾选。
- **已知需要重点回归的迁移差异**
  - M3 `Text` 默认色来自 `LocalContentColor`，全仓迁移处已补显式 `onSurface`/`onSurfaceVariant`；仍可能有漏网的黑色文字（深色模式下最明显）。
  - Miuix `TextButton(text=, colors=)` 改成 M3 `TextButton(onClick){ Text(...) }`：影响 `ManageEditActivity` 图标按钮、`LchImportActivity`、`ImportContent`、`InstallmentDetailActivity`、`AccountChartActivity` 的禁用态与颜色。
  - `AutoSettingActivity` 通知卡片由 `Card(onClick/onLongPress)` 改成 `LedgerCard + combinedClickable`。
  - `LedgerPicker` 的数字滚轮是全新实现，需重点测滚动吸附、日期/时间联动、月份边界。
  - `showLedgerMessage` / `confirmWithOption` 从 Miuix 弹窗改为 `MaterialAlertDialogBuilder`，需核对按钮语义（取消/关闭/中性按钮）与 `cancelable` 行为。
  - 原 `GlassSegmentedTabRow` 的 36dp 胶囊分段统一换成 `LedgerSegments`（44/48dp 高），`AccountReportCards` 标题行高度会略增。

#### 在另一台设备上的审查与测试

**1. 环境与命令**

- JDK 17（`JAVA_HOME` 指向 JDK 17+）。
- Android SDK 需具备：`platforms;android-37.2`、`build-tools;37.0.0`、`platform-tools`、`cmdline-tools;latest`（原设备只有 JDK 17 + platform-tools，缺前三项所以未编译）。
- `gradle.properties` 里 `org.gradle.jvmargs=-Xmx6g -XX:MaxMetaspaceSize=3g`；若机器内存 ≤ 8GB 请临时调小或加 `--no-daemon`，否则 daemon 易崩溃。

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
.\gradlew.bat assemblePreview   # R8 混淆验证
```

**2. 编译优先排查点**

- `ui/LedgerPreference.kt`：`LedgerCard`/`SmallTitle`/`BasicComponent`/`ArrowPreference`/`SwitchPreference`/`WindowDropdownPreference` 与 34 个调用页的参数匹配（如 `title`/`summary`/`startAction`/`endActions`/`bottomAction`/`insideMargin`/`onClick`）。
- `ui/GlassPage.kt`：`LargeFlexibleTopAppBar`、`TopAppBarScrollBehavior`、`Scaffold` 参数；17 个子类（含 `SettingActivity` 去掉 `backdrop ->`）。
- `ui/LedgerPicker.kt`：`LedgerNumberPicker` 的 `rememberSnapFlingBehavior` / `LazyListState` API。
- `extra/AccountChartActivity.kt`：`ModalBottomSheet`、`rememberModalBottomSheetState(skipPartiallyExpanded = true)`、`ExperimentalMaterial3Api` opt-in。
- `transfer/TransferTabsActivity.kt`：`PrimaryTabRow`、`Tab`。
- `main/MainActivity.kt`：`NavigationBar`、`combinedClickable`。
- `ui/LedgerUi.kt`：删除 `MiuixTheme` 兼容桥后若还有遗漏引用会直接报错（预期全仓为 0）。

**3. 真机/模拟器回归清单**

- **启动与主题**：冷启 → 启动页 → 主页；深浅色切换、Android 12+ 动态取色、系统字体缩放（大字号）下各页不截断不重叠。
- **主页**：底部 3 个 Tab 切换与选中态、加号按钮点击/长按、加号位置三种设置模式、抽屉、`BalanceCard` 显隐金额、`FirstEntry` 首笔记账卡片。
- **页面骨架**：`GlassPage` 页面（设置、书设置、分类/标签/账本编辑、导入导出、报销/预算等）的大标题折叠、返回键、输入法弹出时表单滚动与底部按钮避让。
- **记账**：`EntryInputs` 金额/备注输入、`LedgerPicker` 日期/时间与数字滚轮吸附、`LedgerForm` 保存/删除按钮。
- **提示与弹窗**：`showLedgerMessage`（含中性按钮与仅取消/关闭两种路径）、`confirmWithOption` 开关行、各页 `LedgerNotice` 横幅。
- **账户与图表**：账户页、`AccountChartActivity` 资产/负债构成切换（`LedgerSegments`）与「报表设置」底部弹层（开关 + 环图最多显示下拉 + 完成按钮）、`ChartFragment`/`ChartListActivity` 底部周期栏（无 backdrop 后的遮挡与阴影）、`ChartControls` 的左右滑动切期。
- **导入导出**：`TransferTabsActivity` 顶部 Tab 与 ViewPager 双向联动、`ImportContent`/`ImportAccountActivity`/`LchImportActivity` 按钮的可用/禁用态与颜色。
- **自动记账与管理**：`AutoSettingActivity` 通知卡片点击/长按、`AutoConfigActivity`、`ManageEditActivity`（图标按钮）、`TagColorDialog`、`CalendarCard`、`CurrencyEditActivity`、`AboutActivity`。
- **边界**：旋转屏幕/分屏/深色切换后 `ModalBottomSheet`、分段控件状态；返回栈与预测性返回手势。

**4. 若编译或运行发现问题**：优先修 `LedgerPreference.kt` / `GlassPage.kt` 等共享层（影响面大），再把修复同步回文档/日志。

---

## Phase 2：移除老旧第三方 View（调整局部交互）

**目标**：清理 `app/src/main/java/com/` 下的 vendored 第三方 UI 源码，统一交互规范。

- [x] **替换日期滚轮与指示器**：
  - 删除废弃的 `loper7` 4 处 XML 布局及相关资源属性（日期/时间选择已统一走 `ui/LedgerPicker.kt`）。
  - 1 处 `rd` 指示器 → 重写为自研原生 [PageIndicatorView](app/src/main/java/dev/shoreninth/rine/core/widget/PageIndicatorView.kt)。
- [x] **重构 `yanzhenjie.SwipeRecyclerView`**：
  - 全部布局替换为标准 `androidx.recyclerview.widget.RecyclerView`，原 header/footer 逻辑迁入各自 Adapter（`DetailSplitActivity`、`DetailActionConfigActivity`、`CalendarDayAdapter`）。
  - 首页卡片顺序拖拽（`HomeSettingActivity`）与详情操作排序（`DetailActionConfigActivity`）改用原生 `ItemTouchHelper`。
- [x] **处理 2 个特殊页面**：
  - **手势密码锁（`andrognito.PatternLockView`）**：用 Compose `Canvas` 自写 [GesturePattern](app/src/main/java/dev/shoreninth/rine/ui/GesturePattern.kt)（兼容原「列+行」图案编码）。
  - **日历账单页（`haibin.CalendarView`）**：以纯 Compose `CalendarCard` + 自研 [LunarCalendar](app/src/main/java/dev/shoreninth/rine/core/util/LunarCalendar.kt) 替代农历与节气计算，删除 `DetailCalendarMonthView.kt`、`cv_*` 布局及 `app/proguard-rules.pro` 中的 `haibin` 规则。
- [x] **清理 vendored 源码**：删除不再引用的 `andrognito`、`haibin`、`loper7`、`ogaclejapan`、`rd`、`yanzhenjie` 目录及对应残留资源。

**阶段验收**：`testDebugUnitTest`（含 `LunarCalendarTest`）、`assembleDebug`、`assemblePreview`（R8 混淆版）全部通过。

---

## 当前阶段：Android 平台试用与打磨

**目标**：在 Android 真机/日常使用中验证 Phase 0–2 改造效果，集中修复发现的问题并优化 UI/交互不协调的地方。

- [ ] **功能与兼容性回归**：日常使用记账、账户、图表、自动记账、语音、报销/预收支、预算周期、备份恢复、小组件与手势锁/日历等核心链路。
- [ ] **视觉与交互一致性排查**：梳理 MD3E Compose 页面与剩余 XML 页面之间的配色、字体、间距、动画、深浅色、弹窗、导航及 insets 不协调处，按影响优先级逐项修复。
- [ ] **稳定性与性能**：留意闪退、异常刷新、R8/preview 包与 debug 包行为差异，必要时补回归单测。

---

## Phase 3：XML 页面分批迁往 Compose（进行中 / 按需推进）

> **状态**：已按需重启第一批。`setting/` 设置模块全部页面（主设置页 + 17 个二级页）已于 2027-01-02 完成 MD3E Compose 迁移、删除 14 个旧布局 XML（`home_order_item.xml` 仍被 `extra/ChartHomeSettingActivity` 使用而保留）并通过 `compileDebugKotlin` / `testDebugUnitTest` / `assembleDebug` / `assemblePreview` 验证；其余模块仍按需推进。

**目标**：后续如决定继续推进，可逐步消灭剩余 XML/ViewBinding 页面，统一 Android 端 UI 技术栈。

按“从简单到复杂”的顺序分批迁移（每迁完一个包就删除对应的 XML 和 RecyclerView Adapter）：
1. **第一批（静态/表单为主）**：
   - [x] `setting/`（设置主页面及全部二级页已迁移 `GlassPage` + `LedgerPreference`，并清理 14 个废弃布局 XML；`home_order_item.xml` 及 `CommonSettingSwitch` / `CommonSettingTextView` / `CommonTextTipView` 仍被其他模块引用故保留）
   - [x] `manage/`（`ManageActivity` / `ManageEditActivity` 两个抽象基类及全部管理/编辑页此前已是 `GlassPage`；2027-01-02 补迁遗留的 `BookManageActivity` 与 `DetailActionConfigActivity`、清理 4 个废弃布局 XML（`book_list_activity` / `book_list_item` / `detail_action_setting_activity` / `detail_action_order_item`），并通过 `testDebugUnitTest` / `assembleDebug` / `assemblePreview` 验证；`account_list_group.xml` 与 `account_sort_tip.xml` 仍被 `extra/` 使用故保留）
2. **第二批（列表与卡片）**：`budget/`（预算与周期）、`bx/`（报销与预收支）、`account/`（账户页与详情）。
   - [x] `budget/`（2027-01-02）：`BudgetActivity`（原 ViewPager+3×BudgetFragment → 单页 LedgerSegments 三 Tab）、`BudgetEditActivity`、`CycleEditActivity`、`CycleListActivity`（分组列表 + 排序模式 + 组内拖拽）均已迁 `GlassPage`；删除 `BudgetFragment` / `BudgetListAdapter` / `CycleListAdapter` 及 `budget_activity` / `budget_fragment` / `budget_fragment_header` / `budget_create_activity` / `cycle_activity` / `cycle_list_item` / `cycle_list_group` / `activity_menu_cycle` 等废弃资源。
   - [x] `bx/`（2027-01-02）：`BxActivity`（合并 BxWaitFragment/BxFinishFragment → LedgerSegments 双 Tab + 勾选合计底栏）、`PreActivity`（合并 PreListFragment）、`BxConfirmActivity` / `PreConfirmActivity`（KeyboardWidget 入 `Page.bottomBar`）已迁 `GlassPage`；新建共享 `detail/DetailRowCompose.kt`（Compose 版明细行，供 bx/account/detail 复用）。
   - [x] `account/`（2027-01-02）：`AccountEditActivity`（GlassPage + ArrowPreference/SwitchPreference 表单 + KeyboardDialog 金额 + AccountIconActivity 选图）、`AccountDetailActivity`（Compose 头卡：余额大字/信用账单日/还款日/可用额度/卡号复制/年费三态/到期提醒；明细列表复用 `DetailRow`；批量条经 `AndroidView` 复用 `DetailBatchBars`；余额长按改 Compose Popup 复制/粘贴）、`AccountFragment`（布局收敛为单 ComposeView；净资产卡 `BalanceCard` + 待报销卡 + LedgerGroup 分组 + `AccountCard` 行，长按拖动排序改 `detectDragGesturesAfterLongPress` 同组内互换）。删除死代码 `account/AccountBankSelectActivity`（实际流程用 `extra/` 版）、`AccountBanks`、`AccountListAdapter`、`AccountDetailAdapter`、`AccountItemSpacing` 及 `account_create_activity` / `account_type_select_activity` / `account_type_list_item` / `account_detail_activity` / `account_detail_activity_header` / `account_fragment_header` / `detail_amount_paste_view` 等废弃布局；manifest 移除死 Activity。`account_fragment.xml` 收敛为单 ComposeView 容器保留，`account_list_group.xml` 仍被 `extra/ExtraAccountAdapters` 使用故保留。以上第二批全部已通过 `testDebugUnitTest` / `assembleDebug` / `assemblePreview` 验证。
3. **第三批（核心高频页）**：`detail/`（明细列表、搜索、回收站）、`chart/`（报表页）、`main/`（`HomeFragment` 与记一笔 `DetailCreateFragment`）。

**阶段验收**：核心主流程（看账、记账、查账户、看报表、设置）全部由纯 Compose MD3E 驱动。

---

## Phase 4：拆出「内核 + 外壳」架构【已暂停】

> **状态**：已暂停，当前 Android 试用期内**不要执行**。待用户明确重启跨平台计划后，再恢复评估以下方案。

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

## Phase 5：接入 Windows / macOS 桌面外壳【已暂停】

> **状态**：已暂停，当前 Android 试用期内**不要执行**。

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

## 执行建议

| 阶段 | 建议投入重点 | 预期收获 |
| --- | --- | --- |
| **Phase 0 → 2** | 已完成 | 完成改名换包、纯 MD3E 基础层与旧第三方 View 清理 |
| **当前：Android 试用打磨** | 当前唯一重点 | 发现并修复真实使用中的 Bug 与视觉/交互不协调处，稳固 Android 体验 |
| **Phase 3（暂缓）** | 按需推进 | 后续有明确需要时再把剩余 XML 页面迁往 Compose |
| **Phase 4 → 5（已暂停）** | 暂不考虑 | 仅在明确决定重启跨平台计划时再评估启动 |
