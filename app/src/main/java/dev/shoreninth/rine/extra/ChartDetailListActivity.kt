package dev.shoreninth.rine.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.widget.SearchView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.chart.ChartAggregator
import dev.shoreninth.rine.chart.ChartBudgetFilter
import dev.shoreninth.rine.chart.ChartConditions
import dev.shoreninth.rine.chart.ChartDimension
import dev.shoreninth.rine.chart.ChartListActivity
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.detail.DetailVisibility
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListActivityBinding
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.DetailBatchBars
import dev.shoreninth.rine.detail.DetailGrouping
import dev.shoreninth.rine.detail.DetailListAdapter
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.launch
import java.util.Calendar

// 原版 AppConfigEntity hide_tag_none / hide_shop_none（与 ChartListActivity / ChartFragment 同 key）
private const val FLAG_HIDE_TAG_NONE = "hide_tag_none"
private const val FLAG_HIDE_SHOP_NONE = "hide_shop_none"

/**
 * 报表钻取明细（原版 chart/ChartDetailListActivity，复用 detail_list_activity.xml）。
 *
 * 原版继承 DetailListActivity 并复用父类的分组列表；新工程的 DetailListActivity 是封闭实现，
 * 因此本页直接用 [DetailListAdapter]（统计卡 + 日分组 + 明细行）重画同样的列表。
 *
 * 入参（[ChartDetailParams]）：
 * - title / detailType（0 支出 1 收入 -1 不限）；
 * - 时间区间 [start, end)；
 * - 维度过滤 dimension + filterName（类别 / 标签 / 角色 / 商家 / 账户）；
 * - 类别 id（typeId / itemTypeId）直连过滤。
 *
 * 菜单「逐月统计」→ [ChartListActivity]（原版 ChartDetailListActivity.startChart）。
 */
class ChartDetailListActivity : BaseActivity() {

    private lateinit var binding: DetailListActivityBinding
    private lateinit var adapter: DetailListAdapter
    private lateinit var batchBars: DetailBatchBars
    private var loadedDetails: List<DetailEntity> = emptyList()

    private var params: ChartDetailParams = ChartDetailParams()
    private var sortType: Int = DetailGrouping.SORT_DATE_DESC
    private var keyword: String = ""
    private var bookId: Long = 0L

    private val settings: Settings get() = Settings.get(this)

