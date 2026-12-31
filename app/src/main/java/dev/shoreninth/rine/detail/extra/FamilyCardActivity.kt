package dev.shoreninth.rine.detail.extra

import dev.shoreninth.rine.ui.confirmWithOption
import dev.shoreninth.rine.ui.ledgerFormActions
import dev.shoreninth.rine.ui.showLedgerMessage
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.FamilyCardActivityBinding
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 亲情卡（家庭账户）余额重置任务（原版 setting/cycle/FamilyCardActivity，
 * Manifest label=cycle_family「亲情卡余额重置」）。
 *
 * 布局：res/layout/family_card_activity.xml（账户 / 周期间隔 / 重置日期 / 重置金额 / 删除 / 保存 + 说明文案）。
 *
 * 行为：定期把某个账户的余额重置为固定值：
 * - 「每月 N 号 0 点」或「每天 0 点」两种周期（cycleType=3，type=2 / 0）；
 * - 落库为 [CycleEntity]（明细模板为 detailType=4「余额变更」），实际重置由
 *   [CycleExtraRunner] 在到期时按「目标金额 - 当前余额」生成系统明细完成。
 */
class FamilyCardActivity : XxSettingActivity() {

    private lateinit var binding: FamilyCardActivityBinding
    private lateinit var db: AppDatabase
    private lateinit var runner: CycleExtraRunner

    private var cycle: CycleEntity = CycleEntity()
    private var template: CycleDetailModel? = null
    private var account: AccountEntity? = null
    private var accounts: List<AccountEntity> = emptyList()
    private var rates: CurrencySnapshot = CurrencySnapshot(0, emptyMap(), emptyMap(), emptyMap(), emptyMap())
    private var amount: Double = 0.0
    private var editMode: Boolean = false
    private var loaded: Boolean = false

    private val typeLabels: Array<String> by lazy { resources.getStringArray(R.array.cycle_family_type) }

    /** 是否为「每天」周期（cycle.type == 0）。 */
    private val everyDay: Boolean get() = cycle.type == CycleEntity.EVERY_DAY

    override fun initContentView() {
        binding = FamilyCardActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        runner = CycleExtraRunner(db)
        val cycleId = intent.getLongExtra(EXTRA_CYCLE_ID, -1L)
        editMode = cycleId > 0L
        setActionBarTitle(getString(R.string.cycle_family))

        ledgerFormActions(if (editMode) "保存修改" else "创建亲情卡", if (editMode) ::confirmDelete else null, ::save)

        binding.tvType.setOnClickListener { pickType() }
        binding.tvDate.setOnClickListener { pickDate() }
        binding.tvAccount.setOnClickListener { pickAccount() }
        binding.tvAmount.setOnClickListener { pickAmount() }

        lifecycleScope.launch { loadData(cycleId) }
    }

    // ---------------- 数据 ----------------

