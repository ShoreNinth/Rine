package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.showLedgerMessage
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import dev.shoreninth.rine.budget.BudgetOverview
import dev.shoreninth.rine.ui.LedgerTheme
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.BudgetCalc
import dev.shoreninth.rine.budget.BudgetItemSummary
import dev.shoreninth.rine.budget.BudgetEditActivity
import dev.shoreninth.rine.budget.BudgetPeriod
import dev.shoreninth.rine.budget.BudgetRepository
import dev.shoreninth.rine.budget.BudgetSummary
import dev.shoreninth.rine.chart.ChartListActivity
import dev.shoreninth.rine.chart.ChartPeriod
import dev.shoreninth.rine.chart.ChartType
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListActivityBinding
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.DetailBatchBars
import dev.shoreninth.rine.detail.DetailGrouping
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 预算详情（原版 main/budget/BudgetDetailActivity，复用 detail_list_activity.xml + budget_detail_header.xml）。
 *
 * 结构：进度头部（额度 / 已用 / 剩余 / 进度条）+ 命中该预算的明细列表（按日分组）。
 * 菜单：编辑（→ BudgetEditActivity）、报表（→ ChartListActivity）、删除（内置预算只能隐藏）。
 * 头部按钮：编辑 / 转移（→ BudgetTransferActivity）/ 报表。
 */
class BudgetDetailActivity : BaseActivity() {

    private lateinit var binding: DetailListActivityBinding
    private lateinit var adapter: BudgetDetailAdapter
    private lateinit var batchBars: DetailBatchBars

    private var budgetId: Long = 0L
    private var bookId: Long = 0L
    private var detailType: Int = 0
    private var year: Int = 0
    private var month: Int = 0
    private var entity: BudgetItemEntity? = null
    private var firstResume = true

    private val settings: Settings get() = Settings.get(this)

    override fun initContentView() {
        binding = DetailListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        budgetId = intent.getLongExtra(EXTRA_BUDGET_ID, -1L)
        bookId = extraBookId(this)
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR)
        month = now.get(Calendar.MONTH)

        setupToolbar(binding.toolbar)
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarMargin(
            binding.fab, resources.getDimensionPixelSize(R.dimen.fab_margin)
        )
        binding.toolbar.setNavigationOnClickListener { finish() }

        // 预算详情不需要底部日期条与批量操作栏
        binding.layoutTime.visibility = View.GONE
        binding.layoutEdit.root.visibility = View.GONE
        binding.customBottomLayout.visibility = View.GONE

        adapter = BudgetDetailAdapter(
            bindHeader = { header -> bindHeader(header) },
            onItemClick = { detail ->
                // 原版 detail/DetailListActivity.java:211-212：单击明细进入编辑
                DetailCreateActivity.startEdit(this, detail.id)
            },
            onItemLongClick = { detail -> showItemMenu(detail) }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.itemAnimator = null
        binding.rvList.adapter = adapter
        setupBatchBars()
        binding.emptyView.setText(R.string.budget_empty)
        binding.emptyLayout.visibility = View.GONE

        binding.fab.setOnClickListener {
            startActivity(Intent(this, DetailCreateActivity::class.java))
        }

        load()
    }

    // 原版 BudgetDetailActivity.onCreateOptionsMenu：工具栏只有「删除」（编辑/转移/报表在头部按钮）
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_delete, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = onMenu(item)

    // ---------------- 菜单 ----------------

    private fun onMenu(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_edit -> {
            entity?.let { BudgetEditActivity.start(this, it.id) }
            true
        }
        R.id.action_chart -> {
            openChart()
            true
        }
        R.id.action_delete, MENU_DELETE -> {
            confirmDelete()
            true
        }
        else -> false
    }

    /**
     * 打开该预算的报表（原版 main/budget/c.java:33-69）：
     * 标题按预算类型取 chart_type_speeding_item / chart_type_income / 结余（年区间取 chart_type_balance，
     * 否则 chart_type_balance_day），并把预算区间作为自定义时间范围传入。
     */
    private fun openChart() {
        val budget = entity ?: return
        val range = BudgetPeriod.effectiveRange(budget, year, month, settings.monthStartDay, settings.weekStartDay)
        val title = when (budget.detailType) {
            DetailEntity.TYPE_INCOME -> ChartType.INCOME_ITEM.titleOf(this)
            BudgetCalc.DETAIL_TYPE_BALANCE ->
                // 原版 m.j(start,end)/365 > 0 判断是否跨年
                if ((range.end - range.start) / (365L * 24L * 60L * 60L * 1000L) > 0) {
                    ChartType.BALANCE.titleOf(this)
                } else {
                    ChartType.BALANCE_DAY.titleOf(this)
                }
            else -> ChartType.SPEEDING_ITEM.titleOf(this)
        }
        val targetType = if (budget.detailType == BudgetCalc.DETAIL_TYPE_BALANCE) {
            -1
        } else {
            budget.detailType
        }
        // 原版 main/budget/c.java:38-69：预算报表额外带预算范围（类别/账户/角色/标签/商家）
        // 与「计入预算」筛选，且「显示时间栏」= 预算是否周期重复（isRepeat，false 时隐藏）。
        val rangeFilter = dev.shoreninth.rine.chart.ChartBudgetFilter(
            itemTypeIds = budget.itemTypes,
            accountIds = budget.accounts,
            memberIds = budget.members,
            tagIds = budget.tags,
            shopIds = budget.shops
        ).takeIf { !it.isEmpty }
        ChartListActivity.start(
            context = this,
            title = title,
            detailType = targetType,
            year = year,
            month = month,
            dateType = ChartPeriod.TYPE_CUSTOM,
            rangeStart = range.start,
            rangeEnd = range.end,
            bookIds = listOf(bookId),
            from = 1,
            showTimeWidget = budget.isRepeat,
            budgetFilter = rangeFilter
        )
    }

