package dev.shoreninth.rine.main.entry

import dev.shoreninth.rine.ui.showLedgerMessage
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.viewpager.widget.ViewPager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.scheme.schemeType
import dev.shoreninth.rine.scheme.parseSchemeTime
import dev.shoreninth.rine.data.repo.bookIdMatches
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.ui.LedgerHeader
import dev.shoreninth.rine.ui.RoundAction
import androidx.compose.runtime.mutableStateOf
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.showLedgerActions
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.detail.extra.FeeSplitter
import dev.shoreninth.rine.detail.extra.RefundCodec
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.ComposeView
import dev.shoreninth.rine.extra.ExtraReconciliation
import dev.shoreninth.rine.setting.SettingExtras
import dev.shoreninth.rine.widget.BookSelectSheet
import dev.shoreninth.rine.widget.keyboard.KeyboardWidget
import dev.shoreninth.rine.widget.keyboard.OnKbConfirmListener
import dev.shoreninth.rine.widget.keyboard.OnKbTextChangeListener
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

/** 同一次记账在系统切换主题或屏幕配置后，继续使用原来的四个分页和输入值。 */
internal class EntryDraft : ViewModel() {
    val state = EntryState()
    var initialized = false
    var keyboardValue = "0"
    var initBookId = 0L
    var editDetail by mutableStateOf<DetailEntity?>(null)
    var replaceAmount = false
    var fromVoice = false
}

/**
 * 记一笔页面：支出/收入/转账/借贷 四个 tab 共享一份编辑状态。
 */
class DetailCreateActivity : BaseActivity(), OnKbConfirmListener, OnKbTextChangeListener {

    private lateinit var viewPager: ViewPager
    private lateinit var keyboard: KeyboardWidget
    private lateinit var repository: LedgerRepository
    private lateinit var adapter: PagerAdapter

    private var showTabs by mutableStateOf(true)
    private var showCheckedBadge by mutableStateOf(false)
    private var linkButtonText by mutableStateOf<String?>(null)
    private var linkButtonAction by mutableStateOf<(() -> Unit)?>(null)

    private val draft by viewModels<EntryDraft>()
    val state: EntryState get() = draft.state

    /** 保存去抖：防止双击/键盘连续确认插入两条相同明细。 */
    private var saving = false

    /** 给分期 chip 用：编辑态原明细（原版 DetailCreateFragmentViewModel.getEditEntity）。 */
    fun editingDetail(): DetailEntity? = draft.editDetail

    fun entryBookId(): Long = draft.initBookId.takeIf { it > 0L }
        ?: Settings.get(this).currentBookId.takeIf { it > 0L } ?: 1L

    /** 分期 chip 新建态：先保存这笔支出，成功后直接进入分期创建页（原版 doSave 的 z7 分支）。 */
    fun saveForInstallment() {
        save(false, toInstallment = true)
    }

    /** 分期 chip 编辑普通明细态：按原版 `executeSave(false, true, false)` 一样直接保存。 */
    fun saveNow() {
        save(false)
    }

    /** 原版 DetailCreateStarter.INIT_PRE_INCOME / INIT_PRE_SPEEDING：从应收应付页「添加」进入。 */
    private var initPreIncome = false
    private var initPreSpeeding = false

    /** 原版 DetailCreateStarter "init2"：账户详情页 FAB 指定的预选账户（0 = 无）。 */
    private var initAccountId: Long = 0L

    /**
     * 原版 DetailCreateStarter.INIT_REPAY 的 CreditRepayModel：账户详情页「还款」按钮带入。
     * f1038a = 账户类型（2 信用卡 / 7 借贷）、c = 账户 id、f1039b = 本期应还（sumRepayCurrency）。
     */
    private var creditRepayAccountId: Long = 0L
    private var creditRepayAmount: Double = 0.0

    /** 原版 CreditRepayModel.f1038a：2 信用卡 / 7 借贷 / 90 借贷收款 / 91 借贷还款。 */
    private var creditRepayAccountType: Int = 0

    /** 供 Fragment 读取：该预选账户 id（原版 DetailCreateActivityViewModel.getInitAccountEntity）。 */
    fun initAccount(): Long = initAccountId

    /** 原版 DetailCreateStarter INIT_FOR_CYCLE / INIT_ONLY_SPEEDING：为周期任务/消费分期挑选明细模板。 */
    private var forCycle = false
    private var forInstallment = false
    private var cycleTemplateJson: String? = null

    fun isForCycle(): Boolean = forCycle
    fun isForInstallment(): Boolean = forInstallment

    /** 原版 getCreditRepayModel() != null：本页由「还款」按钮带入。 */
    fun creditRepayAccountId(): Long = creditRepayAccountId

    /** 原版 CreditRepayModel.f1038a（2 信用卡 / 7 借贷 / 90 / 91）。 */
    fun creditRepayType(): Int = creditRepayAccountType

    fun isCreditRepay(): Boolean = creditRepayAccountId > 0L

    /** 预选账户的实体，Fragment 用它判断借贷 Tab 与预填账户。 */
    fun initAccountEntity(): dev.shoreninth.rine.data.entity.AccountEntity? =
        if (initAccountId > 0L) state.accounts.firstOrNull { it.id == initAccountId } else null

    private var currentBookName by mutableStateOf("日常账本")

    private fun renderTitle(bookName: String?) {
        if (bookName != null) currentBookName = bookName
    }

    override fun initContentView() {
        // MD3E 化：detail_create_activity.xml 收敛为纯 Compose 外壳；
        // ViewPager（四个 DetailCreateFragment）与 KeyboardWidget 通过 AndroidView 嵌入；
        // FragmentStatePagerAdapter 要求容器必须有 view id。
        viewPager = ViewPager(this).apply { id = R.id.viewpager }
        keyboard = KeyboardWidget(this).apply {
            setKbOnTextChangeListener(this@DetailCreateActivity)
            setKbOnConfirmListener(this@DetailCreateActivity)
        }
        val composeView = ComposeView(this).apply { ledgerContent { EntryShell() } }
        setContentView(composeView)
    }

