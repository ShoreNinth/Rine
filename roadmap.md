# Rine（原 OenTap / 一点记）Android MD3E 演进 Roadmap

> **当前状态（2027-01-02）**：**Phase 0–3 已全部完成并通过构建验证**（`testDebugUnitTest`、`assembleDebug`、`assemblePreview` 全部通过），目前处于 **Phase 3.5（剩余 XML 页面全面迁往 Compose）与 Android 真机试用打磨** 并行阶段。
> **跨平台迁移（Phase 4 / Phase 5）已暂停**；近期只聚焦 Android 端剩余 XML/ViewBinding 页面 Compose 化、试用中发现的问题修复与 UI/交互打磨。新会话无需为多平台/KMP 提前做架构拆分或兼容约束，待后续明确重启时再推进。

本路线图记录已完成改造及后续计划：
1. **视觉与交互统一（Phase 0–3 已完成，Phase 3.5 进行中）**：已完成去品牌化、移除设计语言类第三方 UI 依赖与老旧 vendored View，以及核心业务流程的 **Material 3 Expressive (MD3E)** Compose 化；当前继续推进剩余 `extra/`、`detail/extra/`、`transfer/`、`auto/`、`sms/`、`voice/`、`scheme/`、`misc/`、`appwidget/`、混合页及弹窗的全面 Compose 迁移与旧 XML 清理。
2. **架构解耦与跨平台（已暂停）**：后续如需移植 Windows / macOS，再启动 **纯 Kotlin 内核（Core）+ 平台外壳（Shell）**。

> **推进原则**：小步快跑、每阶段都保持 App 可编译可运行（`testDebugUnitTest`、`assembleDebug`、`assemblePreview` 通过），不一次性推倒重来。

