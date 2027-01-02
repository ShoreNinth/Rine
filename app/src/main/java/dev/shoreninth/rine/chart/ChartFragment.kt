package dev.shoreninth.rine.chart

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.ComposeFragment
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.ChartSummaryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.data.repo.MonthData
import dev.shoreninth.rine.detail.DetailDatePickerDialog
import dev.shoreninth.rine.main.MainActivity
import dev.shoreninth.rine.ui.LedgerCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.abs

/**
 * 报表首页（原版 chart/ChartFragment + ChartViewModel）。
 *
 * MD3E 化：迁移 [ComposeFragment] + Compose `LazyColumn`，删除 `chart_fragment.xml` 与
 * `chart_fragment_summary.xml` 的布局依赖；卡片顺序按用户设置动态排列。
 * 按用户设置的顺序显示四张卡片：
 * 支出报表（分类饼图 + 逐月折线）、收入报表、对比统计（横向柱状 + 收支差折线）、报表小结。
 * 数据口径与原版一致：只统计未删除、非预记账、计入收支的明细，金额取本位币 amount。
 */
class ChartFragment : ComposeFragment() {

    private lateinit var db: AppDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var settings: Settings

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

    /** 卡片顺序与内容（0 支出 / 1 收入 / 2 结余 / 3 小结）。 */
    private var cardOrder by mutableStateOf<List<Int>>(emptyList())
    private var expenseCard by mutableStateOf<FlowCardData?>(null)
    private var incomeCard by mutableStateOf<FlowCardData?>(null)
    private var balanceCard by mutableStateOf<BalanceCardData?>(null)
    private var summaryVisible by mutableStateOf(false)
    private var showSummaryAdd by mutableStateOf(false)
    private var summaryText by mutableStateOf("")

    data class FlowCardData(
        val expense: Boolean,
        val dimensions: List<ChartDimension>,
        val selected: ChartDimension,
        val slices: List<PieSlice>,
        val palette: IntArray,
        val hidden: Boolean,
        val count: Int,
        val daily: Double?,
        val trend: List<TrendPoint>,
        val values: List<Double>,
        val averageMonths: Int?
    )

