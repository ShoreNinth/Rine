package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.chooseOne
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.BudgetCalc
import dev.shoreninth.rine.budget.BudgetPeriod
import dev.shoreninth.rine.budget.BudgetRepository
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.databinding.BudgetTransferActivityBinding
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 预算转移（原版 main/budget/BudgetTransferActivity，布局 budget_transfer_activity.xml）。
 *
 * 把「从」预算当前周期内的额度转给「到」预算/目标；仅对本周期生效，下个周期重置
 * （原版 BudgetTransferViewModel.save + updateNextTime）。
 *
 * 口径：
 * - 可转额度 = max(0, 总额度(d()) - 已用(speeding))；
 * - 转出方 transferAmount -= 金额，转入方 transferAmount += 金额；
 * - 周期预算把 transferValidTime 推到下个周期开始。
 */
class BudgetTransferActivity : XxActivity() {

    private lateinit var binding: BudgetTransferActivityBinding

    private var bookId: Long = 0L
    private var budgetId: Long = 0L
    private var fromEntity: BudgetItemEntity? = null
    private var toEntity: BudgetItemEntity? = null
    private var amount: Double = 0.0
    private var maxAmount: Double = 0.0

    private var year: Int = 0
    private var month: Int = 0
    private var monthStartDay: Int = 1
    private var weekStartDay: Int = 1

    override fun initContentView() {
        binding = BudgetTransferActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        val settings = Settings.get(this)
        bookId = extraBookId(this)
        budgetId = intent.getLongExtra(EXTRA_BUDGET_ID, -1L)
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR)
        month = now.get(Calendar.MONTH)
        monthStartDay = settings.monthStartDay
        weekStartDay = settings.weekStartDay

        binding.tvAmount.setOnClickListener { pickAmount() }
        binding.tvFrom.setOnClickListener { pickFrom() }
        binding.tvTo.setOnClickListener { pickTo() }
        binding.btnSave.setOnClickListener { save() }