    override fun initContentView() {
        binding = DetailListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        params = ChartDetailParams.fromIntent(intent)
        bookId = params.bookId.takeIf { it > 0L } ?: extraBookId(this)

        setupToolbar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.inflateMenu(R.menu.activity_menu_chart_detail)
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_line_chart) {
                openChart()
                true
            } else {
                false
            }
        }
        // 原版 DetailListActivity.java:94-118：钻取页沿用明细页的搜索（备注/类别/标签/商家/金额）
        binding.toolbar.inflateMenu(R.menu.activity_menu_detail_list)
        val searchView = binding.toolbar.menu.findItem(R.id.action_search)?.actionView as? SearchView
        searchView?.apply {
            queryHint = getString(R.string.action_search)
            setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?): Boolean = false

                override fun onQueryTextChange(newText: String?): Boolean {
                    keyword = newText.orEmpty()
                    load()
                    return true
                }
            })
        }
        // 钻取范围固定在报表条件内，「全局搜索」不适用
        binding.toolbar.menu.findItem(R.id.action_search_all)?.isVisible = false
        // 走 supportActionBar 设标题：onCreate 里直接改 toolbar.title 会被 onPostCreate 的 Activity label 覆盖
        setActionBarTitle(params.title.ifEmpty { getString(R.string.menu_chart) })

        binding.layoutTime.visibility = View.GONE
        binding.layoutEdit.root.visibility = View.GONE
        binding.customBottomLayout.visibility = View.GONE

        adapter = DetailListAdapter(
            onItemClick = { detail ->
                if (::batchBars.isInitialized && batchBars.selectionMode) {
                    adapter.toggleSelect(detail)
                } else {
                    openDetail(detail)
                }
            },
            // 原版 ChartDetailListActivity extends DetailListActivity：长按弹完整动态菜单
            onItemLongClick = { detail ->
                DetailActions.show(
                    this,
                    detail,
                    onBatch = { if (::batchBars.isInitialized) batchBars.enter(detail) }
                ) { load() }
            },
            onStatsClick = { _ -> openChart() },
            onSortClick = { anchor -> showSortPopup(anchor) }
        )
        adapter.listTitle = params.title
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.itemAnimator = null
        binding.rvList.adapter = adapter
        setupBatchBars()
        binding.emptyView.setText(emptyTipRes())
        binding.emptyLayout.visibility = View.GONE

        binding.fab.setOnClickListener {
            startActivity(Intent(this, DetailCreateActivity::class.java))
        }
        // 原版 DetailListActivity.java:350：长按 FAB 语音记账（与明细页一致）
        binding.fab.setOnLongClickListener {
            dev.shoreninth.rine.voice.VoiceEntryActivity.start(this)
            true
        }

        load()
    }

    private fun openDetail(detail: DetailEntity) {
        dev.shoreninth.rine.detail.DetailOpen.open(this, detail)
    }

    /** 批量操作条（原版继承自 DetailListActivity 的 mBatchUiHelper）。 */
    private fun setupBatchBars() {
        DetailBatchBars(
            this,
            binding.layoutEdit,
            adapter,
            { loadedDetails },
            { bookId },
            { load() },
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

    /**
     * 排序弹窗（对齐明细页 DetailListActivity.showSortPopup）：点击「排序」行弹出
     * 按金额/日期等排序方式，切换后重新加载。
     */
    private fun showSortPopup(anchor: View) {
        val labels = resources.getStringArray(R.array.detail_list_sort)
        val popup = android.widget.PopupMenu(this, anchor, android.view.Gravity.RIGHT)
        labels.forEachIndexed { index, label ->
            popup.menu.add(0, 1000 + index, index, label)
        }
        popup.setOnMenuItemClickListener { item ->
            sortType = item.order
            load()
            true
        }
        popup.show()
    }

    /**
     * 「逐月统计」：原版 ChartDetailListActivity.startChart 固定切到「逐月」类型，
     * 并把明细页的起止日期一并带过去（不是沿用当前标题/当月）。
     */
    private fun openChart() {
        val start = if (params.start > 0L) params.start else defaultStart()
        val end = if (params.end > start) params.end else System.currentTimeMillis() + 1
        val cal = Calendar.getInstance()
        cal.timeInMillis = start
        val titleRes = if (params.detailType == DetailEntity.TYPE_INCOME) {
            R.string.chart_type_income_month
        } else {
            R.string.chart_type_speeding_month
        }
        ChartListActivity.start(
            context = this,
            title = getString(titleRes),
            detailType = params.detailType.takeIf { it >= 0 } ?: DetailEntity.TYPE_SPEEDING,
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH),
            dimension = params.dimension,
            filterName = params.filterName.takeIf { it.isNotEmpty() },
            conditions = params.conditions,
            dateType = dev.shoreninth.rine.chart.ChartPeriod.TYPE_CUSTOM,
            rangeStart = start,
            rangeEnd = end,
            bookIds = params.bookIds,
            from = 5
        )
    }

    // ---------------- 数据 ----------------

    private fun load() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@ChartDetailListActivity)
            val start = if (params.start > 0L) params.start else defaultStart()
            val end = if (params.end > start) params.end else System.currentTimeMillis() + 1
            // 开启多账本时下钻仍沿用报表首页的统计范围
            val all = if (params.bookIds.size > 1) {
                db.detailDao().listRangeBooks(params.bookIds, start, end)
            } else {
                db.detailDao().listRange(bookId, start, end)
            }
            val aggregator = ChartAggregator(
                context = this@ChartDetailListActivity,
                memberNames = db.memberDao().all().associate { it.id to it.name },
                accountNames = db.accountDao().all().associate { it.id to it.name },
                // 原版 AppConfigEntity hide_tag_none / hide_shop_none：开启「不显示无标签/无商家」时
                // 明细钻取同样要排除，否则报表首页与钻取页笔数/合计不一致。
                hideTagNone = settings.flag(FLAG_HIDE_TAG_NONE),
                hideShopNone = settings.flag(FLAG_HIDE_SHOP_NONE)
            )
            val list = all.filter { matches(it, aggregator) && matchesKeyword(it) && !isHiddenEmpty(it) }
            val days = DetailGrouping.daysOf(start, end)
            val groups = DetailGrouping.build(list, sortType)
            val stats = DetailGrouping.stats(list, days > 1, days, sortText(list.size))

            adapter.renderer.accountNames = db.accountDao().all().associate { it.id to it.name }
            adapter.renderer.subCategoryIcons = db.subCategoryDao().all().associate { it.id to it.icon }
            loadedDetails = list
            adapter.submit(groups, stats)
            if (::batchBars.isInitialized && batchBars.selectionMode) batchBars.update()
            renderEmpty(list.isEmpty())
        }
    }

    private fun matches(detail: DetailEntity, aggregator: ChartAggregator): Boolean {
        if (detail.isDelete) return false
        if (detail.isPre) return false
        if (!DetailVisibility.isVisible(detail, settings.hideSystemType)) return false
        // 原版 detail/vm/i.java:136-146 / :213-230（ChartListViewModel.createSearchModel 的 A/B）：
        // 未设报销筛选时只列非报销（bx=0）；预算报表入口（from=1）排除不计入预算、保留不计入收支；
        // 其余入口排除不计入收支。
        if (detail.bx != DetailEntity.BX_NONE) return false
        if (params.from == 1) {
            if (detail.isReimbursement) return false
        } else if (detail.isNotInclude) {
            return false
        }
        if (params.budgetFilter?.matches(detail) == false) return false
        if (params.detailType >= 0 && detail.detailType != params.detailType) return false
        if (params.typeId > 0L && detail.typeId != params.typeId) return false
        if (params.itemTypeId > 0L && detail.itemTypeId != params.itemTypeId) return false
        if (params.conditions.isNotEmpty()) {
            if (params.conditions.any { (dimension, name) -> !aggregator.matches(detail, dimension, name) }) {
                return false
            }
        } else {
            val dimension = params.dimension
            val name = params.filterName
            if (dimension != null && name.isNotEmpty()) {
                if (!aggregator.matches(detail, dimension, name)) return false
            }
        }
        return true
    }

    /** 原版 detail/DetailListActivity.matches(detail, keyword) 的同口径搜索。 */
    private fun matchesKeyword(detail: DetailEntity): Boolean {
        val kw = keyword.trim()
        if (kw.isEmpty()) return true
        return listOfNotNull(
            detail.itemTypeName,
            detail.typeName,
            detail.remark,
            detail.tagName,
            detail.shopName,
            detail.amount.toString()
        ).any { it.contains(kw, ignoreCase = true) }
    }

    /** 原版 AppConfigEntity hide_tag_none / hide_shop_none：钻取页同样剔除。 */
    private fun isHiddenEmpty(detail: DetailEntity): Boolean =
        (settings.flag(FLAG_HIDE_TAG_NONE) && detail.tagName.isNullOrBlank()) ||
            (settings.flag(FLAG_HIDE_SHOP_NONE) && detail.shopName.isNullOrBlank())

    private fun defaultStart(): Long {
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), 1, 0, 0, 0)
        return cal.timeInMillis
    }

    private fun sortText(count: Int): String {
        val labels = resources.getStringArray(R.array.detail_list_sort)
        val label = labels.getOrElse(sortType) { labels.firstOrNull().orEmpty() }
        return getString(R.string.detail_sort_amount, count) + " " + label
    }

    private fun renderEmpty(empty: Boolean) {
        binding.rvList.visibility = if (empty) View.GONE else View.VISIBLE
        binding.emptyLayout.visibility = if (empty) View.VISIBLE else View.GONE
    }

    /** 空态文案按维度区分（原版 chart_detail_empty_tip_*）。 */
    private fun emptyTipRes(): Int = when (params.dimension) {
        ChartDimension.MEMBER -> R.string.chart_detail_empty_tip_member
        ChartDimension.ACCOUNT -> R.string.chart_detail_empty_tip_account
        ChartDimension.TAG -> R.string.chart_detail_empty_tip_tag
        ChartDimension.SHOP -> R.string.chart_detail_empty_tip_shop
        ChartDimension.TYPE -> R.string.chart_detail_empty_tip_group
        else -> R.string.chart_detail_empty_tip
    }

    companion object {
        /** 打开「报表钻取明细」；返回 false 表示参数非法（原版通过 Params 判定）。 */
        fun start(context: Context, params: ChartDetailParams) {
            val intent = Intent(context, ChartDetailListActivity::class.java)
            params.putTo(intent)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 常用重载：按类别钻取（报表页点击某个分类）。 */
        fun startForType(
            context: Context,
            title: String,
            detailType: Int,
            start: Long,
            end: Long,
            typeId: Long,
            itemTypeId: Long = 0L
        ) {
            start(context, ChartDetailParams(
                title = title,
                detailType = detailType,
                start = start,
                end = end,
                typeId = typeId,
                itemTypeId = itemTypeId
            ))
        }
    }
}