    private suspend fun loadData(cycleId: Long) {
        val bookId = ExtraDb.bookId(this, db)
        rates = CurrencySnapshot.load(db, ExtraDb.bookCurrency(db, bookId))
        accounts = ExtraDb.accounts(db)
        if (editMode) {
            val entity = db.cycleDao().find(cycleId)
            if (entity == null) {
                ExtraUi.toast(this, R.string.cycle_error)
                finish()
                return
            }
            cycle = entity
            template = CycleDetailModel.from(entity.data)
            account = accounts.firstOrNull { it.id == template?.accountId }
                ?: accounts.firstOrNull { it.id == entity.accountId }
            amount = template?.currencyAmount ?: 0.0
        } else {
            cycle = CycleEntity()
            cycle.cycleType = CycleEntity.KIND_FAMILY
            cycle.type = CycleEntity.EVERY_MONTH
            cycle.bookId = bookId
            cycle.endMode = CycleEntity.END_NEVER
            cycle.executeCount = 1
            cycle.addCount = 0
            cycle.startTime = nextMonthZero(1)
            cycle.nextCreateTime = cycle.startTime
            cycle.order = System.currentTimeMillis()
            val accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, -1L)
            account = accounts.firstOrNull { it.id == accountId } ?: accounts.firstOrNull()
            amount = 0.0
            buildTemplate()
        }
        loaded = true
        bindAll()
    }

    /** 构造「余额变更」明细模板（原版 updateCycleEntity）。 */
    private fun buildTemplate() {
        val target = account
        val entity = DetailEntity()
        entity.time = System.currentTimeMillis()
        entity.bookId = cycle.bookId
        entity.detailType = DetailEntity.TYPE_SYSTEM
        if (target != null) {
            entity.accountId = target.id
            entity.currency = target.currency
        }
        ExtraDetail.setCurrencyAmount(entity, amount, entity.currency, rates)
        entity.itemTypeName = BALANCE_ITEM
        template = CycleDetailModel.fromDetail(entity)
    }

    // ---------------- 界面 ----------------

    private fun bindAll() {
        binding.tvType.setText(typeLabels.getOrElse(if (everyDay) 1 else 0) { typeLabels[0] })
        binding.tvDate.visibility = if (everyDay) View.GONE else View.VISIBLE
        binding.tvDate.setText(getString(R.string.cycle_family_date, dayOfMonth()))
        binding.tvAccount.setText(
            account?.name ?: getString(R.string.new_detail_tip_account_error)
        )
        binding.tvAmount.setText(ExtraRounding.plain(amount))
        binding.tvEditTip.setText(editTip())
    }

    private fun editTip(): String {
        val target = template ?: return ""
        val value = ExtraRounding.plain(target.currencyAmount)
        return if (everyDay) {
            getString(R.string.cycle_family_tip2, value)
        } else {
            getString(R.string.cycle_family_tip, dayOfMonth(), value)
        }
    }

    private fun dayOfMonth(): Int {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = cycle.startTime
        return calendar.get(Calendar.DAY_OF_MONTH)
    }

    // ---------------- 交互 ----------------

    private fun pickType() {
        if (!loaded) return
        val labels = typeLabels.map { it as CharSequence }
        ExtraUi.singleChoice(
            this, getString(R.string.cycle_family_type), labels, if (everyDay) 1 else 0
        ) { which ->
            if (which == 1) {
                cycle.type = CycleEntity.EVERY_DAY
                cycle.startTime = tomorrowZero()
            } else {
                cycle.type = CycleEntity.EVERY_MONTH
                cycle.startTime = nextMonthZero(dayOfMonth())
            }
            cycle.nextCreateTime = cycle.startTime
            bindAll()
        }
    }

    private fun pickDate() {
        if (!loaded) return
        ExtraUi.inputInt(this, getString(R.string.cycle_family_time), dayOfMonth()) { value ->
            if (value !in 1..28) {
                ExtraUi.toast(this, R.string.cycle_family_time)
                return@inputInt
            }
            cycle.startTime = nextMonthZero(value)
            cycle.nextCreateTime = cycle.startTime
            bindAll()
        }
    }

    private fun pickAccount() {
        if (!loaded) return
        ExtraUi.pickAccount(
            this, accounts, account?.id ?: 0L, getString(R.string.detail_filter_account)
        ) { picked ->
            account = picked
            buildTemplate()
            bindAll()
        }
    }

    private fun pickAmount() {
        if (!loaded) return
        ExtraUi.inputAmount(
            this, getString(R.string.cycle_family_amount), amount, allowZero = true
        ) { value ->
            amount = value
            buildTemplate()
            bindAll()
        }
    }

    // ---------------- 保存 / 删除 ----------------

    private fun save() {
        if (!loaded) return
        val target = account
        if (target == null) {
            ExtraUi.toast(this, R.string.new_detail_tip_account_error)
            return
        }
        if (amount < 0.0) {
            ExtraUi.toast(this, R.string.budget_create_tip_amount)
            return
        }
        buildTemplate()
        val model = template ?: return
        model.accountId = target.id
        cycle.cycleType = CycleEntity.KIND_FAMILY
        cycle.endMode = CycleEntity.END_NEVER
        if (cycle.executeCount <= 0) cycle.executeCount = 1
        cycle.notIncludeSum = false
        lifecycleScope.launch {
            runner.saveCycle(cycle, model, editMode)
            runner.executeDue(System.currentTimeMillis())
            ExtraUi.toast(this@FamilyCardActivity, R.string.save_success)
            setResult(Activity.RESULT_OK)
            finish()
        }
    }

    private fun confirmDelete() {
        if (!editMode || cycle.id <= 0L) {
            finish()
            return
        }
        confirmWithOption(getString(R.string.cycle_family_delete), getString(R.string.cycle_delete_bill),
            positive = "删除") { deleteAll ->
            lifecycleScope.launch {
                runner.deleteCycle(cycle, deleteAll)
                finish()
            }
        }
    }

    // ---------------- 菜单 ----------------

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_info_circle, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != R.id.action_info) return super.onOptionsItemSelected(item)
        showLedgerMessage(getText(R.string.cycle_family), getText(R.string.cycle_family_help))
        return true
    }

    // ---------------- 时间计算 ----------------

    /** 下个月 [day] 号 0 点（今天已经过该号则顺延到下下个月）。 */
    private fun nextMonthZero(day: Int): Long {
        val calendar = Calendar.getInstance()
        if (calendar.get(Calendar.DAY_OF_MONTH) >= day) {
            calendar.add(Calendar.MONTH, 1)
        }
        calendar.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 28))
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun tomorrowZero(): Long {
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    companion object {

        private const val EXTRA_CYCLE_ID = "init"
        private const val EXTRA_ACCOUNT_ID = "family_account"
        private const val BALANCE_ITEM = "余额变更"

        /** 与原版 FamilyCardActivity.create 对应（参数为任务 id）。 */
        fun create(context: Context, cycleId: Long): Intent {
            val intent = Intent(context, FamilyCardActivity::class.java)
            intent.putExtra(EXTRA_CYCLE_ID, cycleId)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }

        fun start(context: Context, cycleId: Long) {
            context.startActivity(create(context, cycleId))
        }

        /** 新建：指定要重置的账户。 */
        fun startCreate(context: Context, accountId: Long) {
            val intent = Intent(context, FamilyCardActivity::class.java)
            intent.putExtra(EXTRA_CYCLE_ID, -1L)
            intent.putExtra(EXTRA_ACCOUNT_ID, accountId)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
