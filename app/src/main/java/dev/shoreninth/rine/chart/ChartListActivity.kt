package dev.shoreninth.rine.chart

import dev.shoreninth.rine.ui.chooseOne
import android.app.Activity
import dev.shoreninth.rine.ui.pickLedgerDate
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.DetailDatePickerDialog
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailVisibility
import dev.shoreninth.rine.extra.ChartDetailListActivity
import dev.shoreninth.rine.extra.ChartDetailParams
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.SearchFilterActivity
import dev.shoreninth.rine.ui.LedgerHeader
import dev.shoreninth.rine.ui.RoundAction
import dev.shoreninth.rine.ui.ledgerContent
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * 图表明细列表（原版 chart/ChartListActivity + ChartDetailListActivity 的逐月统计入口）。
 *
 * MD3E 化：迁移 [BaseActivity] + Compose 页面，删除 `chart_list_activity.xml`、
 * `chart_list_header.xml`、`chart_action_dialog.xml`、`chart_list_setting_dialog.xml`
 * 及三套 RecyclerView Adapter 的 ViewBinding 依赖；列表与弹层见 [ChartListCompose.kt]，
 * MPAndroidChart 环图通过 AndroidView 保留（Phase 0 决策：功能型库暂留）。
 *
 * 从报表首页的饼图扇区 / 图例 / 卡片进入，按「月份或某一天 + 收支类型 + 某个维度的分组名」过滤明细，
 * 顶部头卡显示金额汇总与小类占比饼图，下面是按天分组的统计行。
 */
class ChartListActivity : BaseActivity() {

    private lateinit var db: AppDatabase
    private lateinit var settings: Settings
    private lateinit var aggregator: ChartAggregator

    private var titleText by mutableStateOf("")
    /** 当前报表类型；标题是类型名时才有（原版 ChartListViewModel.mType）。 */
    private var chartType by mutableStateOf<ChartType?>(null)
    private var detailType: Int = DetailEntity.TYPE_SPEEDING
    /** 过滤条件（多维度按 AND 叠加；点扇区下钻时追加一层）。 */
    private var conditions: List<Pair<ChartDimension, String>> = emptyList()
    private var ringDimension: ChartDimension = ChartDimension.ITEM_TYPE
    private var year: Int = 0
    private var month: Int = 0
    private var day: Long = 0L
    /** 时间维度：0 月账单 / 1 年账单 / 2 自定义区间（原版 ChartViewModel.dateType）。 */
    private var dateType: Int = ChartPeriod.TYPE_MONTH
    private var rangeStart: Long = 0L
    private var rangeEnd: Long = 0L
    private var bookId: Long = 0L
    /** 报表首页传来的统计范围（多本/全部账本），空或单本时按 bookId 查。 */
    private var bookIds: List<Long> = emptyList()
    /** 入口来源（原版 ChartListViewModel.mFrom / init9）：5 = 明细页统计卡或 ChartDetailListActivity「逐月统计」。 */
    private var from: Int = 0
    /** 预算报表过滤条件（原版 BudgetDetailActivity 透传的 DetailFilterModel 预算范围）。 */
    private var budgetFilter: ChartBudgetFilter? = null
    /** 是否显示顶部时间栏（原版 init8 / mShowTimeWidget；预算一次性周期=false 时隐藏）。 */
    private var showTimeWidget: Boolean = true
    private var dateLabel by mutableStateOf("")
    private var showDateTip by mutableStateOf(false)

    private var piePercent by mutableStateOf(true)
    private var pieTotal: Double = 0.0
    private var currentDetails: List<DetailEntity> = emptyList()

    /** 收支差视图的行（原版 i3.a 列表）；普通视图下为空。 */
    private var balanceRows by mutableStateOf<List<ChartBalanceRow>>(emptyList())
    /** 逐月视图的行（原版 i3.a 列表的 month 分支）；其它视图下为空。 */
    private var monthRows by mutableStateOf<List<ChartMonthRow>>(emptyList())
    /** 折线画「收支」双线还是「结余」单线（原版 AppConfig 键 balance_line_si，默认结余）。 */
    private var balanceLineSi by mutableStateOf(false)
    /** 高级筛选条件（原版 ChartListActivity.mFilterModel）。 */
    private var filterModel by mutableStateOf<DetailFilter?>(null)
    private var skipNextResume: Boolean = true

    // ---------------- Compose 状态 ----------------

    private val listState = androidx.compose.foundation.lazy.LazyListState()
    private var headerState by mutableStateOf(ChartHeaderState())
    private var groupRows by mutableStateOf<List<ChartGroup>>(emptyList())
    private var icons by mutableStateOf(ChartIconMaps())
    private var showSettingSheet by mutableStateOf(false)
    private var settingPieCount by mutableStateOf("")
    private var actionSheet by mutableStateOf<ChartActionState?>(null)

    private data class ChartActionState(
        val title: String,
        val actions: List<String>,
        val onPick: (Int) -> Unit
    )

    /** 当前类型是不是收支差（原版 ChartListViewModel.isBalanceType）。 */
    private val isBalanceType: Boolean
        get() = chartType?.isBalance == true

    /** 当前类型是不是逐月支出/收入（原版 ChartListViewModel.isEveryMonthType）。 */
    private val isEveryMonthType: Boolean
        get() = chartType?.isEveryMonth == true

    /** 用折线代替环图的类型：收支差三种 + 逐月两种（原版 isShowLineChart）。 */
    private val isLineChartType: Boolean
        get() = chartType?.isLineChart == true

    override fun initContentView() {
        setContentView(ComposeView(this).apply { ledgerContent { ChartListScreen() } })
    }

    override fun initView(savedInstanceState: Bundle?) {
        settings = Settings.get(this)
        readIntent()
        db = AppDatabase.get(this)
        bookId = settings.currentBookId
        aggregator = ChartAggregator(this)
        updateDateLabel()
        if (showTimeWidget) setupDateTip()
        load()
    }

