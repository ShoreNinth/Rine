package dev.shoreninth.rine.detail.extra

import android.app.Activity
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
import dev.shoreninth.rine.databinding.DetailRefundActivityBinding
import dev.shoreninth.rine.widget.keyboard.OnKbConfirmListener
import dev.shoreninth.rine.widget.keyboard.OnKbTextChangeListener
import kotlinx.coroutines.launch

/**
 * 退款录入 / 编辑（原版 detail/DetailRefundActivity，Manifest label=detail_refund「退款」）。
 *
 * 布局：res/layout/detail_refund_activity.xml（金额标题 + 金额 + 账户 + 折合账户金额 + 日期/时间/备注 +
 * 「锁定退款转入账户」勾选 + 金额键盘）。
 *
 * 两种用法（与原版一致）：
 * 1. [saveDb] = false：作为退款记录列表 / 其它流程的编辑子页，结果通过
 *    setResult(RESULT_OK) 的 [EXTRA_RESULT]（JSON）返回；编辑态下删除时 amount = 0；
 * 2. [saveDb] = true：直接写入数据库（[detailId] 指向原明细），写主明细 refundAmount +
 *    退款子明细（detailType=4 / from=5），并重算账户余额。
 *
 * 对齐说明：
 * - 「折合账户币种」与原版 dialog.d.b 一致，点击该行弹出金额输入框；
 * - 会员额度校验因本工程无会员体系不实现；「锁定退款账户」记忆键沿用原版
 *   （refund_account_speeding / refund_account_income）。
 */
class DetailRefundActivity : XxActivity() {

    private lateinit var binding: DetailRefundActivityBinding
    private lateinit var db: AppDatabase

    private var rates: CurrencySnapshot = CurrencySnapshot(0, emptyMap(), emptyMap(), emptyMap(), emptyMap())
    private var type: Int = DetailEntity.TYPE_SPEEDING
    private var record: RefundRecord = RefundRecord()
    private var editMode: Boolean = false
    private var saveDb: Boolean = false
    private var detailId: Long = -1L
    private var params: RefundParams? = null

    private var detail: DetailEntity? = null
    private var account: AccountEntity? = null
    private var accounts: List<AccountEntity> = emptyList()

    private var amount: Double = 0.0
    private var accountAmount: Double = 0.0
    private var time: Long = System.currentTimeMillis()
    private var remark: String? = null

    /** 明细币种（退款金额的币种）。 */
    private val currency: Int get() = record.currency

    private val income: Boolean get() = type == DetailEntity.TYPE_INCOME

    override fun initContentView() {
        binding = DetailRefundActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        type = intent.getIntExtra(EXTRA_TYPE, DetailEntity.TYPE_SPEEDING)
        record = RefundCodec.recordFromJson(intent.getStringExtra(EXTRA_RECORD)) ?: RefundRecord()
        editMode = intent.getBooleanExtra(EXTRA_EDIT, false)
        saveDb = intent.getBooleanExtra(EXTRA_SAVE_DB, false)
        detailId = intent.getLongExtra(EXTRA_DETAIL_ID, -1L)
        params = RefundParamsCodec.read(intent)

        setActionBarTitle(getString(R.string.detail_refund))
        bindStaticViews()

        amount = params?.amount?.takeIf { it > 0.0 } ?: record.amount
        val recordTime = record.time
        time = params?.time?.takeIf { it > 0L }
            ?: if (recordTime > 0L) recordTime else System.currentTimeMillis()
        remark = params?.remark ?: record.remark
        accountAmount = record.accountAmount

        binding.keyboard.setInitValue(ExtraRounding.plain(amount))
        binding.tvAmount.text = ExtraRounding.plain(amount)
        binding.tvDate.setText(ExtraUi.dateText(time))
        binding.tvTime.setText(ExtraUi.clockText(time))
        binding.tvRemark.setText(remark.orEmpty())
        binding.ckbLayout.visibility = if (editMode) View.GONE else View.VISIBLE
        binding.ckbRemember.isChecked = false

        lifecycleScope.launch { loadData() }
    }