/**
 * 报表钻取明细的入参（原版 ChartDetailListActivity.Params：a=showChart b=speeding d=...
 * 这里按实际需要展开成可读字段）。
 */
data class ChartDetailParams(
    val title: String = "",
    /** 0 支出 / 1 收入 / -1 不限 */
    val detailType: Int = DetailEntity.TYPE_SPEEDING,
    val start: Long = 0L,
    val end: Long = 0L,
    val dimension: ChartDimension? = null,
    val filterName: String = "",
    /** 多维过滤条件（报表下钻时可能叠加「大类=餐饮 + 小类=晚餐」）。 */
    val conditions: List<Pair<ChartDimension, String>> = emptyList(),
    val typeId: Long = 0L,
    val itemTypeId: Long = 0L,
    val bookId: Long = 0L,
    /** 报表首页的统计范围（多本 / 全部账本）；空或单本时按 bookId 查。 */
    val bookIds: List<Long> = emptyList(),
    /** 报表页入口来源（原版 ChartListViewModel.mFrom）；1=预算报表，钻取时沿用 A/B 过滤口径。 */
    val from: Int = 0,
    /** 预算报表过滤范围（原版透传的 DetailFilterModel 预算字段）。 */
    val budgetFilter: ChartBudgetFilter? = null
) {

    fun putTo(intent: Intent) {
        intent.putExtra(EXTRA_TITLE, title)
        intent.putExtra(EXTRA_DETAIL_TYPE, detailType)
        intent.putExtra(EXTRA_START, start)
        intent.putExtra(EXTRA_END, end)
        intent.putExtra(EXTRA_DIMENSION, dimension?.name ?: "")
        intent.putExtra(EXTRA_FILTER_NAME, filterName)
        intent.putExtra(EXTRA_CONDITIONS, ChartConditions.encode(conditions))
        intent.putExtra(EXTRA_TYPE_ID, typeId)
        intent.putExtra(EXTRA_ITEM_TYPE_ID, itemTypeId)
        intent.putExtra(EXTRA_BOOK_ID, bookId)
        intent.putExtra(EXTRA_BOOK_IDS, bookIds.toLongArray())
        intent.putExtra(EXTRA_FROM, from)
        intent.putExtra(EXTRA_BUDGET_FILTER, budgetFilter?.encode())
    }

    companion object {
        private const val EXTRA_TITLE = "init"
        private const val EXTRA_DETAIL_TYPE = "init2"
        private const val EXTRA_START = "init3"
        private const val EXTRA_END = "init4"
        private const val EXTRA_DIMENSION = "init5"
        private const val EXTRA_FILTER_NAME = "init6"
        private const val EXTRA_CONDITIONS = "init10"
        private const val EXTRA_TYPE_ID = "init7"
        private const val EXTRA_ITEM_TYPE_ID = "init8"
        private const val EXTRA_BOOK_ID = "init9"
        private const val EXTRA_BOOK_IDS = "init11"
        private const val EXTRA_FROM = "init12"
        private const val EXTRA_BUDGET_FILTER = "init13"

        fun fromIntent(intent: Intent?): ChartDetailParams {
            if (intent == null) return ChartDetailParams()
            return ChartDetailParams(
                title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, DetailEntity.TYPE_SPEEDING),
                start = intent.getLongExtra(EXTRA_START, 0L),
                end = intent.getLongExtra(EXTRA_END, 0L),
                dimension = ChartDimension.ofName(intent.getStringExtra(EXTRA_DIMENSION)),
                filterName = intent.getStringExtra(EXTRA_FILTER_NAME).orEmpty(),
                conditions = ChartConditions.decode(intent.getStringExtra(EXTRA_CONDITIONS)),
                typeId = intent.getLongExtra(EXTRA_TYPE_ID, 0L),
                itemTypeId = intent.getLongExtra(EXTRA_ITEM_TYPE_ID, 0L),
                bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L),
                bookIds = intent.getLongArrayExtra(EXTRA_BOOK_IDS)?.toList().orEmpty(),
                from = intent.getIntExtra(EXTRA_FROM, 0),
                budgetFilter = ChartBudgetFilter.decode(intent.getStringExtra(EXTRA_BUDGET_FILTER))
            )
        }
    }
}