        loadFrom()
    }

    // ---------------- 数据 ----------------

    private fun loadFrom() {
        if (budgetId <= 0L) {
            extraToast(this, R.string.budget_transfer_tip_from)
            finish()
            return
        }
        lifecycleScope.launch {
            val repository = BudgetRepository.get(this@BudgetTransferActivity)
            val item = repository.find(budgetId)
            if (item == null) {
                extraToast(this@BudgetTransferActivity, R.string.budget_transfer_tip_from)
                finish()
                return@launch
            }
            fromEntity = item
            val isSpeeding = item.detailType == 0
            toolbar.title = getString(
                if (isSpeeding) R.string.budget_transfer_label_speeding
                else R.string.budget_transfer_label_income
            )
            binding.tvTip.setText(getString(
                R.string.budget_transfer_tip2,
                if (isSpeeding) "预算" else "目标"
            ))
            val range = BudgetPeriod.effectiveRange(item, year, month, monthStartDay, weekStartDay)
            val details = repository.matchedDetails(bookId, item, year, month, monthStartDay, weekStartDay)
            val used = BudgetCalc.speedingOf(details, item, range.start, range.end)
            maxAmount = BudgetCalc.round(
                Math.max(0.0, BudgetCalc.totalOf(item) - used)
            )
            binding.tvFrom.setText(item.name)
            binding.tvInfo.text = getString(
                R.string.budget_transfer_tip,
                AmountUtils.plain(maxAmount)
            )
            updateTo()
        }
    }

    private fun updateTo() {
        val to = toEntity
        binding.tvTo.setText(to?.name ?: "")
    }

    // ---------------- 选择 ----------------

    /** 候选预算/目标：同账本、同 detailType；周期预算优先同周期类型，一次性预算始终可选。 */
    private suspend fun candidates(): List<BudgetItemEntity> {
        val from = fromEntity ?: return emptyList()
        val all = AppDatabase.get(this).budgetDao().list(bookId)
            .filter { it.detailType == from.detailType && it.id != from.id }
        if (!from.isRepeat) return all
        val sameType = all.filter { it.isRepeat && it.type == from.type }
        val oneTime = all.filter { !it.isRepeat }
        return (sameType + oneTime).distinctBy { it.id }
    }

    private fun pickFrom() {
        lifecycleScope.launch {
            val list = AppDatabase.get(this@BudgetTransferActivity).budgetDao().list(bookId)
                .filter { it.detailType == (fromEntity?.detailType ?: 0) }
            showPicker(getString(R.string.budget_transfer_from), list) { picked ->
                fromEntity = picked
                toEntity = null
                binding.tvFrom.setText(picked.name)
                updateTo()
                recalcAmount(picked)
            }
        }
    }

    private fun pickTo() {
        lifecycleScope.launch {
            val list = candidates()
            if (list.isEmpty()) {
                extraToast(this@BudgetTransferActivity, R.string.budget_transfer_tip_to)
                return@launch
            }
            showPicker(getString(R.string.budget_transfer_to), list) { picked ->
                toEntity = picked
                updateTo()
            }
        }
    }

    private fun recalcAmount(item: BudgetItemEntity) {
        lifecycleScope.launch {
            val range = BudgetPeriod.effectiveRange(item, year, month, monthStartDay, weekStartDay)
            val repository = BudgetRepository.get(this@BudgetTransferActivity)
            val details = repository.matchedDetails(
                bookId, item, year, month, monthStartDay, weekStartDay
            )
            val used = BudgetCalc.speedingOf(details, item, range.start, range.end)
            maxAmount = BudgetCalc.round(Math.max(0.0, BudgetCalc.totalOf(item) - used))
            binding.tvInfo.text = getString(R.string.budget_transfer_tip, AmountUtils.plain(maxAmount))
        }
    }

    private fun showPicker(
        title: CharSequence,
        items: List<BudgetItemEntity>,
        onPick: (BudgetItemEntity) -> Unit
    ) {
        if (items.isEmpty()) return
        val labels = items.map { it.name }.toTypedArray()
        chooseOne(title, labels.toList(), -1) { which ->
            items.getOrNull(which)?.let(onPick)
        }
    }

    private fun pickAmount() {
        if (fromEntity == null) return
        if (maxAmount <= 0.0) {
            extraToast(this, R.string.budget_transfer_tip_none)
            return
        }
        extraInputAmount(this, getString(R.string.budget_transfer_amount), amount, false) { value ->
            if (value <= 0.0 || value > maxAmount) {
                extraToast(this, R.string.budget_transfer_tip_none)
                return@extraInputAmount
            }
            amount = BudgetCalc.round(value)
            binding.tvAmount.setText(AmountUtils.plain(amount))
        }
    }

    // ---------------- 保存 ----------------

    private fun save() {
        val from = fromEntity
        val to = toEntity
        if (from == null) {
            extraToast(this, R.string.budget_transfer_tip_from)
            return
        }
        if (to == null) {
            extraToast(this, R.string.budget_transfer_tip_to)
            return
        }
        if (to.id == from.id) {
            extraToast(this, R.string.budget_transfer_tip_same)
            return
        }
        if (amount <= 0.0) {
            extraToast(this, R.string.budget_transfer_amount)
            return
        }
        if (amount > maxAmount) {
            extraToast(this, R.string.budget_transfer_tip_none)
            return
        }
        val now = System.currentTimeMillis()
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@BudgetTransferActivity).budgetDao()
            // 过期转账额度归零（原版 save 开头的小结算）
            if (from.isRepeat && now > from.transferValidTime) from.transferAmount = 0.0
            if (to.isRepeat && now > to.transferValidTime) to.transferAmount = 0.0

            from.transferAmount = BudgetCalc.round(from.transferAmount - amount)
            to.transferAmount = BudgetCalc.round(to.transferAmount + amount)
            if (from.isRepeat) from.transferValidTime = BudgetPeriod.nextPeriodStart(from, now)
            if (to.isRepeat) to.transferValidTime = BudgetPeriod.nextPeriodStart(to, now)

            dao.update(from)
            dao.update(to)
            extraToast(this@BudgetTransferActivity, R.string.action_save)
            setResult(Activity.RESULT_OK)
            finish()
        }
    }

    companion object {
        private const val EXTRA_BUDGET_ID = "init"

        /** 预算转移入口（原版 BudgetTransferActivity.create(ctx, budgetId)）。 */
        fun create(context: Context, budgetId: Long): Intent =
            Intent(context, BudgetTransferActivity::class.java).putExtra(EXTRA_BUDGET_ID, budgetId)

        @Suppress("DEPRECATION")
        fun startForResult(activity: Activity, budgetId: Long, requestCode: Int) {
            activity.startActivityForResult(create(activity, budgetId), requestCode)
        }

        fun start(context: Context, budgetId: Long) {
            val intent = create(context, budgetId)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