    @Composable
    private fun EntryShell() {
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier.fillMaxSize().background(colors.background)
                .statusBarsPadding().navigationBarsPadding()
        ) {
            EntryToolbar()
            if (showTabs) EntryModeTabs(selectedMode = selectedMode, onSelect = ::switchMode)
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(24.dp)).background(colors.surface)
            ) {
                AndroidView(factory = { viewPager }, modifier = Modifier.fillMaxSize())
                if (showCheckedBadge) {
                    Text(
                        stringResource(R.string.account_reconciliation_checked),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                linkButtonText?.let { label ->
                    Button(
                        onClick = { linkButtonAction?.invoke() },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                    ) {
                        Icon(painterResource(R.drawable.ic_link), null, Modifier.size(16.dp))
                        Text(label, fontSize = 13.sp)
                    }
                }
            }
            AndroidView(factory = { keyboard }, modifier = Modifier.fillMaxWidth())
        }
    }

    @Composable
    private fun EntryToolbar() {
        val hideBook = Settings.get(this).hideBookBar
        LedgerHeader(
            title = if (hideBook) getString(R.string.new_detail_label) else currentBookName,
            onNavigate = { finish() },
            onBook = if (hideBook) null else ::showBookPicker,
            back = true
        ) {
            if (!forCycle) {
                if (draft.editDetail != null && state.editingId > 0L) {
                    RoundAction(R.drawable.ic_ui_more, "明细操作", ::showEditActions)
                }
                RoundAction(R.drawable.ic_ui_template, getString(R.string.template_title)) { showTemplateSheet() }
                RoundAction(R.drawable.ic_ui_tune, getString(R.string.menu_setting)) {
                    startActivity(android.content.Intent(this@DetailCreateActivity,
                        dev.shoreninth.rine.setting.DetailSettingActivity::class.java))
                }
            }
        }
    }

    override fun initView(savedInstanceState: Bundle?) {
        repository = LedgerRepository(AppDatabase.get(this))
        // 原版 DetailCreateStarter：报销/应收应付「添加」复用主记账页，靠 INIT_* 标记预置
        // 当前 Tab 与报销/应收应付状态（DetailCreateActivityViewModel.getInitDetailType）。
        if (!draft.initialized) draft.initBookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L)
        // 原版 DetailCreateStarter "init2"：账户详情页 FAB 指定预选账户。
        initAccountId = intent.getLongExtra(EXTRA_INIT_ACCOUNT, 0L)
        // 原版 DetailCreateStarter.INIT_REPAY：账户详情页「还款」带入 CreditRepayModel。
        // getInitPageItem()：信用卡（type 2）→ 转账 Tab；借贷（type 7）→ 借贷 Tab。
        creditRepayAccountId = intent.getLongExtra(EXTRA_REPAY_ACCOUNT, 0L)
        creditRepayAmount = intent.getDoubleExtra(EXTRA_REPAY_AMOUNT, 0.0)
        creditRepayAccountType = intent.getIntExtra(EXTRA_REPAY_ACCOUNT_TYPE, 0)
        val prefillBx = intent.getBooleanExtra(EXTRA_BX, false)
        val prefillPreIncome = intent.getBooleanExtra(EXTRA_PRE_INCOME, false)
        val prefillPreSpeeding = intent.getBooleanExtra(EXTRA_PRE_SPEEDING, false)
        forCycle = intent.getBooleanExtra(EXTRA_FOR_CYCLE, false)
        forInstallment = intent.getBooleanExtra(EXTRA_FOR_INSTALLMENT, false)
        cycleTemplateJson = intent.getStringExtra(EXTRA_FOR_CYCLE_DATA)
        // 原版 DetailCreateActivityViewModel.mInitPreIncome / mInitPreSpeeding（:552-553）：
        // 保存成功后据此提示「已保存至【应收款/应付款】」，见 detail_save_pre_toast。
        initPreIncome = prefillPreIncome
        initPreSpeeding = prefillPreSpeeding
        if (!draft.initialized) initializeEntry(prefillBx)
        setupTabs()
        if (forInstallment) {
            // 原版 DetailCreateActivity.initFragment：只保留支出一个 Fragment，隐藏 TabLayout。
            showTabs = false
            viewPager.offscreenPageLimit = 1
        }
        if (forCycle) {
            keyboard.setBtnSaveText(R.string.action_confirm)
            keyboard.findViewById<android.view.View?>(R.id.keyboard_btn_save_and_recreate)
                ?.visibility = android.view.View.GONE
        }
        if (draft.initialized) {
            if (draft.replaceAmount) prefillAmount() else keyboard.setValue(draft.keyboardValue)
            if (state.editingId > 0L) setupEditBadges()
        } else {
            loadBaseData()
        }
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailCreateActivity)
            renderTitle(db.accountBookDao().find(entryBookId())?.name)
        }
        // 原版 DetailCreateActivity.java:474-476：桌面快捷方式「模板」带 INIT_TEMPLATE 进入时直接弹出模板选择器，消费后清除标记
        if (intent.getBooleanExtra(dev.shoreninth.rine.core.AppShortcuts.EXTRA_INIT_TEMPLATE, false)) {
            intent.putExtra(dev.shoreninth.rine.core.AppShortcuts.EXTRA_INIT_TEMPLATE, false)
            showTemplateSheet()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // 键盘保留原始输入（如 12.），显示金额则已格式化成两位小数。
        draft.keyboardValue = keyboard.getValue()
        super.onSaveInstanceState(outState)
    }

    private fun initializeEntry(prefillBx: Boolean) {
        if (creditRepayAccountId > 0L) {
            // 原版 DetailCreateActivityViewModel.getInitPageItem()：
            // 信用卡（2）→ 转账 Tab；借贷（7）→ 借贷 Tab；借贷收款（90）→ 支出 Tab；借贷还款（91）→ 收入 Tab。
            state.mode = when (creditRepayAccountType) {
                2 -> 2
                7 -> 3
                90 -> 0
                91 -> 1
                else -> 2
            }
            if (creditRepayAmount != 0.0) {
                state.amountText = java.math.BigDecimal(kotlin.math.abs(creditRepayAmount))
                    .setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
            }
        } else when {
            prefillBx -> {
                state.mode = 0
                state.tabs[0].bx = 1
            }
            initPreIncome -> {
                state.mode = 1
                state.tabs[1].isPre = true
            }
            initPreSpeeding -> {
                state.mode = 0
                state.tabs[0].isPre = true
            }
            forCycle && forInstallment -> state.mode = 0
            else -> state.mode = Settings.get(this).defaultTab.coerceIn(0, 3)
        }
        // 原版 DetailCreateStarter.startToCreateNew(context, millis)：extra "init4" 指定记账日期
        val initTime = intent.getLongExtra(EXTRA_INIT_TIME, 0L)
        if (initTime > 0L) state.time = initTime
    }

    /** 原版顶栏「账本」→ detail/selector/BookSelectDialog（底部弹窗）。 */
    private fun showBookPicker() {
        lifecycleScope.launch {
            val books = AppDatabase.get(this@DetailCreateActivity).accountBookDao().all()
            if (books.isEmpty()) return@launch
            val current = entryBookId()
            BookSelectSheet.show(this@DetailCreateActivity, books, current) { book ->
                if (book == null) return@show
                draft.initBookId = book.id
                renderTitle(book.name)
                Settings.get(this@DetailCreateActivity).currentBookId = book.id
                // 原版 p.java:82-98：切账本时清空标签/商家，再通知各 Tab 重载
                //（DetailCreateFragment.java:388-392 onEventDetailBookUpdateEvent）。
                state.tagIds = emptyList()
                state.tagName = ""
                state.shopId = 0L
                state.shopName = ""
                supportFragmentManager.fragments.filterIsInstance<DetailCreateFragment>()
                    .forEach { it.reloadForBookChange() }
            }
        }
    }

    // ---------------- 模板选择（P2-1，原版 DetailTemplateFragment 底部弹窗） ----------------

    /**
     * 原版顶栏「模板」→ [DetailTemplateFragment] 底部选择器（DetailCreateActivity.java:185-195），
     * 点模板后先切到模板的 Tab，再把模板内容回填进该 Tab 的状态（DetailCreateFragment.java:422-478
     * + DetailCreateActivityViewModel.useTemplate），页面不关闭、继续编辑；
     * 勾了「快速保存」（原版 isAuto）的模板按原版直接入账并关闭页面（DetailActivity.java:doSave 的
     * fromTemplate 分支：from = 6、toast 保存成功、finish）。
     */
    private fun showTemplateSheet() {
        lifecycleScope.launch {
            val models = try {
                // 只列当前账本的模板（原版 detail/vm/d.java:50-55 按 TemplateEntity.bookId 过滤）
                val bookId = dev.shoreninth.rine.core.Settings.get(this@DetailCreateActivity).currentBookId
                dev.shoreninth.rine.scheme.SchemeStore.listOfBook(this@DetailCreateActivity, bookId)
            } catch (e: Exception) {
                emptyList()
            }
            val db = AppDatabase.get(this@DetailCreateActivity)
            val accountNames = try {
                dev.shoreninth.rine.scheme.SchemePickers.accountNames(db.accountDao().all())
            } catch (e: Exception) {
                emptyMap()
            }
            val context = this@DetailCreateActivity
            val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(context)
            val root = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.VERTICAL
            }

            // 顶栏：← 模板 … 管理
            val toolbar = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(4), dp(8), dp(4))
            }
            toolbar.addView(android.widget.ImageView(context).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(dp(48), dp(48))
                setImageResource(R.drawable.ic_action_arrow_left)
                setPadding(dp(14), dp(14), dp(14), dp(14))
                imageTintList = android.content.res.ColorStateList.valueOf(
                    dev.shoreninth.rine.core.widget.WidgetUtils.colorOnSurface(context)
                )
                setOnClickListener { sheet.dismiss() }
            })
            toolbar.addView(android.widget.TextView(context).apply {
                text = getString(R.string.template_title)
                textSize = 20f
                setTextColor(dev.shoreninth.rine.core.widget.WidgetUtils.colorOnSurface(context))
                setPadding(dp(4), 0, 0, 0)
            })
            toolbar.addView(android.view.View(context).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(0, 1, 1f)
            })
            toolbar.addView(android.widget.TextView(context).apply {
                text = "管理"
                textSize = 15f
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setTextColor(dev.shoreninth.rine.core.widget.WidgetUtils.colorPrimary(context))
                setOnClickListener {
                    sheet.dismiss()
                    dev.shoreninth.rine.scheme.SchemeActivity.start(context)
                }
            })
            root.addView(toolbar)

            if (models.isEmpty()) {
                root.addView(android.widget.TextView(context).apply {
                    text = getString(R.string.template_empty)
                    textSize = 14f
                    setPadding(dp(24), dp(32), dp(24), dp(40))
                    gravity = android.view.Gravity.CENTER
                    setTextColor(dev.shoreninth.rine.core.widget.WidgetUtils.colorOnSurfaceVariant(context))
                })
            } else {
                val list = android.widget.LinearLayout(context).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setPadding(0, dp(4), 0, dp(8))
                }
                models.forEach { model ->
                    val row = android.widget.LinearLayout(context).apply {
                        orientation = android.widget.LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(60)
                        )
                        setPadding(dp(16), 0, dp(16), 0)
                        setBackgroundResource(R.drawable.common_selectable_item_background)
                    }
                    row.addView(android.widget.ImageView(context).apply {
                        layoutParams = android.widget.LinearLayout.LayoutParams(dp(28), dp(28))
                        setImageResource(
                            dev.shoreninth.rine.core.util.CategoryIcon.ofSubItem(
                                model.itemTypeName.ifEmpty { model.name }
                            )
                        )
                    })
                    val texts = android.widget.LinearLayout(context).apply {
                        orientation = android.widget.LinearLayout.VERTICAL
                        setPadding(dp(12), 0, 0, 0)
                    }
                    texts.addView(android.widget.TextView(context).apply {
                        text = model.name
                        textSize = 15f
                        setTextColor(dev.shoreninth.rine.core.widget.WidgetUtils.colorOnSurface(context))
                    })
                    texts.addView(android.widget.TextView(context).apply {
                        text = dev.shoreninth.rine.scheme.SchemeStore.describe(context, model, accountNames)
                        textSize = 12f
                        setTextColor(
                            dev.shoreninth.rine.core.widget.WidgetUtils.colorOnSurfaceVariant(context)
                        )
                    })
                    row.addView(texts)
                    row.setOnClickListener {
                        sheet.dismiss()
                        lifecycleScope.launch { applyTemplate(model) }
                    }
                    list.addView(row)
                }
                val scroll = android.widget.ScrollView(context).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        minOf(
                            dp(420),
                            (resources.displayMetrics.heightPixels * 0.55f).toInt()
                        )
                    )
                }
                scroll.addView(list)
                root.addView(scroll)
            }

            sheet.setContentView(root)
            sheet.show()
        }
    }

    /** 把模板回填进它自己那个 Tab（原版 useTemplate + onEventUseTemplateEvent 的字段映射）。 */
    private suspend fun applyTemplate(model: dev.shoreninth.rine.scheme.SchemeModel) {
        val index = model.detailType.coerceIn(0, 3)
        if (state.mode != index) {
            onModeChanged(index)
            viewPager.setCurrentItem(index, false)
        }
        val tab = state.tabs[index]
        if (model.typeId != 0L) {
            tab.typeId = model.typeId
            tab.itemTypeId = model.itemTypeId
            tab.typeName = model.typeName
            tab.itemTypeName = model.itemTypeName
        }
        if (model.accountId != 0L) tab.accountId = model.accountId
        if (model.account2Id != 0L) tab.account2Id = model.account2Id
        if (model.tagIds.isNotEmpty()) {
            state.tagIds = model.tagIds
            state.tagName = model.tagName
        }
        // 原版 DetailCreateActivityViewModel.java:607 `value.f1882i = template.shop.getTarget()`
        // 是无条件赋值：模板没有商家时要把当前选中的商家清掉。
        state.shopId = model.shopId
        state.shopName = if (model.shopId != 0L) model.shopName else ""
        if (model.memberIds.isNotEmpty()) {
            tab.memberIds = model.memberIds
            tab.memberName = model.memberName
        }
        // 原版 currency.c.d(template.currency)：0 = 人民币（不是「跟随账户」的 -1）
        if (model.currency >= 0) {
            state.currency = model.currency
        }
        // 原版 useTemplate 不写「模板金额」：TemplateEntity 没有 amount 字段；它只用模板的
        // currencyAmount（TemplateEntity(DetailEntity) :66 = 明细原币金额）重算本位币金额
        //（DetailCreateActivityViewModel.java:596-600 + c.d()），这里按同一口径回填。
        if (model.currencyAmount > 0.0) {
            val table = runCatching {
                dev.shoreninth.rine.extra.ExtraCurrencyTable.load(
                    AppDatabase.get(this),
                    Settings.get(this)
                )
            }.getOrNull()
            val currencyId = if (model.currency >= 0) model.currency else (table?.baseCurrencyId ?: 0)
            val baseAmount = table?.toBase(model.currencyAmount, currencyId) ?: model.currencyAmount
            state.currencyAmount = model.currencyAmount
            state.amountText = BigDecimal(baseAmount)
                .setScale(2, RoundingMode.HALF_UP).toPlainString()
            prefillAmount()
        }
        when (index) {
            0 -> {
                tab.bx = if (model.bx) DetailEntity.BX_WAIT else DetailEntity.BX_NONE
                tab.preferentialAmount = model.preferentialAmount
                tab.isPre = model.isPre
            }
            1 -> tab.isPre = model.isPre
            2 -> {
                tab.handlingFee = model.handlingFee
                // 原版取模板的 outIncludeHandlingFee（TemplateEntity.java:32），
                // 但本工程 SchemeModel 未持久化该字段（scheme/SchemeStore.kt:49 只有 handlingFee），
                // 模板里恒为默认值 true，故保持 true（改动受限，已在报告中说明）。
                tab.handlingFeeOutInclude = true
            }
            3 -> tab.interest = model.interest
        }
        if (index in 0..1) {
            tab.isNotInclude = model.isNotInclude
            tab.notIncludeBudget = model.budgetExclude
        }
        if (model.remark.isNotEmpty()) state.remark = model.remark
        currentFragment()?.render()
        // 原版「快速保存」模板：填完直接入账（doSave 的 fromTemplate 分支，from = 6，保存后关闭）
        if (model.isAuto) save(false, fromTemplate = true)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private var selectedMode by mutableIntStateOf(0)

    private fun setupTabs() {
        adapter = PagerAdapter()
        viewPager.adapter = adapter
        // 原版 DetailCreateActivity.java:143：四个 Tab 全部常驻，切 Tab 不重建、不丢各自状态
        viewPager.offscreenPageLimit = 4
        viewPager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                if (state.mode != position) onModeChanged(position)
            }
        })
        // 原版记一笔默认 Tab 取 x9.d.W（设置里的「默认记账类型」）
        onModeChanged(state.mode)
        if (state.mode != 0) {
            viewPager.setCurrentItem(state.mode, false)
        }
    }

    /** 记账类型栏和语音记账共用同一个切换入口。 */
    fun switchMode(mode: Int) {
        val index = mode.coerceIn(0, 3)
        if (index == state.mode) return
        onModeChanged(index)
        viewPager.setCurrentItem(index, false)
    }

    private fun onModeChanged(mode: Int) {
        selectedMode = mode
        state.mode = mode
        // 原版记一笔的键盘功能键恒为「再记」（DetailCreateActivity 从不切 keyboard type），
        // 四个 Tab 各自持有 TabEntryState，切 Tab 只需要按自己的状态重绘，不能清空分类
        viewPager.post {
            supportFragmentManager.fragments.forEach { f ->
                if (f is DetailCreateFragment && f.isAdded && f.view != null) f.renderNow()
            }
        }
    }

    /** 预填的金额可直接保存、退格或参与运算，首次输入数字时整体替换。 */
    fun prefillAmount() {
        draft.replaceAmount = true
        keyboard.setValue("0")
        keyboard.setInitValue(state.amountText)
    }

    private fun loadBaseData() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailCreateActivity)
            state.accounts = db.accountDao().all()
            // 原版每个 Tab 各自记一个默认账户（DetailCreateFragmentViewModel.accountId），
            // 取最近使用的账户，借入账户不能作为默认记账账户
            val defaultAccount = state.accounts
                .filter { it.type != dev.shoreninth.rine.data.entity.AccountEntity.TYPE_BORROW }
                .maxByOrNull { it.recentUseData }
            // 借贷 Tab 的两行由 DetailCreateFragment.applyBorrowAccountLayout() 按原版
            // loadAccount() 规则补默认（借贷对象/资金账户的左右位置随分类方向变化），这里不预填。
            state.tabs.forEachIndexed { index, each ->
                if (index != 3 && each.accountId == 0L) each.accountId = defaultAccount?.id ?: 0L
            }
            // 原版 DetailCreateStarter 的 "init2"（DetailCreateActivityViewModel.initEntity）：
            // 账户详情页 FAB 传入该账户，记一笔预选它；借贷账户（type=7）按
            // getInitPageItem() 直接进「借贷」Tab，另一侧补最近使用的资金账户。
            val initAccountId = intent.getLongExtra(EXTRA_INIT_ACCOUNT, 0L)
            if (initAccountId > 0L) {
                val initAccount = state.accounts.firstOrNull { it.id == initAccountId }
                if (initAccount != null) {
                    if (initAccount.type == dev.shoreninth.rine.data.entity.AccountEntity.TYPE_BORROW) {
                        state.mode = 3
                        val borrowTab = state.tabs[3]
                        borrowTab.accountId = initAccount.id
                        borrowTab.account2Id = state.accounts
                            .filter { it.type != dev.shoreninth.rine.data.entity.AccountEntity.TYPE_BORROW }
                            .maxByOrNull { it.recentUseData }?.id ?: 0L
                        onModeChanged(3)
                        viewPager.setCurrentItem(3, false)
                    } else {
                        state.tabs[state.mode].accountId = initAccount.id
                    }
                }
            }
            // 原版 DetailCreateStarter.INIT_REPAY（CreditRepayModel）：账户详情页「还款」带入。
            // 信用卡 → 转账 Tab 的「信用还款」分类，转入账户=信用卡；
            // 借贷 type 7 → 借贷 Tab，「收款 / 还款」再加借贷对象与资金账户两行；
            // 90/91 → 收入/支出 Tab，分类「收款 / 还款」。
            if (creditRepayAccountId > 0L) {
                val repayAccount = state.accounts.firstOrNull { it.id == creditRepayAccountId }
                if (repayAccount != null) {
                    // 与 DetailCreateFragment.loadData 的账本过滤口径一致：非默认账本精确匹配，
                    // 默认账本（<=1）兼容 bookId = 0 的历史分类。
                    val repayBookId = Settings.get(this@DetailCreateActivity).currentBookId
                    fun bookOk(entityBookId: Long): Boolean =
                        entityBookId == repayBookId || (repayBookId <= 1L && entityBookId == 0L)
                    val repayTab = state.tabs[state.mode]
                    when (state.mode) {
                        2 -> {
                            // 原版 DetailCreateFragmentViewModel.loadTypeData: detailType==2 && a==2 → 选「信用还款」
                            val category = db.categoryDao().list(2)
                                .firstOrNull { it.name == "转账" && bookOk(it.bookId) }
                            if (category != null) {
                                repayTab.typeId = category.id
                                repayTab.typeName = category.name
                                val sub = db.subCategoryDao().all().firstOrNull {
                                    it.detailType == 2 && !it.isDelete && bookOk(it.bookId) &&
                                        it.categoryId == category.id && it.name == "信用还款"
                                }
                                if (sub != null) {
                                    repayTab.itemTypeId = sub.id
                                    repayTab.itemTypeName = sub.name
                                }
                            }
                            repayTab.accountId = state.accounts
                                .filter { it.type != dev.shoreninth.rine.data.entity.AccountEntity.TYPE_BORROW && it.id != repayAccount.id }
                                .maxByOrNull { it.recentUseData }?.id ?: 0L
                            repayTab.account2Id = repayAccount.id
                        }
                        3 -> {
                            // 原版 DetailCreateFragmentViewModel.loadTypeData：detailType==3 且信用卡还款模型
                            // a==7 时，本期应还 > 0 选「收款」，否则选「还款」；账户由 loadAccount 归位。
                            val wantName = if (creditRepayAmount > 0.0) "收款" else "还款"
                            val category = db.categoryDao().list(3)
                                .firstOrNull { it.name == "借贷" && bookOk(it.bookId) }
                            if (category != null) {
                                val sub = db.subCategoryDao().all().firstOrNull {
                                    it.detailType == 3 && !it.isDelete && bookOk(it.bookId) &&
                                        it.categoryId == category.id && it.name == wantName
                                }
                                if (sub != null) {
                                    repayTab.typeId = category.id
                                    repayTab.typeName = category.name
                                    repayTab.itemTypeId = sub.id
                                    repayTab.itemTypeName = sub.name
                                }
                            }
                            repayTab.accountId = repayAccount.id
                            repayTab.account2Id = state.accounts
                                .filter { it.type != dev.shoreninth.rine.data.entity.AccountEntity.TYPE_BORROW }
                                .maxByOrNull { it.recentUseData }?.id ?: 0L
                        }
                        else -> repayTab.accountId = repayAccount.id
                    }
                    prefillAmount()
                    onModeChanged(state.mode)
                    viewPager.setCurrentItem(state.mode, false)
                }
            }
            // 「显示完整地址」是全局开关（原版 x9.d.d，存 app_config 键 location_show_detail），
            // 进入记一笔时读一次，编辑态与新建态共用。
            state.locationShowDetail = runCatching {
                db.appConfigDao().get("location_show_detail")?.toBoolean() ?: false
            }.getOrDefault(false)
            // 语音记账：把解析出的金额/收支/备注/时间预填进来（编辑模式优先）
            val voiceAmount = intent.getDoubleExtra(EXTRA_VOICE_AMOUNT, 0.0)
            if (voiceAmount > 0.0) {
                draft.fromVoice = true
                state.mode = intent.getIntExtra(EXTRA_VOICE_TYPE, 0).coerceIn(0, 3)
                state.amountText = java.math.BigDecimal(voiceAmount)
                    .setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                state.remark = intent.getStringExtra(EXTRA_VOICE_REMARK).orEmpty()
                val voiceTime = intent.getLongExtra(EXTRA_VOICE_TIME, 0L)
                if (voiceTime > 0L) state.time = voiceTime
                // 语音里说到的分类/账户（原版 VoiceResultModel.c/e）：先记在 state 上，
                // 由当前 Tab 的 Fragment 在读完分类与账户后预选（见 DetailCreateFragment.loadData）
                state.voiceTypeId = intent.getLongExtra(EXTRA_VOICE_TYPE_ID, 0L)
                state.voiceItemTypeId = intent.getLongExtra(EXTRA_VOICE_ITEM_TYPE_ID, 0L)
                state.voiceAccountId = intent.getLongExtra(EXTRA_VOICE_ACCOUNT_ID, 0L)
                // 语音里说到账本名（原版 VoiceResultModel.f1491f）：这句话就记在那本账下
                val voiceBookId = intent.getLongExtra(EXTRA_VOICE_BOOK_ID, 0L)
                if (voiceBookId > 0L &&
                    voiceBookId != Settings.get(this@DetailCreateActivity).currentBookId
                ) {
                    db.accountBookDao().find(voiceBookId)?.let { voiceBook ->
                        draft.initBookId = voiceBook.id
                        Settings.get(this@DetailCreateActivity).currentBookId = voiceBook.id
                        renderTitle(voiceBook.name)
                    }
                }
                prefillAmount()
                onModeChanged(state.mode)
                viewPager.setCurrentItem(state.mode, false)
                currentFragment()?.render()
            }
            // 编辑模式：加载已有明细
            val editId = intent.getLongExtra(EXTRA_DETAIL_ID, 0L)
            if (editId > 0) {
                db.detailDao().findById(editId)?.let { detail ->
                    state.editingId = detail.id
                    // 系统明细（余额变更/账单分期）转收支明细时按「支出」预填
                    state.mode = if (detail.detailType == DetailEntity.TYPE_SYSTEM) 0
                    else detail.detailType.coerceIn(0, 3)
                    val tab = state.tabs[state.mode]
                    state.amountText = java.math.BigDecimal(detail.amount).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                    tab.typeId = detail.typeId
                    tab.itemTypeId = detail.itemTypeId
                    tab.typeName = detail.typeName.orEmpty()
                    tab.itemTypeName = detail.itemTypeName.orEmpty()
                    tab.accountId = detail.accountId
                    tab.account2Id = detail.account2Id
                    state.tagIds = detail.tagIds
                    state.tagName = detail.tagName.orEmpty()
                    state.shopId = detail.shopId
                    state.shopName = detail.shopName.orEmpty()
                    tab.memberIds = detail.memberIds
                    // 每角色自定义金额（原版 DetailEntity.E() 的反向解析）：编辑态回填到角色弹窗。
                    // 原版只把 isCustomAmount 的角色算作自定义，其余按「金额-退款」均分。
                    tab.memberAmounts = if (detail.memberIds.size > 1) {
                        dev.shoreninth.rine.budget.BudgetCalc.memberAmountsOf(detail.memberAmount, onlyCustom = true)
                    } else {
                        emptyMap()
                    }
                    state.currency = detail.currency
                    state.currencyAmount = detail.currencyAmount
                    tab.accountAmount = if (detail.accountAmount != 0.0) detail.accountAmount else detail.amount
                    tab.accountAmount2 = detail.accountAmount2
                    tab.bx = detail.bx
                    tab.isNotInclude = detail.isNotInclude
                    tab.notIncludeBudget = detail.isReimbursement
                    tab.isPre = detail.isPre
                    tab.preferentialAmount = detail.preferentialAmount
                    tab.borrowDate = detail.borrowDate
                    tab.refundAmount = detail.refundAmount
                    tab.refundCurrencyAmount = detail.refundCurrencyAmount
                    tab.refundAccountId = detail.refundAccountId
                    tab.refundJson = detail.refundList
                    // 分期明细编辑态要显示「分期第 N 期」chip（原版 DetailCreateFragment.java:628-633）
                    tab.installment = detail.installment
                    // 原版主行只存本金：编辑态把拆出去的手续费/利息还原到 chip 与键盘金额上
                    if (detail.detailType == DetailEntity.TYPE_TRANSFER ||
                        detail.detailType == DetailEntity.TYPE_BORROW
                    ) {
                        val split = FeeSplitter.loadExisting(db, detail)
                        tab.handlingFee = split[0]
                        tab.handlingFeeOutInclude = true
                        tab.interest = split[1]
                        state.amountText = java.math.BigDecimal(
                            FeeSplitter.inputAmount(detail.amount, split[0], true, split[1])
                        ).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                    }
                    // 组合账户编辑态：按关联组还原每个账户的金额（原版 DetailEntity.multiAccounts）。
                    // 主行金额只是其中一个账户的份额，键盘金额要还原成组合合计，
                    // 否则编辑保存会拿单账户份额当总额去校验「合计 != 金额」直接失败。
                    if (detail.linkId > 0L) {
                        val rows = db.detailDao().listByLink(detail.linkId)
                            // 手续费/补贴/利息衍生行用 currencyRate 负值标记，不参与组合还原
                            .filter { it.currencyRate >= 0f && it.accountId > 0L }
                            .sortedBy { it.id }
                        // 原版用 DetailEntity.multiAccounts 判断组合；我方没有该字段，改用结构识别：
                        // 同一 link 下 ≥2 个不同账户、同一明细类型、非转账（account2Id=0）、金额一致。
                        // 不能用组名（明细页允许把「组合」改成任意名字，改名后再编辑会丢账户行）。
                        val comboLike = rows.size >= 2 &&
                            rows.map { it.accountId }.distinct().size == rows.size &&
                            rows.all { it.account2Id == 0L } &&
                            rows.map { it.detailType }.distinct().size == 1
                        if (comboLike) {
                                tab.multiAccounts = rows
                                    .map { MultiAccountEntry(it.accountId, it.amount) }
                                    .toMutableList()
                                val principal = dev.shoreninth.rine.detail.extra.ComboSplitter.sum(tab.multiAccounts)
                                state.amountText = java.math.BigDecimal(
                                    dev.shoreninth.rine.detail.extra.FeeSplitter.inputAmount(
                                        principal, tab.handlingFee, true, tab.interest
                                    )
                                ).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                            }
                        }
                    state.time = detail.time
                    state.remark = detail.remark.orEmpty()
                    state.images = runCatching { dev.shoreninth.rine.misc.DetailPhotoStore.read(detail.img) }.getOrDefault(emptyList())
                    // 记账位置（原版 DetailCreateActivityViewModel.java:75 f1885l = mEditEntity.location.getTarget()）
                    state.location = if (detail.locationId > 0L) {
                        runCatching { db.locationDao().find(detail.locationId) }.getOrNull()
                    } else null
                    prefillAmount()
                    onModeChanged(state.mode)
                    viewPager.setCurrentItem(state.mode, false)
                    // 原版 DetailCreateStarter.startToCreateNewByCopy + DetailCreateActivity.java:163-165：
                    // 复制模式只是用原明细预填表单，保存时按「新建」处理
                    draft.editDetail = detail
                    if (intent.getBooleanExtra(EXTRA_COPY, false)) {
                        state.editingId = 0L
                    } else {
                        setupEditBadges()
                    }
                    currentFragment()?.render()
                }
            }
            // 原版 INIT_FOR_CYCLE / INIT_FOR_CYCLE_DATA：周期/分期模板回填
            if (forCycle) {
                if (forInstallment && state.tabs[0].accountId == 0L) {
                    state.tabs[0].accountId = state.accounts
                        .filter { it.type == dev.shoreninth.rine.data.entity.AccountEntity.TYPE_CREDIT }
                        .maxByOrNull { it.recentUseData }?.id ?: 0L
                }
                val tpl = dev.shoreninth.rine.budget.cycle.CycleDetailModel.from(cycleTemplateJson)
                if (tpl != null) applyCycleTemplate(tpl, db)
                prefillAmount()
                onModeChanged(state.mode)
                viewPager.setCurrentItem(state.mode, false)
                currentFragment()?.render()
            }
            // 「模板」页点某个模板：打开记一笔并回填该模板（原版 DetailTemplateFragment 里
            // w1.java:60-75 → DetailCreateActivityViewModel.useTemplate，页面不关、继续编辑）
            val templateId = intent.getLongExtra(EXTRA_TEMPLATE_ID, 0L)
            if (templateId > 0L) {
                val model = runCatching {
                    dev.shoreninth.rine.scheme.SchemeStore.find(this@DetailCreateActivity, templateId)
                }.getOrNull()
                if (model != null) applyTemplate(model)
            }
            // 外部 rine://api/create 链接：按链接参数回填记账页（原版 detail/scheme/SchemeActivity → x9/l.q）
            val schemeUri = intent.getStringExtra(EXTRA_SCHEME_URI)
            if (!schemeUri.isNullOrEmpty()) {
                applySchemeParams(android.net.Uri.parse(schemeUri), db)
            }
            draft.initialized = true
        }
    }

    /** 回填周期明细模板（原版 DetailCreateActivityViewModel.initDetailCommonModel 的模板分支）。 */
    private suspend fun applyCycleTemplate(
        tpl: dev.shoreninth.rine.budget.cycle.CycleDetailModel,
        db: AppDatabase
    ) {
        val mode = if (forInstallment) 0 else tpl.detailType.coerceIn(0, 3)
        state.mode = mode
        val tab = state.tabs[mode]
        state.amountText = java.math.BigDecimal(tpl.amount)
            .setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
        tab.typeId = tpl.typeId
        tab.itemTypeId = tpl.itemTypeId
        tab.typeName = if (tpl.typeId > 0) {
            runCatching { db.categoryDao().find(tpl.typeId)?.name }.getOrNull().orEmpty()
        } else ""
        tab.itemTypeName = if (tpl.itemTypeId > 0) {
            runCatching { db.subCategoryDao().find(tpl.itemTypeId)?.name }.getOrNull().orEmpty()
        } else ""
        tab.accountId = tpl.accountId
        tab.account2Id = tpl.account2Id
        val tags = if (tpl.tagIds.isNullOrEmpty()) emptyList() else runCatching {
            val map = db.tagDao().all().associateBy { it.id }
            tpl.tagIds.orEmpty().mapNotNull { map[it]?.name }
        }.getOrDefault(emptyList())
        state.tagIds = tpl.tagIds.orEmpty()
        state.tagName = tags.joinToString(",")
        state.shopId = tpl.shopId
        state.shopName = if (tpl.shopId > 0) {
            runCatching { db.shopDao().find(tpl.shopId)?.name }.getOrNull().orEmpty()
        } else ""
        tab.memberIds = tpl.memberIds.orEmpty()
        tab.memberName = if (tpl.memberIds.isNullOrEmpty()) "" else runCatching {
            val map = db.memberDao().all().associate { it.id to it.name }
            tpl.memberIds.orEmpty().mapNotNull { map[it] }.joinToString(",")
        }.getOrDefault("")
        tab.memberAmounts = if (tab.memberIds.size > 1) {
            dev.shoreninth.rine.budget.BudgetCalc.memberAmountsOf(tpl.memberAmount, onlyCustom = true)
        } else emptyMap()
        state.currency = tpl.currency
        state.currencyAmount = tpl.currencyAmount
        tab.accountAmount = if (tpl.accountAmount != 0.0) tpl.accountAmount else tpl.amount
        tab.accountAmount2 = tpl.accountAmount2
        tab.bx = tpl.bx
        tab.isNotInclude = tpl.isNotInclude
        tab.notIncludeBudget = tpl.isReimbursement
        tab.isPre = tpl.isPre
        tab.preferentialAmount = tpl.preferentialAmount
        state.time = tpl.time
        state.remark = tpl.remark.orEmpty()
        state.images = runCatching {
            dev.shoreninth.rine.misc.DetailPhotoStore.read(tpl.img)
        }.getOrDefault(emptyList())
    }

    /**
     * 回填外部链接参数（原版 x9/l.q 的 /create 分支）：
     * type/time/parent/child/amount/account/account2/remark/member/tag/currency/shop/book 全部按名字解析，
     * 解析不到就跳过该项（原版同样是「找不到就留空」）。
     */
    private suspend fun applySchemeParams(uri: android.net.Uri, db: dev.shoreninth.rine.data.AppDatabase) {
        fun p(name: String, def: String = ""): String =
            (uri.getQueryParameter(name) ?: def).trim()

        // 账本：按名字切换当前账本
        val bookName = p("book")
        if (bookName.isNotEmpty()) {
            db.accountBookDao().all().firstOrNull { it.name == bookName }?.let { book ->
                draft.initBookId = book.id
                Settings.get(this@DetailCreateActivity).currentBookId = book.id
                renderTitle(book.name)
                state.accounts = db.accountDao().all()
            }
        }

        val mode = schemeType(p("type"))
        val bookId = entryBookId()
        if (state.mode != mode) {
            onModeChanged(mode)
            viewPager.setCurrentItem(mode, false)
        }
        val tab = state.tabs[mode]

        // 分类：先按「父分类名」找一级分类，再按「子分类名」找它的子类
        val parentName = p("parent")
        val childName = p("child")
        if (parentName.isNotEmpty() || childName.isNotEmpty()) {
            val categories = db.categoryDao().list(mode).filter { bookIdMatches(it.bookId, bookId) }
            val subs = db.subCategoryDao().all().filter { it.detailType == mode && bookIdMatches(it.bookId, bookId) }
            val child = subs.firstOrNull { it.name == childName }
            val category = categories.firstOrNull { it.name == parentName }
                ?: categories.firstOrNull { it.id == child?.categoryId }
            if (category != null) {
                val sub = subs.firstOrNull { it.categoryId == category.id && it.name == childName }
                tab.typeId = category.id
                tab.typeName = category.name
                tab.itemTypeId = sub?.id ?: 0L
                tab.itemTypeName = sub?.name.orEmpty()
            }
        }

        // 账户（按名字）
        val accounts = state.accounts
        p("account").takeIf { it.isNotEmpty() }?.let { name ->
            accounts.firstOrNull { it.name == name }?.let { tab.accountId = it.id }
        }
        p("account2").takeIf { it.isNotEmpty() }?.let { name ->
            accounts.firstOrNull { it.name == name }?.let { tab.account2Id = it.id }
        }

        // 标签 / 角色 / 商家
        val tagName = p("tag")
        if (tagName.isNotEmpty()) {
            val names = tagName.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val tags = db.tagDao().all().filter { bookIdMatches(it.bookId, bookId) && it.name in names }
            if (tags.isNotEmpty()) {
                state.tagIds = tags.map { it.id }
                state.tagName = tags.joinToString(",") { it.name }
            }
        }
        p("member").takeIf { it.isNotEmpty() }?.let { names ->
            val requested = names.split(",").map { it.trim() }
            val list = db.memberDao().all().filter { bookIdMatches(it.bookId, bookId) && it.name in requested }
            if (list.isNotEmpty()) {
                tab.memberIds = list.map { it.id }
                tab.memberName = list.joinToString(",") { it.name }
            }
        }
        p("shop").takeIf { it.isNotEmpty() }?.let { name ->
            db.shopDao().all().firstOrNull { bookIdMatches(it.bookId, bookId) && it.name == name }?.let {
                state.shopId = it.id
                state.shopName = it.name
            }
        }
        p("currency").takeIf { it.isNotEmpty() }?.let { name ->
            db.currencyDao().all().firstOrNull { it.name == name || it.code == name }?.let {
                state.currency = it.id.toInt()
            }
        }

        // 金额 / 备注 / 时间
        p("amount", "0").toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }?.let { amount ->
            state.amountText = java.math.BigDecimal(amount)
                .setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
            prefillAmount()
        }
        p("remark").takeIf { it.isNotEmpty() }?.let { state.remark = it }
        p("time").takeIf { it.isNotEmpty() }?.let { text ->
            parseSchemeTime(text)?.let { state.time = it }
        }
        currentFragment()?.render()
    }

    // ---------------- 键盘回调 ----------------

    override fun onTextChange(value: String) {
        draft.replaceAmount = false
        state.amountText = value
        currentFragment()?.render()
    }

    override fun onConfirm(recreate: Boolean, fromCalculator: Boolean) {
        executeSave(recreate, false, false)
    }

    override fun onStart() {
        super.onStart()
        // 从设置页返回时，记账页显示项可能变了，按需重建 chip
        currentFragment()?.refreshChips()
        refreshAccounts()
        // 原版 x9.d.I 的即时生效：从「功能开关」返回后标题在「账本名 / 明细」间切换
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailCreateActivity)
            val bookId = entryBookId()
            renderTitle(db.accountBookDao().find(bookId)?.name)
        }
    }

    /** 从账户管理/新建账户返回后账户列表可能变化：重新读取，并让借贷行按原版规则归位。 */
    private fun refreshAccounts() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailCreateActivity)
            val accounts = db.accountDao().all()
            if (accounts == state.accounts) return@launch
            state.accounts = accounts
            supportFragmentManager.fragments.forEach { fragment ->
                if (fragment is DetailCreateFragment) {
                    fragment.applyBorrowAccountLayout()
                    fragment.render()
                }
            }
        }
    }

    /**
     * 取当前 Tab 对应的 Fragment。不能用 fragments.firstOrNull { isVisible }：
     * offscreenPageLimit=4 时四个页面都常驻且都算 visible，返回的会是第 0 个，
     * 于是在「收入/转账/借贷」页敲键盘，更新的是支出页的金额。
     */
    /**
     * 取当前 Tab 对应的 Fragment。
     *
     * 不能用 fragments.firstOrNull { isVisible }：offscreenPageLimit=4 时四个页面都常驻而且都算 visible，
     * 返回的永远是第 0 个（支出页）；也不能用 FragmentPagerAdapter 的 "android:switcher:…" tag，
     * 实测本工程 ViewPager 里的 Fragment tag 全是 null。所以按 Fragment 自己的 Tab 下标匹配。
     */
    private fun currentFragment(): DetailCreateFragment? =
        supportFragmentManager.fragments.firstOrNull {
            it is DetailCreateFragment && it.modeIndex() == state.mode.coerceIn(0, 3)
        } as? DetailCreateFragment

    fun onTypeChanged() {
        // 类别变化后可能联动账户/金额，先刷新当前片段
        currentFragment()?.render()
    }

    // ---------------- 保存 ----------------

    /**
     * 保存入口（原版 DetailCreateActivity.executeSave :221-234）。
     *
     * 编辑「已核对」的明细时先弹二次确认（原版核对弹窗的「确定」仍走 doSave，
     * 所以确认后调 [save] 而不是再走一遍 executeSave，避免弹两次）。
     */
    private fun executeSave(
        restart: Boolean,
        toInstallment: Boolean = false,
        fromTemplate: Boolean = false
    ) {
        if (saving) return
        val detail = draft.editDetail
        if (state.editingId > 0L && detail != null && ExtraReconciliation.isChecked(detail)) {
            showLedgerMessage(getText(R.string.account_reconciliation_edit_title), getText(R.string.account_reconciliation_edit_msg),
                getText(R.string.account_reconciliation_edit_ok), other = getText(R.string.account_reconciliation_edit_cancel),
                onOther = ::finish) { save(restart, fromTemplate, toInstallment) }
            return
        }
        save(restart, fromTemplate, toInstallment)
    }

    /**
     * 返回键：编辑态改过退款时先问「保存 / 放弃」（原版 DetailCreateActivity.java:169-177 + :267-270）。
     *
     * 返回 true 表示已经消费掉这次返回（弹了窗），false 交给系统正常退出。
     */
    override fun onBackPressedCompat(): Boolean {
        if (isRefundChanged()) {
            showLedgerMessage(getText(R.string.detail_refund_change_title), getText(R.string.detail_refund_change),
                getText(R.string.action_save), onCancel = ::finish) { executeSave(false, false, false) }
            return true
        }
        return super.onBackPressedCompat()
    }

    /**
     * 编辑态的退款是否被改过（原版 detail/vm/DetailCreateFragmentViewModel.isRefundChanged :347-355）。
     *
     * 只对支出/收入生效；比较的是「当前退款列表」与「原明细里的退款列表」：
     * 金额、账户、时间、备注任一不同即算改动。
     */
    private fun isRefundChanged(): Boolean {
        if (state.editingId <= 0L) return false
        if (state.detailType() !in 0..1) return false
        val base = draft.editDetail ?: return false
        val current = state.tabs[state.mode.coerceIn(0, 3)].refundJson
        val origin = base.refundList
        val currentJson = RefundCodec.listToJson(RefundCodec.listFromJson(current))
        val originJson = RefundCodec.listToJson(RefundCodec.listFromJson(origin))
        return currentJson != originJson
    }

    private fun save(
        recreate: Boolean,
        fromTemplate: Boolean = false,
        toInstallment: Boolean = false
    ) {
        if (saving) return
        saving = true
        val tab = state.tabs[state.mode.coerceIn(0, 3)]
        val amount = try {
            BigDecimal(state.amountText).setScale(2, RoundingMode.HALF_UP).toDouble()
        } catch (e: Exception) {
            0.0
        }
        // 原版 verifyDetailEntity :89-146 的第一道校验（除系统明细 detailType=4 外金额必须 > 0）
        if (amount <= 0.0) {
            toast(getString(R.string.common_error_amount_invalid))
            saving = false
            return
        }
        if (amount > 9.99999999999E9) {
            toast(getString(R.string.common_error_amount_max))
            saving = false
            return
        }
        if (tab.typeId == 0L) {
            toast(getString(R.string.new_detail_no_type))
            saving = false
            return
        }
        // 原版保存前会校验「分类是否属于当前 Tab」（TypeManageViewModel:105-107）：
        // 否则切 Tab 后残留的分类 id 会存出「收入明细挂支出分类」这类脏数据
        val db0 = AppDatabase.get(this)
        lifecycleScope.launch {
            try {
                // 原版 DetailCreateActivityViewModel:105-107：一级分类与二级分类都要校验归属
                val type = state.detailType()
                val cat = db0.categoryDao().find(tab.typeId)
                val sub = if (tab.itemTypeId != 0L) db0.subCategoryDao().find(tab.itemTypeId) else null
                if (cat == null || sub == null && tab.itemTypeId != 0L) {
                    toast(getString(R.string.new_detail_tip_type_error))
                    return@launch
                }
                if (cat.detailType != type || (sub != null && sub.detailType != type)) {
                    toast(getString(R.string.new_detail_tip_type_detail_error))
                    tab.typeId = 0L
                    tab.itemTypeId = 0L
                    return@launch
                }
                saveInternal(recreate, amount, fromTemplate, toInstallment)
            } finally {
                saving = false
            }
        }
    }

    private suspend fun saveInternal(
        recreate: Boolean,
        amount: Double,
        fromTemplate: Boolean = false,
        toInstallment: Boolean = false
    ) {
        val tab = state.tabs[state.mode.coerceIn(0, 3)]
        val type = state.detailType()
        if (tab.accountId == 0L) {
            toast("请选择账户")
            return
        }
        if (state.isTransfer() && tab.account2Id == 0L) {
            toast("请选择转入账户")
            return
        }
        val db = AppDatabase.get(this)
        kotlinx.coroutines.coroutineScope {
            val settings = Settings.get(this@DetailCreateActivity)
            val bookId = entryBookId()
            val base = if (state.editingId > 0) db.detailDao().findById(state.editingId) else null
            // 原版 DetailCreateActivityViewModel.java:190-194：支出/收入保存时若没选角色，
            // 默认带上该账本的「默认角色」（c3.h.o(bookId) 查 isDefault），
            // 否则预算按角色筛选时整条明细会被漏算（docs/audit/setting_gaps.md 附录 A2）。
            if (type in 0..1 && tab.memberIds.isEmpty()) {
                val defaultMember = db.memberDao().all().firstOrNull {
                    it.bookId == (base?.bookId ?: bookId) && it.isDefault
                }
                if (defaultMember != null) {
                    tab.memberIds = listOf(defaultMember.id)
                    tab.memberName = defaultMember.name
                }
            }
            // 原版 DetailCreateActivityViewModel.save + c.a()：明细币种「跟随」时取账本本位币；
            // currencyAmount 存的是明细币种金额，与账本位币相同时就是金额本身（原版 a() == f1877a）。
            val bookCurrency = runCatching {
                dev.shoreninth.rine.detail.extra.ExtraDb.bookCurrency(db, base?.bookId ?: bookId)
            }.getOrDefault(0)
            val currency = if (state.currency > 0) state.currency else bookCurrency
            val detailCurrencyAmount = if (currency == bookCurrency) {
                amount
            } else {
                state.currencyAmount.takeIf { it > 0.0 } ?: amount
            }
            // 原版 c3.i：主行只保存本金，手续费/补贴/利息拆成独立明细（DetailEntity 没有这些字段）
            val fee = if (type == DetailEntity.TYPE_TRANSFER) tab.handlingFee else 0.0
            val interest = if (type == DetailEntity.TYPE_BORROW &&
                (tab.itemTypeName == "还款" || tab.itemTypeName == "收款")
            ) tab.interest else 0.0
            // 原版 DetailCreateActivityViewModel.java:108-122：组合账户保存前先校验；
            // 编辑已存的组合明细时同样按账户拆行整组重建（只改主行会丢掉其他账户的行）
            val multi = tab.multiAccounts.toList()
            if (multi.isNotEmpty()) {
                if (multi.size < 2) {
                    toast(getString(R.string.account_multi_none))
                    return@coroutineScope
                }
                if (kotlin.math.abs(dev.shoreninth.rine.detail.extra.ComboSplitter.sum(multi) - amount) > 0.005) {
                    toast(getString(R.string.account_multi_amount_error))
                    return@coroutineScope
                }
                if ((state.isTransfer() || type == DetailEntity.TYPE_BORROW) &&
                    multi.any { it.accountId == tab.account2Id }
                ) {
                    toast(getString(R.string.new_detail_tip_account_same_error))
                    return@coroutineScope
                }
                if (type == DetailEntity.TYPE_BORROW) {
                    val borrowIn = tab.itemTypeName == "借入" || tab.itemTypeName == "收款"
                    if (borrowIn) {
                        val bad = multi.any { item ->
                            state.accounts.firstOrNull { it.id == item.accountId }?.type !=
                                dev.shoreninth.rine.data.entity.AccountEntity.TYPE_BORROW
                        }
                        if (bad) {
                            toast(getString(R.string.new_detail_tip_account_borrow_error1))
                            return@coroutineScope
                        }
                    } else {
                        val target = state.accounts.firstOrNull { it.id == tab.account2Id }
                        if (target != null &&
                            target.type != dev.shoreninth.rine.data.entity.AccountEntity.TYPE_BORROW
                        ) {
                            toast(getString(R.string.new_detail_tip_account_borrow_error2))
                            return@coroutineScope
                        }
                    }
                }
            }
            // 原版 verifyDetailEntity :97-146：保存前统一校验账户/商家是否属于当前账本、
            // 账户是否存在、应收应付（预置）不能带退款、角色分摊合计必须相等。
            // 本工程老账户的 books 可能是空列表（DefaultData 未回填），空列表按「不限账本」处理，
            // 否则历史账户的每一笔保存都会被拦下；非空时与原版一致。
            val entityBookId = base?.bookId ?: bookId
            val entityBookName = runCatching { db.accountBookDao().find(entityBookId)?.name }
                .getOrNull().orEmpty()
            val accountById = state.accounts.associateBy { it.id }
            fun outOfBook(accountId: Long): Boolean {
                val acc = accountById[accountId] ?: return false
                return acc.books.isNotEmpty() && !acc.books.contains(entityBookId)
            }
            fun warnAccountBook(accountId: Long) {
                toast(
                    getString(
                        R.string.new_detail_tip_account_book_error,
                        accountById[accountId]?.name.orEmpty(),
                        entityBookName
                    )
                )
            }
            // 组合账户：每个账户都必须属于当前账本（原版 :116-121）
            multi.firstOrNull { outOfBook(it.accountId) }?.let { item ->
                warnAccountBook(item.accountId)
                return@coroutineScope
            }
            // 保存用每角色金额（原版 DetailEntity.E()）：在收支校验分支里填，多角色且有人自定义时才写 JSON
            var memberAmountsToSave: Map<Long, Double> = emptyMap()
            var memberCustomIds: Set<Long> = emptySet()
            if (type in 0..1) {
                if (multi.isEmpty()) {
                    if (accountById[tab.accountId] == null) {
                        toast(getString(R.string.new_detail_tip_account_error))
                        return@coroutineScope
                    }
                    // 支出/收入账户的账本归属（原版 :129-131）
                    if (outOfBook(tab.accountId)) {
                        warnAccountBook(tab.accountId)
                        return@coroutineScope
                    }
                }
                // 商家必须是当前账本的（原版 :133-136；bookId<=0 的商家视为全局）
                if (state.shopId > 0L) {
                    val shop = runCatching { db.shopDao().find(state.shopId) }.getOrNull()
                    if (shop != null && shop.bookId > 0L && shop.bookId != entityBookId) {
                        toast(
                            getString(
                                R.string.new_detail_tip_account_book_error,
                                shop.name,
                                entityBookName
                            )
                        )
                        return@coroutineScope
                    }
                }
                // 应收/应付（预置）明细不允许带退款（原版 :137-143）
                if (tab.isPre && tab.refundAmount > 0.0001) {
                    toast(
                        getString(
                            if (type == 1) R.string.new_detail_tip_pre_has_refund
                            else R.string.new_detail_tip_pre_has_refund_speeding
                        )
                    )
                    return@coroutineScope
                }
                // 角色分摊合计必须等于「金额 - 退款」（原版 DetailCreateActivityViewModel:144-146
                // + DetailEntity.h()/m()/l()）。优先用角色弹窗里的自定义金额，
                // 没有时回退编辑前的 memberAmount JSON（历史数据 / 未打开弹窗直接改金额）。
                val targetShare = if (currency == bookCurrency) amount - tab.refundAmount
                else detailCurrencyAmount - tab.refundCurrencyAmount
                val uiShares = if (multi.isEmpty() && tab.memberIds.size > 1 && tab.memberAmounts.isNotEmpty()) {
                    dev.shoreninth.rine.budget.BudgetCalc.allocateMemberAmounts(
                        tab.memberIds, tab.memberAmounts, targetShare
                    )
                } else {
                    emptyMap()
                }
                val memberJson = base?.memberAmount
                val memberSum = when {
                    uiShares.isNotEmpty() -> uiShares.values.sum()
                    // 只有仍是多角色时才拿历史 JSON 校验；降到 1 个角色时保存会写 null（原版 E()）
                    memberJson != null && tab.memberIds.size > 1 -> runCatching {
                        val data = org.json.JSONObject(memberJson).optJSONArray("data")
                            ?: org.json.JSONObject(memberJson).optJSONArray("Data")
                        var sum = 0.0
                        if (data != null) {
                            for (i in 0 until data.length()) {
                                sum += data.optJSONObject(i)?.optDouble("amount", 0.0) ?: 0.0
                            }
                        }
                        sum
                    }.getOrNull()
                    else -> null
                }
                if (memberSum != null && kotlin.math.abs(targetShare - memberSum) > 0.005) {
                    toast(
                        getString(
                            R.string.new_detail_tip_member_amount,
                            dev.shoreninth.rine.core.util.AmountUtils.plain(memberSum),
                            dev.shoreninth.rine.core.util.AmountUtils.plain(targetShare)
                        )
                    )
                    return@coroutineScope
                }
                // 保存用的每角色金额（原版 DetailEntity.E()：多角色且有人自定义时才写 JSON）。
                // uiShares 是全部角色的最终金额（含均分出来的），custom 标记只给用户改过的角色。
                memberAmountsToSave = if (uiShares.isNotEmpty()) uiShares else emptyMap()
                memberCustomIds = if (uiShares.isNotEmpty()) {
                    tab.memberAmounts.keys.filter { it in uiShares }.toSet()
                } else {
                    emptySet()
                }
            } else {
                // 转账/借贷：转入（收款）账户存在性与账本归属（原版 :148-162、:183-185）
                if (accountById[tab.account2Id] == null) {
                    toast(getString(R.string.new_detail_tip_account_error))
                    return@coroutineScope
                }
                if (multi.isEmpty()) {
                    if (accountById[tab.accountId] == null) {
                        toast(getString(R.string.new_detail_tip_account_error))
                        return@coroutineScope
                    }
                    if (tab.accountId == tab.account2Id) {
                        toast(getString(R.string.new_detail_tip_account_same_error))
                        return@coroutineScope
                    }
                    if (outOfBook(tab.accountId)) {
                        warnAccountBook(tab.accountId)
                        return@coroutineScope
                    }
                }
                if (outOfBook(tab.account2Id)) {
                    warnAccountBook(tab.account2Id)
                    return@coroutineScope
                }
            }
            // 组合明细在下面整组重建（含衍生行），这里只清理单账户路径的旧手续费/利息行
            if (base != null && multi.isEmpty()) FeeSplitter.clearDerived(db, base)
            val split = FeeSplitter.adjustAmounts(
                db,
                bookId = base?.bookId ?: bookId,
                amount = amount,
                currency = currency,
                currencyAmount = detailCurrencyAmount,
                accountAmount = if (state.currency > 0 && tab.accountAmount > 0.0) tab.accountAmount else amount,
                accountAmount2 = if (state.isTransfer() && tab.accountAmount2 > 0.0) tab.accountAmount2 else amount,
                accountId = tab.accountId,
                account2Id = if (state.isTransfer()) tab.account2Id else 0L,
                fee = fee,
                outInclude = tab.handlingFeeOutInclude,
                interest = interest
            )
            val saveAmount = split[0]
            val saveCurrencyAmount = split[1]
            val saveAccountAmount = split[2]
            val saveAccountAmount2 = split[3]
            // 借贷页只有「借出」才有收款日，还款/收款不带日期（原版 selected.g() 判断）
            val lendDate = type == 3 && tab.itemTypeName != "还款" && tab.itemTypeName != "收款"
            val entity = DetailEntity(
                id = state.editingId,
                bookId = base?.bookId ?: bookId,
                detailType = type,
                typeId = tab.typeId,
                itemTypeId = tab.itemTypeId,
                accountId = tab.accountId,
                account2Id = if (state.isTransfer()) tab.account2Id else 0L,
                time = state.time,
                amount = saveAmount,
                currency = currency,
                currencyAmount = saveCurrencyAmount,
                accountAmount = saveAccountAmount,
                accountAmount2 = saveAccountAmount2,
                typeName = tab.typeName,
                itemTypeName = tab.itemTypeName,
                remark = state.remark,
                from = base?.from ?: when {
                    fromTemplate -> DetailEntity.FROM_TEMPLATE
                    draft.fromVoice -> DetailEntity.FROM_VOICE
                    else -> DetailEntity.FROM_NORMAL
                },
                tagIds = state.tagIds,
                tagName = state.tagName.ifEmpty { null },
                memberIds = tab.memberIds,
                memberSumAmount = base?.memberSumAmount ?: -1.0,
                // 原版 DetailEntity.E()：多角色且有人自定义金额时才写
                // {"Data":[{"memberId":..,"amount":..}]}，其余情况写 null。
                // memberSumAmount 原版保存路径从不写（默认 -1，统计时按成员过滤惰性计算），保持原样。
                memberAmount = dev.shoreninth.rine.budget.BudgetCalc.encodeMemberAmount(
                    memberAmountsToSave, memberCustomIds
                ),
                img = if (state.images.isEmpty()) base?.img else dev.shoreninth.rine.misc.DetailPhotoStore.encode(state.images),
                shopId = state.shopId,
                shopName = state.shopName.ifEmpty { null },
                // 编辑关联明细（转账/借贷/退款/分期）时必须带回原关联组，否则会丢组
                linkId = base?.linkId ?: 0L,
                // 原版 DetailCreateFragmentViewModel.save：优惠/报销只对支出/收入生效，
                // 退款/应收应付/计入收支/预置状态只在 DetailEntity.y（0/1）生效
                preferentialAmount = if (type == 0) tab.preferentialAmount else 0.0,
                borrowDate = if (lendDate) tab.borrowDate else 0L,
                refundAmount = if (type in 0..1) tab.refundAmount else 0.0,
                refundCurrencyAmount = if (type in 0..1) tab.refundCurrencyAmount else 0.0,
                refundAccountId = if (type in 0..1) tab.refundAccountId else 0L,
                refundList = if (type in 0..1) tab.refundJson else null,
                isNotInclude = if (type in 0..1) tab.isNotInclude else false,
                // 原版 DetailCreateFragmentViewModel:608-621：预置状态只对支出/收入 Tab 生效
                isPre = if (type in 0..1) tab.isPre else false,
                isReimbursement = if (type in 0..1) tab.notIncludeBudget else false,
                // 原版：支出写报销状态；收入只在「已报销」时保留
                bx = when {
                    type == 0 -> tab.bx
                    type == 1 && tab.bx == 2 -> tab.bx
                    else -> 0
                },
                // 原版 DetailCreateFragmentViewModel:571-574：只有「待报销」保留已报销金额，其余清零
                bxAmount = if (type in 0..1 && tab.bx == 1) base?.bxAmount ?: 0.0 else 0.0,
                bxCurrencyAmount = if (type in 0..1 && tab.bx == 1) base?.bxCurrencyAmount ?: 0.0 else 0.0,
                // 原版 DetailCreateFragmentViewModel.save()（:575-580）：非支出明细清掉分期标记；
                // 编辑分期明细时（from==3）要保留 installment/cycleId，否则保存一次就丢了分期归属。
                installment = if (type == DetailEntity.TYPE_SPEEDING) base?.installment ?: 0 else 0,
                cycleId = if (type == DetailEntity.TYPE_SPEEDING) base?.cycleId ?: 0L else 0L,
                lastUpdateTime = System.currentTimeMillis()
            )
            // 原版 DetailCreateActivity.doSave：isForCycle 时只把表单转成 CycleDetailModel 回传，
            // 不落库（周期/分期页面保存时再生成任务和明细）。
            if (forCycle) {
                val model = dev.shoreninth.rine.budget.cycle.CycleDetailModel.fromDetail(entity)
                val out = android.content.Intent().apply {
                    putExtra(RESULT_CYCLE_DATA, model.toJson())
                }
                setResult(android.app.Activity.RESULT_OK, out)
                finish()
                return@coroutineScope
            }
            // 「记账时记录位置」：只在新建、开关打开、非导入来源时取一次定位；
            // 后台取（最多约 8 秒），失败不阻断保存（原版同样只是 toast）
            if (state.editingId == 0L && settings.saveLocation &&
                entity.from != DetailEntity.FROM_IMPORT
            ) {
                val location = runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        dev.shoreninth.rine.core.util.LocationHelper.current(this@DetailCreateActivity)
                    }
                }.getOrNull()
                if (location != null) {
                    entity.locationId = runCatching { db.locationDao().insert(location) }.getOrDefault(0L)
                    // 新位置已入库：刷新地址缓存，否则刚保存的这笔在明细列表里看不到地址。
                    dev.shoreninth.rine.core.util.LocationAddressCache.refresh(this@DetailCreateActivity)
                }
            }
            // 编辑态：位置以用户在位置 chip 里改过的值为准（原版 :443 detailEntity.location.setTarget(value.f1885l)）
            if (state.editingId > 0L) {
                entity.locationId = state.location?.id ?: 0L
            }
            if (multi.isNotEmpty()) {
                // 编辑已存的组合明细：先把旧的关联组（含手续费/利息衍生行）整组删掉再重建，
                // 否则会同时留下旧账户行和新账户行
                if (base != null) {
                    val oldRows = if (base.linkId > 0L) db.detailDao().listByLink(base.linkId)
                    else listOf(base)
                    val affected = HashSet<Long>()
                    oldRows.forEach { row ->
                        if (row.accountId > 0L) affected += row.accountId
                        if (row.account2Id > 0L) affected += row.account2Id
                        db.detailDao().deleteForever(row.id)
                    }
                    if (base.linkId > 0L) runCatching { db.detailLinkDao().deleteById(base.linkId) }
                    affected.forEach { repository.recomputeAccountBalance(it) }
                }
                // 原版 c3.m.k：组合支付/收款/转账按账户拆成多条明细，挂同一个 detail_link
                val touchedAccounts = dev.shoreninth.rine.detail.extra.ComboSplitter.save(
                    db = db,
                    template = entity,
                    items = multi,
                    fee = fee,
                    outInclude = tab.handlingFeeOutInclude,
                    interest = interest
                )
                touchedAccounts.forEach { repository.recomputeAccountBalance(it) }
                multi.firstOrNull()?.let { first ->
                    db.accountDao().find(first.accountId)?.let { acc ->
                        db.accountDao().update(acc.copy(recentUseData = System.currentTimeMillis()))
                    }
                }
                dev.shoreninth.rine.core.util.AppLog.log(
                    this@DetailCreateActivity,
                    "Detail",
                    (if (base != null) "重建" else "新增") + "组合明细 " + multi.size +
                        " 条 金额=" + amount
                )
                runCatching { dev.shoreninth.rine.appwidget.AppWidget.refresh(this@DetailCreateActivity) }
                toast(getString(R.string.action_save) + "成功")
                if (recreate) {
                    restartForNext(db, base?.bookId ?: bookId)
                } else {
                    finish()
                }
                return@coroutineScope
            }
            // 组合明细在弹窗里切回「单选」：把原关联组里其他账户的行删掉再按单账户保存，
            // 否则会留下别的账户那一行，变成「半组」脏数据；
            // 旧组涉及过的账户（含被改成当前账户的那条 base）余额都要重算
            var staleAccounts = emptyList<Long>()
            if (base != null && base.linkId > 0L) {
                val group = db.detailDao().listByLink(base.linkId)
                val siblings = group.filter { it.id != base.id }
                if (siblings.isNotEmpty()) {
                    siblings.forEach { row -> db.detailDao().deleteForever(row.id) }
                    entity.linkId = 0L
                    runCatching { db.detailLinkDao().deleteById(base.linkId) }
                    staleAccounts = group.flatMap { row ->
                        listOfNotNull(
                            row.accountId.takeIf { it > 0L },
                            row.account2Id.takeIf { it > 0L }
                        )
                    }.distinct()
                }
            }
            if (state.editingId > 0) {
                db.detailDao().update(entity)
            } else {
                // repository.save 不会回写 id，拆行前先补上
                entity.id = repository.save(entity)
            }
            // 原版 c3.i：主行落库后再把手续费/补贴/利息拆成独立明细
            FeeSplitter.createDerived(db, entity, fee, interest)
            dev.shoreninth.rine.core.util.AppLog.log(
                this@DetailCreateActivity,
                "Detail",
                (if (state.editingId > 0) "修改" else "新增") + "明细 id=" + entity.id +
                    " 类型=" + entity.detailType + " 金额=" + entity.amount
            )
            repository.recomputeAccountBalance(tab.accountId)
            if (tab.account2Id > 0) repository.recomputeAccountBalance(tab.account2Id)
            // 旧组合组里被删掉的账户（以及 base 原本挂的账户）余额也要重算
            staleAccounts.filter { it != tab.accountId && it != tab.account2Id }
                .forEach { repository.recomputeAccountBalance(it) }
            db.accountDao().find(tab.accountId)?.let { acc ->
                db.accountDao().update(acc.copy(recentUseData = System.currentTimeMillis()))
            }
            runCatching { dev.shoreninth.rine.appwidget.AppWidget.refresh(this@DetailCreateActivity) }
            // 借贷明细保存后重排收还款提醒（原版 c3.m.j 保存后调 q3.a）
            if (entity.detailType == DetailEntity.TYPE_BORROW) {
                runCatching { dev.shoreninth.rine.setting.DueNotify.scheduleBorrowFor(this@DetailCreateActivity, entity.id) }
            }
            // 原版 DetailCreateActivityViewModel.java:462-502：主记账页新建应收/应付（非从应收应付页进入）时
            // 提示「已保存至【应收款/应付款】」；从列表页进入（INIT_PRE_*）则保持静默，由返回列表体现。
            val newPreCreated = state.editingId <= 0L && entity.isPre && !initPreIncome && !initPreSpeeding
            if (newPreCreated) {
                toast(
                    getString(
                        if (entity.detailType == DetailEntity.TYPE_SPEEDING) R.string.pre_save_speeding
                        else R.string.pre_save_income
                    )
                )
            } else {
                toast(getString(R.string.action_save) + "成功")
            }
            if (toInstallment) {
                // 原版 DetailCreateActivity.java:71-73：保存成功后立即进分期创建页
                dev.shoreninth.rine.detail.extra.InstallmentCreateActivity.start(
                    this@DetailCreateActivity, entity.id
                )
                finish()
            } else if (recreate) {
                restartForNext(db, base?.bookId ?: bookId)
            } else {
                finish()
            }
        }
    }

    /** 再记时按重置设置保留金额，并退出编辑状态。 */
    private suspend fun restartForNext(db: AppDatabase, bookId: Long) {
        showCheckedBadge = false
        linkButtonText = null
        linkButtonAction = null
        val defaultMember = runCatching {
            db.memberDao().all().firstOrNull { it.bookId == bookId && it.isDefault }
        }.getOrNull()
        state.restart(
            SettingExtras.restartConfig(this),
            defaultMember?.id ?: 0L,
            defaultMember?.name.orEmpty()
        )
        prefillAmount()
        // 再记后已回到新建态，编辑明细/关联入口都要撤掉
        draft.editDetail = null
        adapter.notifyDataSetChanged()
        currentFragment()?.renderNow()
    }

    private fun showEditActions() {
        val id = state.editingId
        if (id <= 0L || saving) return
        showLedgerActions("明细操作", listOf(
            LedgerAction(getString(R.string.action_copy), R.drawable.ic_action_copy) {
                startCopy(this, id)
                finish()
            },
            LedgerAction(getString(R.string.action_delete), R.drawable.ic_ui_trash, destructive = true) {
                confirmDelete()
            }
        ))
    }

    /**
     * 原版 DetailCreateActivity.java:456-465：
     * - 「已核对」角标按 `editEntity.v()`（refundAccountId == -100）显示；
     * - 从关联组页进来的（INIT_FROM_LINK）不再显示入口，避免来回跳；
     * - 其余情况若所属关联组未删除笔数 ≥ 2 → 显示「查看 N 笔关联明细」，点击进关联组页并关闭编辑页。
     */
    private fun setupEditBadges() {
        val detail = draft.editDetail ?: return
        showCheckedBadge = dev.shoreninth.rine.extra.ExtraReconciliation.isChecked(detail)
        if (intent.getBooleanExtra(EXTRA_INIT_FROM_LINK, false)) return
        if (detail.linkId <= 0L) return
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailCreateActivity)
            val count = runCatching { db.detailDao().countByLink(detail.linkId) }.getOrDefault(0L)
            if (count < 2L || isFinishing || state.editingId != detail.id) return@launch
            linkButtonText = getString(R.string.detail_link_count, count.toInt())
            linkButtonAction = {
                dev.shoreninth.rine.detail.DetailListActivity.startLink(
                    this@DetailCreateActivity, detail.linkId, detail.id
                )
                finish()
            }
        }
    }

    /**
     * 币种选择返回的记账金额（原版 DetailCurrencyActivity 会把「折合后的明细金额」一起回传）：
     * 金额区与键盘都要同步，再重绘当前片段。
     */
    fun setAmount(amount: Double) {
        state.amountText = BigDecimal(amount).setScale(2, RoundingMode.HALF_UP).toPlainString()
        prefillAmount()
        currentFragment()?.render()
    }

    private fun confirmDelete() {
        if (state.editingId <= 0) return
        showLedgerMessage("删除明细", getText(R.string.new_detail_delete_msg), getText(R.string.action_delete)) {
            val id = state.editingId
            val tab = state.tabs[state.mode.coerceIn(0, 3)]
            lifecycleScope.launch {
                // 组合明细是多条明细共用一个关联组，删除要整组删（连同手续费/利息衍生行），
                // 只删主行会留下其他账户的孤儿行
                val db = AppDatabase.get(this@DetailCreateActivity)
                val self = runCatching { db.detailDao().findById(id) }.getOrNull()
                // 关联组里不止一条就是组合明细（组名可能被用户改成「家庭聚餐」之类，不能只认「组合」前缀）
                val groupRows = self?.linkId?.takeIf { it > 0L }
                    ?.let { link -> runCatching { db.detailDao().listByLink(link) }.getOrDefault(emptyList()) }
                    .orEmpty()
                if (self != null && groupRows.size > 1) {
                    val now = System.currentTimeMillis()
                    db.detailDao().listByLink(self.linkId).forEach { row ->
                        db.detailDao().softDelete(row.id, now)
                        if (row.accountId > 0L) repository.recomputeAccountBalance(row.accountId)
                        if (row.account2Id > 0L) repository.recomputeAccountBalance(row.account2Id)
                    }
                } else {
                    repository.delete(id)
                }
                repository.recomputeAccountBalance(tab.accountId)
                if (tab.account2Id > 0) repository.recomputeAccountBalance(tab.account2Id)
                toast(getString(R.string.action_delete) + "成功")
                finish()
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** 打开记一笔并回填该模板（原版模板点击行为）。 */
        const val EXTRA_TEMPLATE_ID = "template_id"

        fun startWithTemplate(context: android.content.Context, templateId: Long) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_TEMPLATE_ID, templateId)
            )
        }

        /** 外部 rine://api/create 链接的完整 uri 字符串（原版 detail/scheme/SchemeActivity 转发）。 */
        const val EXTRA_SCHEME_URI = "scheme_uri"

        fun startWithScheme(context: android.content.Context, uri: String) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_SCHEME_URI, uri)
            )
        }

        const val EXTRA_DETAIL_ID = "detail_id"

        /** 原版 DetailCreateStarter.INIT_* 的等价参数。 */
        const val EXTRA_BX = "bx"
        const val EXTRA_PRE_INCOME = "pre_income"
        const val EXTRA_PRE_SPEEDING = "pre_speeding"
        const val EXTRA_BOOK_ID = "book_id"

        /** 原版 DetailCreateStarter 的 "init4"：指定新建明细的记账时间。 */
        const val EXTRA_INIT_TIME = "init4"

        /**
         * 原版 DetailCreateStarter 的 "init2"：指定预选账户（账户详情页 FAB 走这条）。
         * 原版 getInitPageItem() 在该账户 type==7（借贷）时直接进「借贷」Tab。
         */
        const val EXTRA_INIT_ACCOUNT = "init2"

        /** 原版 DetailCreateStarter.INIT_COPY：复制模式（预填原明细，保存为新建）。 */
        const val EXTRA_COPY = "INIT_COPY"

        /** 原版 DetailCreateStarter.INIT_FROM_LINK：从关联组页进来的编辑页。 */
        const val EXTRA_INIT_FROM_LINK = "INIT_FROM_LINK"
        const val EXTRA_FOR_CYCLE = "FOR_CYCLE"
        const val EXTRA_FOR_INSTALLMENT = "INIT_ONLY_SPEEDING"
        const val EXTRA_FOR_CYCLE_DATA = "FOR_CYCLE_DATA"
        const val RESULT_CYCLE_DATA = "result"

        /**
         * 原版 DetailCreateStarter.INIT_REPAY（CreditRepayModel）的三要素：
         * 账户 id、账户类型（2 信用卡 / 7 借贷 / 90 借贷收款 / 91 借贷还款）、预填金额（本期应还）。
         */
        const val EXTRA_REPAY_ACCOUNT = "INIT_REPAY_ACCOUNT"
        const val EXTRA_REPAY_ACCOUNT_TYPE = "INIT_REPAY_ACCOUNT_TYPE"
        const val EXTRA_REPAY_AMOUNT = "INIT_REPAY_AMOUNT"

        /**
         * 原版 account/o.java case 4/5：账户详情页「还款」按钮。
         * f1038a = 账户类型、c = 账户 id、f1039b = 本期应还（信用卡 sumRepayCurrency / 借贷 getSumBalance）。
         */
        fun startForRepay(
            context: android.content.Context,
            accountId: Long,
            accountType: Int,
            amount: Double
        ) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_REPAY_ACCOUNT, accountId)
                    .putExtra(EXTRA_REPAY_ACCOUNT_TYPE, accountType)
                    .putExtra(EXTRA_REPAY_AMOUNT, amount)
            )
        }

        /**
         * 原版 account/o.java case 5 的借贷「坏账 / 豁免」：
         * 应收（balance > 0）→ 90（支出 Tab 的「坏账」），应付 → 91（收入 Tab 的「豁免」）。
         */
        fun startForBorrowWaive(context: android.content.Context, accountId: Long, balance: Double) =
            startForRepay(context, accountId, if (balance > 0.0) 90 else 91, kotlin.math.abs(balance))

        /** 语音记账带过来的预填参数。 */
        const val EXTRA_VOICE_AMOUNT = "voice_amount"
        const val EXTRA_VOICE_TYPE = "voice_type"
        const val EXTRA_VOICE_REMARK = "voice_remark"
        const val EXTRA_VOICE_TIME = "voice_time"

        /** 语音内容里命中的分类/二级分类/账户（原版 VoiceResultModel.c/d/e）。 */
        const val EXTRA_VOICE_TYPE_ID = "voice_type_id"
        const val EXTRA_VOICE_ITEM_TYPE_ID = "voice_item_type_id"
        const val EXTRA_VOICE_ACCOUNT_ID = "voice_account_id"

        /** 语音命中的账本（原版 VoiceResultModel.f1491f）；0 = 用当前账本。 */
        const val EXTRA_VOICE_BOOK_ID = "voice_book_id"

        fun start(context: android.content.Context) {
            context.startActivity(android.content.Intent(context, DetailCreateActivity::class.java))
        }

        /** 原版 startToCreateNew(context, millis)：带日期新建一笔。 */
        fun startAt(context: android.content.Context, time: Long) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_INIT_TIME, time)
            )
        }

        /** 原版 startToCreateNewByCopy(context, id)：复制一笔明细。 */
        fun startCopy(context: android.content.Context, detailId: Long) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_DETAIL_ID, detailId)
                    .putExtra(EXTRA_COPY, true)
            )
        }

        fun startEdit(context: android.content.Context, detailId: Long) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_DETAIL_ID, detailId)
            )
        }

        /** 原版 DetailLinkActivity.startEdit：关联组页里点一笔进编辑页，不再显示「查看关联明细」。 */
        fun startEditFromLink(context: android.content.Context, detailId: Long) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_DETAIL_ID, detailId)
                    .putExtra(EXTRA_INIT_FROM_LINK, true)
            )
        }

        /** 原版 startToCreateNewBx：预置为支出 + 待报销。 */
        fun startForBx(context: android.content.Context, bookId: Long) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_BX, true)
                    .putExtra(EXTRA_BOOK_ID, bookId)
            )
        }

        /** 原版 startToCreateNewPreIncome：预置为收入 + 应收款。 */
        fun startForPreIncome(context: android.content.Context, bookId: Long) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_PRE_INCOME, true)
                    .putExtra(EXTRA_BOOK_ID, bookId)
            )
        }

        /**
         * 原版 DetailCreateStarter.createForCycle(context, cycleDetailModel, z4, accountId)：
         * 周期/分期模板选择页，确认后通过 [RESULT_CYCLE_DATA] 回传模板 JSON。
         */
        fun startForCycle(
            target: android.app.Activity,
            templateJson: String?,
            forInstallment: Boolean,
            accountId: Long,
            requestCode: Int
        ) {
            val intent = android.content.Intent(target, DetailCreateActivity::class.java)
                .putExtra(EXTRA_FOR_CYCLE, true)
                .putExtra(EXTRA_FOR_INSTALLMENT, forInstallment)
                .putExtra(EXTRA_INIT_ACCOUNT, accountId.takeIf { it > 0 } ?: 0L)
            if (!templateJson.isNullOrEmpty()) intent.putExtra(EXTRA_FOR_CYCLE_DATA, templateJson)
            target.startActivityForResult(intent, requestCode)
        }

        /** 原版 startToCreateNewPreSpeeding：预置为支出 + 应付款。 */
        fun startForPreSpeeding(context: android.content.Context) {
            context.startActivity(
                android.content.Intent(context, DetailCreateActivity::class.java)
                    .putExtra(EXTRA_PRE_SPEEDING, true)
            )
        }
    }

    inner class PagerAdapter : androidx.fragment.app.FragmentStatePagerAdapter(
        supportFragmentManager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT
    ) {
        override fun getCount(): Int = 4
        override fun getItem(position: Int): androidx.fragment.app.Fragment =
            DetailCreateFragment.newInstance(position)

        override fun getItemPosition(obj: Any): Int = POSITION_NONE
    }
}
