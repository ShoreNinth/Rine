package dev.shoreninth.rine.account

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.confirmWithOption
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.SimpleItemAnimator
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.DayGroup
import dev.shoreninth.rine.detail.DetailBatchBars
import dev.shoreninth.rine.databinding.AccountDetailActivityBinding
import dev.shoreninth.rine.databinding.AccountDetailActivityHeaderBinding
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.ExtraCreditFeeStore
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.widget.keyboard.KeyboardDialog
import kotlinx.coroutines.launch

/**
 * 账户详情（原版 AccountDetailActivity + account_detail_activity.xml + header）：
 * 账户信息头（余额 / 本月收支 / 信用账单日还款日可用额度 / 卡号）+ 该账户的明细列表。
 */
class AccountDetailActivity : XxActivity() {

    private lateinit var binding: AccountDetailActivityBinding
    private lateinit var repository: AccountRepository
    private lateinit var adapter: AccountDetailAdapter
    private var batchBars: DetailBatchBars? = null
    private var groups: List<DayGroup> = emptyList()

    private var accountId: Long = 0L
    private var account: AccountEntity? = null
    private var balance: Double = 0.0
    private var monthIncome: Double = 0.0
    private var monthExpense: Double = 0.0
    private var currencyName: String = "元"

    /** 信用卡未入账分期金额（原版 entity.installment）。 */
    private var installment: Double = 0.0
    /** 信用卡本期待还（原版 sumRepayCurrency）。 */
    private var sumRepay: Double = 0.0
    /** 年费达标结果（原版 mCreditFeeInfo）。 */
    private var creditFeeInfo: CreditFeeInfo? = null
    /** 最近一次绑定的头部，用于菜单关闭提示条（原版 tvTips.hide()）。 */
    private var headerBinding: AccountDetailActivityHeaderBinding? = null