```mermaid
flowchart LR
    P0["Phase 0\n改名换包与基线准备\n(已完成)"] --> P1["Phase 1\n剥离 Miuix 与液态玻璃\n(已完成)"]
    P1 --> P2["Phase 2\n替换老旧第三方 View\n(已完成)"]
    P2 --> P3["Phase 3\n核心页面迁往 Compose\n(已完成)"]
    P3 --> P35["当前：Phase 3.5\n剩余 XML 全面迁往 Compose\n& Android 真机打磨"]
    P35 -. "已暂停" .-> P4["Phase 4\n拆分 Core 内核模块\n(已暂停)"]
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

- [x] **主题与页面骨架**：`ui/LedgerUi.kt` 切为 `MaterialExpressiveTheme` + `MotionScheme.expressive()` + 动态取色；`ui/LedgerPage.kt` 重写为 MD3 `LargeFlexibleTopAppBar` / `TopAppBar` 骨架；`MainActivity` 底部导航改为 M3 `NavigationBar` + 64dp 圆形加号按钮；`BalanceCard` 移除毛玻璃层改用渐变遮罩。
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
  - `setting/`：主设置页及全部 17 个二级页均迁移至 `LedgerPage` + `LedgerPreference`，删除 14 个废弃布局 XML（`home_order_item.xml` 仍被 `extra/ChartHomeSettingActivity` 使用，`CommonSetting*` 仍被 `extra/` 等次级模块引用故保留）。
  - `manage/`：`ManageActivity` / `ManageEditActivity` 及遗留的 `BookManageActivity`、`DetailActionConfigActivity` 全部迁完，删除 4 个废弃布局 XML（`book_list_activity`、`book_list_item`、`detail_action_setting_activity`、`detail_action_order_item`）。
- [x] **第二批（预算、报销与账户）**：
  - `budget/`：`BudgetActivity`（合并原 ViewPager + 3×`BudgetFragment` 为单页 `LedgerSegments`）、`BudgetEditActivity`、`CycleListActivity`、`CycleEditActivity` 均迁 `LedgerPage`；删除 `BudgetFragment`、`BudgetListAdapter`、`CycleListAdapter` 及对应布局与菜单资源。
  - `bx/`：`BxActivity`、`PreActivity`、`BxConfirmActivity`、`PreConfirmActivity` 均迁 `LedgerPage`；新建共享 `detail/DetailRowCompose.kt`；删除 `BxWaitFragment`、`BxFinishFragment`、`PreListFragment`、`BxListAdapter` 及对应布局与菜单资源。
  - `account/`：`AccountFragment`（单 `ComposeView` 容器）、`AccountDetailActivity`、`AccountEditActivity` 全部迁往 Compose；删除死代码 `account/AccountBankSelectActivity`、`AccountBanks`、`AccountListAdapter`、`AccountDetailAdapter`、`AccountItemSpacing` 及 7 个废弃布局（`account_list_group.xml` 仍被 `extra/ExtraAccountAdapters` 使用故保留）。
- [x] **第三批（核心高频页：明细、报表、首页与记账）**：
  - 新增公共基类 `core/base/ComposeFragment.kt`（继承 `XxFragment`，保留 `MainActivity` 的 `onShow()` 刷新分发契约）。
  - `detail/`：`DetailListActivity`、`SearchActivity`、`RecycleActivity` 迁往 Compose；新增 `DetailListCompose.kt`、`DetailBatchController.kt`；删除 `RecycleDetailAdapter.kt`。
  - `chart/`：`ChartFragment` 迁 `ComposeFragment`，`ChartListActivity` 迁 Compose + `ChartListCompose.kt`（`PieChart` 经 `AndroidView` 复用 MPAndroidChart）；删除 `ChartListAdapter`、`ChartBalanceAdapter`、`ChartMonthAdapter` 及 9 个废弃布局。
  - `main/`：`HomeFragment` 与 `DetailCreateFragment` 迁 `ComposeFragment`（新增 `EntryFormCompose.kt`），`DetailCreateActivity` 改为 Compose 外壳 + `AndroidView` 承载 `ViewPager`/`KeyboardWidget`；删除 `HomeDayAdapter`、`HomeBudgetAdapter`、`HomeQuickEntryAdapter` 及 6 个废弃布局（`main_home_quick_entry_item.xml` 仍被 `scheme/QuickEntryActivity` 使用故保留）。

**阶段验收**：核心主流程（首页、记账、明细/搜索/回收站、账户、报表、预算/周期、报销/预收支、管理、设置）全部由纯 Compose MD3E 驱动；`testDebugUnitTest`、`assembleDebug`、`assemblePreview`（R8）均已通过，且已完成首轮真机启动、记账、账户页问题修复。

---

## Phase 3.5：剩余 XML 页面全面迁往 Compose 与新 Android 标准适配【进行中】

**目标**：将应用内除系统 RemoteViews（桌面小组件、通知栏）之外的所有剩余 XML / ViewBinding 页面、混合页内嵌列表、底部弹窗与自定义 View 全部迁移至 MD3E Compose，同时积极适配 Android 15 / 16 / 17 新平台规范（`targetSdk = 36` / `compileSdk = 37`），最终清理废弃 XML 布局与旧适配器/外壳。

> **迁移原则**：
> - **一步到位迁 `LedgerPage`**：后续页面优先直接迁移为 `LedgerPage`（MD3E 顶栏 + `enableEdgeToEdge()`）+ `LedgerPreference` / `LedgerSegments`，不再保留 `XxActivity` / `XxSettingActivity` 外壳，避免二次返工。
> - **特例边界**：`CommonWebViewActivity` 改为 `LedgerPage` + `AndroidView { WebView }`；`AutoConfirmOverlay` 评估抽离共享 Compose 内容与轻量 `WindowManager` 宿主；桌面小组件与通知栏 `RemoteViews` 按平台约束保留 XML（或后续可选迁 Jetpack Glance）。

### 已完成
- [x] `extra/AccountBalanceNotifyActivity`：`account_balance_notify_activity.xml` 已直接替换为 `AccountBalanceNotifyScreen.kt`（通过 `ComposeView.ledgerContent` 接入，已删除原 XML 并补齐视觉与功能测试；后续可与其他设置页一并收口至 `LedgerPage`）。

### 批次 A：`extra/` 扩展功能页（25 个）
- [ ] **账户扩展（9 个）**：`AccountExpireNotifyActivity`（`account_expire_notify_activity.xml`）、`CreditManageFeeActivity`（`credit_manage_fee_activity.xml`）、`AccountDetailCheckActivity`（`account_reconciliation_activity.xml`）、`AccountSortHomeActivity`（`account_sort_home_activity.xml`）、`AccountSortActivity`（`account_sort_activity.xml`）、`AccountGroupSortActivity`（`account_sort_group_activity.xml`）、`AccountListActivity`（`account_manage_activity.xml`）、`AccountTypeCreateActivity`（`account_type_create_activity.xml`）、`AccountIconActivity`（`detail_type_edit_activity.xml`）。
- [ ] **预算 / 报表 / 币种 / 分类 / 位置 / 帮助（9 个）**：`BudgetTransferActivity`（`budget_transfer_activity.xml`）、`BudgetDetailActivity`（`detail_list_activity.xml`）、`ChartDetailListActivity`（`detail_list_activity.xml`）、`ChartHomeSettingActivity`（`account_sort_tip.xml` + `home_order_item.xml`）、`CommonlyTypeActivity`（`detail_type_commonly_activity.xml`）、`DetailCurrencyActivity`（`detail_currency_activity.xml`）、`LocationEditActivity`（`location_edit_activity.xml`）、`TypeIconActivity`（`detail_type_icon_activity.xml`）、`CommonWebViewActivity`（`common_webview_activity.xml`）。
- [ ] **回收站 / 备注 / 高级筛选（7 个）**：`RecycleTypeActivity`（`recycle_type_activity.xml`）、`RecycleForAccountActivity`（`recycle_list_activity.xml`）、`RecycleForBookActivity`（`recycle_list_activity.xml`）、`RemarkSettingActivity`（`detail_remark_setting_activity.xml`）、`RemarkManageActivity`（`detail_common_remark_setting_activity.xml`）、`SearchFilterActivity`（`main_search_filter_activity.xml`）、`SearchFilterSelectActivity`（`main_search_select_activity.xml`）。

### 批次 B：`detail/` 及 `detail/extra/` 明细批量与扩展（7 个）
- [ ] `DetailBatchEditActivity`（`detail_batch_edit_activity.xml`）、`DetailRefundActivity`（`detail_refund_activity.xml`）、`DetailRefundListActivity`（`detail_refund_list_activity.xml`）、`DetailSplitActivity`（`detail_split_activity.xml`）、`FamilyCardActivity`（`family_card_activity.xml`）、`InstallmentCreateActivity`（`installment_create_activity.xml`）、`RefundSearchActivity`（`main_search_activity.xml`）。

### 批次 C：`transfer/` 备份、WebDAV 与导入导出（7 个）
- [ ] `BackupActivity`（`backup_activity.xml`）、`WebDavSettingActivity`（`backup_web_login_activity.xml`）、`TransferTabsActivity`（`setting_backup_activity.xml`）、`ExportFragment`（`setting_export_fragment.xml` + `setting_export_fragment_setting.xml`）、`ImportFragment`（`setting_import_fragment.xml`）、`ImportManageActivity`（`import_manage_activity.xml`）、`ImportPreviewActivity`（`recycle_list_activity.xml` + `dialog_import_type.xml`）。

### 批次 D：`auto/`、`sms/`、`voice/` 自动记账、短信与语音（9 个）
- [ ] `AutoConfirmActivity`（`auto_confirm_panel.xml`，含 `AutoConfirmOverlay` 悬浮确认面板评估与迁移）、`AutoAccountSettingActivity`（`setting_auto_account_activity.xml`）、`AutoCustomPkgActivity`（`auto_custom_pkg_activity.xml`）、`AutoDefaultTypeActivity`（`auto_default_type_activity.xml`）、`AutoDraftActivity`（`auto_draft_activity.xml`）、`AutoNotifySettingActivity`（`setting_auto_notify_activity.xml`）。
- [ ] `SmsActivity`（`sms_activity.xml`）、`SmsFilterActivity`（`sms_filter_activity.xml`）、`VoiceEntryActivity`（`main_home_voice_layout.xml`）。

### 批次 E：`scheme/`、`misc/`、`appwidget/`、`startup/`（8 个）
- [ ] `DetailTemplateCreateActivity`（`detail_template_create_activity.xml`）、`QuickEntryActivity`（`quick_entry_activity.xml`）、`SchemeActivity`（`detail_template_activity.xml`）。
- [ ] `DetailCalendarActivity`（`detail_calendar_activity.xml` 及 header XML）、`DetailPhotoActivity`（`detail_photo_activity.xml`）、`PhotoCropActivity`（纯代码 Android View 迁 Compose Canvas）、`AppWidgetDataSettingActivity`（`setting_app_widget_data_activity.xml`）、`StartupActivity`（`startup_activity.xml`）。

### 批次 F：混合页面去 XML 收口、弹窗与历史残留清理
- [ ] **管理页内嵌列表去 XML**：`ManageActivity` 及 7 个子类（`CategoryManageActivity`、`SubCategoryManageActivity`、`BigTypeSelectActivity`、`TagManageActivity`、`ShopManageActivity`、`MemberManageActivity`、`misc/CurrencyManageActivity`）移除 `DetailTypeManageActivityBinding` 与各 XML `RecyclerView` item，改为纯 Compose 列表与拖拽排序。
- [ ] **样式预览与宿主外壳收口**：`setting/DetailStyleActivity` 预览项改用 `DetailRowCompose`（移除 `DetailListItemBinding`）；`MainActivity`（`main_activity.xml`）、`AccountFragment`（`account_fragment.xml`）、`AccountBalanceNotifyActivity`、`AccountBankSelectActivity` 统一收口为纯 Compose / `LedgerPage`。
- [ ] **XML 弹窗与自定义输入控件**：迁移 `ChartSummarySheet`（`chart_summary_dialog.xml`）、`ChartTypePickerSheet`（`chart_type_picker_fragment.xml`）、`BackupDialogSheet`（`backup_dialog.xml` / `backup_import_dialog.xml`）、`DayPickerDialog`（`base_day_picker_dialog.xml`）、`KeyboardDialog` / `KeyboardWidget`（`widget_keyboard*.xml`）。
- [ ] **废弃资源与旧基类清理**：清理已无引用的历史残留布局（如 `bx_confirm_activity.xml`、`pre_confirm_activity.xml`），待全部页面迁完后删除不再使用的 `CommonSetting*`、`CommonOptionTextView`、`DetailListAdapter`、`XxActivity`、`XxSettingActivity` 及配套 XML（**保留** Android RemoteViews 必需的桌面小组件与通知栏 XML：`app_widget_layout*.xml`、`miui_widget_layout*.xml`、`auto_notify_layout.xml`、`auto_widget_layout.xml`）。

### 新 Android 标准与 AOSP 规范适配（Android 15 / 16 / 17，随 Phase 3.5 与测 Bug 同步推进）

#### 1. 安全、权限与 Manifest 合规
- [ ] **移除已废弃的 `security-crypto`**：`WebDavConfig` 统一收口到 Android Keystore + `Cipher(AES/GCM)`，删除 `androidx.security:security-crypto:1.1.0-alpha06` 依赖。
- [ ] **收紧明文流量策略**：`AndroidManifest.xml` 将全局 `android:usesCleartextTraffic` 改为 `false`，如需兼容局域网 HTTP WebDAV 改用 `res/xml/network_security_config.xml` 精细放行。
- [ ] **清理废弃/无效 Manifest 声明**：删除已废弃权限 `USE_FINGERPRINT`（仅保留 `USE_BIOMETRIC`）；移除 `SelectToSpeakService` 上对三方应用无效的 `android:persistent="true"` 并核查 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 说明；评估移除 `android:largeHeap="true"`；补齐 Android 12+ `android:dataExtractionRules` 声明。
- [x] **16 KB 内存页对齐核验（Android 15/16+ 强制）**：当前 debug APK 已通过 `zipalign -c -P 16` 与 `readelf -lW` 校验（唯一原生库 `libandroidx.graphics.path.so` 全 4 个 ABI 均按 `0x4000` 16 KB 对齐；发版前对 `release` 包与 16 KB 模拟器复核）。
- [ ] **清理已替代的 `uCrop` 残留**：已自研 `PhotoCropActivity` 替代裁剪流程后，评估清理 `com.github.yalantis:ucrop` 依赖、`UCropActivity` 声明与手工复制资源。

#### 2. 废弃 Android API 清理
- [ ] **统一迁移 Activity Result API**：将残余 15+ 处 `startActivityForResult` / `onActivityResult`（`StartupActivity`、`BackupActivity`、`BudgetEditActivity`、`BookEditActivity`、`ChartListActivity`、`SearchActivity`、`HomeSettingActivity`、`InstallmentCreateActivity`、`InstallmentDetailActivity`、`DetailRefundListActivity`、`SearchFilterActivity`、`DetailCalendarActivity` 等）全部替换为 `registerForActivityResult(ActivityResultContracts.*)`。
- [ ] **预测性返回手势（Predictive Back）**：`AndroidManifest.xml` 显式配置并验证 `android:enableOnBackInvokedCallback="true"`；移除 `HomeSettingActivity` 残余的 `override fun onBackPressed()`，并将 `onBackPressedCompat()` 逐步收口到 `OnBackPressedDispatcher` / Compose `BackHandler`（及 SDK 36+ `androidx.navigationevent`）。

#### 3. UI 交互与现代系统体验
- [ ] **全量 Edge-to-Edge 与 Insets 规范化**：随页面迁入 `LedgerPage` / `Scaffold` 统一消费状态栏、手势导航栏、挖孔与 IME 软键盘 Insets，消除旧 `fitsSystemWindows` 与手动 `InsetsUtils` 补丁及底部按钮遮挡问题。
- [ ] **接入官方 SplashScreen API**：`StartupActivity` 迁往 `androidx.core:core-splashscreen`（`installSplashScreen()` + `setKeepOnScreenCondition`），消除 Android 12+ 双启动屏闪烁并清理 `startup_activity.xml`。
- [ ] **大屏 / 折叠屏 / 自由窗口适应性（Android 16 API 36+）**：逐步审计并解除 `AndroidManifest.xml` 中非必要的 `android:screenOrientation="portrait"` 锁定，验证旋转、分屏与窗口尺寸变化下的状态保持与排版自适应。
- [x] **静态品牌色板统一**：`LedgerTheme` 已将非动态色浅/深回退色板对齐 `res/values(-night)/colors.xml` 的 `md_theme_*`（`RineLightColorScheme` / `RineDarkColorScheme`），消除 Compose 与 XML 页面/键盘/弹窗间的蓝紫色彩割裂。
- [ ] **非线性字体缩放核查**：检查 `FontScaleHelper` 与 Android 14+ 200% 非线性字体缩放的协作表现。
- [ ] **系统生态特性（按需补齐）**：为自适应启动图标补充 `<monochrome>` 层适配 Material You 主题图标；配置 `locales_config.xml` + `android:localeConfig` 支持 Android 13+ 按应用语言设置；评估将标准小组件（`AppWidget` / `AppWidget2`）迁往 Jetpack Glance 并适配 Android 17 小组件位图内存与刷新约束（MIUI 小组件按兼容性单独评估）。

#### 4. 依赖治理、数据健壮性与质量基线
- [ ] **开启 Debug `StrictMode` 与恢复 Android Lint**：在 `debug` 构建开启 `StrictMode`（捕获主线程磁盘 IO、未关闭资源与泄漏）；逐步开启 `app/build.gradle.kts` 中的 Lint 关键规则（`NewApi`、`Deprecated`、`MissingPermission` 等）辅助测 Bug。
- [ ] **依赖标准化（`libs.versions.toml` + 版本对齐）**：将硬编码依赖迁至 Gradle Version Catalog；移除 `minSdk = 24` 下多余的 `multiDexEnabled = true`；对齐并升级滞后的 AndroidX 核心库（如 `activity-ktx` 与 `activity-compose` 对齐、`core-ktx`、`lifecycle-*`、`work-runtime-ktx`、`fragment-ktx`、`biometric`，保持 `material3:1.5.0` 约束不变）；全量去 XML 后瘦身传统 View 依赖并回归 `assemblePreview`（R8）。
- [ ] **Room Schema 导出与迁移单测**：`AppDatabase` 开启 `exportSchema = true`（配置 `room.schemaLocation` 签入版本库），使用 `MigrationTestHelper` 为 `MIGRATION_2_3` ~ `MIGRATION_5_6` 及后续升级补充自动化迁移测试。
- [ ] **性能与长期演进**：核心流程稳定后引入 **Baseline Profiles** 优化 Compose 冷启动与滑动帧率；中长期评估将 `core/Settings.kt` 由 `SharedPreferences` 渐进迁往 **Jetpack DataStore**；待 Android 17 适配稳定后将 `targetSdk` 由 `36` 推进至 `37`。

---

## 并行推进：Android 平台试用与打磨

**目标**：在 Android 真机日常使用中验证全链路体验，持续修复发现的问题并打磨视觉与交互细节。

### 真机回归清单
- [ ] **首页**：下拉刷新（含立即备份/打开记账等配置）、封面三栏金额与隐身切换、模块排序、最近明细长按菜单、预算列表、快捷入口长按拖动换位与持久化、今日卡及各类顶部提示。
- [ ] **记账**：四个 Tab 切换不丢状态、金额键盘/再记/保存、常用分类选择、账户与转账互换、借贷双账户、备注与拍照、功能 chip 显隐/排序/高亮、模板回填、编辑态与复制/删除。
- [ ] **明细 / 搜索 / 回收站**：统计卡与排序、日/年分组、批量操作（删除/对账/编辑/迁移/合并/关联/导出）与返回键退出、搜索历史回填与长按删除、回收站恢复与彻底删除。
- [ ] **账户**：净资产卡与隐身切换、分组展开/折叠与同组长按拖动排序、待报销跳转、账户详情（余额编辑、信用卡账单/还款/年费/分期）、新增/编辑账户及数字小键盘实时回显。
- [ ] **报表**：卡片顺序、左右滑动切期、账本筛选、饼图/折线、`ChartListActivity` 三种视图及设置/下钻弹层、底部周期栏。
- [ ] **预算 / 周期 / 报销 / 设置**：预算筛选与拖拽、周期任务执行与排序、报销与预收支勾选核销、深浅色与动态取色、字体缩放、手势锁/生物识别、自动记账、备份恢复与桌面小组件。
- [ ] **视觉与稳定性**：检查迁移中页面与 Compose 主页面之间的风格衔接、状态栏/导航栏 Insets、旋转与分屏边界，以及 `preview`（R8）与 `debug` 包行为一致性。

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
| **Phase 3.5（当前重点）** | 进行中 | 将剩余 55 个 XML 页面、混合页内嵌列表及 XML 弹窗一步到位迁往 `LedgerPage` / MD3E Compose，同步适配 Android 15–17 新标准（Edge-to-Edge、Predictive Back、大屏适应性、主题统一与依赖瘦身），并行推进真机打磨 |
| **Phase 4 → 5** | 已暂停 | 仅在明确决定重启跨平台计划时再评估启动 |
