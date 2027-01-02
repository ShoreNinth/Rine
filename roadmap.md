# Rine（原 OenTap / 一点记）Android MD3E 演进 Roadmap

> **当前状态（2027-01-02）**：**Phase 0–3 已全部完成并通过构建验证**（`testDebugUnitTest`、`assembleDebug`、`assemblePreview` 全部通过），目前进入 **Android 真机试用与打磨期**。
> **跨平台迁移（Phase 4 / Phase 5）已暂停**；近期只聚焦 Android 端试用中发现的问题修复、UI/交互不协调处打磨，以及必要的局部改进。新会话无需为多平台/KMP 提前做架构拆分或兼容约束，待后续明确重启时再推进。

本路线图记录已完成改造及后续备选方向：
1. **视觉与交互统一（Phase 0–3 已完成）**：完成去品牌化、移除设计语言类第三方 UI 依赖与老旧 vendored View，并将全部核心业务流程迁移至 **Material 3 Expressive (MD3E)** Compose 体系。
2. **架构解耦与跨平台（已暂停）**：后续如需移植 Windows / macOS，再启动 **纯 Kotlin 内核（Core）+ 平台外壳（Shell）**。

> **推进原则**：小步快跑、每阶段都保持 App 可编译可运行（`testDebugUnitTest`、`assembleDebug`、`assemblePreview` 通过），不一次性推倒重来。

```mermaid
flowchart LR
    P0["Phase 0\n改名换包与基线准备\n(已完成)"] --> P1["Phase 1\n剥离 Miuix 与液态玻璃\n(已完成)"]
    P1 --> P2["Phase 2\n替换老旧第三方 View\n(已完成)"]
    P2 --> P3["Phase 3\n核心页面迁往 Compose\n(已完成)"]
    P3 --> TRIAL["当前：Android 试用与打磨\n真机回归 / 修 Bug / 调体验"]
    TRIAL -. "已暂停" .-> P4["Phase 4\n拆分 Core 内核模块\n(已暂停)"]
    P4 -. "已暂停" .-> P5["Phase 5\n接入 Windows / macOS\n(已暂停)"]
```

---

## Phase 0：改名换包、基线准备与边界确认【已完成】

**目标**：完成新品牌标识（应用名与包名）替换，建立可顺畅构建与测试的基线，并明确依赖去留边界。

- [x] **改名换包**：应用名切换为 `Rine`，包名（`applicationId` / `namespace` / Kotlin 包路径）迁移至 `dev.shoreninth.rine`，深链接新增 `rine://`（保留 `xxjz://` 兼容）；同步更新多语言 `strings.xml`、`AndroidManifest.xml` 与 `proguard-rules.pro`（保留 `SelectToSpeakService.kt` 独立包名）。
- [x] **引入 MD3E 基础依赖**：接入 `androidx.compose.material3:material3:1.5.0` 与 `material-icons-extended:1.7.8`。
- [x] **明确依赖去留边界**（详见 `AGENTS.md`）：移除设计语言类与老旧第三方 View；保留功能型库（`MPAndroidChart`、`Glide`、`uCrop`、Room、WorkManager、OkHttp、Gson 等）。

---

## Phase 1：剥离 Miuix 与液态玻璃 → 纯 Compose MD3E 基础层【已完成】

**目标**：将共享 UI 层统一到纯 MD3E Compose，彻底移除 Miuix 与 Kyant 依赖。

- [x] **主题与页面骨架**：`ui/LedgerUi.kt` 切为 `MaterialExpressiveTheme` + `MotionScheme.expressive()` + 动态取色；`ui/GlassPage.kt` 重写为 MD3 `LargeFlexibleTopAppBar` / `TopAppBar` 骨架；`MainActivity` 底部导航改为 M3 `NavigationBar` + 64dp 圆形加号按钮；`BalanceCard` 移除毛玻璃层改用渐变遮罩。
- [x] **共享 Compose 组件**：新增 `ui/LedgerPreference.kt`（`LedgerCard`、`SmallTitle`、`BasicComponent`、`ArrowPreference`、`SwitchPreference`、`WindowDropdownPreference`），重写 `LedgerSegments`、`LedgerNotice`、`LedgerPicker`（内置 `LedgerNumberPicker`）、`LedgerForm`、`LedgerActionSheet`、`HomeCards`、`LedgerList`、`LedgerMenu`、`ChoicePanel` 等组件。
- [x] **清理依赖**：全仓 `top.yukonga.miuix` 与 `io.github.kyant0` 引用清零并从 `app/build.gradle.kts` 删除，`ui/glass/` 目录已删除（保留 `NOTICE` 署名）。

