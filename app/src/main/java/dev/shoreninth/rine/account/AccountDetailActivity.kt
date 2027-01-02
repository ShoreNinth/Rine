package dev.shoreninth.rine.account

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.confirmWithOption
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.DayGroup
import dev.shoreninth.rine.databinding.DetailBatchEditLayoutBinding
import dev.shoreninth.rine.detail.DetailBatchBars
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailOpen
import dev.shoreninth.rine.detail.DetailRow
import dev.shoreninth.rine.detail.DetailRowConfig
import dev.shoreninth.rine.detail.BatchSelectAdapter
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.ExtraCreditFeeStore
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.showLedgerActions
import dev.shoreninth.rine.widget.keyboard.KeyboardDialog
import kotlinx.coroutines.launch

/**
 * 账户详情（原版 AccountDetailActivity + account_detail_activity.xml + header）：
 * 账户信息头（余额 / 本月收支 / 信用账单日还款日可用额度 / 卡号）+ 该账户的明细列表。
 */
class AccountDetailActivity : LedgerPage() {

    private lateinit var repository: AccountRepository
    private lateinit var batchBinding: DetailBatchEditLayoutBinding
    private var batchBars: DetailBatchBars? = null
    private var groups by mutableStateOf<List<DayGroup>>(emptyList())

    // 账户/金额都是可变实体与普通字段，用 tick 驱动重组；勾选集合另用 selTick。
    private var tick by mutableIntStateOf(0)
    private var selTick by mutableIntStateOf(0)

    private var accountId: Long = 0L
    private var account by mutableStateOf<AccountEntity?>(null)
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

    /** 明细行渲染参数（DetailRowCompose）。 */
    private var rowConfig = DetailRowConfig()

    /** 批量模式（原版 binding.layoutEdit 显隐）。 */
    private var batchMode by mutableStateOf(false)

    /** 余额编辑中的临时金额（原版 tvAmount 顶替 layoutAmount）。 */
    private var editingAmount by mutableStateOf<String?>(null)

    /** 信用卡提示条（原版 tvTips；菜单里除「编辑」外的操作都会关掉它）。 */
    private var tipVisible by mutableStateOf(false)

    /** 余额长按的「复制 / 粘贴」气泡（原版 PopupWindow）。 */
    private var pastePopup by mutableStateOf(false)

    private val selectedIds = mutableSetOf<Long>()