    // ---------------- 初始化 ----------------

    private fun bindStaticViews() {
        if (income) {
            // 原版 DetailRefundActivity.initView：收入退款账户标题改为 batch_account「转出账户」
            binding.tvAccount.setTitle(R.string.batch_account)
            binding.ckbRemember.setText(R.string.detail_refund_account_ckb_income)
            binding.tipView.setTips(getString(R.string.detail_refund_account_ckb_tip_income))
        }
        binding.tvAmount.setOnClickListener { editAmount() }
        binding.tvAccountAmount.setOnClickListener { editAccountAmount() }
        binding.tvAccount.setOnClickListener { pickAccount() }
        binding.tvDate.setOnClickListener {
            ExtraUi.pickDate(this, time) { value ->
                time = value
                binding.tvDate.setText(ExtraUi.dateText(time))
            }
        }
        binding.tvTime.setOnClickListener {
            ExtraUi.pickTime(this, time) { value ->
                time = value
                binding.tvTime.setText(ExtraUi.clockText(time))
            }
        }
        binding.tvRemark.setOnClickListener {
            ExtraUi.inputText(this, getString(R.string.auto_widget_remark), remark) { value ->
                remark = value
                binding.tvRemark.setText(value)
            }
        }
        binding.keyboard.setType(if (editMode) 3 else 2)
        binding.keyboard.setKbOnTextChangeListener(object : OnKbTextChangeListener {
            override fun onTextChange(value: String) {
                val parsed = value.toDoubleOrNull() ?: 0.0
                amount = if (parsed < 0.0) 0.0 else parsed
                binding.tvAmount.text = value
                refreshAccountAmount()
            }
        })
        binding.keyboard.setKbOnConfirmListener(object : OnKbConfirmListener {
            override fun onConfirm(recreate: Boolean, fromCalculator: Boolean) {
                if (recreate) confirmDelete() else save()
            }
        })
    }

    private suspend fun loadData() {
        val bookId = ExtraDb.bookId(this, db)
        val bookCurrency = ExtraDb.bookCurrency(db, bookId)
        rates = CurrencySnapshot.load(db, bookCurrency)
        accounts = ExtraDb.accounts(db)
        if (saveDb && detailId > 0L) {
            detail = db.detailDao().findById(detailId)
        }
        val entity = detail
        if (entity != null && record.currency == 0 && entity.currency != 0) {
            record.currency = entity.currency
        }
        if (record.currency == 0 && entity == null) {
            record.currency = bookCurrency
        }
        // 预选账户：锁定账户 → 退款参数 → 记录自带账户 → 原明细账户
        var accountId = 0L
        if (!editMode) {
            val remembered = RefundStore.rememberedAccountId(db, income)
            if (remembered > 0L && accounts.any { it.id == remembered }) {
                accountId = remembered
                binding.ckbRemember.isChecked = true
            }
        }
        val refundParams = params
        if (accountId <= 0L && refundParams != null && refundParams.accountId > 0L) {
            accountId = refundParams.accountId
        }
        if (accountId <= 0L && record.accountId > 0L) accountId = record.accountId
        if (accountId <= 0L && entity != null) accountId = entity.accountId
        account = accounts.firstOrNull { it.id == accountId }
        if (account == null && accounts.isNotEmpty()) account = accounts.first()

        val current = account
        if (record.accountAmount == 0.0 && current != null) {
            record.accountAmount = rates.convert(amount, currency, current.currency)
        }
        accountAmount = record.accountAmount
        refreshAccountViews()
    }

    // ---------------- 刷新 ----------------