    data class BalanceCardData(
        val income: Double,
        val expense: Double,
        val daily: Double?,
        val hidden: Boolean,
        val redExpense: Boolean,
        val trend: List<TrendPoint>,
        val averageMonths: Int?
    )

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
        cardOrder = pendingCardOrder()
    }

    // ---------------- 页面组合 ----------------

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        Column(Modifier.fillMaxSize().background(colors.background)) {
            Box(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    var distance = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { distance = 0f },
                        onDragEnd = {
                            if (abs(distance) >= 36.dp.toPx()) shiftPeriod(if (distance > 0) -1 else 1)
                        }
                    ) { _, delta -> distance += delta }
                }
            ) {
                ChartHeader(
                    period = period, books = books, selection = selectedBooks,
                    onMenu = { (activity as? MainActivity)?.openDrawer() },
                    onDate = ::showDatePicker, onShift = ::shiftPeriod, onSelect = ::applyChartScope
                )
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                cardOrder.forEach { key ->
                    when (key) {
                        0 -> expenseCard?.let { data ->
                            item(key = "expense") {
                                FlowReport(
                                    expense = data.expense, dimensions = data.dimensions,
                                    selected = data.selected, slices = data.slices, palette = data.palette,
                                    hidden = data.hidden, count = data.count, daily = data.daily,
                                    trend = data.trend, values = data.values, averageMonths = data.averageMonths,
                                    onSelect = { expenseDimension = it },
                                    onBreakdown = { openList(DetailEntity.TYPE_SPEEDING, expenseDimension) },
                                    onTrend = {
                                        openList(
                                            DetailEntity.TYPE_SPEEDING, expenseDimension,
                                            ChartType.SPEEDING_MONTH
                                        )
                                    }
                                )
                            }
                        }
                        1 -> incomeCard?.let { data ->
                            item(key = "income") {
                                FlowReport(
                                    expense = data.expense, dimensions = data.dimensions,
                                    selected = data.selected, slices = data.slices, palette = data.palette,
                                    hidden = data.hidden, count = data.count, daily = data.daily,
                                    trend = data.trend, values = data.values, averageMonths = data.averageMonths,
                                    onSelect = { incomeDimension = it },
                                    onBreakdown = { openList(DetailEntity.TYPE_INCOME, incomeDimension) },
                                    onTrend = {
                                        openList(
                                            DetailEntity.TYPE_INCOME, incomeDimension,
                                            ChartType.INCOME_MONTH
                                        )
                                    }
                                )
                            }
                        }
                        2 -> balanceCard?.let { data ->
                            item(key = "balance") {
                                BalanceReport(
                                    income = data.income, expense = data.expense, daily = data.daily,
                                    hidden = data.hidden, redExpense = data.redExpense,
                                    trend = data.trend, averageMonths = data.averageMonths,
                                    onBreakdown = { openList(TYPE_ALL, null, ChartType.BALANCE_DAY) },
                                    onTrend = { openList(TYPE_ALL, null, ChartType.BALANCE) }
                                )
                            }
                        }
                        3 -> if (summaryVisible) {
                            item(key = "summary") { SummaryCard() }
                        }
                    }
                }
            }
        }
    }

    /** 报表小结卡（对应 chart_fragment_summary.xml）。 */
    @Composable
    private fun SummaryCard() {
        val colors = MaterialTheme.colorScheme
        LedgerCard(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = { editSummary() })
                    .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showSummaryAdd) {
                    Icon(
                        painterResource(R.drawable.ic_chart_summary), null,
                        Modifier.padding(end = 4.dp).size(20.dp), tint = colors.outline
                    )
                    Text(
                        stringResource(R.string.chart_summary_add),
                        color = colors.outline, fontSize = 14.sp
                    )
                } else {
                    Spacer(
                        Modifier.padding(end = 8.dp).size(18.dp)
                            .background(colorResource(R.color.pie_chart_3), androidx.compose.foundation.shape.CircleShape)
                    )
                    Text(
                        summaryText,
                        Modifier.weight(1f),
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // 卡片顺序

    /** 原版 ChartHomeSettingActivity 的卡片顺序（0 支出 / 1 收入 / 2 结余 / 3 小结）。 */
    private fun pendingCardOrder(): List<Int> =
        dev.shoreninth.rine.extra.ExtraPrefs(requireContext()).chartCardOrder()
            .filter { it != 3 || settings.chartSummary }
            .ifEmpty { listOf(0, 1, 2) }

    // 工具栏 / 月份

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

    /** 原版 ChartFragment 点标题 → widget/datepicker/DetailDatePickerDialog。 */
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
        val context = requireContext()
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

        fun buildFlow(expense: Boolean): Pair<FlowCardData, Double> {
            val type = if (expense) DetailEntity.TYPE_SPEEDING else DetailEntity.TYPE_INCOME
            val items = ChartAggregator.included(data.details, type)
            val total = items.sumOf(aggregator::countedAmount)
            val palette = ChartStyles.pieColors(context, expense == redExpense)
            val dims = if (expense) dimensions else incomeDimensions
            val selectedDim = if (expense) expenseDimension else incomeDimension
            val groups = aggregator.slices(items, type, selectedDim)
            val slices = ChartAggregator.topSlices(groups, PIE_TOP_COUNT, context.getString(R.string.other))
            val monthly = trend.map { if (expense) it.expense else it.income }
            return FlowCardData(
                expense = expense,
                dimensions = dims,
                selected = selectedDim,
                slices = slices,
                palette = palette,
                hidden = hidden,
                count = items.size,
                daily = days?.let { total / it },
                trend = trend,
                values = monthly,
                averageMonths = months
            ) to total
        }

        val (expenseData, expense) = buildFlow(true)
        val (incomeData, income) = buildFlow(false)
        expenseCard = expenseData
        incomeCard = incomeData
        balanceCard = BalanceCardData(
            income = income, expense = expense, daily = days?.let { (income - expense) / it },
            hidden = hidden, redExpense = redExpense, trend = trend, averageMonths = months
        )
    }

    private fun averageMonths(): Int {
        val today = Calendar.getInstance()
        val year = Calendar.getInstance().apply { timeInMillis = period.end - 1 }.get(Calendar.YEAR)
        return if (year < today.get(Calendar.YEAR)) 12 else today.get(Calendar.MONTH) + 1
    }

    // 报表小结

    /** 小结 key = 报表标题（原版 ChartViewModel.getTitle()：月 yyyy-MM、年 yyyy）。 */
    private fun summaryKey(): String? = period.summaryKey()

    /** 原版 updateChartSummary：有正文显示总结、没有则显示「添加小结」。 */
    private fun renderSummary() {
        val key = summaryKey()
        // 原版 loadChartSummary 只在 book.length == 1 时加载小结；合并多本或全部账本时不显示
        if (key == null || chartScope.size != 1) {
            summaryVisible = false
            showSummaryAdd = false
            summaryText = ""
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val targetBookId = chartScope.firstOrNull() ?: bookId
            val entity = db.chartSummaryDao().findByKey(key, targetBookId)
            if (!isAdded || view == null || summaryKey() != key || chartScope.singleOrNull() != targetBookId) return@launch
            val text = entity?.value.orEmpty()
            summaryVisible = true
            showSummaryAdd = text.isEmpty()
            summaryText = text
        }
    }

    /** 原版 chart.ChartSummaryDialog：整屏底部弹窗编辑，保存后写库并刷新卡片。 */
    private fun editSummary() {
        val currentKey = summaryKey() ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val key = currentKey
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
            val aggregator = ChartAggregator(
                context,
                memberNames,
                accountNames,
                hideTagNone = settings.flag(FLAG_HIDE_TAG_NONE),
                hideShopNone = settings.flag(FLAG_HIDE_SHOP_NONE)
            )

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
            cardOrder = pendingCardOrder()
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
        val title = when {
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
        if (::repository.isInitialized) {
            bookId = Settings.get(requireContext()).currentBookId
        }
        if (::settings.isInitialized && pendingCardOrder() != cardOrder) {
            cardOrder = pendingCardOrder()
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