    /** 批量条所需的最小适配器（原版 AccountDetailAdapter 的 BatchSelectAdapter 部分）。 */
    private val batchAdapter = object : BatchSelectAdapter {
        override var selectionMode: Boolean = false
        override val selected: MutableSet<Long> get() = selectedIds
        override var onSelectionChanged: (() -> Unit)? = null
        override val accountNames: Map<Long, String> get() = rowConfig.accountNames
        override fun toggleSelect(detail: DetailEntity) {
            if (!selectedIds.add(detail.id)) selectedIds.remove(detail.id)
            selTick++
            onSelectionChanged?.invoke()
        }
        override fun selectAll(details: List<DetailEntity>) {
            selectedIds.clear()
            selectedIds.addAll(details.map { it.id })
            selTick++
            onSelectionChanged?.invoke()
        }
        override fun clearSelection() {
            selectedIds.clear()
            selTick++
            onSelectionChanged?.invoke()
        }
        override fun notifySelectionChanged() {
            onSelectionChanged?.invoke()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        repository = AccountRepository(AppDatabase.get(this))
        accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L)
        val callback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                batchBars?.exit()
            }
        }
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, callback)
        // 原版 fab 距屏幕底 40dp = fab_margin 16dp + 手势/三键导航栏高度；Compose 底栏自行处理 inset
        batchBinding = DetailBatchEditLayoutBinding.inflate(layoutInflater)
        batchBars = DetailBatchBars(
            this,
            batchBinding,
            batchAdapter,
            { groups.flatMap { it.items } },
            { Settings.get(this).currentBookId },
            { lifecycleScope.launch { load() } }
        ) { inBatch ->
            batchMode = inBatch
            callback.isEnabled = inBatch
        }.also { it.setup() }
        lifecycleScope.launch { load() }
    }

    override fun onResume() {
        super.onResume()
        if (account == null) return
        lifecycleScope.launch { load() }
    }

    private fun openCreate() {
        // 原版 account/o.java case1 → DetailCreateStarter.startToCreateNew(context, entity)
        // 走 extra "init2" 预选账户；DetailCreateActivity 读取后按该账户记账
        // （借贷账户会自动切到「借贷」tab，对齐原版 getInitPageItem type==7 → 3）。
        val entity = account
        if (entity != null) {
            startActivity(
                Intent(this, dev.shoreninth.rine.main.entry.DetailCreateActivity::class.java)
                    .putExtra(dev.shoreninth.rine.main.entry.DetailCreateActivity.EXTRA_INIT_ACCOUNT, entity.id)
            )
        } else {
            startActivity(Intent(this, dev.shoreninth.rine.main.entry.DetailCreateActivity::class.java))
        }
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

        // 原版 initView：信用卡才显示提示条（key=account_detail_credit_tip），其他类型恒隐藏。
        tipVisible = AccountTypes.isCredit(entity.type) && !WidgetConfig.isTipDismissed(this, TIP_KEY)

        groups = repository.detailsOf(accountId, all)
            .groupBy { DateUtils.dayStart(it.time) }
            .toSortedMap(compareByDescending { it })
            .map { (dayStart, list) -> DayGroup(dayStart, list) }

        val settings = Settings.get(this)
        val subs = AppDatabase.get(this).subCategoryDao().all()
        rowConfig = DetailRowConfig(
            showDate = false,
            accountNames = repository.accounts().associate { it.id to it.name },
            subCategoryIcons = subs.associate { it.id to it.icon },
            subCategoryTints = subs.associate { it.id to it.tint }
        )
        tick++
    }

    // ---------------- 头部 ----------------

    /**
     * 原版 AccountDetailActivity 头部（tvLimitBalance/tvRepayAmount/tvMonthIncome/tvMonthSpeeding、
     * 余额）不读隐身开关，恒按 utils.b.e 千分位显示；隐身只作用于首页/账户列表。
     */
    @Composable
    private fun HeaderCard(@Suppress("UNUSED_PARAMETER") renderTick: Int) {
        val entity = account ?: return
        val colors = MaterialTheme.colorScheme
        val credit = AccountTypes.isCredit(entity.type)
        val borrow = AccountTypes.isBorrow(entity.type)
        val eps = 0.01

        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            // 信用卡提示条（原版 CommonTextTipView tvTips）
            if (tipVisible) {
                dev.shoreninth.rine.ui.LedgerNotice(
                    getString(R.string.account_credit_tip),
                    Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp)).background(colors.surfaceContainerLowest)) {
                Image(
                    painterResource(R.drawable.rine_savings),
                    null,
                    Modifier.matchParentSize().alpha(0.34f),
                    contentScale = ContentScale.Crop
                )
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    // 标题：有分期时显示「总欠款（当前 + 分期）」并可点进分期列表（原版 :114-122）
                    var title: String = ""
                    var titleClick: (() -> Unit)? = null
                    when {
                        credit -> {
                            if (installment > 0.0) {
                                val debt = -balance
                                title = getString(
                                    R.string.account_detail_installment,
                                    currencyName,
                                    amount(debt - installment),
                                    amount(installment)
                                )
                                titleClick = {
                                    dev.shoreninth.rine.budget.CycleListActivity.start(this@AccountDetailActivity, entity.id)
                                }
                            } else {
                                title = getString(R.string.account_detail_balance_credit, currencyName)
                            }
                        }
                        borrow -> title = getString(
                            if (balance >= 0.0) R.string.account_need_income else R.string.account_need_speeding,
                            currencyName
                        )
                        else -> title = getString(R.string.account_detail_balance_normal, currencyName)
                    }
                    Text(
                        title,
                        Modifier.fillMaxWidth().clickable(enabled = titleClick != null) { titleClick?.invoke() },
                        color = colors.onSurface, fontSize = 13.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    // 余额大字（点击弹金额键盘；长按弹「复制/粘贴」气泡）
                    Box(Modifier.padding(top = 8.dp)) {
                        val shown = when {
                            credit -> -balance
                            borrow && balance < 0.0 -> -balance
                            else -> balance
                        }
                        if (editingAmount != null) {
                            Text(
                                editingAmount!!,
                                Modifier.padding(vertical = 2.dp),
                                color = colors.onSurface,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        } else {
                            Row(
                                Modifier.combinedClickable(
                                    onClick = { editBalance() },
                                    onLongClick = { pastePopup = true }
                                ),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                val text = AmountUtils.grouped(shown)
                                val dot = text.indexOf('.')
                                if (dot >= 0) {
                                    Text(text.substring(0, dot), Modifier.padding(bottom = 2.dp),
                                        color = colors.onSurface, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                                    Text(text.substring(dot), Modifier.padding(bottom = 2.dp),
                                        color = colors.onSurface, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                                } else {
                                    Text(text, color = colors.onSurface, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Icon(
                                    painterResource(R.drawable.ic_ui_edit), "调整余额",
                                    Modifier.padding(start = 6.dp, end = 16.dp, bottom = 6.dp).size(24.dp),
                                    tint = colors.primary
                                )
                            }
                        }
                        if (pastePopup) {
                            PastePopup(
                                onCopy = {
                                    pastePopup = false
                                    copyText(AmountUtils.plain(if (credit) -balance else balance))
                                },
                                onPaste = {
                                    pastePopup = false
                                    pasteAmount()
                                }
                            )
                        }
                    }
                    // 中段信息块：普通账户=本月收支；信用=账单日/还款日/可用额度
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLowest).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (credit) {
                            val cycle = AccountCredit.cycle(entity)
                            InfoLine(getString(R.string.account_create_credit_billing),
                                AccountCredit.formatMonthDayShort(cycle.billingDay))
                            InfoLine(getString(R.string.account_create_credit_repay),
                                AccountCredit.formatMonthDayShort(cycle.repayDay))
                            InfoLine(getString(R.string.account_create_credit_limit_balance),
                                amount(AccountCredit.available(entity, balance)))
                        } else {
                            InfoLine(getString(R.string.account_detail_in), amount(monthIncome))
                            InfoLine(getString(R.string.account_detail_out), amount(monthExpense))
                        }
                    }
                    // 卡号：现金账户/无卡号隐藏；每 4 位空格，点击复制（原版 account/o.java case2）
                    val cardNum = entity.cardNum
                    if (entity.type != AccountEntity.TYPE_CASH && !cardNum.isNullOrEmpty()) {
                        Row(
                            Modifier.padding(top = 8.dp).clip(RoundedCornerShape(10.dp))
                                .clickable { copyCardNum(cardNum) }.padding(vertical = 4.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(getString(R.string.account_create_card), color = colors.onSurface, fontSize = 13.sp)
                            Text(
                                AccountCredit.formatCardNum(cardNum),
                                Modifier.padding(start = 8.dp),
                                color = colors.onSurface, fontSize = 15.sp
                            )
                            Icon(painterResource(R.drawable.ic_copy), null,
                                Modifier.padding(start = 6.dp).size(16.dp), tint = colors.onSurface)
                        }
                    }
                }
                // 年费达标徽标（原版 tv_credit_fee_completed，右上角）
                if (credit && creditFeeInfo?.completed == true) {
                    Text(
                        getString(R.string.account_create_credit_fee),
                        Modifier.align(Alignment.TopEnd).padding(16.dp)
                            .background(colors.onSecondaryContainer, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        color = colors.secondaryContainer, fontSize = 11.sp
                    )
                }
            }
            // 还款卡（信用：本期待还；借贷：应收/应付）
            val repayCard = when {
                credit && sumRepay > 0.0 -> RepayCard(
                    getString(R.string.account_credit_repay_title), amount(sumRepay),
                    getString(R.string.cycle_installment), getString(R.string.account_credit_repay),
                    onRepay = {
                        // 原版 account/o.java case4：还款 → CreditRepayModel（预填本期应还，进转账 Tab 的「信用还款」）
                        dev.shoreninth.rine.main.entry.DetailCreateActivity.startForRepay(this@AccountDetailActivity, entity.id, entity.type, sumRepay)
                    },
                    onSecond = {
                        // 原版 account/o.java case5：分期 → InstallmentCreateActivity.create(-1, id, true)
                        startActivity(dev.shoreninth.rine.detail.extra.InstallmentCreateActivity.create(this@AccountDetailActivity, -1L, entity.id, true))
                    }
                )
                borrow && kotlin.math.abs(balance) >= eps -> if (balance > 0.0) RepayCard(
                    getString(R.string.account_credit_repay_title2), amount(balance),
                    getString(R.string.account_credit_ins2), getString(R.string.account_credit_repay1),
                    onRepay = {
                        // 原版 account/o.java case4：借贷账户 → CreditRepayModel(a=7, c=id, b=getSumBalance())
                        dev.shoreninth.rine.main.entry.DetailCreateActivity.startForRepay(this@AccountDetailActivity, entity.id, 7, balance)
                    },
                    onSecond = {
                        // 原版 account/o.java case5：借贷账户的「豁免 / 坏账」→ CreditRepayModel(a=90/91)
                        dev.shoreninth.rine.main.entry.DetailCreateActivity.startForBorrowWaive(this@AccountDetailActivity, entity.id, balance)
                    }
                ) else RepayCard(
                    getString(R.string.account_credit_repay_title), amount(-balance),
                    getString(R.string.account_credit_ins1), getString(R.string.account_credit_repay),
                    onRepay = {
                        dev.shoreninth.rine.main.entry.DetailCreateActivity.startForRepay(this@AccountDetailActivity, entity.id, 7, balance)
                    },
                    onSecond = {
                        dev.shoreninth.rine.main.entry.DetailCreateActivity.startForBorrowWaive(this@AccountDetailActivity, entity.id, balance)
                    }
                )
                else -> null
            }
            repayCard?.let {
                Column(Modifier.padding(top = 8.dp)) { it }
            }
            // 到期提醒（原版 :96-103）：entity.n(context,false,false) 为 null 时隐藏
            val expire = AccountSubTitle.expire(
                this@AccountDetailActivity,
                entity,
                colors.error.toArgb(),
                colors.onSurfaceVariant.toArgb()
            )
            if (expire != null) {
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerLowest)
                        .clickable { dev.shoreninth.rine.extra.AccountExpireNotifyActivity.start(this@AccountDetailActivity, entity.id) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(painterResource(R.drawable.ic_circle_small), null, Modifier.size(10.dp),
                        tint = colors.onSurfaceVariant)
                    // expire 可能带强调色 Span（AccountSubTitle.emphasized），用 TextView 保留样式
                    AndroidView(
                        factory = { ctx -> android.widget.TextView(ctx).apply { textSize = 15f } },
                        update = { it.text = expire },
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
            // 年费未达标卡（原版 updateCreditFee 三态）
            val feeInfo = creditFeeInfo
            if (credit && feeInfo != null && !feeInfo.completed && !feeInfo.hint.isNullOrEmpty()) {
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerLowest)
                        .clickable { dev.shoreninth.rine.extra.CreditManageFeeActivity.start(this@AccountDetailActivity, entity.id) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(painterResource(R.drawable.ic_circle_small), null, Modifier.size(10.dp),
                        tint = colors.onSurfaceVariant)
                    Text(feeInfo.hint.orEmpty(), Modifier.padding(start = 8.dp),
                        color = colors.onSurface, fontSize = 15.sp)
                }
            }
        }
    }

    /** 头部小信息行（原版 FlexboxLayout layout_normal / layout_credit 的一行）。 */
    @Composable
    private fun InfoLine(label: String, value: String) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
            Text(value, Modifier.padding(start = 8.dp),
                color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }

    /** 还款卡（原版 layout_repay：标题 + 金额 + 两个按钮）。 */
    @Composable
    private fun RepayCard(
        title: String,
        value: String,
        secondLabel: String,
        repayLabel: String,
        onRepay: () -> Unit,
        onSecond: () -> Unit
    ) {
        val colors = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerLowest)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.ic_circle_small), null, Modifier.size(10.dp),
                tint = colors.onSurfaceVariant)
            Text(title, Modifier.padding(start = 8.dp), color = colors.onSurface, fontSize = 15.sp)
            Text(
                value,
                Modifier.weight(1f).padding(horizontal = 8.dp),
                color = colors.onSurface, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            OutlinedButton(
                onClick = onSecond,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.padding(end = 8.dp).height(34.dp)
            ) {
                Text(secondLabel, fontSize = 13.sp)
            }
            Button(
                onClick = onRepay,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text(repayLabel, fontSize = 13.sp)
            }
        }
    }

    /** 余额长按气泡（原版 detail_amount_paste_view：复制 / 粘贴金额）。 */
    @Composable
    private fun PastePopup(onCopy: () -> Unit, onPaste: () -> Unit) {
        val colors = MaterialTheme.colorScheme
        Popup(
            onDismissRequest = { pastePopup = false },
            alignment = Alignment.TopEnd
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainer)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(getString(R.string.action_copy), Modifier
                    .clip(RoundedCornerShape(10.dp)).clickable(onClick = onCopy)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                    color = colors.onSurface, fontSize = 14.sp)
                Text(getString(R.string.action_paste), Modifier
                    .clip(RoundedCornerShape(10.dp)).clickable(onClick = onPaste)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                    color = colors.onSurface, fontSize = 14.sp)
            }
        }
    }

    /** 日分组头（原版 main_home_day_header：日期 + 收/支）。 */
    @Composable
    private fun DayHeader(group: DayGroup) {
        val context = this
        val settings = Settings.get(this)
        val compact = settings.amountCompact
        val hide = settings.hideAmount
        val dayText = (DateUtils.dayHeader(group.dayStart).replace("星期", "周"))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(dayText, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (group.income > 0) {
                Text("收", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text(
                    amount(group.income, compact, hide),
                    Modifier.padding(start = 4.dp),
                    color = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, 0, false)),
                    fontSize = 13.sp, maxLines = 1
                )
            }
            if (group.expense > 0) {
                Text("支", Modifier.padding(start = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text(
                    amount(group.expense, compact, hide),
                    Modifier.padding(start = 4.dp),
                    color = Color(DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, 0, false)),
                    fontSize = 13.sp, maxLines = 1
                )
            }
        }
    }

    private fun amount(value: Double, compact: Boolean = false, hide: Boolean = false): String =
        if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(value, compact)

    // 原版 AccountDetailActivity.java:113/125/137/142 的头部金额（余额、可用额度、本月收入/支出）
    // 全部用 utils.b.e 千分位，不受「金额缩写」开关影响；缩写只作用于明细列表。
    private fun amount(value: Double): String = AmountUtils.grouped(value)

    // ---------------- 渲染 ----------------

    @Composable
    override fun Content() {
        val currentGroups = groups
        val currentRowConfig = rowConfig
        val inBatch = batchMode
        val currentTick = tick
        val currentSelTick = selTick
        val entity = account
        val title = entity?.name.orEmpty()
        val remark = entity?.remark.orEmpty()
        val barTitle = if (remark.isEmpty()) title else "$title · $remark"
        val colors = MaterialTheme.colorScheme
        Page(
            barTitle,
            bottomBar = {
                if (inBatch) {
                    AndroidView(factory = { batchBinding.root })
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(end = 20.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        FloatingActionButton(
                            onClick = { openCreate() },
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ) {
                            Icon(painterResource(R.drawable.ic_ui_add), "记一笔")
                        }
                    }
                }
            },
            actions = {
                val current = account
                IconButton(onClick = { current?.let { AccountEditActivity.startToEdit(this@AccountDetailActivity, it) } }) {
                    Icon(painterResource(R.drawable.ic_ui_edit), getString(R.string.action_edit),
                        Modifier.size(22.dp), tint = colors.onSurface)
                }
                IconButton(onClick = { showMoreMenu(current) }) {
                    Icon(painterResource(R.drawable.ic_ui_more), "更多操作",
                        Modifier.size(22.dp), tint = colors.onSurface)
                }
            }
        ) {
            item(key = "header") { HeaderCard(currentTick) }
            item { Spacer(Modifier.height(8.dp)) }
            if (currentGroups.isEmpty()) {
                item {
                    Text(
                        getString(R.string.empty_data),
                        Modifier.fillMaxWidth().padding(vertical = 64.dp),
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                currentGroups.forEach { group ->
                    item(key = "day_${group.dayStart}") { DayHeader(group) }
                    items(group.items, key = { "detail_${it.id}" }) { detail ->
                        val selectedNow = currentSelTick >= 0 && selectedIds.contains(detail.id)
                        DetailRow(
                            detail = detail,
                            config = currentRowConfig,
                            selectable = inBatch,
                            checked = selectedNow,
                            onClick = {
                                if (batchMode) batchAdapter.toggleSelect(detail)
                                else DetailOpen.open(this@AccountDetailActivity, detail)
                            },
                            onLongClick = {
                                if (batchMode) batchAdapter.toggleSelect(detail)
                                else showItemActions(detail)
                            }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    /** 右上角「更多」菜单（原版 activity_menu_account_detail 的溢出项）。 */
    private fun showMoreMenu(entity: AccountEntity?) {
        val credit = entity != null && AccountTypes.isCredit(entity.type)
        val actions = buildList {
            // 原版 :335-338：除「编辑」外任何菜单项都先关闭信用卡提示条
            fun closeTip() {
                if (tipVisible) {
                    WidgetConfig.setTipDismissed(this@AccountDetailActivity, TIP_KEY)
                    tipVisible = false
                }
            }
            add(LedgerAction(getString(R.string.account_edit), R.drawable.ic_ui_search) {
                closeTip()
                SearchActivity.startForBatch(this@AccountDetailActivity,
                    DetailFilter(accountIds = longArrayOf(accountId)), 0L)
            })
            add(LedgerAction(getString(R.string.account_reconciliation), R.drawable.ic_ui_check) {
                closeTip()
                dev.shoreninth.rine.extra.AccountDetailCheckActivity.start(this@AccountDetailActivity, accountId)
            })
            if (entity != null && entity.type != AccountEntity.TYPE_BORROW) {
                add(LedgerAction(getString(R.string.account_balance_tip), R.drawable.ic_ui_bell) {
                    closeTip()
                    dev.shoreninth.rine.extra.AccountBalanceNotifyActivity.start(this@AccountDetailActivity, accountId)
                })
            }
            add(LedgerAction(getString(R.string.account_create_expire_title), R.drawable.ic_ui_bell) {
                closeTip()
                dev.shoreninth.rine.extra.AccountExpireNotifyActivity.start(this@AccountDetailActivity, accountId)
            })
            if (credit) {
                add(LedgerAction(getString(R.string.credit_fee_label), R.drawable.ic_ui_coin) {
                    closeTip()
                    dev.shoreninth.rine.extra.CreditManageFeeActivity.start(this@AccountDetailActivity, accountId)
                })
                add(LedgerAction(getString(R.string.cycle_add_installment_manage), R.drawable.ic_ui_cycle) {
                    closeTip()
                    dev.shoreninth.rine.budget.CycleListActivity.start(this@AccountDetailActivity, accountId)
                })
                add(LedgerAction(getString(R.string.account_credit_repay_mark), R.drawable.ic_ui_pass) {
                    closeTip()
                    markRepay()
                })
            }
            if (entity != null && entity.hideType == AccountEntity.HIDE_TYPE_NORMAL) {
                add(LedgerAction(
                    getString(if (entity.isHide) R.string.account_hidden_cancel else R.string.account_hidden),
                    if (entity.isHide) R.drawable.ic_ui_eye else R.drawable.ic_ui_eye_off
                ) {
                    closeTip()
                    toggleHide()
                })
            }
            add(LedgerAction(getString(R.string.action_delete), R.drawable.ic_ui_trash, destructive = true) {
                closeTip()
                confirmDelete()
            })
        }
        showLedgerActions(getString(R.string.tip), actions)
    }

    // ---------------- 弹窗 / 复制粘贴 ----------------

    /** 原版 account/vm/b.i：复制卡号并 toast。 */
    private fun copyCardNum(cardNum: String?) {
        if (cardNum.isNullOrEmpty()) return
        copyTextWithLabel(getString(R.string.account_create_card), cardNum)
    }

    private fun copyText(text: String) {
        copyTextWithLabel("", text)
    }

    private fun copyTextWithLabel(label: String, text: String) {
        val manager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        if (manager == null) {
            toast(getString(R.string.base_copy_text_failure))
            return
        }
        runCatching {
            manager.setPrimaryClip(ClipData.newPlainText(label, text))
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

    // ---------------- 菜单动作 ----------------

    /** 原版 account/o.java case3：点余额弹金额键盘，差额按勾选写「收支」或「余额变更」明细。 */
    private fun editBalance() {
        val entity = account ?: return
        val credit = AccountTypes.isCredit(entity.type)
        val dialog = KeyboardDialog(this)
        // 原版 account/o.java case3：输入框初始为空，不预填当前余额。
        dialog.setInitValue("")
        dialog.setSupportNegative(true)
        // 原版：编辑期间隐藏余额行、显示 tvAmount，取消/确认后恢复 → Compose 用 editingAmount 状态顶替
        dialog.setOnDismissListener { editingAmount = null }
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
            editingAmount = value
        }
        dialog.setKbOnConfirmListener { _, _ ->
            editingAmount = null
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
            tick++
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