    private fun refreshCurrencyViews() {
        val bookCurrency = rates.bookCurrency
        val title = if (currency == bookCurrency) {
            getString(R.string.detail_refund_title)
        } else {
            getString(R.string.detail_refund_title_currency, rates.code(currency))
        }
        binding.tvAmountTitle.text = title
        val current = account
        if (current == null || current.currency == currency) {
            binding.tvAccountAmount.visibility = View.GONE
        } else {
            binding.tvAccountAmount.visibility = View.VISIBLE
            binding.tvAccountAmount.setTitle(
                getString(R.string.currency_detail_amount1, rates.code(current.currency))
            )
            binding.tvAccountAmount.setText(ExtraRounding.plain(accountAmount))
        }
        binding.tvAmount.text = ExtraRounding.plain(amount)
    }

    private fun refreshAccountViews() {
        val current = account
        if (current == null) {
            binding.tvAccount.setText(R.string.detail_refund_none)
        } else {
            binding.tvAccount.setText(current.name)
        }
        refreshCurrencyViews()
    }

    private fun refreshAccountAmount() {
        val current = account ?: return
        accountAmount = if (current.currency == currency) {
            0.0
        } else {
            rates.convert(amount, currency, current.currency)
        }
        if (binding.tvAccountAmount.visibility == View.VISIBLE) {
            binding.tvAccountAmount.setText(ExtraRounding.plain(accountAmount))
        }
    }

    // ---------------- 交互 ----------------

    private fun pickAccount() {
        if (accounts.isEmpty()) {
            ExtraUi.toast(this, R.string.account_empty_tip)
            return
        }
        ExtraUi.pickAccount(
            this,
            accounts,
            account?.id ?: 0L,
            getString(if (income) R.string.batch_account else R.string.bx_account_title)
        ) { picked ->
            account = picked
            refreshAccountAmount()
            refreshAccountViews()
        }
    }

    private fun editAmount() {
        ExtraUi.inputAmount(this, getString(R.string.detail_refund_title), amount) { value ->
            amount = value
            refreshAccountAmount()
            binding.tvAmount.text = ExtraRounding.plain(amount)
        }
    }

    private fun editAccountAmount() {
        val current = account ?: return
        ExtraUi.inputAmount(
            this,
            getString(R.string.currency_detail_amount1, rates.code(current.currency)),
            accountAmount,
            allowZero = true
        ) { value ->
            accountAmount = value
            binding.tvAccountAmount.setText(ExtraRounding.plain(accountAmount))
        }
    }

    // ---------------- 保存 / 删除 ----------------

    private fun buildRecord(): RefundRecord {
        val current = record
        current.amount = ExtraRounding.round(amount)
        val selected = account
        if (selected != null) current.accountId = selected.id
        current.time = time
        current.remark = remark?.trim().orEmpty()
        current.accountAmount = accountAmount
        current.baseAmount = rates.toBook(current.amount, currency)
        if (current.accountAmount == 0.0 && selected != null) {
            current.accountAmount = rates.convert(current.amount, currency, selected.currency)
        }
        return current
    }

    private fun save() {
        val target = buildRecord()
        if (target.amount <= 0.0) {
            ExtraUi.toast(this, R.string.detail_refund_amount_error)
            return
        }
        if (target.accountId <= 0L) {
            ExtraUi.toast(this, R.string.new_detail_tip_account_error)
            return
        }
        if (saveDb) {
            saveToDatabase(target)
        } else {
            val data = Intent()
            data.putExtra(EXTRA_RESULT, RefundCodec.recordToJson(target))
            data.putExtra(EXTRA_RESULT_EDIT, editMode)
            setResult(Activity.RESULT_OK, data)
            finish()
        }
    }

