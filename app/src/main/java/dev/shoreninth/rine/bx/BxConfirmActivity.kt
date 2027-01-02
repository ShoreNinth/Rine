package dev.shoreninth.rine.bx

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.widget.keyboard.KeyboardWidget
import dev.shoreninth.rine.widget.keyboard.OnKbConfirmListener
import dev.shoreninth.rine.widget.keyboard.OnKbTextChangeListener
import kotlinx.coroutines.launch

/**
 * 确认报销（原版 com.cxincx.xxjz.setting.bx.BxConfirmActivity）。
 *
 * - 报销金额（底部数字键盘输入）、共 N 笔明细的待报销总额、转入账户、报销日期/时间
 * - 「结束报销」复选框：单笔且金额已达待报销总额时强制勾选；多笔始终勾选
 * - 底部键盘「保存」＝完成报销（原 KeyboardWidget 经 AndroidView 保留，含计算器能力）
 *
 * 保存逻辑见 [BxRepository.saveBx]：结束报销时明细 bx 置 2 并写一条「报销款」收入明细；
 * 差额部分按原版规则记为收入/支出明细。
 */
class BxConfirmActivity : LedgerPage() {

    private lateinit var repository: BxRepository

    private var detailIds: List<Long> = emptyList()
    private var details: List<DetailEntity> = emptyList()
    private var accounts: List<AccountEntity> = emptyList()
    private var accountId: Long = 0L
    private var time: Long = System.currentTimeMillis()
    private var amount: Double = 0.0
    private var remain: Double = 0.0

    /** 原版 BxParams：改记到报销时携带（日期/账户/初始金额，币种固定本位币 0）。 */
    private var relink: BxRelinkParams? = null

    /** 账本本位币 id（原版 currency.c.i 的判定基准）。 */
    private var bookCurrency: Int = 0

    /** 报销款币种：勾选明细币种一致时为其 id，多币种为 -1（原版 BxConfirmViewModel.mCurrency）。 */
    private var reportCurrency: Int = 0
    private lateinit var currencyTable: ExtraCurrencyTable

    private var keyboard: KeyboardWidget? = null