    private fun confirmDelete() {
        val budget = entity ?: return
        if (budget.isDefault) {
            extraMessage(
                this,
                getString(R.string.budget_delete_default_title),
                getString(R.string.budget_delete_default_msg)
            )
            return
        }
        showLedgerMessage(getText(R.string.action_delete),
            getString(R.string.budget_delete_msg, budget.name)) {
            lifecycleScope.launch {
                BudgetRepository.get(this@BudgetDetailActivity).delete(budget.id)
                finish()
            }
        }
    }

    /**
     * 明细长按：原版 BudgetDetailActivity extends DetailListActivity，继承完整动态菜单
     * （account/vm/b.u(activity, detail, true, callback)）；「批量」在本页进入批量模式。
     */
    private fun showItemMenu(detail: DetailEntity) {
        DetailActions.show(
            this,
            detail,
            onBatch = { if (::batchBars.isInitialized) batchBars.enter(detail) }
        ) {
            if (!isFinishing && !isDestroyed) lifecycleScope.launch { load() }
        }
    }

    /** 底部批量操作条（原版继承自 DetailListActivity 的 mBatchUiHelper）。 */
    private fun setupBatchBars() {
        DetailBatchBars(
            this,
            binding.layoutEdit,
            adapter,
            { adapter.details() },
            { bookId },
            { lifecycleScope.launch { load() } },
            onChrome = { inBatch ->
                binding.fab.visibility = if (inBatch) View.GONE else View.VISIBLE
            }
        ).also {
            batchBars = it
            it.setup()
        }
    }

    override fun onBackPressedCompat(): Boolean {
        if (::batchBars.isInitialized && batchBars.selectionMode) {
            batchBars.exit()
            return true
        }
        return super.onBackPressedCompat()
    }

    // ---------------- 数据 ----------------

