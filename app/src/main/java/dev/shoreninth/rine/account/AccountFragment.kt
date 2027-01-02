package dev.shoreninth.rine.account

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.lifecycleScope
import kotlin.math.roundToInt
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.core.util.AmountUtils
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
import dev.shoreninth.rine.ui.AccountHeader
import dev.shoreninth.rine.ui.BalanceCard
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.LedgerGroup
import dev.shoreninth.rine.ui.ledgerContent
import java.util.Calendar
import kotlinx.coroutines.launch

/**
 * 账户首页（原版 account.AccountFragment + account_fragment.xml）。
 *
 * 结构：净资产卡（总资产 / 总负债 / 净资产，支持金额隐身）+ 按账户类型分组 + 账户行。
 * 数据：余额由明细汇总而来（[AccountRepository.balanceOf]），不是账户表里的存量值。
 *
 * MD3E 化：布局收敛为单个 ComposeView，列表 / 拖动排序 / 待报销卡全部走 Compose
 * （拖动复用 CycleListActivity 的 detectDragGesturesAfterLongPress 方案，仍限同组内排序）。
 */
class AccountFragment : XxFragment<AccountFragmentBinding>() {

    private lateinit var repository: AccountRepository

    // groups 的行是可变对象，展开/拖拽等就地变更用 tick 配合 state 驱动重组。
    private var tick by mutableIntStateOf(0)

    private var groups by mutableStateOf<List<AccountGroup>>(emptyList())
    private var summary by mutableStateOf(AccountSummary())
    private var hideAmount by mutableStateOf(false)
    private var bookIcon by mutableStateOf<String?>(null)
    private var bookTextDark by mutableStateOf(false)
    private var currencyTable by mutableStateOf<ExtraCurrencyTable?>(null)
    private val expandState = mutableMapOf<Int, Boolean>()
    private var storedExpand: Map<Int, Boolean> = emptyMap()

    /** 支付推荐掩码账户（原版 AccountFragmentViewModel.mMaskId）。 */
    private var maskId by mutableStateOf(0L)

    /** 账户排序方式（原版 AccountManageViewModel.accountSort：0=手动）。 */
    private var sortMode = 0
    private var creditSortAuto = false
    private var creditSortAutoAmount = false

    /** 长按拖动中的账户 id 与分组（原版 ItemTouchHelper.startDrag）。 */
    private var draggingKey by mutableStateOf(0L)
    private var draggingGroup by mutableStateOf(0)
    private var dragOffset by mutableFloatStateOf(0f)

