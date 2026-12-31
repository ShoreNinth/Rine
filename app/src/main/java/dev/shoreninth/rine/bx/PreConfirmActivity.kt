package dev.shoreninth.rine.bx

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.PreConfirmActivityBinding
import dev.shoreninth.rine.widget.keyboard.OnKbConfirmListener
import dev.shoreninth.rine.widget.keyboard.OnKbTextChangeListener
import kotlinx.coroutines.launch

/**
 * 收款 / 付款确认（原版 com.cxincx.xxjz.detail.PreIncomeConfirmActivity）。
 *
 * 布局：res/layout/pre_confirm_activity.xml
 * - 单笔：数字键盘可直接改本次收款/付款金额（不足额时剩余部分保留为未结清明细）
 * - 多笔：显示「合并为一笔明细」复选框，金额固定为所选合计
 * - 保存后未结清明细转为普通明细（isPre=false），逻辑见 [BxRepository.settlePre]
 */
class PreConfirmActivity : XxActivity(), OnKbTextChangeListener, OnKbConfirmListener {

    private lateinit var binding: PreConfirmActivityBinding
    private lateinit var repository: BxRepository

    private var ids: List<Long> = emptyList()
    private var details: List<DetailEntity> = emptyList()
    private var accounts: List<AccountEntity> = emptyList()
    private var accountId: Long = 0L
    private var time: Long = System.currentTimeMillis()
    private var amount: Double = 0.0
    private var speeding: Boolean = false

    /** 原版 PreIncomeConfirmViewModel：改记携带的 BxParams（金额/账户/日期预填）。 */
    private var relink: BxRelinkParams? = null

    override fun initContentView() {
        binding = PreConfirmActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        repository = BxRepository(this)
        ids = intent.getLongArrayExtra(EXTRA_IDS)?.toList().orEmpty()
        speeding = intent.getBooleanExtra(EXTRA_SPEEDING, false)
        relink = BxRelinkParams.from(intent)
        relink?.time?.takeIf { it > 0L }?.let { time = it }
        toolbar.title = getString(
            if (speeding) R.string.pre_speeding_confirm else R.string.pre_income_confirm
        )
        binding.tvAmountTitle.setText(
            if (speeding) R.string.pre_amount_speeding else R.string.pre_amount_income
        )
        binding.tvBxAccount.setTitle(
            if (speeding) R.string.pre_account_speeding else R.string.pre_account_income
        )
        binding.tvDate.setTitle(
            if (speeding) R.string.pre_speeding_date else R.string.pre_income_date
        )
        binding.tvTime.setTitle(
            if (speeding) R.string.pre_speeding_time else R.string.pre_income_time
        )
        binding.tvBxAccount.setText(
            if (speeding) R.string.pre_speeding_account_none else R.string.pre_account_none
        )
        binding.tvBxAccount.setOnClickListener { pickAccount() }
        binding.tvDate.setOnClickListener { pickDate() }
        binding.tvTime.setOnClickListener { pickTime() }
        binding.btnSave.setOnClickListener { save() }
        binding.keyboard.setType(2)
        binding.keyboard.setKbOnTextChangeListener(this)
        binding.keyboard.setKbOnConfirmListener(this)
        renderDate()

        lifecycleScope.launch {
            details = repository.details(ids).filter { it.isPre && !it.isDelete }.sortedBy { it.time }
            accounts = repository.accounts()
            // 原版 PreIncomeConfirmViewModel.java:92,102：确认页合计不减退款；
            // 带 BxParams（改记）时金额/账户改由参数覆盖（:96-101）。
            val total = BxFormat.round(details.sumOf { BxFormat.preAmount(it) })
            amount = relink?.amount ?: total
            accountId = relink?.accountId?.takeIf { it > 0L }
                ?: details.firstOrNull()?.accountId
                ?: 0L
            renderAccount()
            binding.tvAmount.text = BxFormat.plain(amount)
            if (details.size > 1) {
                // 多笔：固定合计金额，可选合并为一笔
                binding.keyboard.visibility = View.GONE
                binding.ckb.visibility = View.VISIBLE
                binding.ckb.setText(
                    getString(R.string.pre_income_one, if (speeding) "付款" else "收款")
                )
                binding.btnSave.visibility = View.VISIBLE
                // 原版 PreIncomeConfirmActivity.java:97 → detail/g.java:105：多笔金额不可改，点了提示。
                binding.tvAmount.setOnClickListener {
                    BxUi.toast(
                        this@PreConfirmActivity,
                        if (speeding) R.string.pre_amount_speeding_not_support
                        else R.string.pre_amount_income_not_support
                    )
                }
            } else {
                binding.keyboard.visibility = View.VISIBLE
                binding.btnSave.visibility = View.GONE
                binding.ckb.visibility = View.GONE
                binding.keyboard.setInitValue(BxFormat.plain(amount))
                // 原版 PreIncomeConfirmActivity.java:108 → detail/u0.java（case 1）：提示用键盘输入。
                binding.tvAmount.setOnClickListener {
                    BxUi.toast(this@PreConfirmActivity, R.string.detail_refund_amount_tip)
                }
            }
            if (details.isEmpty()) {
                BxUi.toast(this@PreConfirmActivity, R.string.pre_income_empty)
                finish()
            }
        }
    }

    // ---------------- 金额 / 账户 / 时间 ----------------

    override fun onTextChange(value: String) {
        amount = BxFormat.parseAmount(value)
        binding.tvAmount.text = value
    }

    override fun onConfirm(recreate: Boolean, fromCalculator: Boolean) {
        save()
    }

    private fun renderAccount() {
        val account = accounts.firstOrNull { it.id == accountId }
        val noneText = if (speeding) R.string.pre_speeding_account_none else R.string.pre_account_none
        binding.tvBxAccount.setText(account?.name ?: getString(noneText))
    }

    private fun renderDate() {
        binding.tvDate.setText(BxFormat.dateText(time))
        binding.tvTime.setText(BxFormat.timeText(time))
    }

    private fun pickAccount() {
        val titleRes = if (speeding) R.string.pre_account_speeding else R.string.pre_account_income
        BxUi.showAccountPicker(this, accounts, accountId, titleRes) { account ->
            accountId = account.id
            renderAccount()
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
            // 原版 PreIncomeConfirmActivity.java:24-38 —— 账户为空只在账户行回显「未选择」，不弹 toast
            binding.tvBxAccount.setText(
                getString(if (speeding) R.string.pre_speeding_account_none else R.string.pre_account_none)
            )
            return
        }
        if (amount <= 0.0) {
            BxUi.toast(this, R.string.budget_create_tip_amount)
            return
        }
        val merge = details.size > 1 && binding.ckb.isChecked
        showLoadingDialog(R.string.doing)
        lifecycleScope.launch {
            val result = repository.settlePre(ids, amount, accountId, time, merge)
            dismissLoadingDialog()
            if (result.success) {
                BxUi.toast(
                    this@PreConfirmActivity,
                    if (speeding) R.string.pre_speeding_success else R.string.pre_income_success
                )
                finish()
            } else {
                BxUi.toast(this@PreConfirmActivity, result.message)
            }
        }
    }

    companion object {
        const val EXTRA_IDS = "init"
        const val EXTRA_SPEEDING = "init2"

        fun start(context: Context, ids: LongArray, speeding: Boolean, relink: BxRelinkParams? = null) {
            val intent = Intent(context, PreConfirmActivity::class.java)
                .putExtra(EXTRA_IDS, ids)
                .putExtra(EXTRA_SPEEDING, speeding)
            BxRelinkParams.put(intent, relink)
            if (context !is android.app.Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