    private fun load() {
        if (budgetId <= 0L) {
            finish()
            return
        }
        lifecycleScope.launch {
            val repository = BudgetRepository.get(this@BudgetDetailActivity)
            val budget = repository.find(budgetId)
            if (budget == null) {
                finish()
                return@launch
            }
            entity = budget
            detailType = budget.detailType
            (findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar))?.title = budget.name

            val startDay = settings.monthStartDay
            val weekDay = settings.weekStartDay
            val range = BudgetPeriod.effectiveRange(budget, year, month, startDay, weekDay)
            val all = repository.matchedDetails(bookId, budget, year, month, startDay, weekDay)
            val used = BudgetCalc.speedingOf(all, budget, range.start, range.end)
            val summary = BudgetCalc.summaryWith(
                item = budget,
                used = used,
                year = year,
                month = month,
                monthStartDay = startDay,
                weekStartDay = weekDay
            )

            val matched = all.filter { matches(it, budget, range.start, range.end) }
            val groups = DetailGrouping.build(matched, DetailGrouping.SORT_DATE_DESC)

            val db = AppDatabase.get(this@BudgetDetailActivity)
            adapter.renderer.accountNames = db.accountDao().all().associate { it.id to it.name }
            adapter.renderer.subCategoryIcons = db.subCategoryDao().all().associate { it.id to it.icon }

            val todayStart = DateUtils.dayStart(System.currentTimeMillis())
            val day = 24L * 60L * 60L * 1000L
            val todayUsed = BudgetCalc.speedingOf(all, budget, todayStart, todayStart + day)
            ui = BudgetDetailUi(
                summary = summary.toBudgetSummary(),
                detailType = budget.detailType,
                todayUsed = todayUsed,
                dayRemain = BudgetPeriod.dayRemain(summary.start, summary.end),
                dayPassed = dayPassed(summary.start, summary.end),
                dateText = BudgetPeriod.formatRange(summary.start, summary.end)
            )
            adapter.submit(groups)
            if (::batchBars.isInitialized && batchBars.selectionMode) batchBars.update()
            renderEmpty(matched.isEmpty())
        }
    }

    private var ui: BudgetDetailUi = BudgetDetailUi()

    /** 单项预算汇总 → 通用汇总（详情头部只需要金额与周期）。 */
    private fun BudgetItemSummary.toBudgetSummary(): BudgetSummary = BudgetSummary(
        total = total,
        used = used,
        remain = remain,
        progress = progress,
        start = start,
        end = end,
        periodTitle = dateText
    )

    /** 命中预算的明细（口径与 [BudgetCalc.speedingOf] 一致）。 */
    private fun matches(
        detail: DetailEntity,
        item: BudgetItemEntity,
        start: Long,
        end: Long
    ): Boolean {
        if (detail.isDelete || detail.isPre) return false
        if (detail.time < start || detail.time >= end) return false
        if (detail.bx != DetailEntity.BX_NONE || detail.isReimbursement) return false
        val typeOk = if (item.detailType == BudgetCalc.DETAIL_TYPE_BALANCE) {
            detail.detailType == DetailEntity.TYPE_INCOME || detail.detailType == DetailEntity.TYPE_SPEEDING
        } else {
            detail.detailType == item.detailType
        }
        if (!typeOk) return false
        if (item.itemTypes.isNotEmpty() && detail.itemTypeId !in item.itemTypes) return false
        if (item.accounts.isNotEmpty() && detail.accountId !in item.accounts) return false
        if (item.shops.isNotEmpty() && detail.shopId !in item.shops) return false
        if (item.tags.isNotEmpty() && detail.tagIds.none { it in item.tags }) return false
        if (item.members.isNotEmpty() && BudgetCalc.memberSharesOf(detail).keys.none { it in item.members }) return false
        return true
    }

    private fun dayPassed(start: Long, end: Long): Int {
        val now = System.currentTimeMillis()
        val last = Math.min(now, if (end > start) end - 1 else end)
        val day = 24L * 60L * 60L * 1000L
        val diff = ((DateUtils.dayStart(last) - DateUtils.dayStart(start)) / day).toInt()
        return Math.max(1, diff + 1)
    }

    /**
     * 原版 main/budget/BudgetDetailActivity.java:32-63 把预算头部作为列表头并禁用空视图
     * （emptyLayout GONE、setEmptyView(null)），空列表时头部依旧可见，因此这里不再切换空态。
     */
    private fun renderEmpty(@Suppress("UNUSED_PARAMETER") empty: Boolean) {
        binding.rvList.visibility = View.VISIBLE
        binding.emptyLayout.visibility = View.GONE
    }

    // ---------------- 头部绑定 ----------------

    private fun bindHeader(header: dev.shoreninth.rine.databinding.BudgetDetailHeaderBinding) {
        val data = ui
        val active = entity?.isRepeat == true || System.currentTimeMillis() in data.summary.start until data.summary.end
        val days = daysInclusive(data.summary.start, data.summary.end)
        header.root.setContent {
            LedgerTheme {
                BudgetOverview(data, days, active,
                    edit = { entity?.let { BudgetEditActivity.start(this, it.id) } },
                    transfer = {
                        if (data.summary.used < data.summary.total) {
                            entity?.let { BudgetTransferActivity.start(this, it.id) }
                        } else extraToast(this, getString(R.string.budget_transfer_tip_none))
                    },
                    chart = ::openChart)
            }
        }
    }

    /** 周期总天数（含首尾，原版 m.j(start,end)）。 */
    private fun daysInclusive(start: Long, end: Long): Int {
        if (end <= start) return 1
        val day = 24L * 60L * 60L * 1000L
        // summary.end 是 exclusive，原版 m.j(start,end) 含首尾，先退到 end-1
        val last = end - 1
        val diff = ((DateUtils.dayStart(last) - DateUtils.dayStart(start)) / day).toInt()
        return Math.max(1, diff + 1)
    }

    override fun onResume() {
        super.onResume()
        if (firstResume) {
            firstResume = false
            return
        }
        if (::adapter.isInitialized) load()
    }

    companion object {
        private const val EXTRA_BUDGET_ID = "init_budget"
        private const val MENU_DELETE = 0x3001
        private const val MENU_DELETE_ORDER = 130

        /** 预算详情入口（原版 BudgetDetailActivity.startForBudget(ctx, budgetId)）。 */
        fun startForBudget(context: Context, budgetId: Long) {
            val intent = Intent(context, BudgetDetailActivity::class.java)
                .putExtra(EXTRA_BUDGET_ID, budgetId)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 预算页/首页预算卡通用入口。 */
        fun start(context: Context, budgetId: Long) {
            startForBudget(context, budgetId)
        }
    }
}