    private val database: AppDatabase get() = AppDatabase.get(requireContext())

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): AccountFragmentBinding =
        AccountFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        repository = AccountRepository(database)
        hideAmount = Settings.get(requireContext()).flag(KEY_HIDE_AMOUNT)
        binding.toolbar.ledgerContent { AccountPage() }
    }

    override fun onResume() {
        super.onResume()
        onShow()
    }

    override fun onShow() {
        if (view == null || !::repository.isInitialized) return
        viewLifecycleOwner.lifecycleScope.launch { reload() }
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

    // ---------------- 展开 / 隐身 ----------------

    private fun toggleGroup(group: AccountGroup) {
        group.expanded = !group.expanded
        expandState[group.type] = group.expanded
        persistExpand()
        tick++
    }

    private fun toggleAllGroups() {
        val expandAll = groups.any { !it.expanded }
        groups.forEach {
            it.expanded = expandAll
            expandState[it.type] = expandAll
        }
        persistExpand()
        tick++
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
        tick++
    }

    // ---------------- 拖动排序（原版 f0.java + base.adapter.a：长按账户行，同组内互换） ----------------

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

    private fun moveDraggedBy(shift: Int): Int {
        val id = draggingKey
        if (id <= 0L) return 0
        val group = groups.firstOrNull { it.type == draggingGroup } ?: return 0
        val rows = group.rows
        val from = rows.indexOfFirst { it.account.id == id }
        if (from < 0) return 0
        val to = (from + shift).coerceIn(0, rows.size - 1)
        if (to == from) return 0
        val moved = rows.removeAt(from)
        rows.add(to, moved)
        tick++
        return to - from
    }

    /** 拖动结束后按界面顺序写回 order（原版 g0.d → AccountEntity 批量保存）。 */
    private fun persistAccountOrder() {
        val snapshot = groups.map { group -> group.rows.toList() }
        viewLifecycleOwner.lifecycleScope.launch {
            snapshot.forEach { rows ->
                rows.forEachIndexed { index, row ->
                    val order = (index + 1).toLong()
                    if (row.account.order != order) {
                        row.account.order = order
                        repository.update(row.account)
                    }
                }
            }
        }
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
        tick++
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

    // ---------------- 渲染 ----------------

    @Composable
    private fun AccountPage() {
        val currentTick = tick
        val currentGroups = groups
        val colors = MaterialTheme.colorScheme
        Column(Modifier.fillMaxSize().background(colors.background)) {
            val canSelectBook = !Settings.get(requireContext()).hideBookBar
            AccountHeader(
                onMenu = { (activity as? MainActivity)?.openDrawer() },
                onBook = if (canSelectBook) ({ startActivity(BookManageActivity.create(requireContext())) }) else null,
                onAction = ::onAccountAction
            )
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 120.dp)
            ) {
                @Suppress("UNUSED_VARIABLE") val renderTick = currentTick
                item(key = "summary") { SummaryCards() }
                currentGroups.forEach { group ->
                    if (group.rows.isEmpty()) return@forEach
                    val expanded = group.expanded
                    val groupSum = group.sum
                    item(key = "group_${group.type}") {
                        LedgerGroup(group.name, group.count, expanded, amountText(groupSum)) {
                            toggleGroup(group)
                        }
                    }
                    if (expanded) {
                        items(group.rows.toList(), key = { "account_${it.account.id}" }) { row ->
                            DraggableAccountRow(row, group)
                        }
                    }
                }
                item { Spacer(Modifier.height(4.dp)) }
            }
        }
    }

    /** 净资产卡 + 待报销卡（原版 account_fragment_header 的 card_top / card_bx）。 */
    @Composable
    private fun SummaryCards() {
        val context = requireContext()
        val settings = Settings.get(context)
        val colors = MaterialTheme.colorScheme
        val current = summary
        val hidden = hideAmount
        val values = listOf(
            R.string.account_balance to current.net,
            R.string.account_sum to current.total,
            R.string.account_borrow to current.debt
        ).map { (label, value) ->
            context.getString(label) to if (hidden) "••••" else amountText(value)
        }
        BalanceCard(
            values, hidden,
            onToggle = ::toggleHideAmount,
            onOpen = {
                if (settings.clickCoverToBook && !settings.hideBookBar) {
                    startActivity(BookManageActivity.create(context))
                } else toggleHideAmount()
            },
            cover = bookIcon, darkText = bookTextDark, artwork = R.drawable.rine_savings
        )
        // 待报销卡：开关打开且确有待报销笔数才显示；金额颜色随「待报销计入净资产」变化
        val showBx = settings.bxShow && current.bxCount > 0
        if (showBx) {
            LedgerCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            startActivity(Intent(context, dev.shoreninth.rine.bx.BxActivity::class.java))
                        }
                        .padding(horizontal = 15.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        context.getString(R.string.bx_wait),
                        Modifier.weight(1f, fill = false),
                        color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "(${current.bxCount})",
                        Modifier.padding(start = 4.dp),
                        color = colors.onSurfaceVariant, fontSize = 13.sp
                    )
                    Spacer(Modifier.weight(1f))
                    // 原版 AccountFragment.java:241-243：隐身时待报销卡金额留空（净资产卡仍是 ****）
                    Text(
                        if (hideAmount) "" else AmountUtils.grouped(current.bxAmount),
                        color = if (settings.bxInclude) colors.onSurface else colors.outline,
                        fontSize = 15.sp, fontWeight = FontWeight.Medium
                    )
                    Icon(
                        painterResource(R.drawable.ic_group_arrow_right), null,
                        Modifier.padding(start = 6.dp).height(16.dp),
                        tint = colors.onSurfaceVariant
                    )
                }
            }
        }
    }

    /** 账户行（可长按拖动排序，同组内互换；原版 ItemTouchHelper + 长按启动）。 */
    @Composable
    private fun DraggableAccountRow(row: AccountRow, group: AccountGroup) {
        val code = currencyTable?.codeSuffix(row.account.currency).orEmpty()
        val dragging = draggingKey == row.account.id
        val stepPx = with(LocalDensity.current) { 78.dp.toPx() }
        Box(
            Modifier
                .fillMaxWidth()
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                .alpha(if (dragging) 0.85f else 1f)
                .pointerInput(row.account.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            val currentGroup = groups.firstOrNull { g ->
                                g.rows.any { it.account.id == row.account.id }
                            } ?: group
                            startRowDrag(row, currentGroup)
                        },
                        onDrag = { change, dragAmount ->
                            if (draggingKey != row.account.id) return@detectDragGesturesAfterLongPress
                            change.consume()
                            dragOffset += dragAmount.y
                            val shift = (dragOffset / stepPx).roundToInt()
                            if (shift != 0) {
                                val delta = moveDraggedBy(shift)
                                if (delta != 0) dragOffset -= delta * stepPx
                            }
                        },
                        onDragEnd = {
                            val shouldPersist = draggingKey == row.account.id
                            draggingKey = 0L
                            draggingGroup = 0
                            dragOffset = 0f
                            if (shouldPersist) persistAccountOrder()
                        },
                        onDragCancel = {
                            draggingKey = 0L
                            draggingGroup = 0
                            dragOffset = 0f
                        }
                    )
                }
        ) {
            AccountCard(
                row,
                amountText(row.balance, code),
                code,
                hideAmount,
                masked = row.account.id == maskId,
                onClick = { AccountDetailActivity.start(requireContext(), row.account) },
                onLongClick = null
            )
        }
    }

    /** 长按进入拖动：不允许排序时只弹提示（原版 startRowDrag 的消费语义）。 */
    private fun startRowDrag(row: AccountRow, group: AccountGroup) {
        if (!canDragSort(group)) return
        draggingKey = row.account.id
        draggingGroup = group.type
        dragOffset = 0f
    }

    /** 账户行金额：隐身时留空（原版 utils.b 的 hideAmount 分支），否则千分位；可带币种后缀。 */
    private fun amountText(value: Double, currencyCode: String = ""): String {
        if (hideAmount) return ""
        val code = currencyCode.trim().takeIf { it.isNotEmpty() }
        return AmountUtils.withCurrency(AmountUtils.grouped(value), code)
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** 金额隐身开关（对应原版 hide_account_amount）。 */
        private const val KEY_HIDE_AMOUNT = "hide_account_amount"
    }
}