    // ---- UI state（原版直接操作 View，这里全部 state 驱动） ----
    private var amountText by mutableStateOf("")
    private var infoText by mutableStateOf("")
    private var amountTitle by mutableStateOf("")
    private var currencyTip by mutableStateOf<String?>(null)
    private var accountName by mutableStateOf("")
    private var dateText by mutableStateOf("")
    private var timeText by mutableStateOf("")
    private var finishChecked by mutableStateOf(true)
    private var finishEnabled by mutableStateOf(false)
    private var finishTip by mutableStateOf(R.string.bx_ckb_finish_tip_def)
    private var saving by mutableStateOf(false)
    private var loaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        repository = BxRepository(this)
        detailIds = intent.getLongArrayExtra(EXTRA_IDS)?.toList().orEmpty()
        relink = BxRelinkParams.from(intent)
        amount = intent.getDoubleExtra(EXTRA_AMOUNT, 0.0)
        accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L)
        time = intent.getLongExtra(EXTRA_TIME, System.currentTimeMillis())
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            // 原版 BxConfirmViewModel.java:338-343 的候选池与 BxRepository.bxList 一致：只收支出、未预收预支。
            details = repository.details(detailIds).filter {
                it.detailType == DetailEntity.TYPE_SPEEDING &&
                    it.bx != DetailEntity.BX_FINISH &&
                    !it.isPre
            }
            accounts = repository.accounts()
            if (accountId <= 0L) {
                // 原版 BxConfirmViewModel：默认账户优先取最近一笔报销款收入用的账户
                accountId = repository.lastBxIncomeAccountId()
                    ?: details.firstOrNull()?.accountId
                    ?: accounts.firstOrNull()?.id ?: 0L
            }
            loadCurrencyContext()
            remain = calcRemain()
            // 原版 getInitAmount()：改记带 BxParams 时用其金额，否则用当前待报销合计。
            amount = relink?.amount ?: remain
            renderAccount()
            renderDate()
            amountText = BxFormat.plain(amount)
            keyboard?.setInitValue(BxFormat.plain(amount))
            updateFinishCkb(amount)
            updateCurrency()
            // 原版 BxConfirmActivity.java:112：utils.b.b(amount, getCurrency())，非本位币时追加币种代码。
            infoText = getString(
                R.string.bx_sum_info,
                details.size,
                amountWithCode(remain, amountCurrency())
            )
            loaded = true
        }
    }

    /**
     * 原版 BxConfirmViewModel.getAmount()：
     * 勾选明细同币种时按该币种合计（币种金额 - 币种退款 - 已报币种金额），
     * 多币种时回落账本本位币合计（amount - refundAmount - bxAmount）。
     */
    private fun calcRemain(): Double {
        if (details.isEmpty()) return 0.0
        return if (reportCurrency == -1) {
            BxFormat.round(details.sumOf { BxFormat.bxRemain(it) })
        } else {
            BxFormat.round(details.sumOf { detail ->
                val amount = if (detail.currency == bookCurrency) detail.amount else detail.currencyAmount
                val refund = if (detail.currency == bookCurrency) detail.refundAmount else detail.refundCurrencyAmount
                amount - refund - detail.bxCurrencyAmount
            })
        }
    }

    /** 原版 com.cxincx.xxjz.utils.b.b(double,int)：本位币返回纯数字，否则追加 " CODE"。 */
    private fun amountWithCode(value: Double, currencyId: Int): String {
        val text = BxFormat.plain(value)
        if (!::currencyTable.isInitialized || currencyId < 0) return text
        return text + currencyTable.codeSuffix(currencyId)
    }

    // ---------------- 键盘回调 ----------------

    private fun onTextChange(value: String) {
        amount = BxFormat.parseAmount(value)
        amountText = value
        updateFinishCkb(amount)
    }

    /** 与原版 BxConfirmActivity.updateFinishCkb 一致。 */
    private fun updateFinishCkb(amount: Double) {
        when {
            details.size != 1 -> {
                finishChecked = true
                finishEnabled = false
                finishTip = R.string.bx_ckb_finish_tip2
            }
            amount >= remain -> {
                finishChecked = true
                finishEnabled = false
                finishTip = R.string.bx_ckb_finish_tip
            }
            else -> {
                finishChecked = false
                finishEnabled = true
                finishTip = R.string.bx_ckb_finish_tip_def
            }
        }
    }

    // ---------------- 币种（原版 BxConfirmActivity.updateCurrency） ----------------

    /**
     * 读取币种表与报销款币种（原版 BxConfirmViewModel.getCurrency 的口径）：
     * 勾选明细币种全部一致时取该币种，否则记 -1 表示多币种（回落账本本位币）。
     */
    private suspend fun loadCurrencyContext() {
        val bookId = details.firstOrNull()?.bookId ?: repository.resolveBookId()
        val book = AppDatabase.get(this).accountBookDao().find(bookId)
        bookCurrency = book?.currency ?: 0
        currencyTable = ExtraCurrencyTable.of(AppDatabase.get(this), bookCurrency)
        val currencies = details.map { it.currency }.distinct()
        reportCurrency = if (currencies.size == 1) currencies.first() else -1
    }

    /** 原版 getCurrency()：带 BxParams（改记）时固定返回 0；多币种（-1）时回落账本本位币。 */
    private fun amountCurrency(): Int =
        if (relink != null) 0 else if (reportCurrency == -1) bookCurrency else reportCurrency

    /** 原版 getAccountCurrency()：未选账户时与报销款币种相同。 */
    private fun accountCurrency(): Int {
        val account = accounts.firstOrNull { it.id == accountId }
        return account?.currency ?: amountCurrency()
    }

    /**
     * 原版 BxConfirmActivity.updateCurrency：
     * 标题只有「报销款币种即账本本位币且与转入账户币种一致」时才是不带代码的「报销金额」，
     * 否则显示「报销金额（USD）」；两币种不一致时额外提示用户保存后调整报销款明细。
     */
    private fun updateCurrency() {
        if (!::currencyTable.isInitialized) return
        val currency = amountCurrency()
        val accountCur = accountCurrency()
        val currencyCode = currencyTable.entity(currency).code
        val accountCode = currencyTable.entity(accountCur).code
        amountTitle = if (currencyTable.isBase(currency) && currency == accountCur) {
            getString(R.string.bx_amount_title)
        } else {
            getString(R.string.bx_amount_title2, currencyCode)
        }
        currencyTip = if (currency == accountCur) {
            null
        } else {
            getString(R.string.bx_currency_tip, currencyCode, accountCode)
        }
    }

    private fun renderAccount() {
        val account = accounts.firstOrNull { it.id == accountId }
        accountName = account?.name ?: getString(R.string.bx_account_none)
    }

    private fun renderDate() {
        dateText = BxFormat.dateText(time)
        timeText = BxFormat.timeText(time)
    }

    private fun pickAccount() {
        BxUi.showAccountPicker(this, accounts, accountId, R.string.bx_account_title) { account ->
            accountId = account.id
            renderAccount()
            updateCurrency()
        }
    }

    private fun pickDate() {
        BxUi.pickDate(this, time) { value ->
            time = value
            renderDate()
        }
    }

    private fun pickTime() {
        BxUi.pickTime(this, time) { value ->
            time = value
            renderDate()
        }
    }

    // ---------------- 渲染 ----------------

    @Composable
    override fun Content() {
        Box(Modifier.fillMaxSize()) {
            Page(
                getString(R.string.bx),
                bottomBar = {
                    // 底部数字键盘（原 KeyboardWidget 保留，含计算器能力；「保存」＝完成报销）
                    AndroidView(
                        factory = { ctx ->
                            KeyboardWidget(ctx).apply {
                                setType(2)
                                setKbOnTextChangeListener(object : OnKbTextChangeListener {
                                    override fun onTextChange(value: String) =
                                        this@BxConfirmActivity.onTextChange(value)
                                })
                                setKbOnConfirmListener(object : OnKbConfirmListener {
                                    override fun onConfirm(recreate: Boolean, fromCalculator: Boolean) =
                                        this@BxConfirmActivity.save()
                                })
                                if (loaded) setInitValue(BxFormat.plain(amount))
                                keyboard = this
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            ) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(amountTitle.ifEmpty { stringResource(R.string.bx_amount_title) },
                            color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            amountText,
                            Modifier.clickable {
                                // 原版 BxConfirmActivity.java:120 → detail/u0.java（case 3）：点报销金额只提示用键盘输入。
                                BxUi.toast(this@BxConfirmActivity, R.string.detail_refund_amount_tip)
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                item {
                    Surface(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Text(
                            infoText,
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
                item {
                    LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                        ArrowPreference(
                            title = stringResource(R.string.bx_account_title),
                            endActions = { ValueText(accountName) },
                            onClick = { pickAccount() }
                        )
                    }
                }
                item {
                    currencyTip?.let { tip ->
                        Text(
                            tip,
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp
                        )
                    }
                }
                item {
                    LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                        ArrowPreference(
                            title = stringResource(R.string.bx_date),
                            endActions = { ValueText(dateText) },
                            onClick = { pickDate() }
                        )
                        ArrowPreference(
                            title = stringResource(R.string.bx_time),
                            endActions = { ValueText(timeText) },
                            onClick = { pickTime() }
                        )
                    }
                }
                item {
                    LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Checkbox(checked = finishChecked, onCheckedChange = { finishChecked = it },
                                enabled = finishEnabled)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.bx_ckb_finish),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            )
                        }
                        Text(
                            stringResource(finishTip),
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            // 保存中的全屏遮罩（原版 showLoadingDialog(R.string.doing)）
            if (saving) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
            }
        }
    }

    @Composable
    private fun ValueText(text: String) {
        Text(
            text,
            Modifier.padding(end = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            maxLines = 1
        )
    }

    // ---------------- 保存 ----------------

    private fun save() {
        if (!loaded) return
        if (accountId <= 0L) {
            BxUi.toast(this, R.string.bx_account_none)
            return
        }
        if (amount <= 0.0) {
            BxUi.toast(this, R.string.budget_create_tip_amount)
            return
        }
        saving = true
        lifecycleScope.launch {
            val result = repository.saveBx(
                detailIds,
                amount,
                accountId,
                time,
                finishChecked,
                null,
                amountCurrency()
            )
            saving = false
            if (result.success) {
                BxUi.toast(this@BxConfirmActivity, R.string.bx_success)
                finish()
            } else {
                BxUi.toast(this@BxConfirmActivity, result.message)
            }
        }
    }

    companion object {
        const val EXTRA_IDS = "init"
        const val EXTRA_AMOUNT = "init2"
        const val EXTRA_ACCOUNT_ID = "init3"
        const val EXTRA_TIME = "init4"
        const val EXTRA_REMARK = "init5"

        fun start(
            context: Context,
            ids: LongArray,
            amount: Double,
            accountId: Long,
            time: Long,
            remark: String? = null,
            relink: BxRelinkParams? = null
        ) {
            val intent = Intent(context, BxConfirmActivity::class.java)
                .putExtra(EXTRA_IDS, ids)
                .putExtra(EXTRA_AMOUNT, amount)
                .putExtra(EXTRA_ACCOUNT_ID, accountId)
                .putExtra(EXTRA_TIME, time)
                .putExtra(EXTRA_REMARK, remark)
            BxRelinkParams.put(intent, relink)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
