package dev.shoreninth.rine.chart

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.ChartSummaryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.data.repo.MonthData
import dev.shoreninth.rine.databinding.ChartFragmentBinding
import dev.shoreninth.rine.databinding.ChartFragmentSummaryBinding
import dev.shoreninth.rine.detail.DetailDatePickerDialog
import dev.shoreninth.rine.detail.widget.SwipeFrameLayout
import dev.shoreninth.rine.main.MainActivity
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.ui.ledgerContent
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 报表首页（原版 chart/ChartFragment + ChartViewModel）。
 *
 * 按用户设置的顺序显示四张卡片：
 * 支出报表（分类饼图 + 逐月折线）、收入报表、对比统计（横向柱状 + 收支差折线）、报表小结。
 * 数据口径与原版一致：只统计未删除、非预记账、计入收支的明细，金额取本位币 amount。
 */
class ChartFragment : XxFragment<ChartFragmentBinding>() {

    private lateinit var db: AppDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var settings: Settings

    private lateinit var expenseCard: ComposeView
    private lateinit var incomeCard: ComposeView
    private lateinit var balanceCard: ComposeView
    private lateinit var summaryBinding: ChartFragmentSummaryBinding
    private var loadJob: Job? = null
    private var expenseDimension by mutableStateOf(ChartDimension.ITEM_TYPE)
    private var incomeDimension by mutableStateOf(ChartDimension.ITEM_TYPE)

    /** 报表时间维度：月账单 / 年账单 / 自定义区间（原版 ChartViewModel.dateType）。 */
    private var period by mutableStateOf(ChartPeriod(ChartPeriod.TYPE_MONTH, 0L, 0L))
    private var bookId: Long = 0L
    private var books by mutableStateOf<List<AccountBookEntity>>(emptyList())
    // -1 表示全部账本。保留原始选择，统计时再展开为实际 id。
    private var selectedBooks by mutableStateOf<List<Long>>(emptyList())
    private var chartScope: List<Long> = emptyList()