---

## Phase 2：移除老旧第三方 View【已完成】

**目标**：清理 `app/src/main/java/com/` 下的老旧 vendored UI 源码，统一交互规范。

- [x] **删除 6 个 vendored 目录及残留资源**：移除 `andrognito`、`haibin`、`loper7`、`ogaclejapan`、`rd`、`yanzhenjie` 源码、废弃布局与 `proguard-rules.pro` 对应规则。
- [x] **原生/Compose 替代**：
  - 手势密码锁：自写 Compose Canvas 版 `ui/GesturePattern.kt`（兼容原「列+行」编码）。
  - 农历与节气：自写纯 Kotlin `core/util/LunarCalendar.kt`（附 `LunarCalendarTest` 单测）。
  - 指示器与列表：自写原生 `core/widget/PageIndicatorView.kt`，列表全面改用标准 `RecyclerView` + `ItemTouchHelper`。

---

## Phase 3：核心 XML 页面分批迁往 Compose【已完成】

**目标**：将全部核心高频模块从 XML/ViewBinding 迁往 MD3E Compose，删除冗余布局与旧适配器。

- [x] **第一批（设置与管理）**：
  - `setting/`：主设置页及全部 17 个二级页均迁移至 `GlassPage` + `LedgerPreference`，删除 14 个废弃布局 XML（`home_order_item.xml` 仍被 `extra/ChartHomeSettingActivity` 使用，`CommonSetting*` 仍被 `extra/` 等次级模块引用故保留）。
  - `manage/`：`ManageActivity` / `ManageEditActivity` 及遗留的 `BookManageActivity`、`DetailActionConfigActivity` 全部迁完，删除 4 个废弃布局 XML（`book_list_activity`、`book_list_item`、`detail_action_setting_activity`、`detail_action_order_item`）。
- [x] **第二批（预算、报销与账户）**：
  - `budget/`：`BudgetActivity`（合并原 ViewPager + 3×`BudgetFragment` 为单页 `LedgerSegments`）、`BudgetEditActivity`、`CycleListActivity`、`CycleEditActivity` 均迁 `GlassPage`；删除 `BudgetFragment`、`BudgetListAdapter`、`CycleListAdapter` 及对应布局与菜单资源。
  - `bx/`：`BxActivity`、`PreActivity`、`BxConfirmActivity`、`PreConfirmActivity` 均迁 `GlassPage`；新建共享 `detail/DetailRowCompose.kt`；删除 `BxWaitFragment`、`BxFinishFragment`、`PreListFragment`、`BxListAdapter` 及对应布局与菜单资源。
  - `account/`：`AccountFragment`（单 `ComposeView` 容器）、`AccountDetailActivity`、`AccountEditActivity` 全部迁往 Compose；删除死代码 `account/AccountBankSelectActivity`、`AccountBanks`、`AccountListAdapter`、`AccountDetailAdapter`、`AccountItemSpacing` 及 7 个废弃布局（`account_list_group.xml` 仍被 `extra/ExtraAccountAdapters` 使用故保留）。
- [x] **第三批（核心高频页：明细、报表、首页与记账）**：
  - 新增公共基类 `core/base/ComposeFragment.kt`（继承 `XxFragment`，保留 `MainActivity` 的 `onShow()` 刷新分发契约）。
  - `detail/`：`DetailListActivity`、`SearchActivity`、`RecycleActivity` 迁往 Compose；新增 `DetailListCompose.kt`、`DetailBatchController.kt`；删除 `RecycleDetailAdapter.kt`。
  - `chart/`：`ChartFragment` 迁 `ComposeFragment`，`ChartListActivity` 迁 Compose + `ChartListCompose.kt`（`PieChart` 经 `AndroidView` 复用 MPAndroidChart）；删除 `ChartListAdapter`、`ChartBalanceAdapter`、`ChartMonthAdapter` 及 9 个废弃布局。
  - `main/`：`HomeFragment` 与 `DetailCreateFragment` 迁 `ComposeFragment`（新增 `EntryFormCompose.kt`），`DetailCreateActivity` 改为 Compose 外壳 + `AndroidView` 承载 `ViewPager`/`KeyboardWidget`；删除 `HomeDayAdapter`、`HomeBudgetAdapter`、`HomeQuickEntryAdapter` 及 6 个废弃布局（`main_home_quick_entry_item.xml` 仍被 `scheme/QuickEntryActivity` 使用故保留）。

