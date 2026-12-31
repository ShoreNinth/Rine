package dev.shoreninth.rine.account

import android.os.Bundle
import android.view.LayoutInflater
import dev.shoreninth.rine.ui.AccountHeader
import dev.shoreninth.rine.ui.ledgerContent
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.AccountFragmentBinding
import dev.shoreninth.rine.extra.ExtraAccountStore
import dev.shoreninth.rine.extra.ExtraAccountTypes
import dev.shoreninth.rine.extra.ExtraConfig
import dev.shoreninth.rine.extra.ExtraCreditFee
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import dev.shoreninth.rine.extra.ExtraCreditFeeStore
import dev.shoreninth.rine.extra.ExtraKeys
import dev.shoreninth.rine.main.MainActivity
import dev.shoreninth.rine.manage.BookManageActivity
import java.util.Calendar
import kotlinx.coroutines.launch

/**
 * 账户首页（原版 account.AccountFragment + account_fragment.xml）。
 *
 * 结构：净资产卡（总资产 / 总负债 / 净资产，支持金额隐身）+ 按账户类型分组 + 账户行。
 * 数据：余额由明细汇总而来（[AccountRepository.balanceOf]），不是账户表里的存量值。
 */
class AccountFragment : XxFragment<AccountFragmentBinding>() {

    private lateinit var repository: AccountRepository
    private lateinit var adapter: AccountListAdapter
    private lateinit var touchHelper: ItemTouchHelper

    private var groups: MutableList<AccountGroup> = mutableListOf()
    private var summary: AccountSummary = AccountSummary()
    private var hideAmount = false
    private var bookIcon: String? = null
    private var bookTextDark = false
    private var currencyTable: ExtraCurrencyTable? = null
    private val expandState = mutableMapOf<Int, Boolean>()
    private var storedExpand: Map<Int, Boolean> = emptyMap()

    /** 支付推荐掩码账户（原版 AccountFragmentViewModel.mMaskId）。 */
    private var maskId = 0L

    /** 账户排序方式（原版 AccountManageViewModel.accountSort：0=手动）。 */
    private var sortMode = 0
    private var creditSortAuto = false
    private var creditSortAutoAmount = false