    private fun saveToDatabase(target: RefundRecord) {
        lifecycleScope.launch {
            val id = detailId
            val main = if (id > 0L) db.detailDao().findById(id) else null
            if (main == null) {
                ExtraUi.toast(this@DetailRefundActivity, R.string.cycle_error)
                return@launch
            }
            val bookCurrency = rates.bookCurrency
            val remainingBook = ExtraDetail.remaining(main, bookCurrency)
            val remaining = if (main.currency == bookCurrency) {
                remainingBook
            } else {
                rates.convert(remainingBook, bookCurrency, main.currency)
            }
            if (target.amount > remaining + 0.005) {
                ExtraUi.toast(this@DetailRefundActivity, R.string.detail_refund_tip_no_need)
                return@launch
            }
            val records = RefundStore.records(db, main).toMutableList()
            records.add(target)
            val touched = RefundStore.apply(db, main, records, rates)
            ExtraDb.recompute(db, touched)
            if (!editMode) {
                RefundStore.rememberAccount(
                    db, income, if (binding.ckbRemember.isChecked) target.accountId else 0L
                )
            }
            ExtraUi.toast(this@DetailRefundActivity, R.string.save_success)
            setResult(Activity.RESULT_OK)
            finish()
        }
    }

    private fun confirmDelete() {
        ExtraUi.confirm(
            this,
            getString(R.string.action_delete),
            getString(R.string.detail_refund_delete)
        ) {
            if (saveDb) {
                deleteFromDatabase()
            } else {
                val removed = buildRecord()
                removed.amount = 0.0
                val data = Intent()
                data.putExtra(EXTRA_RESULT, RefundCodec.recordToJson(removed))
                data.putExtra(EXTRA_RESULT_EDIT, editMode)
                setResult(Activity.RESULT_OK, data)
                finish()
            }
        }
    }

    private fun deleteFromDatabase() {
        lifecycleScope.launch {
            val main = db.detailDao().findById(detailId) ?: return@launch
            val current = buildRecord()
            val records = RefundStore.records(db, main).toMutableList()
            records.removeAll { sameRecord(it, current) }
            val touched = RefundStore.apply(db, main, records, rates)
            ExtraDb.recompute(db, touched)
            ExtraUi.toast(this@DetailRefundActivity, R.string.action_delete)
            setResult(Activity.RESULT_OK)
            finish()
        }
    }

    private fun sameRecord(left: RefundRecord, right: RefundRecord): Boolean =
        kotlin.math.abs(left.time - right.time) < 1000L &&
            kotlin.math.abs(left.amount - right.amount) < 0.005 &&
            left.accountId == right.accountId

    companion object {

        private const val EXTRA_TYPE = "init3"
        private const val EXTRA_RECORD = "init"
        private const val EXTRA_EDIT = "init2"
        private const val EXTRA_SAVE_DB = "init4"
        private const val EXTRA_DETAIL_ID = "init5"

        /** 返回：退款记录 JSON（RefundCodec.recordToJson）。 */
        const val EXTRA_RESULT = "result"

        /** 返回：是否编辑态（true 时 [EXTRA_RESULT] 是一条已存在的记录，amount=0 表示删除）。 */
        const val EXTRA_RESULT_EDIT = "result_edit"

        /**
         * 与原版 DetailRefundActivity.create 参数一一对应。
         * @param type 明细类型（0 支出 / 1 收入）
         * @param editMode 编辑已有退款记录
         * @param saveDb 直接落库（否则把结果回传给调用方）
         * @param detailId 原明细 id（saveDb 时必填）
         */
        fun create(
            context: Context,
            type: Int,
            record: RefundRecord,
            editMode: Boolean = false,
            saveDb: Boolean = false,
            detailId: Long = -1L,
            params: RefundParams? = null
        ): Intent {
            val intent = Intent(context, DetailRefundActivity::class.java)
            intent.putExtra(EXTRA_TYPE, type)
            intent.putExtra(EXTRA_RECORD, RefundCodec.recordToJson(record))
            intent.putExtra(EXTRA_EDIT, editMode)
            intent.putExtra(EXTRA_SAVE_DB, saveDb)
            intent.putExtra(EXTRA_DETAIL_ID, detailId)
            RefundParamsCodec.write(intent, params)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun start(
            context: Context,
            type: Int,
            record: RefundRecord,
            editMode: Boolean = false,
            saveDb: Boolean = false,
            detailId: Long = -1L,
            params: RefundParams? = null
        ) {
            context.startActivity(create(context, type, record, editMode, saveDb, detailId, params))
        }
    }
}