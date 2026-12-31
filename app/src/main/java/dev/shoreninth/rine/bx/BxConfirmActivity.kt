package dev.shoreninth.rine.bx

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.BxConfirmActivityBinding
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import dev.shoreninth.rine.widget.keyboard.OnKbConfirmListener
import dev.shoreninth.rine.widget.keyboard.OnKbTextChangeListener
import kotlinx.coroutines.launch

/**
 * 确认报销（原版 com.cxincx.xxjz.setting.bx.BxConfirmActivity）。
 *
 * 布局：res/layout/bx_confirm_activity.xml
 * - 报销金额（数字键盘可改）、共 N 笔明细的待报销总额、转入账户、报销日期/时间
 * - 「结束报销」复选框：单笔且金额已达待报销总额时强制勾选；多笔始终勾选
 * - 底部键盘「保存」＝完成报销；页内新增的「取消」按钮＝撤销本次操作
 *
 * 保存逻辑见 [BxRepository.saveBx]：结束报销时明细 bx 置 2 并写一条「报销款」收入明细；
 * 差额部分按原版规则记为收入/支出明细。
 */
class BxConfirmActivity : XxActivity(), OnKbTextChangeListener, OnKbConfirmListener {

    private lateinit var binding: BxConfirmActivityBinding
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

    override fun initContentView() {
        binding = BxConfirmActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        repository = BxRepository(this)
        detailIds = intent.getLongArrayExtra(EXTRA_IDS)?.toList().orEmpty()
        relink = BxRelinkParams.from(intent)
        amount = intent.getDoubleExtra(EXTRA_AMOUNT, 0.0)
        accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L)
        time = intent.getLongExtra(EXTRA_TIME, System.currentTimeMillis())

        toolbar.title = getString(R.string.bx)
        binding.keyboard.setType(2)
        binding.keyboard.setKbOnTextChangeListener(this)
        binding.keyboard.setKbOnConfirmListener(this)
        binding.tvBxAccount.setOnClickListener { pickAccount() }
        binding.tvDate.setOnClickListener { pickDate() }
        binding.tvTime.setOnClickListener { pickTime() }
        // 原版 BxConfirmActivity.java:120 → detail/u0.java（case 3）：点报销金额只提示用键盘输入。
        binding.tvBxAmount.setOnClickListener {
            BxUi.toast(this, R.string.detail_refund_amount_tip)
        }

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
            binding.tvBxAmount.text = BxFormat.plain(amount)
            binding.keyboard.setInitValue(BxFormat.plain(amount))
            updateFinishCkb(amount)
            updateCurrency()
            // 原版 BxConfirmActivity.java:112：utils.b.b(amount, getCurrency())，非本位币时追加币种代码。
            binding.tvInfo.text = getString(
                R.string.bx_sum_info,
                details.size,
                amountWithCode(remain, amountCurrency())
            )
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

    // ---------------- 视图 ----------------

    // ---------------- 金额 / 账户 / 时间 ----------------

    override fun onTextChange(value: String) {
        amount = BxFormat.parseAmount(value)
        binding.tvBxAmount.text = value
        updateFinishCkb(amount)
    }

    override fun onConfirm(recreate: Boolean, fromCalculator: Boolean) {
        save()
    }

    /** 与原版 BxConfirmActivity.updateFinishCkb 一致。 */
    private fun updateFinishCkb(amount: Double) {
        when {
            details.size != 1 -> {
                binding.ckbFinish.isChecked = true
                binding.ckbFinish.isEnabled = false
                binding.tvTip.setText(R.string.bx_ckb_finish_tip2)
            }
            amount >= remain -> {
                binding.ckbFinish.isChecked = true
                binding.ckbFinish.isEnabled = false
                binding.tvTip.setText(R.string.bx_ckb_finish_tip)
            }
            else -> {
                binding.ckbFinish.isChecked = false
                binding.ckbFinish.isEnabled = true
                binding.tvTip.setText(R.string.bx_ckb_finish_tip_def)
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
        if (currencyTable.isBase(currency) && currency == accountCur) {
            binding.tvBxAmountTitle.setText(R.string.bx_amount_title)
        } else {
            binding.tvBxAmountTitle.text = getString(R.string.bx_amount_title2, currencyCode)
        }
        if (currency == accountCur) {
            binding.tvCurrencyTip.visibility = View.GONE
        } else {
            binding.tvCurrencyTip.visibility = View.VISIBLE
            binding.tvCurrencyTip.setText(getString(R.string.bx_currency_tip, currencyCode, accountCode))
        }
    }

    private fun renderAccount() {
        val account = accounts.firstOrNull { it.id == accountId }
        binding.tvBxAccount.setText(account?.name ?: getString(R.string.bx_account_none))
    }

    private fun renderDate() {
        binding.tvDate.setText(BxFormat.dateText(time))
        binding.tvTime.setText(BxFormat.timeText(time))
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

    // ---------------- 保存 ----------------

    private fun save() {
        if (accountId <= 0L) {
            BxUi.toast(this, R.string.bx_account_none)
            return
        }
        if (amount <= 0.0) {
            BxUi.toast(this, R.string.budget_create_tip_amount)
            return
        }
        showLoadingDialog(R.string.doing)
        lifecycleScope.launch {
            val result = repository.saveBx(
                detailIds,
                amount,
                accountId,
                time,
                binding.ckbFinish.isChecked,
                null,
                amountCurrency()
            )
            dismissLoadingDialog()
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