    private val database: AppDatabase get() = AppDatabase.get(requireContext())

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): AccountFragmentBinding =
        AccountFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        repository = AccountRepository(database)
        hideAmount = Settings.get(requireContext()).flag(KEY_HIDE_AMOUNT)
        setupToolbar()
        setupList()
    }

    override fun onResume() {
        super.onResume()
        onShow()
    }

    override fun onShow() {
        if (view == null || !::repository.isInitialized) return
        viewLifecycleOwner.lifecycleScope.launch { reload() }
    }

    // ---------------- 工具栏 ----------------

    private fun setupToolbar() {
        val canSelectBook = !Settings.get(requireContext()).hideBookBar
        binding.toolbar.ledgerContent {
            AccountHeader(
                onMenu = { (activity as? MainActivity)?.openDrawer() },
                onBook = if (canSelectBook) ({ startActivity(BookManageActivity.create(requireContext())) }) else null,
                onAction = ::onAccountAction
            )
        }
    }

    private fun onAccountAction(action: Int) {
        when (action) {
            R.id.action_add -> AccountTypeSelectActivity.start(requireContext())
            R.id.action_chart -> dev.shoreninth.rine.extra.AccountChartActivity.start(requireContext())
            R.id.action_search -> dev.shoreninth.rine.extra.AccountListActivity.start(requireContext(), false)
            R.id.action_show_hidden -> dev.shoreninth.rine.extra.AccountListActivity.start(requireContext(), true)
            R.id.action_sort_manage -> dev.shoreninth.rine.extra.AccountSortHomeActivity.start(requireContext())
            R.id.action_expand -> toggleAllGroups()
        }
    }

    // ---------------- 列表 ----------------

    private fun setupList() {
        adapter = AccountListAdapter(
            onAccountClick = { account -> AccountDetailActivity.start(requireContext(), account) },
            onGroupClick = { group -> toggleGroup(group) },
            onEyeClick = { toggleHideAmount() },
            onRowLongClick = { position -> startRowDrag(position) }
        )
        binding.rvList.layoutManager = LinearLayoutManager(requireContext())
        // 原版 AccountFragment：o1.a.f(getContext(), 2.0f) —— 条目之间 2dp 间距。
        binding.rvList.addItemDecoration(
            AccountItemSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(requireContext(), 2f))
        )
        binding.rvList.adapter = adapter
        (binding.rvList.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        setupDrag()
    }

    /** 原版 f0.java + base.adapter.a：长按账户行开始同组拖动排序。 */
    private fun setupDrag() {
        touchHelper = ItemTouchHelper(object : ItemTouchHelper.Callback() {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                if (adapter.rowGroupAt(viewHolder.bindingAdapterPosition) == null) return 0
                return makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = adapter.moveRow(
                viewHolder.bindingAdapterPosition,
                target.bindingAdapterPosition
            )

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = false

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                persistAccountOrder()
            }
        })
        touchHelper.attachToRecyclerView(binding.rvList)
    }

    private fun startRowDrag(position: Int): Boolean {
        // 长按必须消费事件：原版拒绝拖动时只弹提示，不会顺带打开账户详情
        val group = adapter.rowGroupAt(position) ?: return true
        if (!canDragSort(group)) return true
        val holder = binding.rvList.findViewHolderForAdapterPosition(position) ?: return true
        touchHelper.startDrag(holder)
        return true
    }

    /**
     * 原版 AccountExpandListAdapter.canDragSort：
     * 非手动排序、或信用账户启用了自动排序时不允许拖动，只提示。
     */
    private fun canDragSort(group: AccountGroup): Boolean {
        if (sortMode != 0) {
            toast(getString(R.string.account_sort_manage_tip))
            return false
        }
        if (group.type == AccountEntity.TYPE_CREDIT &&
            group.name == AccountTypes.nameOf(requireContext(), AccountEntity.TYPE_CREDIT)
        ) {
            if (creditSortAuto) {
                toast(getString(R.string.account_sort_manage_tip_credit))
                return false
            }
            if (creditSortAutoAmount) {
                toast(getString(R.string.account_sort_manage_tip_credit2))
                return false
            }
        }
        return true
    }

    /** 拖动结束后按界面顺序写回 order（原版 g0.d → AccountEntity 批量保存）。 */
    private fun persistAccountOrder() {
        val snapshot = adapter.groupsSnapshot()
        viewLifecycleOwner.lifecycleScope.launch {
            snapshot.forEach { group ->
                group.rows.forEachIndexed { index, row ->
                    val order = (index + 1).toLong()
                    if (row.account.order != order) {
                        row.account.order = order
                        repository.update(row.account)
                    }
                }
            }
        }
    }

    private fun toggleGroup(group: AccountGroup) {
        group.expanded = !group.expanded
        expandState[group.type] = group.expanded
        persistExpand()
        render()
    }

    private fun toggleAllGroups() {
        val expandAll = groups.any { !it.expanded }
        groups.forEach {
            it.expanded = expandAll
            expandState[it.type] = expandAll
        }
        persistExpand()
        render()
    }

    private fun persistExpand() {
        val snapshot = groups.associate { it.type to it.expanded }
        viewLifecycleOwner.lifecycleScope.launch {
            ExtraAccountTypes.saveGroupExpand(database, snapshot)
        }
    }

    private fun toggleHideAmount() {
        hideAmount = !hideAmount
        Settings.get(requireContext()).setFlag(KEY_HIDE_AMOUNT, hideAmount)
        // 组件金额也跟着隐身/显示（原版 AppWidget.c 在隐藏金额变化后重绘）
        runCatching { dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh(requireContext()) }
        render()
    }

    // ---------------- 数据 ----------------

    private suspend fun reload() {
        val settings = Settings.get(requireContext())
        val book = repository.book(settings.currentBookId)
        bookIcon = book?.icon
        // 原版 AccountFragment.updateCover()：useCount == 1 时封面文字切深色
        bookTextDark = book?.useCount == 1L
        val accounts = repository.accounts()
        val details = repository.allDetails()
        // 原版 utils.b.f 以当前账本本位币判断是否追加币种代号（currency.c.i）。
        currencyTable = ExtraCurrencyTable.of(database, book?.currency ?: 0)
        val rows = accounts.map { account ->
            val balance = AccountRepository.balanceOf(account.id, details)
            if (account.balance != balance || account.balanceCurrency != balance) {
                repository.updateBalance(account.id, balance)
            }
            // 原版账户列表绑定前会调用 AccountEntity.j() 写 sumRepayCurrency，供信用账户第二行使用。
            val sumRepay = if (AccountTypes.isCredit(account.type)) {
                AccountCredit.outstanding(account, balance, details).amount
            } else {
                0.0
            }
            AccountRow(account, balance, sumRepay)
        }
        // 原版 AccountDetailViewModel.g() case0：加载账户后先 entity.i() 算共享额度并缓存到表。
        if (rows.any { AccountTypes.isCredit(it.account.type) }) {
            // 原版 i() 累加成员 balanceCurrency（含未入账分期扣减），这里先把分期算出来。
            val installments = HashMap<Long, Double>()
            rows.forEach { row ->
                if (!AccountTypes.isCredit(row.account.type)) return@forEach
                installments[row.account.id] = AccountCredit.installmentRemaining(
                    row.account,
                    database.cycleDao().listByAccount(row.account.id)
                )
            }
            rows.forEach { row ->
                if (!AccountTypes.isCredit(row.account.type)) return@forEach
                val maxLimit = AccountCredit.maxLimit(row.account, accounts) { member ->
                    val raw = rows.firstOrNull { it.account.id == member.id }?.balance
                        ?: AccountRepository.balanceOf(member.id, details)
                    raw - (installments[member.id] ?: 0.0)
                }
                if (row.account.maxLimit != maxLimit) {
                    repository.updateMaxLimit(row.account.id, maxLimit)
                    row.account.maxLimit = maxLimit
                }
            }
        }
        rows.forEach { row -> refreshCreditFeeMark(row.account, details) }
        summary = buildSummary(rows, details)

        storedExpand = ExtraAccountTypes.loadGroupExpand(database)
        sortMode = ExtraAccountStore(database).sortMode()
        creditSortAuto = ExtraConfig.getBoolean(database, ExtraKeys.CREDIT_SORT_AUTO, false)
        creditSortAutoAmount = ExtraConfig.getBoolean(database, ExtraKeys.CREDIT_SORT_AUTO_AMOUNT, false)
        groups = buildGroups(rows)
        maskId = resolveMaskId(accounts)
        render()
    }

    /**
     * 净资产汇总，并顺带算「待报销」。
     *
     * 原版（AccountFragment + c3/q.k）：
     * - 卡片金额/笔数 = **全部账户**的待报销（detailType=支出、bx=待报销、未删除、非预记账）；
     * - 净资产只在「计入净资产」的账户上叠加，且受「待报销计入净资产」开关控制。
     */
    private fun buildSummary(rows: List<AccountRow>, details: List<DetailEntity>): AccountSummary {
        val netAssetAccounts = rows.filter { it.account.isRecordNetAssets }.map { it.account.id }.toSet()
        var total = 0.0
        var debt = 0.0
        rows.forEach { row ->
            val account = row.account
            if (!account.isRecordNetAssets) return@forEach
            val balance = row.balance
            val isDebtType = AccountTypes.isCredit(account.type) || AccountTypes.isBorrow(account.type)
            if (balance < 0.0 && isDebtType) debt += -balance else total += balance
        }

        val bxPending = details.filter {
            it.detailType == DetailEntity.TYPE_SPEEDING &&
                it.bx == DetailEntity.BX_WAIT &&
                !it.isDelete && !it.isPre
        }
        val bxAmountAll = bxPending.sumOf { dev.shoreninth.rine.bx.BxFormat.bxRemain(it) }
        if (Settings.get(requireContext()).bxInclude) {
            total += bxPending.filter { netAssetAccounts.contains(it.accountId) }
                .sumOf { dev.shoreninth.rine.bx.BxFormat.bxRemain(it) }
        }

        return AccountSummary(
            total = AccountRepository.round(total),
            debt = AccountRepository.round(debt),
            net = AccountRepository.round(total - debt),
            bxCount = bxPending.size,
            bxAmount = AccountRepository.round(bxAmountAll)
        )
    }

    /**
     * 分组列表（原版 account/vm/j + AccountFragmentViewModel.loadAccountAmount）：
     * - 首页不显示已隐藏账户，也不追加「隐藏账户」组（原版 AccountFragmentViewModel 构造里 setShowHidden(false)，
     *   隐藏账户只能从右上角菜单「隐藏账户」进入 account/AccountListActivity）；
     * - 分组顺序取 app_config 的 GROUP_ORDER（原版 AccountGroupEntity.order）；
     * - 展开状态取 app_config（原版 AccountGroupEntity.close）。
     */
    private suspend fun buildGroups(rows: List<AccountRow>): MutableList<AccountGroup> {
        val visibleRows = rows.filter { !it.account.isHide }
        val map = LinkedHashMap<Int, AccountGroup>()
        visibleRows.forEach { row ->
            val type = row.account.type
            val group = map.getOrPut(type) {
                AccountGroup(
                    type = type,
                    name = ExtraAccountTypes.nameOf(requireContext(), database, type),
                    expanded = isExpanded(type)
                )
            }
            group.rows.add(row)
            if (row.account.isRecordNetAssets) group.sum += row.balance
        }
        val order = ExtraAccountTypes.sortGroups(
            map.keys.toList(),
            ExtraAccountTypes.loadGroupOrder(database)
        )
        val result = order.mapNotNull { map[it] }.toMutableList()
        result.forEach { it.sum = AccountRepository.round(it.sum) }
        return result
    }

    private fun isExpanded(type: Int): Boolean =
        expandState[type] ?: storedExpand[type] ?: true

    /** 原版 AccountFragmentViewModel：信用分组可见账户超过 1 个时，按下一还款日取最晚者为支付推荐。 */
    private fun resolveMaskId(accounts: List<AccountEntity>): Long {
        val creditRows = groups.firstOrNull { it.type == AccountEntity.TYPE_CREDIT }?.rows ?: return 0L
        if (creditRows.size <= 1) return 0L
        return accounts.filter { it.type == AccountEntity.TYPE_CREDIT && !it.isNotRanking }
            .maxByOrNull { AccountCredit.rankRepayTime(it) }
            ?.id ?: 0L
    }

    /**
     * 信用账户年费徽标（原版 AccountEntity.s() + AccountManageViewModel）：
     * 存在年费规则、周期已开始且当前周期内未达标时显示（showCreditFeeMark）。
     */
    private suspend fun refreshCreditFeeMark(account: AccountEntity, details: List<DetailEntity>) {
        if (!AccountTypes.isCredit(account.type)) {
            account.showCreditFeeMark = false
            return
        }
        val fee = ExtraCreditFeeStore.load(database, account.id)
        if (fee == null) {
            account.showCreditFeeMark = false
            return
        }
        val now = System.currentTimeMillis()
        if (fee.startTime > 0L && now < fee.startTime) {
            account.showCreditFeeMark = false
            return
        }
        val start = ExtraCreditFeeStore.currentPeriodStart(fee, now)
        val end = ExtraCreditFeeStore.periodEnd(start)
        // 原版只统计支出/转账/借入：排除收入(1)与系统(4)、排除周期记账(from=3)、预记账、已删除
        val period = details.filter {
            it.accountId == account.id &&
                !it.isDelete && !it.isPre &&
                it.time in start..end &&
                it.detailType != DetailEntity.TYPE_INCOME &&
                it.detailType != DetailEntity.TYPE_SYSTEM &&
                it.from != DetailEntity.FROM_CYCLE
        }
        val achieved = when (fee.type) {
            ExtraCreditFee.TYPE_COUNT -> period.size.toDouble() >= fee.value
            ExtraCreditFee.TYPE_AMOUNT ->
                period.sumOf { if (it.accountAmount != 0.0) it.accountAmount else it.amount } >= fee.value
            ExtraCreditFee.TYPE_MONTH ->
                period.map { monthKey(it.time) }.distinct().size.toDouble() >= fee.value
            else -> true
        }
        account.showCreditFeeMark = !achieved
    }

    private fun monthKey(time: Long): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = time }
        return calendar.get(Calendar.YEAR) * 12 + calendar.get(Calendar.MONTH)
    }

    private fun render() {
        adapter.bookCover = bookIcon
        adapter.bookTextDark = bookTextDark
        adapter.currencyTable = currencyTable
        adapter.submit(
            groups = groups,
            summary = summary,
            hideAmount = hideAmount,
            maskId = maskId
        )
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** 金额隐身开关（对应原版 hide_account_amount）。 */
        private const val KEY_HIDE_AMOUNT = "hide_account_amount"

        /** 「隐藏账户」分组（原版 account/vm/j 用 type=-1 表示）。 */
        }
}