    private fun readIntent() {
        val cal = Calendar.getInstance()
        year = intent.getIntExtra(EXTRA_YEAR, cal.get(Calendar.YEAR))
        month = intent.getIntExtra(EXTRA_MONTH, cal.get(Calendar.MONTH))
        day = intent.getLongExtra(EXTRA_DAY, 0L)
        dateType = intent.getIntExtra(EXTRA_DATE_TYPE, ChartPeriod.TYPE_MONTH)
        rangeStart = intent.getLongExtra(EXTRA_START, 0L)
        rangeEnd = intent.getLongExtra(EXTRA_END, 0L)
        bookIds = intent.getLongArrayExtra(EXTRA_BOOK_IDS)?.toList().orEmpty()
        from = intent.getIntExtra(EXTRA_FROM, 0)
        showTimeWidget = intent.getBooleanExtra(EXTRA_SHOW_TIME_WIDGET, true)
        budgetFilter = ChartBudgetFilter.decode(intent.getStringExtra(EXTRA_BUDGET_FILTER))
        detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, DetailEntity.TYPE_SPEEDING)
        titleText = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.chart_speeding)
        var conds = ChartConditions.decode(intent.getStringExtra(EXTRA_CONDITIONS))
        val itemName = intent.getStringExtra(EXTRA_ITEM_NAME)
        if (!itemName.isNullOrEmpty()) conds = conds + (ChartDimension.ITEM_TYPE to itemName)
        val dimension = ChartDimension.ofName(intent.getStringExtra(EXTRA_DIMENSION))
        val filterName = intent.getStringExtra(EXTRA_FILTER_NAME)
        if (conds.isEmpty() && dimension != null && !filterName.isNullOrEmpty()) {
            conds = listOf(dimension to filterName)
        }
        conditions = conds
        ringDimension = ChartDimension.ofName(intent.getStringExtra(EXTRA_RING_DIMENSION))
            ?: if (conds.isEmpty()) (dimension ?: ChartDimension.ITEM_TYPE) else ChartDimension.ITEM_TYPE
        chartType = ChartType.ofTitle(this, titleText)
    }

    // ============ 页面组合 ============

    @Composable
    private fun ChartBottomBar() {
        if (!showTimeWidget) return
        DetailPeriodBar(
            label = dateLabel,
            canShift = canShiftPeriod(),
            showTip = showDateTip,
            onDate = {
                hideDateTip()
                if (day > 0L) showDayPicker() else showDatePicker()
            },
            onShift = { offset -> hideDateTip(); shiftPeriod(offset) }
        )
    }

    @Composable
    private fun ChartListScreen() {
        val colors = MaterialTheme.colorScheme
        Scaffold(
            topBar = {
                Box(Modifier.background(colors.background).statusBarsPadding()) {
                    LedgerHeader(
                        title = titleText,
                        onNavigate = { finish() },
                        onBook = ::showTypePicker,
                        back = true,
                        showDropdown = chartType != null
                    ) {
                        val filtered = filterModel?.isEmpty == false
                        RoundAction(
                            icon = if (filtered) R.drawable.ic_ui_filter_active else R.drawable.ic_ui_filter,
                            label = getString(R.string.search_filter),
                            action = ::showFilter
                        )
                        RoundAction(R.drawable.ic_ui_tune, getString(R.string.menu_setting), ::showSettingDialog)
                    }
                }
            },
            bottomBar = { ChartBottomBar() }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                state = listState,
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                item(key = "header") {
                    ChartHeaderCard(
                        state = headerState,
                        onTogglePiePercent = {
                            piePercent = !piePercent
                            bindHeader(currentDetails)
                        },
                        onToggleBalanceLine = { showIncome ->
                            if (isBalanceType && showIncome != balanceLineSi) {
                                balanceLineSi = showIncome
                                lifecycleScope.launch {
                                    db.appConfigDao().put(
                                        AppConfigEntity(PREF_BALANCE_LINE_SI, showIncome.toString())
                                    )
                                }
                                bindBalanceChart()
                            }
                        }
                    )
                }
                val rowsEmpty = when {
                    isBalanceType -> balanceRows.isEmpty()
                    isEveryMonthType -> monthRows.isEmpty()
                    else -> groupRows.isEmpty()
                }
                if (rowsEmpty) {
                    item(key = "empty") {
                        Text(
                            stringResource(emptyTipRes()),
                            Modifier.fillMaxSize().padding(vertical = 96.dp),
                            color = colors.onSurfaceVariant,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else when {
                    isBalanceType -> items(balanceRows, key = { "b_${it.start}" }) { row ->
                        ChartBalanceRowItem(row, ::money) { openBalanceDetail(row) }
                    }
                    isEveryMonthType -> items(monthRows, key = { "m_${it.start}" }) { row ->
                        ChartMonthRowItem(
                            row = row,
                            format = ::money,
                            highestAmount = monthRows.maxOfOrNull { it.amount } ?: 0.0,
                            onClick = { showMonthAction(row) }
                        )
                    }
                    else -> items(groupRows, key = { "g_${it.name}" }) { row ->
                        val index = groupRows.indexOf(row)
                        val percent = percentOf(row.amount)
                        val palette = ChartStyles.pieColors(this@ChartListActivity,
                            (detailType != DetailEntity.TYPE_INCOME) == settings.amountColorRed)
                        val tint = Color(palette[minOf(index, palette.lastIndex)])
                        ChartGroupRow(
                            row = row,
                            dimension = ringDimension,
                            detailType = detailType,
                            icons = icons,
                            percent = percent,
                            tint = tint,
                            hideCount = ringDimension == ChartDimension.TAG,
                            hidden = settings.hideAmount,
                            onClick = { showGroupAction(row) }
                        )
                    }
                }
            }
        }
        ChartSettingSheet(
            show = showSettingSheet,
            tagVisible = !settings.flag(FLAG_HIDE_TAG_NONE),
            shopVisible = !settings.flag(FLAG_HIDE_SHOP_NONE),
            pieCountText = settingPieCount,
            onTagChange = { settings.setFlag(FLAG_HIDE_TAG_NONE, !it) },
            onShopChange = { settings.setFlag(FLAG_HIDE_SHOP_NONE, !it) },
            onPickPieCount = {
                val counts = (ChartPrefs.MIN_PIE_ITEM_COUNT..ChartPrefs.MAX_PIE_ITEM_COUNT)
                    .map { it.toString() }
                val index = counts.indexOf(ChartPrefs.pieItemCount(this).toString()).coerceAtLeast(0)
                chooseOne(getString(R.string.setting_chart_count2), counts, index) { which ->
                    ChartPrefs.setPieItemCount(this, counts[which].toInt())
                    settingPieCount = counts[which]
                    bindHeader(currentDetails)
                }
            },
            onDismiss = { showSettingSheet = false }
        )
        actionSheet?.let { sheet ->
            ChartActionSheet(
                title = sheet.title,
                actions = sheet.actions,
                onPick = { index ->
                    actionSheet = null
                    sheet.onPick(index)
                },
                onDismiss = { actionSheet = null }
            )
        }
    }

    // ============ 工具栏 / 筛选 ============

    private fun showFilter() {
        val type = when (detailType) {
            DetailEntity.TYPE_SPEEDING -> 1
            DetailEntity.TYPE_INCOME -> 2
            else -> 3
        }
        SearchFilterActivity.startForResult(this, filterModel, REQUEST_FILTER, SearchFilterActivity.FROM_CHART, type)
    }

    /** 原版 ChartListActivity.showTypePicker：左上角标题弹出的类型选择器。 */
    private fun showTypePicker() {
        val pickerType = when (from) {
            4 -> 3
            2 -> 1
            3 -> 2
            else -> 0
        }
        ChartTypePickerSheet(this, chartType, pickerType).apply {
            onSelected = { applyChartType(it) }
        }.show()
    }

    /**
     * 切换报表类型（原版 o0.a case7）：点到当前类型只回到顶部；换类型时原地更新标题、
     * 收支方向与环图维度后重新聚合，不重开页面。
     */
    private fun applyChartType(type: ChartType) {
        if (type == chartType) {
            lifecycleScope.launch { listState.scrollToItem(0) }
            return
        }
        chartType = type
        detailType = type.detailType
        ringDimension = type.dimensionFor(this)
        titleText = type.titleOf(this)
        load()
    }

    @Deprecated("原版 ChartListActivity.onActivityResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_FILTER && resultCode == Activity.RESULT_OK) {
            filterModel = DetailFilter.fromJson(data?.getStringExtra(SearchFilterActivity.RESULT_FILTER))
            load()
        }
    }

    private fun showSettingDialog() {
        settingPieCount = ChartPrefs.pieItemCount(this).toString()
        showSettingSheet = true
    }

    // ============ 时间区间 ============

    private fun updateDateLabel() {
        dateLabel = if (day > 0L) DateUtils.dayHeader(day) else currentPeriod().pickerTitle()
    }

    private fun canShiftPeriod() = day > 0L || dateType != ChartPeriod.TYPE_CUSTOM || rangeStart > 0L

    private fun setupDateTip() {
        lifecycleScope.launch {
            if (db.appConfigDao().get(KEY_DATE_TIP).toBoolean()) return@launch
            showDateTip = true
            kotlinx.coroutines.delay(2600)
            hideDateTip()
        }
    }

    private fun hideDateTip() {
        if (!showDateTip) return
        showDateTip = false
        lifecycleScope.launch {
            db.appConfigDao().put(AppConfigEntity(KEY_DATE_TIP, "true"))
        }
    }

    /** 当前时间区间（原版 ChartListViewModel 的 startDate/endDate + dateType）。 */
    private fun currentPeriod(): ChartPeriod = when (dateType) {
        ChartPeriod.TYPE_YEAR -> ChartPeriod.ofYear(
            if (year > 0) year else Calendar.getInstance().get(Calendar.YEAR),
            settings.monthStartDay
        )

        ChartPeriod.TYPE_CUSTOM -> ChartPeriod.ofCustomRange(rangeStart, rangeEnd)

        else -> ChartPeriod.ofMonth(year, month, settings.monthStartDay)
    }

    private fun periodTitle(): String =
        if (day > 0L) DateUtils.dayHeader(day) else currentPeriod().title()

    private fun applyPeriod(period: ChartPeriod) {
        dateType = period.type
        year = period.year
        month = period.month
        rangeStart = period.start
        rangeEnd = period.end
        day = 0L
    }

    private fun shiftPeriod(offset: Int) {
        if (day > 0L) {
            val cal = Calendar.getInstance()
            cal.timeInMillis = day
            cal.add(Calendar.DAY_OF_MONTH, offset)
            day = cal.timeInMillis
        } else {
            val period = currentPeriod()
            if (period.isCustom && period.start <= 0L) return
            applyPeriod(period.shift(offset, settings.monthStartDay))
        }
        updateDateLabel()
        load()
    }

    /** 原版 ChartListActivity：点时间栏 → widget/datepicker/DetailDatePickerDialog。 */
    private fun showDatePicker() {
        val period = currentPeriod()
        val pickedEnd = if (period.end > period.start) period.end - 1 else period.end
        DetailDatePickerDialog.show(
            this,
            period.type,
            period.year,
            period.month,
            period.start,
            pickedEnd
        ) { mode, pickedYear, pickedMonth, start, end ->
            applyPeriod(
                when (mode) {
                    ChartPeriod.TYPE_YEAR -> ChartPeriod.ofYear(pickedYear, settings.monthStartDay)
                    ChartPeriod.TYPE_CUSTOM -> ChartPeriod.ofCustomPicked(start, end)
                    else -> ChartPeriod.ofMonth(pickedYear, pickedMonth, settings.monthStartDay)
                }
            )
            updateDateLabel()
            load()
        }
    }

    private fun showDayPicker() {
        pickLedgerDate(day) {
            day = DateUtils.dayStart(it)
            updateDateLabel()
            load()
        }
    }

    /** 空态文案按当前分组维度区分（原版 ChartListViewModel 用 chart_detail_empty_tip_*）。 */
    private fun emptyTipRes(): Int = when (ringDimension) {
        ChartDimension.MEMBER -> R.string.chart_detail_empty_tip_member
        ChartDimension.ACCOUNT -> R.string.chart_detail_empty_tip_account
        ChartDimension.TAG -> R.string.chart_detail_empty_tip_tag
        ChartDimension.SHOP -> R.string.chart_detail_empty_tip_shop
        else -> R.string.chart_detail_empty_tip
    }

    /** 钻取到明细列表（原版 ChartDetailListActivity）。 */
    private fun openDetailList(conds: List<Pair<ChartDimension, String>>) {
        val period = periodRange()
        val (startTime, endTime) = filterModel?.dateRange(period.first, period.second) ?: period
        ChartDetailListActivity.start(
            this,
            ChartDetailParams(
                title = titleText,
                detailType = detailType,
                start = startTime,
                end = endTime,
                conditions = conds,
                bookId = bookId,
                bookIds = bookIds,
                from = from,
                budgetFilter = budgetFilter
            )
        )
    }

    private fun load() {
        lifecycleScope.launch {
            if (bookId == 0L) {
                bookId = db.accountBookDao().all().firstOrNull()?.id ?: 0L
                settings.currentBookId = bookId
            }
            val memberNames = db.memberDao().all().associate { it.id to it.name }
            val accountNames = db.accountDao().all().associate { it.id to it.name }
            // 原版 ChartListActivity.SettingDialog + updateDataByTag/Shop：隐藏无标签/无商家时
            // 这些明细不参与分组统计，这里把两个开关透传给聚合器。
            aggregator = ChartAggregator(
                this@ChartListActivity,
                memberNames,
                accountNames,
                hideTagNone = settings.flag(FLAG_HIDE_TAG_NONE),
                hideShopNone = settings.flag(FLAG_HIDE_SHOP_NONE),
                includeNotInclude = from == 1
            )
            bindChartListIcons()

            balanceLineSi = db.appConfigDao().get(PREF_BALANCE_LINE_SI)?.toBoolean() ?: false
            when {
                isBalanceType -> loadBalance()
                isEveryMonthType -> loadEveryMonth()
                else -> loadNormal()
            }
            listState.scrollToItem(0)
        }
    }

    /** 普通报表：按天分组的明细 + 饼图（原版非 balance 分支）。 */
    private suspend fun loadNormal() {
        val period = periodRange()
        val (start, end) = filterModel?.dateRange(period.first, period.second) ?: period
        val rows = queryRows(start, end)
        val all = DetailVisibility.filter(rows, settings.hideSystemType)
        val filtered = hideEmptyGroups(all.filter { detail ->
            (detailType == ChartFragment.TYPE_ALL || detail.detailType == detailType) &&
                matchFilter(detail) &&
                (filterModel?.matches(detail) ?: true)
        })
        currentDetails = filtered
        render(filtered)
    }

    /**
     * 原版 ChartListViewModel.filter：开启「不显示无标签/无商家」时，列表页直接剔除对应明细
     * （首页仍计入总额，只把该组从饼图/排行里拿掉）。两个开关对列表页所有维度生效。
     */
    private fun hideEmptyGroups(details: List<DetailEntity>): List<DetailEntity> {
        val hideTag = settings.flag(FLAG_HIDE_TAG_NONE)
        val hideShop = settings.flag(FLAG_HIDE_SHOP_NONE)
        if (!hideTag && !hideShop) return details
        return details.filter {
            !(hideTag && it.tagName.isNullOrBlank()) &&
                !(hideShop && it.shopName.isNullOrBlank())
        }
    }

    /** 报表首页选了「全部账本/多账本」时，下钻沿用同一范围（原版 ChartViewModel.getBook() 透传）。 */
    private suspend fun queryRows(start: Long, end: Long): List<DetailEntity> =
        if (bookIds.size > 1) {
            db.detailDao().listRangeBooks(bookIds, start, end)
        } else {
            db.detailDao().listRange(bookId, start, end)
        }

    // ============ 收支差视图（原版 ChartListViewModel.updateBalanceDataBy*） =============

    /** 收支差：把明细按日/月/年归桶（空桶补齐），画结余折线并显示收入/支出/结余三栏。 */
    private suspend fun loadBalance() {
        val (start, end) = balanceRange()
        val rows = queryRows(start, end)
        val details = hideEmptyGroups(DetailVisibility.filter(rows, settings.hideSystemType).filter { detail ->
            (detail.detailType == DetailEntity.TYPE_SPEEDING ||
                detail.detailType == DetailEntity.TYPE_INCOME) &&
                matchFilter(detail) &&
                (filterModel?.matches(detail) ?: true)
        })
        currentDetails = details
        balanceRows = buildBalanceRows(details, start, end)
        bindBalanceHeader(details)
        bindBalanceChart()
    }

    // ============ 逐月视图（原版 ChartListViewModel.updateDataByMonth） =============

    /** 逐月支出/收入：把明细按「账单月」归桶（空月补齐），画一条收支折线。 */
    private suspend fun loadEveryMonth() {
        val (start, end) = everyMonthRange()
        val rows = queryRows(start, end)
        val all = DetailVisibility.filter(rows, settings.hideSystemType)
        val details = hideEmptyGroups(all.filter { detail ->
            detail.detailType == detailType &&
                matchFilter(detail) &&
                (filterModel?.matches(detail) ?: true)
        })
        currentDetails = details
        monthRows = buildMonthRows(details, start, end)
        bindEveryMonthHeader(details)
        bindLineChart(monthRows)
    }

    /** 逐月的查询范围（原版 setting/recycle/j.java:497-528）。 */
    private fun everyMonthRange(): Pair<Long, Long> {
        val period = periodRange()
        val base = if (dateType == ChartPeriod.TYPE_MONTH && day <= 0L) {
            val (firstYear, firstMonth) = DateUtils.monthOffset(year, month, -5)
            val start = DateUtils.monthRange(firstYear, firstMonth, settings.monthStartDay).first
            start to period.second
        } else {
            period
        }
        return filterModel?.dateRange(base.first, base.second) ?: base
    }

    /** 按账单月归桶（原版 updateDataByMonth）：从最新月往回逐月补齐空桶，并算环比。 */
    private fun buildMonthRows(details: List<DetailEntity>, start: Long, end: Long): List<ChartMonthRow> {
        if (details.isEmpty()) return emptyList()
        val unit = Calendar.MONTH
        val sorted = details.sortedBy { it.time }
        val oldest = bucketStart(sorted.first().time, unit)
        val cal = Calendar.getInstance()
        cal.timeInMillis = bucketStart(sorted.last().time, unit)
        val keys = ArrayList<Long>()
        while (true) {
            keys.add(cal.timeInMillis)
            cal.add(unit, -1)
            if (cal.timeInMillis < oldest) break
        }
        val sums = HashMap<Long, Double>()
        val counts = HashMap<Long, Int>()
        details.forEach { detail ->
            val key = bucketStart(detail.time, unit)
            sums[key] = (sums[key] ?: 0.0) + countedAmount(detail)
            counts[key] = (counts[key] ?: 0) + 1
        }
        return keys.mapIndexed { index, key ->
            val cur = DetailFormat.round(sums[key] ?: 0.0)
            val prev = if (index + 1 < keys.size) DetailFormat.round(sums[keys[index + 1]] ?: 0.0) else null
            val monthCal = Calendar.getInstance()
            monthCal.timeInMillis = key
            val next = Calendar.getInstance()
            next.timeInMillis = key
            next.add(unit, 1)
            ChartMonthRow(
                title = DetailFormat.monthKey(monthCal.get(Calendar.YEAR), monthCal.get(Calendar.MONTH)),
                amount = cur,
                count = counts[key] ?: 0,
                ring = ringText(cur, prev),
                start = maxOf(key, start),
                end = minOf(next.timeInMillis, end),
                detailType = detailType,
                monthLabel = (monthCal.get(Calendar.MONTH) + 1).toString()
            )
        }
    }

    /** 环比文案（原版 ChartListViewModel.updateDataByMonth 的 f6821l）。 */
    private fun ringText(current: Double, previous: Double?): String {
        if (previous == null) return ""
        val diff = DetailFormat.round(current - previous)
        if (diff == 0.0) return ""
        val arrow = if (diff > 0) " ↑ " else " ↓ "
        if (previous <= 0.0) return arrow
        return arrow + String.format(Locale.getDefault(), "%.2f%%", Math.abs(diff) / previous * 100.0)
    }

    /** 逐月表头：主金额 + 「N个月平均 支出/收入 X」（原版 getEveryMonthTypeSubtitle）。 */
    private fun bindEveryMonthHeader(details: List<DetailEntity>) {
        val sum = details.sumOf { countedAmount(it) }
        val subtitle = if (monthRows.isEmpty()) {
            ""
        } else {
            val months = monthRows.size
            val direction = getString(
                if (detailType == DetailEntity.TYPE_INCOME) R.string.income else R.string.speeding
            )
            months.toString() + getString(R.string.chart_month_avg_prefix) + direction + " " +
                money(sum / months)
        }
        headerState = ChartHeaderState(
            centerAmount = money(sum),
            centerAmountColor = DetailFormat.amountColor(this, detailType, DetailEntity.BX_NONE, false),
            centerSubtitle = subtitle,
            pie = null,
            trend = headerState.trend,
            hidden = settings.hideAmount
        )
    }

    /** 逐月折线：一条线（支出或收入），X 轴是「M月」。 */
    private fun bindLineChart(rows: List<ChartMonthRow>) {
        val ordered = rows.asReversed()
        val expense = detailType != DetailEntity.TYPE_INCOME
        val line = flowSeries(expense, ordered.map { it.amount })
        bindTrend(ordered.map { it.monthLabel + "月" }, listOf(line))
    }

    private fun flowSeries(expense: Boolean, values: List<Double>): TrendSeries {
        val tint = if (expense == settings.amountColorRed) R.color.pie_chart_1 else R.color.pie_chart_7
        return TrendSeries(getString(if (expense) R.string.speeding else R.string.income), values, Color(getColor(tint)))
    }

    private fun bindTrend(labels: List<String>, series: List<TrendSeries>) {
        headerState = headerState.copy(trend = if (labels.isEmpty()) null else ChartTrendState(labels, series))
    }

    /** 点某个月（原版 ChartListActivity.clickItem + ChartActionDialog）。 */
    private fun showMonthAction(row: ChartMonthRow) {
        // 原版 clickItem：from==5（明细统计卡 / 逐月统计入口）点月行直接进明细，不弹 ChartActionDialog。
        if (from == FROM_DETAIL_CHART) {
            openMonthDetail(row)
            return
        }
        val income = detailType == DetailEntity.TYPE_INCOME
        showChartActionDialog(
            title = row.title,
            type = if (income) ACTION_TYPE_INCOME else ACTION_TYPE_SPEEDING,
            onStats = {
                start(
                    context = this,
                    title = getString(ChartDimension.ITEM_TYPE.titleRes(detailType)),
                    detailType = detailType,
                    year = year,
                    month = month,
                    ringDimension = ChartDimension.ITEM_TYPE,
                    dateType = ChartPeriod.TYPE_CUSTOM,
                    rangeStart = row.start,
                    rangeEnd = row.end,
                    bookIds = bookIds,
                    from = if (income) 3 else 2
                )
            },
            onDetail = { openMonthDetail(row) }
        )
    }

    /** 点某个月下钻到该月明细（原版 createSearchModel 的 month 分支）。 */
    private fun openMonthDetail(row: ChartMonthRow) {
        ChartDetailListActivity.start(
            this,
            ChartDetailParams(
                title = row.title,
                detailType = detailType,
                start = row.start,
                end = row.end,
                bookId = bookId,
                bookIds = bookIds,
                from = from,
                budgetFilter = budgetFilter
            )
        )
    }

    /** 自定义日期优先，月收支差和逐月收支使用相同的账单月范围。 */
    private fun balanceRange(): Pair<Long, Long> {
        val period = periodRange()
        if (dateType == ChartPeriod.TYPE_CUSTOM) return period
        return when (chartType) {
            ChartType.BALANCE -> everyMonthRange()
            ChartType.BALANCE_YEAR -> 0L to period.second
            else -> period
        }
    }

    private fun bucketUnit(): Int = when (chartType) {
        ChartType.BALANCE_DAY -> Calendar.DAY_OF_MONTH
        ChartType.BALANCE_YEAR -> Calendar.YEAR
        else -> Calendar.MONTH
    }

    /** 归桶起点：日=当天零点、月=按「每月起始日」对齐的月初、年=元旦零点。 */
    private fun bucketStart(time: Long, unit: Int): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        when (unit) {
            Calendar.YEAR -> {
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
            }
            Calendar.MONTH -> {
                val startDay = settings.monthStartDay.coerceAtLeast(1)
                if (cal.get(Calendar.DAY_OF_MONTH) < startDay) cal.add(Calendar.MONTH, -1)
                val day = startDay.coerceAtMost(cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                cal.set(Calendar.DAY_OF_MONTH, day)
            }
        }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** 从最新桶往回逐桶补齐到最旧桶（原版 updateBalanceDataByDay 的 LinkedHashMap 逻辑）。 */
    private fun buildBalanceRows(details: List<DetailEntity>, start: Long, end: Long): List<ChartBalanceRow> {
        if (details.isEmpty()) return emptyList()
        val unit = bucketUnit()
        val sorted = details.sortedBy { it.time }
        val oldest = bucketStart(sorted.first().time, unit)
        val cal = Calendar.getInstance()
        cal.timeInMillis = bucketStart(sorted.last().time, unit)
        val keys = ArrayList<Long>()
        while (true) {
            keys.add(cal.timeInMillis)
            cal.add(unit, -1)
            if (cal.timeInMillis < oldest) break
        }
        val income = HashMap<Long, Double>()
        val speeding = HashMap<Long, Double>()
        details.forEach { detail ->
            val key = bucketStart(detail.time, unit)
            val amount = countedAmount(detail)
            when (detail.detailType) {
                DetailEntity.TYPE_INCOME -> income[key] = (income[key] ?: 0.0) + amount
                DetailEntity.TYPE_SPEEDING -> speeding[key] = (speeding[key] ?: 0.0) + amount
            }
        }
        return keys.map { key ->
            val inc = income[key] ?: 0.0
            val spe = speeding[key] ?: 0.0
            val next = Calendar.getInstance()
            next.timeInMillis = key
            next.add(unit, 1)
            ChartBalanceRow(bucketTitle(key, unit), inc, spe, maxOf(key, start), minOf(next.timeInMillis, end))
        }
    }

    /** 原版「memberSumAmount 为 -1 时用 amount - refundAmount」。 */
    private fun countedAmount(detail: DetailEntity): Double =
        if (detail.memberSumAmount >= 0.0) detail.memberSumAmount else detail.amount - detail.refundAmount

    private fun bucketTitle(time: Long, unit: Int): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        return when (unit) {
            Calendar.YEAR -> DetailFormat.yearKey(cal.get(Calendar.YEAR))
            Calendar.MONTH -> DetailFormat.monthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
            else -> if (cal.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)) {
                String.format(
                    Locale.getDefault(), "%02d-%02d",
                    cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
                )
            } else {
                String.format(
                    Locale.getDefault(), "%d-%02d-%02d",
                    cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
                )
            }
        }
    }

    /** 顶部三栏：收入 / 支出 / 结余 + 日均（原版 ChartListActivity.updateListView 的 balance 分支）。 */
    private fun bindBalanceHeader(details: List<DetailEntity>) {
        val income = details.filter { it.detailType == DetailEntity.TYPE_INCOME }.sumOf { countedAmount(it) }
        val expense = details.filter { it.detailType == DetailEntity.TYPE_SPEEDING }.sumOf { countedAmount(it) }
        val dateTitleRes = when (chartType) {
            ChartType.BALANCE_DAY -> R.string.auto_widget_time
            ChartType.BALANCE_YEAR -> R.string.auto_widget_year
            else -> R.string.auto_widget_month
        }
        headerState = ChartHeaderState(
            balanceColumns = ChartBalanceColumns(
                income = money(income),
                expense = money(expense),
                balance = money(income - expense),
                avgIncome = avgText(income),
                avgExpense = avgText(expense),
                avgBalance = avgText(income - expense)
            ),
            columnTitles = listOf(
                getString(dateTitleRes),
                getString(R.string.income),
                getString(R.string.speeding),
                getString(R.string.balance)
            ),
            showBalanceLineToggle = true,
            balanceLineSi = balanceLineSi,
            hidden = settings.hideAmount
        )
    }

    /** 原版 getAvg：分母是桶的数量（日均 / 月均 / 年均）。 */
    private fun avgText(sum: Double): String {
        if (balanceRows.isEmpty()) return ""
        val avg = money(sum / balanceRows.size)
        return when (chartType) {
            ChartType.BALANCE_DAY -> getString(R.string.avg_day) + " " + avg
            ChartType.BALANCE_YEAR -> getString(R.string.avg_year) + " " + avg
            else -> getString(R.string.chart_avg, avg)
        }
    }

    /** 折线：结余单线，或「收支」模式下支出/收入双线（原版 getLineChartData）。 */
    private fun bindBalanceChart() {
        val ordered = balanceRows.asReversed()
        val series = if (balanceLineSi) {
            listOf(flowSeries(true, ordered.map { it.speeding }), flowSeries(false, ordered.map { it.income }))
        } else {
            listOf(TrendSeries(getString(R.string.balance), ordered.map { it.balance }, Color(getColor(R.color.line_chart_blue))))
        }
        bindTrend(ordered.map { lineLabel(bucketStart(it.start, bucketUnit())) }, series)
        headerState = headerState.copy(balanceLineSi = balanceLineSi)
    }

    private fun lineLabel(time: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        return when {
            chartType == ChartType.BALANCE_YEAR -> cal.get(Calendar.YEAR).toString() + "年"
            chartType == ChartType.BALANCE_DAY && dateType != ChartPeriod.TYPE_YEAR ->
                cal.get(Calendar.DAY_OF_MONTH).toString() + "日"
            else -> (cal.get(Calendar.MONTH) + 1).toString() + "月"
        }
    }

    /** 点余额行（原版 ChartListActivity.clickItem 的 balance 分支 / ChartActionDialog type=3）。 */
    private fun openBalanceDetail(row: ChartBalanceRow) {
        // 原版 clickItem：from==5 点余额行直接进明细，不弹 ChartActionDialog。
        if (from == FROM_DETAIL_CHART) {
            openBalanceRowDetail(row)
            return
        }
        showChartActionDialog(
            title = row.title,
            type = ACTION_TYPE_BALANCE,
            onStats = { which ->
                val statsType =
                    if (which == 2) DetailEntity.TYPE_INCOME else DetailEntity.TYPE_SPEEDING
                ChartListActivity.start(
                    this,
                    title = getString(ChartDimension.ITEM_TYPE.titleRes(statsType)),
                    detailType = statsType,
                    year = currentPeriod().year,
                    month = currentPeriod().month,
                    ringDimension = ChartDimension.ITEM_TYPE,
                    dateType = ChartPeriod.TYPE_CUSTOM,
                    rangeStart = row.start,
                    rangeEnd = row.end,
                    bookIds = bookIds,
                    from = 4
                )
            },
            onDetail = { openBalanceRowDetail(row) }
        )
    }

    /** 点余额行直接进该段明细（收支不限）。 */
    private fun openBalanceRowDetail(row: ChartBalanceRow) {
        ChartDetailListActivity.start(
            this,
            ChartDetailParams(
                title = row.title,
                detailType = ChartFragment.TYPE_ALL,
                start = row.start,
                end = row.end,
                bookId = bookId,
                bookIds = bookIds,
                from = from,
                budgetFilter = budgetFilter
            )
        )
    }

    private fun periodRange(): Pair<Long, Long> {
        if (day > 0L) {
            val start = DateUtils.dayStart(day)
            return start to start + DAY_MILLIS
        }
        val period = currentPeriod()
        return period.start to period.end
    }

    /**
     * 报表统计的通用过滤口径（复刻原版 ChartListViewModel.query/filter + DetailQueryModel A/B）。
     */
    private fun matchFilter(detail: DetailEntity): Boolean {
        if (detail.isPre) return false
        val bxFilter = filterModel?.bx
        if (bxFilter != null) {
            if (detail.bx !in bxFilter) return false
        } else if (detail.bx != DetailEntity.BX_NONE) {
            return false
        }
        if (from != 1 && detail.isNotInclude) return false
        if (from == 1 && detail.isReimbursement) return false
        if (budgetFilter?.matches(detail) == false) return false
        return conditions.all { (dimension, name) -> aggregator.matches(detail, dimension, name) }
    }

    private fun percentOf(amount: Double): Double =
        if (pieTotal <= 0.0) 0.0 else amount / pieTotal * 100.0

    /** 普通报表列表：按当前维度聚合成排行行（原版 ChartListAdapter 的 itemViewType 0/3）。 */
    private fun render(details: List<DetailEntity>) {
        bindHeader(details)
        val type = if (detailType == ChartFragment.TYPE_ALL) null else detailType
        groupRows = aggregator.groups(details, type, ringDimension)
    }

    /** 聚合行的图标映射：按维度从各实体表取（原版 ChartListAdapter.loadIcon）。 */
    private suspend fun bindChartListIcons() {
        icons = ChartIconMaps(
            subCategories = db.subCategoryDao().all().associateBy { it.id },
            categories = db.categoryDao().all().associateBy { it.id },
            accounts = db.accountDao().all().associateBy { it.id },
            members = db.memberDao().all().associateBy { it.id },
            shops = db.shopDao().all().associateBy { it.id },
            tags = db.tagDao().all().associateBy { it.id }
        )
    }

    /**
     * 原版 ChartListActivity.clickItem（ChartListActivity.java:86-94）。
     */
    private fun showGroupAction(group: ChartGroup) {
        val next = conditions + (ringDimension to group.name)
        val bigType = chartType == ChartType.SPEEDING_TYPE || chartType == ChartType.INCOME_TYPE
        if (bigType) {
            showChartActionDialog(
                title = group.name,
                type = ACTION_TYPE_ITEM,
                onStats = { openDimensionStats(next) },
                onDetail = { openDetailList(next) }
            )
            return
        }
        if (!isLineChartType || from == FROM_DETAIL_CHART) {
            openDetailList(next)
            return
        }
        when (chartType) {
            ChartType.SPEEDING_MONTH -> showChartActionDialog(
                title = group.name,
                type = ACTION_TYPE_SPEEDING,
                onStats = { openDimensionStats(next, DetailEntity.TYPE_SPEEDING, from = 2) },
                onDetail = { openDetailList(next) }
            )
            ChartType.INCOME_MONTH -> showChartActionDialog(
                title = group.name,
                type = ACTION_TYPE_INCOME,
                onStats = { openDimensionStats(next, DetailEntity.TYPE_INCOME, from = 3) },
                onDetail = { openDetailList(next) }
            )
            else -> showChartActionDialog(
                title = group.name,
                type = ACTION_TYPE_BALANCE,
                onStats = { which ->
                    openDimensionStats(
                        next,
                        if (which == 2) DetailEntity.TYPE_INCOME else DetailEntity.TYPE_SPEEDING,
                        from = 4
                    )
                },
                onDetail = { openDetailList(next) }
            )
        }
    }

    /** 原版 chart/ChartActionDialog（chart_action_dialog.xml 底部弹窗），改 Compose ModalBottomSheet。 */
    private fun showChartActionDialog(
        title: String,
        type: Int,
        onStats: ((Int) -> Unit)?,
        onDetail: () -> Unit
    ) {
        val actions: List<String>
        val onPick: (Int) -> Unit
        if (type == ACTION_TYPE_BALANCE) {
            actions = listOf(
                getString(R.string.chart_action_1, getString(R.string.speeding)),
                getString(R.string.chart_action_1, getString(R.string.income)),
                getString(R.string.chart_action_2)
            )
            onPick = { which ->
                when (which) {
                    0 -> onStats?.invoke(1)
                    1 -> onStats?.invoke(2)
                    else -> onDetail()
                }
            }
        } else {
            val statsLabel = when (type) {
                ACTION_TYPE_SPEEDING -> getString(R.string.chart_action_1, getString(R.string.speeding))
                ACTION_TYPE_INCOME -> getString(R.string.chart_action_1, getString(R.string.income))
                else -> getString(R.string.chart_action_1, "小类")
            }
            actions = listOf(statsLabel, getString(R.string.chart_action_2))
            onPick = { which ->
                if (which == 0) onStats?.invoke(if (type == ACTION_TYPE_INCOME) 2 else 1)
                else onDetail()
            }
        }
        actionSheet = ChartActionState(title, actions, onPick)
    }

    /** 原版 ChartActionDialog 的「查看支出/收入统计」：按小类打开同一时间区间。 */
    private fun openDimensionStats(
        conditions: List<Pair<ChartDimension, String>>,
        statsDetailType: Int = detailType,
        from: Int = 0
    ) {
        start(
            context = this,
            title = getString(ChartDimension.ITEM_TYPE.titleRes(statsDetailType)),
            detailType = statsDetailType,
            year = year,
            month = month,
            day = day,
            ringDimension = ChartDimension.ITEM_TYPE,
            conditions = conditions,
            dateType = dateType,
            rangeStart = rangeStart,
            rangeEnd = rangeEnd,
            bookIds = bookIds,
            from = from
        )
    }

    private fun bindHeader(details: List<DetailEntity>) {
        // 原版 ChartListViewModel.getSum：优先 memberSumAmount（角色分摊合计），否则 amount - refundAmount
        val income = details.filter { it.detailType == DetailEntity.TYPE_INCOME }.sumOf { countedAmount(it) }
        val expense = details.filter { it.detailType == DetailEntity.TYPE_SPEEDING }.sumOf { countedAmount(it) }
        val amount = when (detailType) {
            DetailEntity.TYPE_INCOME -> income
            DetailEntity.TYPE_SPEEDING -> expense
            else -> income - expense
        }
        val pie = buildPieState(details)
        headerState = ChartHeaderState(
            centerAmount = money(amount),
            centerAmountColor = DetailFormat.amountColor(this, detailType, DetailEntity.BX_NONE, false),
            centerSubtitle = buildSubtitle(),
            pie = pie,
            trend = null,
            hidden = settings.hideAmount
        )
    }

    /** 副标题对齐原版 ChartListViewModel.getNormalTypeSubtitle。 */
    private fun buildSubtitle(): String {
        if (isEveryMonthType && dateType != ChartPeriod.TYPE_YEAR) {
            val range = everyMonthRange()
            val first = Calendar.getInstance().apply { timeInMillis = range.first }
            val last = Calendar.getInstance().apply {
                timeInMillis = if (range.second > range.first) range.second - 1 else range.first
            }
            return DetailFormat.monthTitle(first.get(Calendar.YEAR), first.get(Calendar.MONTH)) +
                "-" + DetailFormat.monthTitle(last.get(Calendar.YEAR), last.get(Calendar.MONTH))
        }
        val res = if (detailType == DetailEntity.TYPE_INCOME) {
            R.string.chart_income_sum
        } else {
            R.string.chart_speeding_sum
        }
        return getString(res, periodTitle())
    }

    private fun buildPieState(details: List<DetailEntity>): ChartPieState? {
        val type = if (detailType == ChartFragment.TYPE_ALL) null else detailType
        val slices = aggregator.slices(details, type, ringDimension)
        pieTotal = slices.sumOf { it.amount }
        // 原版 setting/recycle/j.java:430：设置值 N 传入聚合时取 N-1，第 N 片起合并成「其他」
        val maxSlices = (ChartPrefs.pieItemCount(this) - 1).coerceAtLeast(1)
        val top = ChartAggregator.topSlices(slices, maxSlices, getString(R.string.other))
        if (top.isEmpty()) return null
        val expense = detailType != DetailEntity.TYPE_INCOME
        val palette = ChartStyles.pieColors(this, expense == settings.amountColorRed)
        return ChartPieState(top, palette, pieTotal, piePercent)
    }

    private fun money(amount: Double): String =
        if (settings.hideAmount) "****" else AmountUtils.compactGrouped(amount)

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onResume() {
        super.onResume()
        if (skipNextResume) {
            skipNextResume = false
            return
        }
        if (::db.isInitialized) load()
    }

    companion object {
        private const val EXTRA_TITLE = "chart_title"
        private const val EXTRA_DETAIL_TYPE = "chart_detail_type"
        private const val EXTRA_YEAR = "chart_year"
        private const val EXTRA_MONTH = "chart_month"
        private const val EXTRA_DAY = "chart_day"
        private const val EXTRA_DATE_TYPE = "chart_date_type"
        private const val EXTRA_START = "chart_start"
        private const val EXTRA_END = "chart_end"
        private const val EXTRA_BOOK_IDS = "chart_book_ids"
        private const val EXTRA_DIMENSION = "chart_dimension"
        private const val EXTRA_FILTER_NAME = "chart_filter_name"
        private const val EXTRA_ITEM_NAME = "chart_item_name"
        private const val EXTRA_CONDITIONS = "chart_conditions"
        private const val EXTRA_RING_DIMENSION = "chart_ring_dimension"
        private const val EXTRA_FROM = "chart_from"
        private const val EXTRA_SHOW_TIME_WIDGET = "chart_show_time_widget"
        private const val EXTRA_BUDGET_FILTER = "chart_budget_filter"

        /** 入口来源常量（原版 ChartListActivity.start 的 init9）：明细页统计卡 / ChartDetailListActivity「逐月统计」。 */
        private const val FROM_DETAIL_CHART = 5

        /** ChartActionDialog 类型（原版 ChartActionDialog.ITEM_TYPE / SPEEDING / INCOME / BALANCE）。 */
        private const val ACTION_TYPE_ITEM = 0
        private const val ACTION_TYPE_SPEEDING = 1
        private const val ACTION_TYPE_INCOME = 2
        private const val ACTION_TYPE_BALANCE = 3

        private const val DAY_MILLIS = 24L * 60 * 60 * 1000

        private const val REQUEST_FILTER = 0

        /** 日期栏首次提示（原版 AppConfig 键 tip_date_select_bottom_layout2，明细页同 key）。 */
        private const val KEY_DATE_TIP = "tip_date_select_bottom_layout2"
        private const val FLAG_HIDE_TAG_NONE = "hide_tag_none"
        private const val FLAG_HIDE_SHOP_NONE = "hide_shop_none"

        /** 收支差折线画「收支」还是「结余」（原版 AppConfig 键 balance_line_si，默认 false=结余）。 */
        private const val PREF_BALANCE_LINE_SI = "balance_line_si"

        /**
         * 打开图表明细。
         * @param detailType  0 支出 / 1 收入 / -1 不限（对比统计）
         * @param dimension   报表首页当前 tab 的维度：没有 filterName 时它就是环图的聚合维度
         * @param filterName  该维度下选中的分组名（图例/表格行点击），会作为一层过滤条件
         * @param itemName    二级分类下钻条件（兼容旧调用）
         * @param ringDimension 环图聚合维度；为空时按 dimension / filterName 推导
         * @param conditions  叠加的过滤条件（下钻时逐层追加）
         */
        fun start(
            context: Context,
            title: CharSequence,
            detailType: Int,
            year: Int,
            month: Int,
            day: Long = 0L,
            dimension: ChartDimension? = null,
            filterName: String? = null,
            itemName: String? = null,
            ringDimension: ChartDimension? = null,
            conditions: List<Pair<ChartDimension, String>> = emptyList(),
            dateType: Int = ChartPeriod.TYPE_MONTH,
            rangeStart: Long = 0L,
            rangeEnd: Long = 0L,
            bookIds: List<Long> = emptyList(),
            from: Int = 0,
            showTimeWidget: Boolean = true,
            budgetFilter: ChartBudgetFilter? = null
        ) {
            val intent = Intent(context, ChartListActivity::class.java).apply {
                putExtra(EXTRA_TITLE, title.toString())
                putExtra(EXTRA_DETAIL_TYPE, detailType)
                putExtra(EXTRA_YEAR, year)
                putExtra(EXTRA_MONTH, month)
                putExtra(EXTRA_DAY, day)
                putExtra(EXTRA_DATE_TYPE, dateType)
                putExtra(EXTRA_START, rangeStart)
                putExtra(EXTRA_END, rangeEnd)
                putExtra(EXTRA_BOOK_IDS, bookIds.toLongArray())
                putExtra(EXTRA_DIMENSION, dimension?.name ?: "")
                putExtra(EXTRA_FILTER_NAME, filterName)
                putExtra(EXTRA_ITEM_NAME, itemName)
                putExtra(EXTRA_RING_DIMENSION, ringDimension?.name ?: "")
                putExtra(EXTRA_CONDITIONS, ChartConditions.encode(conditions))
                putExtra(EXTRA_FROM, from)
                putExtra(EXTRA_SHOW_TIME_WIDGET, showTimeWidget)
                putExtra(EXTRA_BUDGET_FILTER, budgetFilter?.encode())
            }
            try {
                context.startActivity(intent)
            } catch (e: android.content.ActivityNotFoundException) {
                Toast.makeText(context, "图表明细页未注册", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