**阶段验收**：核心主流程（首页、记账、明细/搜索/回收站、账户、报表、预算/周期、报销/预收支、管理、设置）全部由纯 Compose MD3E 驱动；`testDebugUnitTest`、`assembleDebug`、`assemblePreview`（R8）均已通过，且已完成首轮真机启动、记账、账户页问题修复。

---

## 当前阶段：Android 平台试用与打磨

**目标**：在 Android 真机日常使用中验证全链路体验，持续修复发现的问题并打磨视觉与交互细节。

### 真机回归清单
- [ ] **首页**：下拉刷新（含立即备份/打开记账等配置）、封面三栏金额与隐身切换、模块排序、最近明细长按菜单、预算列表、快捷入口长按拖动换位与持久化、今日卡及各类顶部提示。
- [ ] **记账**：四个 Tab 切换不丢状态、金额键盘/再记/保存、常用分类选择、账户与转账互换、借贷双账户、备注与拍照、功能 chip 显隐/排序/高亮、模板回填、编辑态与复制/删除。
- [ ] **明细 / 搜索 / 回收站**：统计卡与排序、日/年分组、批量操作（删除/对账/编辑/迁移/合并/关联/导出）与返回键退出、搜索历史回填与长按删除、回收站恢复与彻底删除。
- [ ] **账户**：净资产卡与隐身切换、分组展开/折叠与同组长按拖动排序、待报销跳转、账户详情（余额编辑、信用卡账单/还款/年费/分期）、新增/编辑账户及数字小键盘实时回显。
- [ ] **报表**：卡片顺序、左右滑动切期、账本筛选、饼图/折线、`ChartListActivity` 三种视图及设置/下钻弹层、底部周期栏。
- [ ] **预算 / 周期 / 报销 / 设置**：预算筛选与拖拽、周期任务执行与排序、报销与预收支勾选核销、深浅色与动态取色、字体缩放、手势锁/生物识别、自动记账、备份恢复与桌面小组件。
- [ ] **视觉与稳定性**：检查剩余 `extra/` / `misc/` XML 页面与 Compose 主页面之间的风格衔接、状态栏/导航栏 Insets、旋转与分屏边界，以及 `preview`（R8）与 `debug` 包行为一致性。

---

## Phase 4：拆出「内核 + 外壳」架构【已暂停】

> **状态**：已暂停，当前 Android 试用期内**不要执行**。待明确重启跨平台计划后再恢复评估。

**目标**：在项目内建立独立的多平台内核模块 `:core`，确保业务逻辑与 Android 解耦。

- [ ] 新建 `:core` 模块（纯 Kotlin / KMP，零 `android.*` 依赖）。
- [ ] 迁入纯计算与解析模块（`auto/parser/`、`voice/VoiceParser`、`budget/BudgetCalc`、`budget/cycle/CycleSchedule`、`transfer/import/BillParser` 等）。
- [ ] 抽象平台存储/文件/日志接口，迁入 Room 数据库（`AppDatabase`）与仓储层。
- [ ] 收拢 `:androidApp` 专属能力（无障碍、通知监听、短信、悬浮窗、桌面小组件、生物识别）。

---

## Phase 5：接入 Windows / macOS 桌面外壳【已暂停】

> **状态**：已暂停，当前 Android 试用期内**不要执行**。

**目标**：复用 `:core` 和共享 Compose MD3E UI，产出桌面端应用。

- [ ] 新增 `:desktopApp` 模块（Compose Multiplatform Desktop / JVM Target）与桌面端平台接口实现。
- [ ] 适配宽屏导航（`NavigationRail` / 侧边栏）、双栏布局、窗口记忆、键盘快捷键与右键菜单。
- [ ] 配置桌面端原生打包（Windows `.msi`/`.exe`、macOS `.dmg`）。

---

## 阶段总览

| 阶段 | 状态 | 摘要 |
| --- | --- | --- |
| **Phase 0 → 3** | 已完成 | 完成改名换包、纯 MD3E 基础层、旧第三方 View 清理及核心业务全量 Compose 化 |
| **当前：Android 试用打磨** | 进行中（唯一重点） | 真机回归并修复真实使用中的 Bug、刷新与视觉/交互不协调处 |
| **Phase 4 → 5** | 已暂停 | 仅在明确决定重启跨平台计划时再评估启动 |