    override fun initContentView() {
        binding = AccountDetailActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        repository = AccountRepository(AppDatabase.get(this))
        accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L)
        binding.layoutEdit.root.visibility = View.GONE
        // 原版 fab 距屏幕底 40dp = fab_margin 16dp + 手势/三键导航栏高度
        InsetsUtils.setNavigationBarMargin(
            binding.fab,
            resources.getDimensionPixelSize(R.dimen.fab_margin)
        )
        setupList()
        binding.fab.setOnClickListener {
            // 原版 account/o.java case1 → DetailCreateStarter.startToCreateNew(context, entity)
            // 走 extra "init2" 预选账户；DetailCreateActivity 读取后按该账户记账
            // （借贷账户会自动切到「借贷」tab，对齐原版 getInitPageItem type==7 → 3）。
            val entity = account
            if (entity != null) {
                startActivity(
                    Intent(this@AccountDetailActivity, dev.shoreninth.rine.main.entry.DetailCreateActivity::class.java)
                        .putExtra(dev.shoreninth.rine.main.entry.DetailCreateActivity.EXTRA_INIT_ACCOUNT, entity.id)
                )
            } else {
                startActivity(Intent(this, dev.shoreninth.rine.main.entry.DetailCreateActivity::class.java))
            }
        }
        lifecycleScope.launch { load() }
    }

    override fun onResume() {
        super.onResume()
        if (account == null || !::repository.isInitialized) return
        lifecycleScope.launch { load() }
    }

    private fun setupList() {
        adapter = AccountDetailAdapter(
            bindHeader = { header -> renderHeader(header) },
            // 原版 AccountDetailActivity 用 detail/j0.java 的条目点击 → DetailCreateStarter.startToEdit；
            // 系统明细（detailType=4，如余额变更）由 DetailOpen 拦截并提示 detail_system_tip。
            onClick = { detail -> dev.shoreninth.rine.detail.DetailOpen.open(this, detail) },
            onLongClick = { detail -> showItemActions(detail) }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.adapter = adapter
        (binding.rvList.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        batchBars = DetailBatchBars(
            this,
            binding.layoutEdit,
            adapter,
            { groups.flatMap { it.items } },
            { Settings.get(this).currentBookId },
            { lifecycleScope.launch { load() } }
        ) { inBatch ->
            binding.fab.visibility = if (inBatch) View.GONE else View.VISIBLE
        }.also { it.setup() }
    }

    /**
     * 原版 account/AccountDetailActivity.java:184 + j7.d → account/vm/b.u(this, detail, true, callback)：
     * 完整动态长按菜单（无标题），「批量」进入本页批量模式，操作后刷新列表。
     */
    private fun showItemActions(detail: DetailEntity) {
        dev.shoreninth.rine.detail.DetailActions.show(
            this,
            detail,
            onBatch = { batchBars?.enter(detail) }
        ) { lifecycleScope.launch { load() } }
    }

    override fun onBackPressedCompat(): Boolean {
        if (batchBars?.selectionMode == true) {
            batchBars?.exit()
            return true
        }
        return super.onBackPressedCompat()
    }

    // ---------------- 数据 ----------------

    private suspend fun load() {
        val entity = repository.account(accountId) ?: run {
            finish()
            return
        }
        account = entity
        val all = repository.allDetails()
        balance = AccountRepository.balanceOf(accountId, all)
        val sums = repository.monthSums(accountId, all)
        monthIncome = sums.first
        monthExpense = sums.second
        val table = dev.shoreninth.rine.extra.ExtraCurrencyTable.load(AppDatabase.get(this), Settings.get(this))
        currencyName = table.entity(entity.currency).name.takeIf { it.isNotEmpty() } ?: "人民币"

        if (AccountTypes.isCredit(entity.type)) {
            // 原版 account/vm/g.java case0：entity.i() → 明细 → entity.j() → mCreditFeeInfo = entity.s()
            val accounts = repository.accounts()
            val cycleDao = AppDatabase.get(this).cycleDao()
            // 原版 f() 的 balanceCurrency 会扣掉未入账分期；这里先按账户算好（挂起调用不能进 lambda）。
            val installments = HashMap<Long, Double>()
            accounts.forEach { member ->
                if (AccountTypes.isCredit(member.type)) {
                    installments[member.id] = AccountCredit.installmentRemaining(
                        member,
                        cycleDao.listByAccount(member.id)
                    )
                }
            }
            val maxLimit = AccountCredit.maxLimit(entity, accounts) { member ->
                AccountRepository.balanceOf(member.id, all) - (installments[member.id] ?: 0.0)
            }
            if (entity.maxLimit != maxLimit) {
                repository.updateMaxLimit(entity.id, maxLimit)
                entity.maxLimit = maxLimit
            }
            installment = installments[entity.id]
                ?: AccountCredit.installmentRemaining(entity, cycleDao.listByAccount(entity.id))
            entity.installment = installment
            sumRepay = AccountCredit.outstanding(entity, balance, all).amount
            creditFeeInfo = AccountCredit.creditFeeInfo(
                this,
                entity,
                all,
                ExtraCreditFeeStore.load(AppDatabase.get(this), entity.id)
            )
        } else {
            installment = 0.0
            sumRepay = 0.0
            creditFeeInfo = null
        }

        toolbar.title = entity.name
        toolbar.subtitle = entity.remark
        invalidateOptionsMenu()

        groups = repository.detailsOf(accountId, all)
            .groupBy { DateUtils.dayStart(it.time) }
            .toSortedMap(compareByDescending { it })
            .map { (dayStart, list) -> DayGroup(dayStart, list) }

        val settings = Settings.get(this)
        val subs = AppDatabase.get(this).subCategoryDao().all()
        adapter.renderer.subCategoryIcons = subs.associate { it.id to it.icon }
        adapter.renderer.subCategoryTints = subs.associate { it.id to it.tint }
        adapter.renderer.accountNames = repository.accounts().associate { it.id to it.name }
        adapter.submit(groups, settings.amountCompact, settings.hideAmount)
    }

    // ---------------- 头部 ----------------

    private fun renderHeader(header: AccountDetailActivityHeaderBinding) {
        val entity = account ?: return
        headerBinding = header
        // 原版 AccountDetailActivity 头部（tvLimitBalance/tvRepayAmount/tvMonthIncome/tvMonthSpeeding、
        // 余额）不读隐身开关，恒按 utils.b.e 千分位显示；隐身只作用于首页/账户列表。
        val hide = false
        val credit = AccountTypes.isCredit(entity.type)
        val borrow = AccountTypes.isBorrow(entity.type)
        val eps = 0.01

        // 原版 initView：信用卡才显示提示条（key=account_detail_credit_tip），其他类型恒隐藏。
        if (credit) {
            header.tvTips.autoVisibility(TIP_KEY)
        } else {
            header.tvTips.visibility = View.GONE
        }
        header.tvAmount.visibility = View.GONE
        header.layoutAmount.visibility = View.VISIBLE
        header.layoutAmount.setOnClickListener { editBalance() }
        // 原版 account/r.java case0：长按余额弹「复制/粘贴金额」气泡。
        header.layoutAmount.setOnLongClickListener {
            showAmountPopup(header.layoutAmount)
            true
        }

        // 卡号：现金账户/无卡号隐藏；其余每 4 位空格，点击复制（原版 account/o.java case2）。
        if (entity.type == AccountEntity.TYPE_CASH || entity.cardNum.isNullOrEmpty()) {
            header.layoutCardNumber.visibility = View.GONE
        } else {
            header.layoutCardNumber.visibility = View.VISIBLE
            header.tvCard.text = AccountCredit.formatCardNum(entity.cardNum)
            header.layoutCardNumber.setOnClickListener { copyCardNum(entity.cardNum) }
        }

        // 到期提醒（原版 :96-103）：entity.n(context,false,false) 为 null 时隐藏。
        val expire = AccountSubTitle.expire(
            this,
            entity,
            MaterialColors.getColor(header.tvExpire, R.attr.colorError, android.graphics.Color.BLACK),
            MaterialColors.getColor(
                header.tvExpire,
                com.google.android.material.R.attr.colorOnSurfaceVariant,
                android.graphics.Color.BLACK
            )
        )
        if (expire == null) {
            header.layoutExpire.visibility = View.GONE
            header.layoutExpire.setOnClickListener(null)
        } else {
            header.layoutExpire.visibility = View.VISIBLE
            header.tvExpire.text = expire
            header.layoutExpire.setOnClickListener {
                dev.shoreninth.rine.extra.AccountExpireNotifyActivity.start(this, entity.id)
            }
        }

        if (credit) {
            header.layoutNormal.visibility = View.GONE
            header.layoutCredit.visibility = View.VISIBLE
            val cycle = AccountCredit.cycle(entity)
            header.tvBillingDay.text = AccountCredit.formatMonthDayShort(cycle.billingDay)
            header.tvRepayDay.text = AccountCredit.formatMonthDayShort(cycle.repayDay)
            header.tvLimitBalance.text = amount(AccountCredit.available(entity, balance), hide)

            // 标题：有分期时显示「总欠款（当前 + 分期）」并可点进分期列表（原版 :114-122）。
            if (installment > 0.0) {
                val debt = -balance
                header.tvTitle.text = getString(
                    R.string.account_detail_installment,
                    currencyName,
                    amount(debt - installment, hide),
                    amount(installment, hide)
                )
                header.tvTitle.setOnClickListener {
                    dev.shoreninth.rine.budget.CycleListActivity.start(this, entity.id)
                }
            } else {
                header.tvTitle.text = getString(R.string.account_detail_balance_credit, currencyName)
                header.tvTitle.setOnClickListener(null)
            }

            // 本期待还（原版 sumRepayCurrency > 0 才显示）。
            if (sumRepay > 0.0) {
                header.layoutRepay.visibility = View.VISIBLE
                header.tvRepayAmount.text = amount(sumRepay, hide)
            } else {
                header.layoutRepay.visibility = View.GONE
            }
            // 原版 account/o.java case4：还款 → CreditRepayModel（预填本期应还，进转账 Tab 的「信用还款」）；
            // case5：分期 → InstallmentCreateActivity.create(-1, id, true)。
            header.btnRepay.setOnClickListener {
                dev.shoreninth.rine.main.entry.DetailCreateActivity.startForRepay(
                    this,
                    entity.id,
                    entity.type,
                    sumRepay
                )
            }
            header.btnInstallment.setOnClickListener {
                startActivity(
                    dev.shoreninth.rine.detail.extra.InstallmentCreateActivity.create(
                        this,
                        -1L,
                        entity.id,
                        true
                    )
                )
            }
            // 年费块（原版 updateCreditFee 三态）。
            val feeInfo = creditFeeInfo
            when {
                feeInfo == null -> {
                    header.layoutCreditFee.visibility = View.GONE
                    header.tvCreditFeeCompleted.visibility = View.GONE
                }
                feeInfo.completed -> {
                    header.layoutCreditFee.visibility = View.GONE
                    header.tvCreditFeeCompleted.visibility = View.VISIBLE
                }
                else -> {
                    header.layoutCreditFee.visibility = View.VISIBLE
                    header.tvCreditFeeCompleted.visibility = View.GONE
                    header.tvCreditFee.text = feeInfo.hint
                }
            }
            header.layoutCreditFee.setOnClickListener {
                dev.shoreninth.rine.extra.CreditManageFeeActivity.start(this, entity.id)
            }
            header.layoutRepay.setOnClickListener(null)
        } else {
            header.layoutNormal.visibility = View.VISIBLE
            header.layoutCredit.visibility = View.GONE
            header.tvMonthIncome.text = amount(monthIncome, hide)
            header.tvMonthSpeeding.text = amount(monthExpense, hide)
            header.tvCreditFeeCompleted.visibility = View.GONE
            header.layoutCreditFee.visibility = View.GONE
            header.layoutCreditFee.setOnClickListener(null)

            if (borrow) {
                if (kotlin.math.abs(balance) >= eps) {
                    header.layoutRepay.visibility = View.VISIBLE
                    if (balance > 0.0) {
                        // 别人欠我（应收）
                        header.tvRepayTitle.setText(R.string.account_credit_repay_title2)
                        header.tvRepayAmount.text = amount(balance, hide)
                        header.btnRepay.setText(R.string.account_credit_repay1)
                        header.btnInstallment.setText(R.string.account_credit_ins2)
                    } else {
                        // 我欠别人（应还）
                        header.tvRepayTitle.setText(R.string.account_credit_repay_title)
                        header.tvRepayAmount.text = amount(-balance, hide)
                        header.btnRepay.setText(R.string.account_credit_repay)
                        header.btnInstallment.setText(R.string.account_credit_ins1)
                    }
                    header.btnRepay.setOnClickListener {
                        // 原版 account/o.java case4：借贷账户 → CreditRepayModel(a=7, c=id, b=getSumBalance())
                        // getInitPageItem() 进「借贷」Tab；本期余额 > 0 选「收款」、否则「还款」。
                        dev.shoreninth.rine.main.entry.DetailCreateActivity.startForRepay(
                            this,
                            entity.id,
                            7,
                            balance
                        )
                    }
                    // 原版 account/o.java case5：借贷账户的「豁免 / 坏账」→ CreditRepayModel(a=90/91)，
                    // 应收（余额>0）走支出 Tab 的「坏账」，应付走收入 Tab 的「豁免」。
                    header.btnInstallment.setOnClickListener {
                        dev.shoreninth.rine.main.entry.DetailCreateActivity.startForBorrowWaive(
                            this,
                            entity.id,
                            balance
                        )
                    }
                } else {
                    header.layoutRepay.visibility = View.GONE
                }
                header.tvTitle.text = getString(
                    if (balance >= 0.0) R.string.account_need_income else R.string.account_need_speeding,
                    currencyName
                )
            } else {
                header.layoutRepay.visibility = View.GONE
                header.tvTitle.text = getString(R.string.account_detail_balance_normal, currencyName)
                header.btnRepay.setOnClickListener(null)
                header.btnInstallment.setOnClickListener(null)
            }
        }

        // 余额：信用卡/借贷显示欠款绝对值（原版最后 updateBalance(sumBalance)）。
        val shown = when {
            credit -> -balance
            borrow && balance < 0.0 -> -balance
            else -> balance
        }
        if (hide) {
            header.tvMonthBalance1.text = getString(R.string.account_hide_amount)
            header.tvMonthBalance2.text = ""
        } else {
            // 原版账户详情头部金额恒用千分位（不跟随明细行「金额缩写」开关）
            val text = AmountUtils.grouped(shown)
            val dot = text.indexOf('.')
            if (dot >= 0) {
                header.tvMonthBalance1.text = text.substring(0, dot)
                header.tvMonthBalance2.text = text.substring(dot)
            } else {
                header.tvMonthBalance1.text = text
                header.tvMonthBalance2.text = ""
            }
        }
    }

    /** 原版 account/vm/b.i：复制卡号并 toast。 */
    private fun copyCardNum(cardNum: String?) {
        if (cardNum.isNullOrEmpty()) return
        val manager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        if (manager == null) {
            toast(getString(R.string.base_copy_text_failure))
            return
        }
        runCatching {
            manager.setPrimaryClip(ClipData.newPlainText(getString(R.string.account_create_card), cardNum))
            toast(getString(R.string.base_copy_text_success))
        }.onFailure {
            toast(getString(R.string.base_copy_text_failure))
        }
    }

    /**
     * 原版 account/r.java case0 + kotlin/reflect/w.java：余额长按弹「复制 / 粘贴金额」气泡。
     * 气泡用 detail_amount_paste_view.xml（144x68dp 里的两个按钮），锚在余额行下方 4dp。
     */
    private fun showAmountPopup(anchor: View) {
        val entity = account ?: return
        val shown = if (AccountTypes.isCredit(entity.type)) -balance else balance
        val inflate = dev.shoreninth.rine.databinding.DetailAmountPasteViewBinding.inflate(layoutInflater)
        val popup = android.widget.PopupWindow(inflate.root)
        val density = resources.displayMetrics.density
        popup.height = (64 * density).toInt()
        popup.width = (140 * density).toInt()
        popup.isTouchable = true
        popup.isFocusable = true
        popup.isOutsideTouchable = true
        inflate.tvCopy.setOnClickListener {
            popup.dismiss()
            copyText(AmountUtils.plain(shown))
        }
        inflate.tvPaste.setOnClickListener {
            popup.dismiss()
            pasteAmount()
        }
        popup.showAsDropDown(anchor, 0, -(4 * density).toInt(), android.view.Gravity.RIGHT)
    }

    private fun copyText(text: String) {
        val manager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        if (manager == null) {
            toast(getString(R.string.base_copy_text_failure))
            return
        }
        runCatching {
            manager.setPrimaryClip(ClipData.newPlainText("", text))
            toast(getString(R.string.base_copy_text_success))
        }.onFailure {
            toast(getString(R.string.base_copy_text_failure))
        }
    }

    /** 原版 c4/a.java case20 + account/b.java case2：粘贴金额 → 确认框 → saveBalance。 */
    private fun pasteAmount() {
        val manager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        val raw = manager?.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(this)
            ?.toString()
        val value = parseAmount(raw)
        if (value == null) {
            toast(getString(R.string.detail_amount_paste_error))
            return
        }
        confirmWithOption("调整余额", getString(R.string.account_edit_amount),
            message = getString(R.string.account_balance_edit_tip, AmountUtils.plain(value))) { createDetail ->
            saveBalance(AmountUtils.plain(value), createDetail)
        }
    }

    /** 原版 q2.d.i + a4.e.t：去千分位后提取金额，绝对值不超过 9999999。 */
    private fun parseAmount(text: String?): Double? {
        if (text.isNullOrBlank()) return null
        val match = Regex("""\d+(?:\.\d+)?""").find(text.replace(",", "")) ?: return null
        val value = match.value.toDoubleOrNull() ?: return null
        return if (kotlin.math.abs(value) <= 9_999_999) AccountRepository.round(value) else null
    }

    /**
     * 原版 AccountDetailActivity.saveBalance：
     * 勾选「将差额补记为收支」→ 写一条收入/支出明细；否则写系统「余额变更」明细
     * （原版 c3.m.i）。原版还用 AccountBalanceEditEntity 持久化勾选态，本工程无该表。
     */
    private fun saveBalance(input: String, adjust: Boolean) {
        val entity = account ?: return
        val value = input.replace(",", "").trim().toDoubleOrNull() ?: return
        val target = if (AccountTypes.isCredit(entity.type)) -value else value
        val delta = AccountRepository.round(target - balance)
        if (delta == 0.0) return
        lifecycleScope.launch {
            val settings = Settings.get(this@AccountDetailActivity)
            val current = settings.currentBookId
            // 账户若限定在若干账本中，优先写它所属账本；否则退回当前账本。
            val book = when {
                entity.books.contains(current) -> current
                entity.books.isNotEmpty() -> entity.books.first()
                current > 0L -> current
                else -> 1L
            }
            if (adjust) repository.addBalanceAdjustDetail(entity, delta, book)
            else repository.addBalanceChangeDetail(entity, delta, book)
            // 余额缓存是派生值，写完明细后必须重算回写，否则账户表 balance 仍是旧值。
            repository.recomputeBalance(entity.id)
            load()
        }
    }

    // 原版 AccountDetailActivity.java:113/125/137/142 的头部金额（余额、可用额度、本月收入/支出）
    // 全部用 utils.b.e 千分位，不受「金额缩写」开关影响；缩写只作用于明细列表。
    private fun amount(value: Double, hide: Boolean): String =
        if (hide) getString(R.string.account_hide_amount)
        else AmountUtils.grouped(value)

    // ---------------- 菜单 ----------------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.activity_menu_account_detail, menu)
        val entity = account
        val credit = entity != null && AccountTypes.isCredit(entity.type)
        setVisible(menu, R.id.action_installment, credit)
        setVisible(menu, R.id.action_credit_fee, credit)
        setVisible(menu, R.id.action_mask, credit)
        setVisible(menu, R.id.action_search, true)
        setVisible(menu, R.id.action_reconciliation, true)
        setVisible(menu, R.id.action_balance_tip, entity != null && entity.type != AccountEntity.TYPE_BORROW)
        val hideItem = menu.findItem(R.id.action_hide)
        if (hideItem != null) {
            hideItem.isVisible = entity != null && entity.hideType == AccountEntity.HIDE_TYPE_NORMAL
            hideItem.setTitle(
                if (entity?.isHide == true) R.string.account_hidden_cancel else R.string.account_hidden
            )
        }
        return true
    }

    private fun setVisible(menu: Menu, itemId: Int, visible: Boolean) {
        menu.findItem(itemId)?.let { it.isVisible = visible }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        // 原版 :335-338：除「编辑」外任何菜单项都先关闭信用卡提示条。
        if (item.itemId != R.id.action_edit) headerBinding?.tvTips?.hide()
        when (item.itemId) {
            R.id.action_edit -> {
                account?.let { AccountEditActivity.startToEdit(this, it) }
                return true
            }
            R.id.action_hide -> {
                toggleHide()
                return true
            }
            R.id.action_delete -> {
                confirmDelete()
                return true
            }
            R.id.action_search -> {
                // 原版 :341 SearchActivity.start(this, accountId) → init=accountId →
                // SearchViewModel 用 DetailFilterModel.f1762i = {accountId} 过滤。
                SearchActivity.startForBatch(
                    this,
                    DetailFilter(accountIds = longArrayOf(accountId)),
                    0L
                )
                return true
            }
            R.id.action_reconciliation -> {
                dev.shoreninth.rine.extra.AccountDetailCheckActivity.start(this, accountId)
                return true
            }
            R.id.action_balance_tip -> {
                dev.shoreninth.rine.extra.AccountBalanceNotifyActivity.start(this, accountId)
                return true
            }
            R.id.action_expire_tip -> {
                dev.shoreninth.rine.extra.AccountExpireNotifyActivity.start(this, accountId)
                return true
            }
            R.id.action_credit_fee -> {
                dev.shoreninth.rine.extra.CreditManageFeeActivity.start(this, accountId)
                return true
            }
            R.id.action_installment -> {
                dev.shoreninth.rine.budget.CycleListActivity.start(this, accountId)
                return true
            }
            R.id.action_mask -> {
                markRepay()
                return true
            }
        }
        return super.onOptionsItemSelected(item)
    }

    /** 原版 account/o.java case3：点余额弹金额键盘，差额按勾选写「收支」或「余额变更」明细。 */
    private fun editBalance() {
        val entity = account ?: return
        val credit = AccountTypes.isCredit(entity.type)
        val header = headerBinding
        val dialog = KeyboardDialog(this)
        // 原版 account/o.java case3：输入框初始为空，不预填当前余额。
        dialog.setInitValue("")
        dialog.setSupportNegative(true)
        // 原版 account/o.java case3：编辑期间隐藏余额行、显示 tvAmount，取消/确认后恢复。
        header?.layoutAmount?.visibility = View.GONE
        header?.tvAmount?.visibility = View.VISIBLE
        header?.tvAmount?.text = ""
        dialog.setOnDismissListener {
            header?.layoutAmount?.visibility = View.VISIBLE
            header?.tvAmount?.visibility = View.GONE
        }
        // 原版：type != 7 时才显示「将差额补记为收支」勾选项。原版默认值读
        // AccountBalanceEditEntity（默认 false）；本工程无该表，恒传 false。
        if (entity.type != AccountEntity.TYPE_BORROW) {
            dialog.setShowBalanceEdit(
                true,
                false,
                if (credit && AccountRepository.round(balance) != 0.0) -balance else balance
            )
        }
        dialog.setKbOnTextChangeListener { value ->
            header?.tvAmount?.visibility = View.VISIBLE
            header?.tvAmount?.text = value
        }
        dialog.setKbOnConfirmListener { _, _ ->
            header?.tvAmount?.visibility = View.GONE
            saveBalance(dialog.getValue(), dialog.isBalanceEditChecked())
        }
        dialog.show()
    }

    /**
     * 原版 vm/AccountDetailViewModel.markRepay：
     * 已标记时多一个「清除标记」中性按钮；未标记时正按钮「标记已还」。
     */
    private fun markRepay() {
        val entity = account ?: return
        val marked = entity.repayMark > 0L
        showLedgerMessage(getText(R.string.account_credit_repay_mark), getText(R.string.account_mark_repay_msg),
            getText(R.string.account_credit_repay_mark),
            other = if (marked) getText(R.string.account_credit_repay_mark_cancel) else null,
            onOther = { updateRepayMark(entity, 0L) }) {
            updateRepayMark(entity, System.currentTimeMillis())
        }
    }

    private fun updateRepayMark(entity: AccountEntity, value: Long) {
        entity.repayMark = value
        lifecycleScope.launch {
            repository.update(entity)
            toast(
                getString(
                    if (value > 0L) R.string.account_credit_repay_mark_tip
                    else R.string.account_credit_repay_mark_tip_cancel
                )
            )
            load()
        }
    }

    private fun toggleHide() {
        val entity = account ?: return
        entity.isHide = !entity.isHide
        lifecycleScope.launch {
            repository.update(entity)
            invalidateOptionsMenu()
            toast(getString(if (entity.isHide) R.string.account_hidden_tip_hide else R.string.account_hidden_tip_show))
        }
    }

    private fun confirmDelete() {
        val entity = account ?: return
        showLedgerMessage(getText(R.string.action_delete), getText(R.string.account_delete_msg),
            getText(R.string.action_delete)) {
            lifecycleScope.launch {
                repository.delete(entity)
                finish()
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_ACCOUNT_ID = "init"

        /** 原版 AccountDetailActivity.java:34 `TIP = "account_detail_credit_tip"`（SharedPreferences 键）。 */
        private const val TIP_KEY = "account_detail_credit_tip"

        fun start(context: Context, account: AccountEntity) = start(context, account.id)

        fun start(context: Context, accountId: Long) {
            val intent = Intent(context, AccountDetailActivity::class.java)
                .putExtra(EXTRA_ACCOUNT_ID, accountId)
            context.startActivity(intent)
        }
    }
}