    /** 已装配到 contentLayout 的卡片顺序，用于 onResume 比对是否需要重排。 */
    private var appliedCardOrder: List<Int> = emptyList()

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): ChartFragmentBinding =
        ChartFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(requireContext())
        repository = LedgerRepository(db)
        settings = Settings.get(requireContext())
        bookId = settings.currentBookId

        val now = Calendar.getInstance()
        period = ChartPeriod.ofMonth(
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH),
            settings.monthStartDay
        )

        setupContentCards()
        setupToolbar()
        setupSummaryCard()
    }

    // 卡片装配

    private fun setupContentCards() {
        val inflater = layoutInflater
        expenseCard = ComposeView(requireContext())
        incomeCard = ComposeView(requireContext())
        balanceCard = ComposeView(requireContext())
        summaryBinding = ChartFragmentSummaryBinding.inflate(inflater, binding.contentLayout, false)

        applyCardOrder()
    }

    /** 原版 ChartHomeSettingActivity 的卡片顺序（0 支出 / 1 收入 / 2 结余 / 3 小结）。 */
    private fun pendingCardOrder(): List<Int> =
        dev.shoreninth.rine.extra.ExtraPrefs(requireContext()).chartCardOrder()
            .filter { it != 3 || settings.chartSummary }
            .ifEmpty { listOf(0, 1, 2) }

    /**
     * 按设置的顺序重新装配四张卡片。
     *
     * 原版改完顺序会发 `p4.f`，ChartFragment.onEventChartOrderChangedEvent 直接
     * `initContentLayout(false)` 重建，不用退出报表页；这里 onResume 比对顺序后重排，
     * 达到同样的即时生效（卡片实例复用，监听不丢）。
     */
    private fun applyCardOrder() {
        val contentMargin = resources.getDimensionPixelSize(R.dimen.content_margin)
        val cardMargin = resources.getDimensionPixelSize(R.dimen.card_margin)
        val cards = mapOf(
            0 to expenseCard,
            1 to incomeCard,
            2 to balanceCard,
            3 to summaryBinding.root
        )
        val order = pendingCardOrder()
        appliedCardOrder = order
        binding.contentLayout.removeAllViews()
        var index = 0
        order.forEach { key ->
            val card = cards[key] ?: return@forEach
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginStart = contentMargin
            lp.marginEnd = contentMargin
            lp.topMargin = if (index == 0) contentMargin / 2 else cardMargin
            // 原版卡片之间只靠 topMargin 拉开，最后一张不留底部间距（q2/j.java:93-100）
            lp.bottomMargin = 0
            binding.contentLayout.addView(card, lp)
            index++
        }
    }

    // 工具栏 / 月份

    private fun setupToolbar() {
        binding.toolbar.ledgerContent {
            ChartHeader(
                period = period, books = books, selection = selectedBooks,
                onMenu = { (activity as? MainActivity)?.openDrawer() },
                onDate = ::showDatePicker, onShift = ::shiftPeriod, onSelect = ::applyChartScope
            )
        }
        binding.periodSwipe.setOnSwipeListener(object : SwipeFrameLayout.OnSwipeListener {
            override fun onSwipeRight() = shiftPeriod(-1)
            override fun onSwipeLeft() = shiftPeriod(1)
        })
    }

    private fun applyChartScope(id: Long) {
        val targetBook = bookId
        viewLifecycleOwner.lifecycleScope.launch {
            val book = db.accountBookDao().find(targetBook) ?: return@launch
            db.accountBookDao().update(book.copy(chartBooks = listOf(id)))
            if (bookId == targetBook) load()
        }
    }

    private suspend fun resolveScope(): List<Long> {
        books = db.accountBookDao().all()
        val book = books.find { it.id == bookId }
        selectedBooks = book?.chartBooks?.takeIf { it.isNotEmpty() } ?: listOf(bookId)
        return if (selectedBooks == listOf(-1L)) books.map { it.id } else selectedBooks
    }

    /**
     * 原版 ChartFragment 点标题 → widget/datepicker/DetailDatePickerDialog：
     * 月账单 / 年账单 / 自定义区间三种粒度（原版 ChartViewModel.dateType）。
     */
    private fun showDatePicker() {
        val pickedEnd = if (period.end > period.start) period.end - 1 else period.end
        val year = if (period.year > 0) period.year else Calendar.getInstance().get(Calendar.YEAR)
        DetailDatePickerDialog.show(
            requireActivity(),
            period.type,
            year,
            period.month,
            period.start,
            pickedEnd
        ) { mode, pickedYear, pickedMonth, start, end ->
            period = when (mode) {
                ChartPeriod.TYPE_YEAR -> ChartPeriod.ofYear(pickedYear, settings.monthStartDay)
                ChartPeriod.TYPE_CUSTOM -> ChartPeriod.ofCustomPicked(start, end)
                else -> ChartPeriod.ofMonth(pickedYear, pickedMonth, settings.monthStartDay)
            }
            load()
        }
    }

    private fun shiftPeriod(offset: Int) {
        if (period.isCustom) return
        period = period.shift(offset, settings.monthStartDay)
        load()
    }

    private fun renderCharts(data: MonthData, trend: List<TrendPoint>, aggregator: ChartAggregator) {
        val days = if (period.start > 0L) countedDays(data) else null
        val months = if (period.type == ChartPeriod.TYPE_YEAR) averageMonths() else null
        val hidden = settings.hideAmount
        val redExpense = settings.amountColorRed
        val dimensions = ChartDimension.TAB_ORDER.filterNot {
            when (it) {
                ChartDimension.TAG -> settings.hideTag
                ChartDimension.MEMBER -> settings.hideMember
                ChartDimension.SHOP -> settings.hideShop
                else -> false
            }
        }
        val incomeDimensions = if (settings.showIncomeBig) dimensions else dimensions - ChartDimension.ITEM_TYPE
        if (expenseDimension !in dimensions) expenseDimension = dimensions.first()
        if (incomeDimension !in incomeDimensions) incomeDimension = incomeDimensions.first()

        fun bindFlow(card: ComposeView, expense: Boolean): Double {
            val type = if (expense) DetailEntity.TYPE_SPEEDING else DetailEntity.TYPE_INCOME
            val items = ChartAggregator.included(data.details, type)
            val total = items.sumOf(aggregator::countedAmount)
            val palette = ChartStyles.pieColors(card.context, expense == redExpense)
            val monthly = trend.map { if (expense) it.expense else it.income }
            card.ledgerContent {
                val dimension = if (expense) expenseDimension else incomeDimension
                val slices = remember(aggregator, dimension) {
                    val groups = aggregator.slices(items, type, dimension)
                    ChartAggregator.topSlices(groups, PIE_TOP_COUNT, card.context.getString(R.string.other))
                }
                FlowReport(
                    expense = expense, dimensions = if (expense) dimensions else incomeDimensions,
                    selected = dimension, slices = slices, palette = palette, hidden = hidden,
                    count = items.size, daily = days?.let { total / it },
                    trend = trend, values = monthly, averageMonths = months,
                    onSelect = { if (expense) expenseDimension = it else incomeDimension = it },
                    onBreakdown = { openList(type, dimension) },
                    onTrend = { openList(type, dimension, if (expense) ChartType.SPEEDING_MONTH else ChartType.INCOME_MONTH) }
                )
            }
            return total
        }
        val expense = bindFlow(expenseCard, true)
        val income = bindFlow(incomeCard, false)
        balanceCard.ledgerContent {
            BalanceReport(
                income = income, expense = expense, daily = days?.let { (income - expense) / it },
                hidden = hidden, redExpense = redExpense, trend = trend, averageMonths = months,
                onBreakdown = { openList(TYPE_ALL, null, ChartType.BALANCE_DAY) },
                onTrend = { openList(TYPE_ALL, null, ChartType.BALANCE) }
            )
        }
    }

    private fun averageMonths(): Int {
        val today = Calendar.getInstance()
        val year = Calendar.getInstance().apply { timeInMillis = period.end - 1 }.get(Calendar.YEAR)
        return if (year < today.get(Calendar.YEAR)) 12 else today.get(Calendar.MONTH) + 1
    }

    // 报表小结

    private fun setupSummaryCard() {
        renderSummary()
        val listener = View.OnClickListener { editSummary() }
        summaryBinding.tvAddSummary.setOnClickListener(listener)
        summaryBinding.layoutSummary.setOnClickListener(listener)
    }

    /**
     * 小结 key = 报表标题（原版 ChartViewModel.getTitle()：月 yyyy-MM、年 yyyy），
     * 一个账本一个时间段一条（原版 ChartViewModel.loadChartSummary 按 key + bookId 查）。
     * 自定义区间没有标题可言，原版此时不加载小结，返回 null。
     */
    private fun summaryKey(): String? = period.summaryKey()

    /** 原版 updateChartSummary：有正文显示总结、没有则显示「添加小结」。 */
    private fun renderSummary() {
        val key = summaryKey()
        // 原版 loadChartSummary 只在 book.length == 1 时加载小结；合并多本或全部账本时不显示
        if (key == null || chartScope.size != 1) {
            summaryBinding.tvAddSummary.visibility = View.GONE
            summaryBinding.layoutSummary.visibility = View.GONE
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            // 原版 ChartViewModel.loadChartSummary 用 getBook()（chartBooks 的第一本），不是当前账本
            val targetBookId = chartScope.firstOrNull() ?: bookId
            val entity = db.chartSummaryDao().findByKey(key, targetBookId)
            if (!isAdded || view == null || summaryKey() != key || chartScope.singleOrNull() != targetBookId) return@launch
            val text = entity?.value.orEmpty()
            val hasText = text.isNotEmpty()
            summaryBinding.tvAddSummary.visibility = if (hasText) View.GONE else View.VISIBLE
            summaryBinding.layoutSummary.visibility = if (hasText) View.VISIBLE else View.GONE
            if (hasText) summaryBinding.tvSummary.text = text
        }
    }

    /** 原版 chart.ChartSummaryDialog：整屏底部弹窗编辑，保存后写库并刷新卡片。 */
    private fun editSummary() {
        val currentKey = summaryKey() ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val key = currentKey
            // 与 renderSummary 一致：小结挂在 chartScope 的第一本账本上（原版 getBook()）
            val book = chartScope.firstOrNull() ?: bookId
            val existing = db.chartSummaryDao().findByKey(key, book)
                ?: ChartSummaryEntity(key = key, bookId = book)
            if (!isAdded || view == null) return@launch
            ChartSummarySheet.show(requireContext(), existing) { text ->
                viewLifecycleOwner.lifecycleScope.launch {
                    db.chartSummaryDao().put(
                        ChartSummaryEntity(
                            id = existing.id,
                            key = key,
                            value = text,
                            time = System.currentTimeMillis(),
                            bookId = book
                        )
                    )
                    renderSummary()
                }
            }
        }
    }

    // 快速切换账期时，仅让最新一次查询更新整页图表。
    private fun load() {
        val context = context ?: return
        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val startDay = settings.monthStartDay
            // 统计范围（原版 ChartViewModel.getBookList）：当前账本 / 指定账本 / 全部账本
            chartScope = resolveScope()
            val scope = chartScope
            val hideSystem = settings.hideSystemType
            val data = if (period.type == ChartPeriod.TYPE_MONTH) {
                repository.loadMonth(scope, period.year, period.month, startDay, hideSystem)
            } else {
                repository.loadRange(scope, period.start, period.end, hideSystem)
            }

            val memberNames = db.memberDao().all().associate { it.id to it.name }
            val accountNames = db.accountDao().all().associate { it.id to it.name }
            // 原版 ChartViewModel 的分组统计沿用报表设置里的「隐藏无标签/无商家」开关
            val aggregator = ChartAggregator(
                context,
                memberNames,
                accountNames,
                hideTagNone = settings.flag(FLAG_HIDE_TAG_NONE),
                hideShopNone = settings.flag(FLAG_HIDE_SHOP_NONE)
            )

            // 自定义区间的首尾可能只占账单月的一部分，曲线和饼图共用已筛选的明细。
            val months = period.trendMonths(TREND_MONTHS, startDay, data.dayGroups.lastOrNull()?.dayStart)
            val trend = months.map { (year, month) ->
                val (start, end) = DateUtils.monthRange(year, month, startDay)
                val rows = if (period.type == ChartPeriod.TYPE_MONTH && end <= data.start) {
                    repository.loadRange(scope, start, end, hideSystem).details
                } else {
                    data.dayGroups.filter { it.dayStart in start until end }.flatMap { it.items }
                }
                val expense = ChartAggregator.included(rows, DetailEntity.TYPE_SPEEDING).sumOf(aggregator::countedAmount)
                val income = ChartAggregator.included(rows, DetailEntity.TYPE_INCOME).sumOf(aggregator::countedAmount)
                TrendPoint(year, month, expense, income)
            }
            if (!isAdded || view == null) return@launch
            renderCharts(data, trend, aggregator)
            renderSummary()
        }
    }

    /** 统计天数：本月 1 日 ~ min(月末, 今天)。 */
    private fun countedDays(data: MonthData): Int {
        val last = minOf(data.end - 1, System.currentTimeMillis())
        if (last < data.start) return 1
        val startDay = DateUtils.dayStart(data.start)
        val endDay = DateUtils.dayStart(last)
        return ((endDay - startDay) / DAY_MILLIS).toInt() + 1
    }

    // 跳转

    private fun openList(
        detailType: Int,
        dimension: ChartDimension?,
        chartType: ChartType? = null
    ) {
        // 标题取「类型名」而不是维度名：收入首个 tab 在「收入大类」开关开/关时是「小类/类别」，
        // 对应同一个 ChartType.INCOME_ITEM，文案由它按开关解析（原版 ChartListActivity.initView）。
        val title = when {
            // 收支差没有维度，标题直接用类型名（日收支差 / 月收支差 / 年收支差）
            chartType != null -> chartType.titleOf(requireContext())
            dimension != null -> ChartType.entries
                .firstOrNull { it.detailType == detailType && it.dimensionFor(requireContext()) == dimension }
                ?.titleOf(requireContext())
                ?: getString(dimension.titleRes(detailType))

            detailType == DetailEntity.TYPE_INCOME -> getString(R.string.chart_income)
            detailType == DetailEntity.TYPE_SPEEDING -> getString(R.string.chart_speeding)
            else -> getString(R.string.chart_balance)
        }
        ChartListActivity.start(
            context = requireContext(),
            title = title,
            detailType = detailType,
            year = period.year,
            month = period.month,
            dimension = dimension,
            dateType = period.type,
            rangeStart = period.start,
            rangeEnd = period.end,
            bookIds = chartScope
        )
    }

    override fun onResume() {
        super.onResume()
        // 账本管理切换账本后，图表也要跟着切
        if (::repository.isInitialized) {
            bookId = Settings.get(requireContext()).currentBookId
        }
        if (::expenseCard.isInitialized && pendingCardOrder() != appliedCardOrder) {
            applyCardOrder()
        }
        onShow()
    }

    override fun onShow() {
        if (::repository.isInitialized) load()
    }

    companion object {
        /** 饼图最多展示的扇区数（其余合并为「其他」）。 */
        private const val PIE_TOP_COUNT = 4

        /** 逐月折线展示的月份数（原版非年模式为最近 6 个月）。 */
        private const val TREND_MONTHS = 6

        /** 表示「不限收支类型」的筛选值。 */
        const val TYPE_ALL = -1

        private const val DAY_MILLIS = 24L * 60 * 60 * 1000

        /** 报表设置里「隐藏无标签/无商家明细」的开关键（原版 AppConfig hide_tag_none / hide_shop_none）。 */
        private const val FLAG_HIDE_TAG_NONE = "hide_tag_none"
        private const val FLAG_HIDE_SHOP_NONE = "hide_shop_none"
    }
}
