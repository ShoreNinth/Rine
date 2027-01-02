@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.shoreninth.rine.detail

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.chart.DetailPeriodBar
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.inputLedgerText
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.ui.showLedgerMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 明细列表页（原版 detail/DetailListActivity）。
 *
 * MD3E 化：迁移 [BaseActivity] + Compose 页面，删除 `detail_list_activity.xml` 的布局依赖，
 * 统计卡 / 日分组 / 年分组 / 批量条 / 关联组底栏全部走 [DetailListCompose.kt] 与 [DetailRow]，
 * 底部日期条复用 [DetailPeriodBar]。业务查询、筛选、批量与关联组口径保持不变。
 *
 * 批量模式（DetailBatchBars 口径）、高级筛选（SearchFilterActivity）、报表下钻均已接入；
 * 「年视图」按原版归到明细日历页与报表页，本页保持月/日列表。
 */
open class DetailListActivity : BaseActivity() {

    private var bookId: Long = 0L
    private var year: Int = 0
    private var month: Int = 0
    private var sortType: Int = DetailGrouping.SORT_DATE_DESC
    /** 日期模式：0 月账单 / 1 年账单 / 2 自定义（原版 DetailQueryModel.f1852j + mCustomDate）。 */
    private var dateMode: Int = 0
    /** 自定义区间起止（原版 f1850h / f1851i，0 表示不限）。 */
    private var customStart: Long = 0L
    private var customEnd: Long = 0L
    private var keyword: String = ""

    /** 日期栏滑动提示是否在本次页面内被关掉（避免异步读配置回来又把提示显示出来）。 */
    private var dateTipDismissed = false

    private var loadJob: Job? = null
    private var firstResume = true
    private var initialized = false

    /** 来源页过滤（原版 DetailQueryModel.from，-1 = 不过滤）。 */
    private var filterFrom: Int = -1
    /** 跨账本（原版 DetailQueryModel.F）。 */
    private var crossBook: Boolean = false
    /** 列表上限（原版 DetailQueryModel.C，0 = 不限）。 */
    private var limit: Int = 0
    /** 指定明细 id（原版 DetailQueryModel.D：导入批次明细页只看该批次导入的那些行）。 */
    private var filterIds: List<Long> = emptyList()
    private var emptyTipRes: Int = R.string.detail_empty_tip
    private var customTitle: String? = null

    /** 批量选择状态与原版底部操作条。 */
    private var selectionMode by mutableStateOf(false)
    private var selected by mutableStateOf<Set<Long>>(emptySet())
    private var loadedDetails: List<DetailEntity> = emptyList()
    /** 不限月份（原版 DetailQueryModel 时间区间为空）。 */
    private var allTime: Boolean = false

    /** 关联组模式（原版 DetailLinkActivity）：只看这一组的明细，0 = 普通列表。 */
    private var linkId: Long = 0L
    /** 关联组页：从记一笔页的关联图标进来时底部条要显示「当前明细」（原版 INIT_LINK_DETAIL_ID）。 */
    private var linkDetailId: Long = -1L
    /** 关联组名（原版 DetailLinkActivity.mLinkEntity.name）。 */
    private var linkName: String? = null
    /** 周期明细模式（原版 CycleListActivity extends DetailListActivity）：只看该周期任务生成的明细。 */
    private var cycleId: Long = 0L

    /** 通用筛选（原版 DetailQueryModel.H）：管理页「查看明细」按分类/商家/标签/角色过滤。 */
    private var queryFilter: dev.shoreninth.rine.extra.DetailFilter? = null

    /** startForBatch 传入的待预选明细；等首次加载完成后再进入批量模式。 */
    private var pendingBatchDetail: DetailEntity? = null

    // ---------------- Compose 状态 ----------------

    private var tick by mutableIntStateOf(0)
    private var groups by mutableStateOf<List<DetailGroup>>(emptyList())
    private var stats by mutableStateOf(DetailStats())
    private var periodLabel by mutableStateOf("")
    private var canShift by mutableStateOf(true)
    private var showDateTip by mutableStateOf(false)
    private var titleText by mutableStateOf("")
    private var subtitleText by mutableStateOf<String?>(null)
    private var accountNames by mutableStateOf<Map<Long, String>>(emptyMap())
    private var subCategoryIcons by mutableStateOf<Map<Long, String?>>(emptyMap())
    private var showDateInRow by mutableStateOf(false)
    private var showStats by mutableStateOf(true)
    private var showSortRow by mutableStateOf(true)
    private var statsClickable by mutableStateOf(true)
    private var expandedMonths by mutableStateOf<Set<Long>>(emptySet())
    private var linkDetailName by mutableStateOf<String?>(null)
    private var showLinkRename by mutableStateOf(true)
    private var searchOpen by mutableStateOf(false)
    private var sortMenuOpen by mutableStateOf(false)

    private val settings: Settings get() = Settings.get(this)

    override fun initContentView() {
        setContentView(ComposeView(this).apply { ledgerContent { DetailListScreen() } })
    }

    override fun initView(savedInstanceState: Bundle?) {
        initialized = true
        bookId = settings.currentBookId
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR)
        month = now.get(Calendar.MONTH)

        filterFrom = intent.getIntExtra(EXTRA_FROM, -1)
        crossBook = intent.getBooleanExtra(EXTRA_CROSS_BOOK, false)
        limit = intent.getIntExtra(EXTRA_LIMIT, 0)
        filterIds = intent.getLongArrayExtra(EXTRA_IDS)?.toList().orEmpty()
        emptyTipRes = intent.getIntExtra(EXTRA_EMPTY_TIP, R.string.detail_empty_tip)
        customTitle = intent.getStringExtra(EXTRA_TITLE)
        allTime = intent.getBooleanExtra(EXTRA_ALL_TIME, false)
        linkId = intent.getLongExtra(EXTRA_LINK_ID, 0L)
        cycleId = intent.getLongExtra(EXTRA_CYCLE_ID, 0L)
        linkDetailId = intent.getLongExtra(EXTRA_LINK_DETAIL_ID, -1L)
        queryFilter = dev.shoreninth.rine.extra.DetailFilter.fromJson(intent.getStringExtra(EXTRA_FILTER))
        val batchDetailId = intent.getLongExtra(EXTRA_BATCH_DETAIL_ID, 0L)
        // 原版 DetailLinkActivity.java:77-96：关联组页 detailQueryModel.F=true（跨账本、
        // 全类型）、f1850h/f1851i 不赋值（起止日期为 null → 全时段）。老入口没有传这两个
        // extra 时这里兜底，避免关联组只显示「当前账本 + 当前月」。
        if (linkId > 0L) {
            allTime = true
            crossBook = true
        }

        titleText = customTitle ?: getString(R.string.detail_list)
        updateDateTitle()
        applyQueryPageModel()
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailListActivity)
            if (bookId <= 0L) {
                bookId = db.accountBookDao().all().firstOrNull()?.id ?: 1L
                settings.currentBookId = bookId
            }
            if (batchDetailId > 0L) {
                // 原版 DetailListViewModel.setArguments("init2")：定位到该明细的记账月
                // （q2.d.p/m，按账本 monthStartDay 口径），并预选该明细进入批量模式。
                val target = db.detailDao().findById(batchDetailId)
                if (target != null && !target.isDelete) {
                    val cal = Calendar.getInstance().apply { timeInMillis = target.time }
                    val startDay = settings.monthStartDay
                    if (startDay in 2..28 && cal.get(Calendar.DAY_OF_MONTH) < startDay) {
                        cal.add(Calendar.MONTH, -1)
                    }
                    year = cal.get(Calendar.YEAR)
                    month = cal.get(Calendar.MONTH)
                    pendingBatchDetail = target
                    updateDateTitle()
                }
            }
            reload()
        }
        lifecycleScope.launch {
            val dismissed = AppDatabase.get(this@DetailListActivity).appConfigDao()
                .get(KEY_DATE_TIP)?.toBoolean() ?: false
            if (!dismissed && !dateTipDismissed) showDateTip = true
        }
    }

    // ---------------- 页面组合 ----------------

    @Composable
    private fun DetailListScreen() {
        val colors = MaterialTheme.colorScheme
        Scaffold(
            topBar = { DetailTopBar() },
            bottomBar = { DetailBottomBar() }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                Column(Modifier.fillMaxSize().background(colors.background)) {
                    if (searchOpen) {
                        OutlinedTextField(
                            value = keyword,
                            onValueChange = { keyword = it; reload() },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.action_search), color = colors.onSurfaceVariant) }
                        )
                    }
                    LazyColumn(
                        Modifier.fillMaxSize().imePadding(),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        @Suppress("UNUSED_VARIABLE")
                        val t = tick
                        if (showStats || showSortRow) {
                            item(key = "stats") {
                                DetailStatsCard(
                                    stats = stats,
                                    showStats = showStats,
                                    showSortRow = showSortRow,
                                    clickable = statsClickable,
                                    onStatsClick = ::openStatsChart,
                                    onSortClick = { sortMenuOpen = true }
                                )
                            }
                        }
                        if (groups.isEmpty()) {
                            item(key = "empty") {
                                Text(
                                    stringResource(emptyTipRes),
                                    Modifier.fillMaxWidth().padding(vertical = 96.dp),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 15.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            val rowConfig = DetailRowConfig(
                                showDate = showDateInRow,
                                accountNames = accountNames,
                                subCategoryIcons = subCategoryIcons
                            )
                            groups.forEach { group ->
                                if (dateMode == 1) {
                                    item(key = "month_${group.dayStart}") {
                                        DetailYearGroupHeader(
                                            group = group,
                                            expanded = group.dayStart in expandedMonths,
                                            onClick = { toggleMonth(group.dayStart) }
                                        )
                                    }
                                    if (group.dayStart in expandedMonths) {
                                        items(group.items, key = { "d_${it.id}" }) { detail ->
                                            DetailRowItem(detail, rowConfig)
                                        }
                                    }
                                } else {
                                    item(key = "day_${group.dayStart}_${group.title}") {
                                        DetailDayGroupHeader(group) { createNewOnDay(group) }
                                    }
                                    items(group.items, key = { "d_${it.id}" }) { detail ->
                                        DetailRowItem(detail, rowConfig)
                                    }
                                }
                            }
                        }
                    }
                }
                if (hasDateBar && !selectionMode) {
                    AddEntryFab(
                        modifier = Modifier.align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 16.dp)
                    )
                }
            }
        }
        if (sortMenuOpen) {
            val labels = resources.getStringArray(R.array.detail_list_sort)
            DropdownMenu(
                expanded = true,
                onDismissRequest = { sortMenuOpen = false }
            ) {
                labels.forEachIndexed { index, label ->
                    DropdownMenuItem(
                        text = { Text(label, color = colors.onSurface) },
                        onClick = {
                            sortType = index
                            sortMenuOpen = false
                            reload()
                        }
                    )
                }
            }
        }
    }

    @Composable
    private fun DetailTopBar() {
        val colors = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth().background(colors.surface)
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { performBackPressed() }) {
                Icon(
                    painterResource(R.drawable.ic_ui_back), "返回",
                    Modifier.size(24.dp), tint = colors.onSurface
                )
            }
            Column(
                Modifier.weight(1f).clickable(onClick = ::onTitleClick)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    titleText,
                    color = colors.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitleText.isNullOrEmpty()) {
                    Text(
                        subtitleText.orEmpty(),
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (cycleId > 0L) {
                IconButton(onClick = { openCycleEdit() }) {
                    Icon(
                        painterResource(R.drawable.ic_ui_edit), stringResource(R.string.action_edit),
                        Modifier.size(22.dp), tint = colors.onSurface
                    )
                }
            } else {
                IconButton(onClick = { searchOpen = !searchOpen }) {
                    Icon(
                        painterResource(R.drawable.ic_ui_search), stringResource(R.string.action_search),
                        Modifier.size(22.dp), tint = colors.onSurface
                    )
                }
                if (linkId <= 0L) {
                    IconButton(onClick = { SearchActivity.start(this@DetailListActivity) }) {
                        Icon(
                            painterResource(R.drawable.ic_ui_search), stringResource(R.string.action_search_all),
                            Modifier.size(22.dp), tint = colors.onSurface
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun DetailBottomBar() {
        when {
            selectionMode -> DetailBatchBar(
                count = selected.size,
                totalText = batchTotalText(),
                allSelected = selected.isNotEmpty() && selected.size == loadedDetails.size,
                actions = batchActions(),
                onSelectAll = { checked ->
                    selected = if (checked) loadedDetails.map { it.id }.toSet() else emptySet()
                }
            )
            linkId > 0L -> DetailLinkBottomBar(
                currentDetailName = linkDetailName,
                showRename = showLinkRename,
                onOpenCurrent = { openCurrentLinkDetail() },
                onRename = { showRenameDialog() },
                onLinkOff = { linkOff() },
                onCopy = { copyAll() },
                onBatch = { enterSelection(null) }
            )
            hasDateBar -> DetailPeriodBar(
                periodLabel, canShift, showDateTip,
                onDate = { hideDateTip(); showMonthPicker() },
                onShift = { offset -> hideDateTip(); shiftDate(offset) }
            )
        }
    }

    @Composable
    private fun DetailRowItem(detail: DetailEntity, config: DetailRowConfig) {
        DetailRow(
            detail = detail,
            config = config,
            selectable = selectionMode,
            checked = detail.id in selected,
            cornerFirst = true,
            cornerLast = true,
            onClick = { if (selectionMode) toggleSelect(detail) else openDetail(detail) },
            onLongClick = {
                if (selectionMode) toggleSelect(detail) else showDetailActionMenu(detail)
            }
        )
    }

    @Composable
    private fun AddEntryFab(modifier: Modifier = Modifier) {
        val colors = MaterialTheme.colorScheme
        Surface(
            modifier = modifier.size(56.dp)
                .combinedClickable(
                    onClick = { startActivity(Intent(this, DetailCreateActivity::class.java)) },
                    onLongClick = { dev.shoreninth.rine.voice.VoiceEntryActivity.start(this) }
                ),
            shape = CircleShape,
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            shadowElevation = 6.dp
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_ui_add), stringResource(R.string.action_add),
                    Modifier.size(24.dp)
                )
            }
        }
    }

    @Composable
    private fun batchTotalText(): String {
        val total = loadedDetails.filter { it.id in selected }
            .filter { it.detailType == DetailEntity.TYPE_SPEEDING }
            .sumOf { it.amount }
        return if (settings.hideAmount) DetailFormat.HIDE_TEXT else AmountUtils.display(total, settings.amountCompact)
    }

    @Composable
    private fun batchActions(): List<DetailBatchAction> {
        val enabled = selected.isNotEmpty()
        val multi = selected.size >= 2
        return listOf(
            DetailBatchAction(getString(R.string.action_migrate), R.drawable.ic_book_move, enabled,
                onClick = ::migrateSelected),
            DetailBatchAction(getString(R.string.action_edit), R.drawable.ic_ui_edit, enabled,
                onClick = ::openBatchEdit),
            DetailBatchAction(getString(R.string.detail_merge), R.drawable.ic_merge, multi,
                onClick = ::confirmMergeSelected),
            DetailBatchAction(getString(R.string.detail_link), R.drawable.ic_link, multi,
                onClick = ::confirmLinkSelected),
            DetailBatchAction(getString(R.string.action_check), R.drawable.ic_check_circle_outline, enabled,
                onClick = ::markSelectedChecked),
            DetailBatchAction(getString(R.string.action_delete), R.drawable.ic_ui_trash, enabled,
                destructive = true, onClick = ::confirmDeleteSelected),
            DetailBatchAction(getString(R.string.action_export), R.drawable.ic_export, enabled,
                onClick = ::exportSelected)
        )
    }

    // ---------------- 日期标题 ----------------

    private fun onTitleClick() {
        if (linkId > 0L) {
            if (linkName != LINK_NAME_REFUND) showRenameDialog()
        } else {
            showMonthPicker()
        }
    }

    /**
     * 原版 DetailListActivity.initView:290-297 + onEventDateUpdate:131-144：
     * 日期条存在时，工具栏标题 = getDate(true)，日期条标题 = getDate(false)；
     * 自定义「全部」区间时隐藏左右箭头（h.f2771e）。没有日期条的查询页不设日期标题（原版整段在 if (c) 里）。
     */
    private fun updateDateTitle() {
        if (!hasDateBar) return
        val fullTitle = when (dateMode) {
            1 -> DetailFormat.yearTitle(year)
            2 -> DetailFormat.rangeTitle(customStart, customEnd)
            else -> DetailFormat.monthTitle(year, month)
        }
        titleText = fullTitle
        periodLabel = fullTitle
        canShift = dateMode != 2 || (customStart > 0L && customEnd > 0L)
    }

    /** 左右箭头：月模式切月、年模式切年、自定义区间整体平移（原版 DetailListViewModel.updateDate）。 */
    private fun shiftDate(offset: Int) {
        when (dateMode) {
            1 -> year += offset
            2 -> {
                if (customStart <= 0L || customEnd <= 0L) return
                val span = (customEnd - customStart) / DetailFormat.DAY
                val delta = span * offset
                customStart = shiftDays(customStart, delta)
                customEnd = shiftDays(customEnd, delta)
            }
            else -> {
                val (y, m) = DateUtils.monthOffset(year, month, offset)
                year = y
                month = m
            }
        }
        updateDateTitle()
        reload()
    }

    private fun shiftDays(time: Long, days: Long): Long =
        Calendar.getInstance().apply { timeInMillis = time }.apply {
            add(Calendar.DAY_OF_MONTH, days.toInt())
        }.timeInMillis

    /** 日期选择（原版 DetailDatePickerDialog：月账单 / 年账单 / 自定义三个 Tab）。 */
    private fun showMonthPicker() {
        if (!hasDateBar) return
        DetailDatePickerDialog.show(
            this,
            dateMode,
            year,
            month,
            customStart,
            customEnd
        ) { mode: Int, y: Int, m: Int, start: Long, end: Long ->
            when (mode) {
                1 -> {
                    dateMode = 1
                    year = y
                }
                2 -> {
                    dateMode = 2
                    customStart = start
                    customEnd = end
                }
                else -> {
                    dateMode = 0
                    year = y
                    month = m
                }
            }
            updateDateTitle()
            reload()
        }
    }

    // ---------------- 统计卡点击 ----------------

    /**
     * 统计卡点击进报表（原版 detail/e0.java:26-37 + DetailListActivity.java:50-58）：
     * index 0=左卡（收入）、1=中卡（支出）、2=右卡（结余）；
     * 原版 e0 把左卡映射到 startChart(1)=chart_type_income，中卡映射到 startChart(0)=chart_type_speeding_item。
     */
    private fun openStatsChart(index: Int) {
        val now = java.util.Calendar.getInstance()
        val chartYear = if (year > 0) year else now.get(java.util.Calendar.YEAR)
        val chartMonth = month.coerceIn(0, 11)
        val dateType = when (dateMode) {
            2 -> dev.shoreninth.rine.chart.ChartPeriod.TYPE_CUSTOM
            1 -> dev.shoreninth.rine.chart.ChartPeriod.TYPE_YEAR
            else -> dev.shoreninth.rine.chart.ChartPeriod.TYPE_MONTH
        }
        val rangeStart = if (dateMode == 2) customStart.coerceAtLeast(0L) else 0L
        // 弹窗给的是闭区间（当天 23:59:59.999），报表页按左闭右开取数，这里 +1ms。
        val rangeEnd = if (dateMode == 2 && customEnd > 0L) customEnd + 1 else 0L
        when (index) {
            0 -> dev.shoreninth.rine.chart.ChartListActivity.start(
                this, getString(R.string.chart_type_income), DetailEntity.TYPE_INCOME,
                chartYear, chartMonth, dateType = dateType, rangeStart = rangeStart, rangeEnd = rangeEnd,
                from = 5
            )
            1 -> dev.shoreninth.rine.chart.ChartListActivity.start(
                this, getString(R.string.chart_type_speeding_item), DetailEntity.TYPE_SPEEDING,
                chartYear, chartMonth, dateType = dateType, rangeStart = rangeStart, rangeEnd = rangeEnd,
                from = 5
            )
            else -> dev.shoreninth.rine.chart.ChartListActivity.start(
                this, getString(R.string.chart_type_balance_day), dev.shoreninth.rine.chart.ChartFragment.TYPE_ALL,
                chartYear, chartMonth, dateType = dateType, rangeStart = rangeStart, rangeEnd = rangeEnd,
                from = 5
            )
        }
    }

    // ---------------- 关联组页底部操作条 ----------------

    private fun showRenameDialog() {
        val id = linkId
        if (id <= 0L) return
        inputLedgerText(getText(R.string.action_rename), linkName, getText(R.string.common_error_name), maxLength = 30) { name ->
            if (name.isEmpty()) {
                toast(getString(R.string.common_error_name))
                return@inputLedgerText
            }
            if (name == linkName) return@inputLedgerText
            lifecycleScope.launch {
                val db = AppDatabase.get(this@DetailListActivity)
                db.detailLinkDao().find(id)?.let {
                    it.name = name
                    db.detailLinkDao().update(it)
                }
                linkName = name
                titleText = name
                reload()
            }
        }
    }

    /** 原版 DetailLinkActivity.updateCurrentDetail:98-106：底部条显示当前明细分类，点击进编辑页。 */
    private fun updateCurrentDetail() {
        if (linkDetailId <= 0L) {
            linkDetailName = null
            return
        }
        lifecycleScope.launch {
            val detail = AppDatabase.get(this@DetailListActivity).detailDao().findById(linkDetailId)
            linkDetailName = detail?.itemTypeName
        }
    }

    private fun openCurrentLinkDetail() {
        if (linkDetailId <= 0L) return
        lifecycleScope.launch {
            val detail = AppDatabase.get(this@DetailListActivity).detailDao().findById(linkDetailId)
                ?: return@launch
            DetailOpen.open(this@DetailListActivity, detail)
        }
    }

    /**
     * 原版 DetailLinkActivity.copyAll:28-36 + detail/v1.java case 10：
     * 在当前时间整体复制这一组明细（第 i 笔时间 = now - i，新建一个同名关联组）。
     */
    private fun copyAll() {
        val id = linkId
        if (id <= 0L) return
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailListActivity)
            val details = db.detailDao().listByLink(id)
            if (details.isEmpty()) {
                toast(getString(R.string.error))
                return@launch
            }
            this@DetailListActivity.showLedgerMessage(this@DetailListActivity.getText(R.string.detail_link_copy),
                getString(R.string.detail_link_copy_msg, details.size)) {
                lifecycleScope.launch {
                    val source = db.detailLinkDao().find(id)
                    val targetId = db.detailLinkDao().insert(
                        dev.shoreninth.rine.data.entity.DetailLinkEntity(
                            name = source?.name ?: getString(R.string.detail_link_default_name)
                        )
                    )
                    val now = System.currentTimeMillis()
                    details.forEachIndexed { index, detail ->
                        val copy = detail.copy(
                            id = 0L,
                            time = now - index,
                            linkId = targetId,
                            lastUpdateTime = now
                        )
                        db.detailDao().insert(copy)
                    }
                    db.accountDao().all().forEach { repo(db).recomputeAccountBalance(it.id) }
                    toast(getString(R.string.detail_link_copy_success))
                    finish()
                }
            }
        }
    }

    /** 原版 DetailLinkActivity.linkOff:40-48 + detail/v1.java case 9：清空整组关联并删除关联实体。 */
    private fun linkOff() {
        val id = linkId
        if (id <= 0L) return
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailListActivity)
            val details = db.detailDao().listByLink(id)
            if (details.isEmpty()) {
                toast(getString(R.string.error))
                return@launch
            }
            this@DetailListActivity.showLedgerMessage(this@DetailListActivity.getText(R.string.detail_cancel_link),
                getString(R.string.detail_link_off_msg, details.size)) {
                lifecycleScope.launch {
                    val now = System.currentTimeMillis()
                    details.forEach {
                        it.linkId = 0L
                        it.lastUpdateTime = now
                        db.detailDao().update(it)
                    }
                    db.detailLinkDao().deleteById(id)
                    toast(getString(R.string.detail_link_off_success))
                    finish()
                }
            }
        }
    }

    /**
     * 原版 DetailLinkActivity.updateListView:143-168：只有组内 ≥2 笔且组名不是「报销关联」时才设副标题；
     * 「退款关联」显示「退款 X」，其余「合计 X」。金额按 item_show_micrometer 决定是否千分位
     * （原版 x9.d.v ? utils.b.e : utils.b.a）。
     */
    private suspend fun linkSubtitle(
        db: AppDatabase,
        link: dev.shoreninth.rine.data.entity.DetailLinkEntity?
    ): String? {
        if (link == null) return null
        val details = db.detailDao().listByLink(link.id)
        if (details.size < 2 || link.name == LINK_NAME_BX) return null
        val sum = details.sumOf { detail ->
            if (link.name == LINK_NAME_REFUND && detail.refundAmount > 0.0) detail.refundAmount
            else detail.amount
        }
        val amount =
            if (settings.itemShowMicrometer) AmountUtils.grouped(sum) else AmountUtils.plain(sum)
        return if (link.name == LINK_NAME_REFUND) {
            getString(R.string.detail_refund) + " " + amount
        } else {
            getString(R.string.batch_amount, amount)
        }
    }

    /** 长按明细的操作菜单，对齐原版 `account/vm/b.java:532-568 u(activity, detail, true, callback)`。 */
    private fun showDetailActionMenu(detail: DetailEntity) {
        DetailActions.show(this, detail, onBatch = { enterSelection(detail) }) { reload() }
    }

    /** 条目点击，复刻原版 `DetailCreateStarter`。 */
    protected open fun openDetail(detail: DetailEntity) {
        // 原版 detail/DetailLinkActivity.java:139-141 startEdit：
        // 关联组页里点某一笔直接进编辑页，而不是再次进同一个关联组页。
        if (linkId > 0L) {
            DetailCreateActivity.startEditFromLink(this, detail.id)
            return
        }
        DetailOpen.open(this, detail)
    }

    /** 原版 j0.java:80-94：点日分组标题 → 按该组第一笔的日期新建一笔（保留当前时分）。 */
    private fun createNewOnDay(group: DetailGroup) {
        if (selectionMode || DetailGrouping.isSortByAmount(sortType)) return
        val first = group.items.firstOrNull() ?: return
        val source = Calendar.getInstance().apply { timeInMillis = first.time }
        val target = Calendar.getInstance()
        target.set(
            source.get(Calendar.YEAR),
            source.get(Calendar.MONTH),
            source.get(Calendar.DAY_OF_MONTH)
        )
        DetailCreateActivity.startAt(this, target.timeInMillis)
    }

    /** 年账单月份分组展开/收起（原版 expandFirstParent + ExpandableAdapter）。 */
    private fun toggleMonth(dayStart: Long) {
        expandedMonths = if (dayStart in expandedMonths) expandedMonths - dayStart else expandedMonths + dayStart
    }

    /**
     * 按来源页设置统计卡 / 排序行（原版 DetailQueryModel 的 d=统计卡、g=排序行、f1866y=行内日期）：
     * - 主列表 c=d=g=true；
     * - 关联组页 detail/DetailLinkActivity.java:77-96：d、g 保持默认 true；
     * - 周期页 setting/cycle/CycleListActivity.java:19-34：d=true、g=false（无排序行）；
     * - 自动记账明细 setting/auto/o.java:75-90：d=false、f1866y=true → 整个表头不 inflate，行内显示日期；
     * - 导入批次明细 setting/export/q.java:26-37：d=false、g=true → 只有排序行没有统计卡。
     */
    private fun applyQueryPageModel() {
        statsClickable = hasDateBar
        when {
            hasDateBar || linkId > 0L || queryFilter != null -> {
                showStats = true
                showSortRow = true
            }
            cycleId > 0L -> {
                showStats = true
                showSortRow = false
            }
            filterFrom == DetailEntity.FROM_AUTO -> {
                showStats = false
                showSortRow = false
            }
            else -> {
                showStats = false
                showSortRow = true
            }
        }
    }

    /** 是否有底部日期条（原版 DetailQueryModel.c）。 */
    private val hasDateBar: Boolean
        get() = filterFrom < 0 && linkId <= 0L && cycleId <= 0L && queryFilter == null

    private fun hideDateTip() {
        if (dateTipDismissed) return
        showDateTip = false
        dateTipDismissed = true
        lifecycleScope.launch {
            AppDatabase.get(this@DetailListActivity).appConfigDao()
                .put(AppConfigEntity(KEY_DATE_TIP, "true"))
        }
    }

    // ---------------- 数据 ----------------

    /** 周期明细页右上角「编辑」：按任务类型进对应的编辑页（原版 CycleListActivity.onOptionsItemSelected）。 */
    private fun openCycleEdit() {
        if (cycleId <= 0L) return
        lifecycleScope.launch {
            val cycle = AppDatabase.get(this@DetailListActivity).cycleDao().find(cycleId) ?: return@launch
            when {
                dev.shoreninth.rine.budget.cycle.CycleSchedule.isInstallment(cycle) ->
                    dev.shoreninth.rine.detail.extra.InstallmentCreateActivity.startEdit(this@DetailListActivity, cycle.id)
                cycle.cycleType == dev.shoreninth.rine.data.entity.CycleEntity.KIND_FAMILY ->
                    dev.shoreninth.rine.detail.extra.FamilyCardActivity.start(this@DetailListActivity, cycle.id)
                else -> dev.shoreninth.rine.budget.CycleEditActivity.start(this@DetailListActivity, cycle.id)
            }
        }
    }

    private fun reload() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            // 原版 DetailQueryModel.f1850h/f1851i：月账单取整月、年账单取整年、自定义取所选区间
            val (start, end) = when {
                allTime -> 0L to Long.MAX_VALUE
                dateMode == 2 -> customStart.coerceAtLeast(0L) to
                    (if (customEnd > 0L) customEnd else Long.MAX_VALUE)
                dateMode == 1 -> DateUtils.monthRange(year, 0, settings.monthStartDay).first to
                    DateUtils.monthRange(year, 11, settings.monthStartDay).second
                else -> DateUtils.monthRange(year, month, settings.monthStartDay)
            }
            val db = AppDatabase.get(this@DetailListActivity)
            val all = if (crossBook) {
                db.accountBookDao().all().flatMap { db.detailDao().listRange(it.id, start, end) }
            } else {
                db.detailDao().listRange(bookId, start, end)
            }.let { source ->
                val byLink = if (linkId <= 0L) source else source.filter { it.linkId == linkId }
                val byCycle = if (cycleId <= 0L) byLink else byLink.filter { it.cycleId == cycleId }
                val byIds = if (filterIds.isEmpty()) byCycle else {
                    val ids = filterIds.toHashSet()
                    byCycle.filter { ids.contains(it.id) }
                }
                val filtered = if (filterFrom < 0) byIds else byIds.filter { it.from == filterFrom }
                if (limit > 0) filtered.sortedByDescending { it.time }.take(limit) else filtered
            }
            val visible = DetailVisibility.filter(all, settings.hideSystemType)
            val matched = queryFilter?.filter(visible) ?: visible
            val list = if (keyword.isBlank()) matched else matched.filter { matches(it, keyword) }
            loadedDetails = list
            if (linkId > 0L) {
                val link = db.detailLinkDao().find(linkId)
                linkName = link?.name ?: getString(R.string.detail_link_default_name)
                titleText = linkName.orEmpty()
                subtitleText = linkSubtitle(db, link)
                showLinkRename = linkName != LINK_NAME_REFUND
                updateCurrentDetail()
            }
            // 原版 DetailListViewModel.transformData：年账单按「年+月」分组（DetailYearListAdapter），
            // 其余按月内按日分组。
            val yearMode = dateMode == 1
            val built =
                if (yearMode) DetailGrouping.buildMonths(list)
                else DetailGrouping.build(list, sortType)
            if (yearMode && expandedMonths.isEmpty() && built.isNotEmpty()) {
                expandedMonths = setOf(built.first().dayStart)
            }
            // 原版 needShowAvg()：开始日期有效且区间大于 1 天才显示日均（「全部」区间不显示）
            val days = if (start > 0L) DetailGrouping.daysOf(start, end) else 1
            // 原版 DetailListViewModel.showItemDate() = isSortByAmount() || searchModel.f1866y：
            // 金额排序时行内显示日期；自动记账明细页（setting/auto/o.java:86）f1866y=true 恒显示日期；
            // 年账单模式下分组成员是月份，行内必须带日期（原版 DetailYearListAdapter.ChildHolder 固定 true）
            showDateInRow = DetailGrouping.isSortByAmount(sortType) ||
                filterFrom == DetailEntity.FROM_AUTO || yearMode
            accountNames = db.accountDao().all().associate { it.id to it.name }
            subCategoryIcons = db.subCategoryDao().all().associate { it.id to it.icon }
            groups = built
            stats = DetailGrouping.stats(list, start > 0L && days > 1, days, sortText(list.size))
            tick++
            pendingBatchDetail?.let { target ->
                pendingBatchDetail = null
                if (loadedDetails.any { it.id == target.id }) enterSelection(target)
            }
        }
    }

    // ---------------- 批量模式 ----------------

    /** 长按明细进入批量模式（原版行为）；detail 为 null 表示关联组页「批量」按钮进入（不预选）。 */
    private fun enterSelection(detail: DetailEntity?) {
        if (selectionMode) return
        selectionMode = true
        selected = detail?.let { setOf(it.id) } ?: emptySet()
    }

    private fun exitSelection() {
        selectionMode = false
        selected = emptySet()
    }

    private fun toggleSelect(detail: DetailEntity) {
        selected = if (detail.id in selected) selected - detail.id else selected + detail.id
    }

    private fun confirmDeleteSelected() {
        val ids = selected.toList()
        if (ids.isEmpty()) return
        showLedgerMessage(getText(R.string.action_delete), String.format("确定删除选中的 %d 笔明细吗？", ids.size),
            getText(R.string.action_delete)) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@DetailListActivity)
                val repo = LedgerRepository(db)
                ids.forEach { repo.delete(it) }
                db.accountDao().all().forEach { repo.recomputeAccountBalance(it.id) }
                exitSelection()
                reload()
            }
        }
    }

    override fun onBackPressedCompat(): Boolean {
        if (selectionMode) {
            exitSelection()
            return true
        }
        return super.onBackPressedCompat()
    }

    /** 批量对账：把选中明细标记为已核对（口径同 ExtraReconciliation：refundAccountId == -100）。 */
    private fun markSelectedChecked() {
        val ids = selected.toList()
        if (ids.isEmpty()) return
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailListActivity)
            ids.forEach { id ->
                db.detailDao().findById(id)?.let { detail ->
                    dev.shoreninth.rine.extra.ExtraReconciliation.setChecked(db, detail, true)
                }
            }
            toast(getString(R.string.account_reconciliation_confirm_tip, ids.size))
            exitSelection()
            reload()
        }
    }

    /** 批量迁出：把选中明细移动到其它账本。 */
    private fun migrateSelected() {
        val ids = selected.toList()
        if (ids.isEmpty()) return
        lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailListActivity)
            val books = db.accountBookDao().all().filter { it.id != bookId }
            if (books.isEmpty()) return@launch
            val names = books.map { it.name }.toTypedArray()
            chooseOne(getString(R.string.action_migrate), names.toList(), -1) { which ->
                lifecycleScope.launch {
                    val target = books[which]
                    ids.forEach { id ->
                        db.detailDao().findById(id)?.let { detail ->
                            detail.bookId = target.id
                            detail.lastUpdateTime = System.currentTimeMillis()
                            db.detailDao().update(detail)
                        }
                    }
                    db.accountDao().all().forEach { repo(db).recomputeAccountBalance(it.id) }
                    exitSelection()
                    reload()
                }
            }
        }
    }

    /** 合并明细：把选中明细合成一笔（金额相加，保留最早那笔的分类/账户）。 */
    private fun confirmMergeSelected() {
        val ids = selected.toList()
        if (ids.size < 2) return
        showLedgerMessage(getText(R.string.detail_merge), getString(R.string.detail_merge_msg, ids.size)) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@DetailListActivity)
                val repo = repo(db)
                val details = ids.mapNotNull { db.detailDao().findById(it) }.sortedBy { it.time }
                if (details.size < 2) return@launch
                val base = details.first()
                base.amount = details.sumOf { it.amount }
                base.lastUpdateTime = System.currentTimeMillis()
                db.detailDao().update(base)
                details.drop(1).forEach { repo.delete(it.id) }
                db.accountDao().all().forEach { repo.recomputeAccountBalance(it.id) }
                exitSelection()
                reload()
            }
        }
    }

    /** 导出明细：把选中明细拼成 CSV 文本分享。 */
    private fun exportSelected() {
        val details = loadedDetails.filter { it.id in selected }
        if (details.isEmpty()) return
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
        val sb = StringBuilder()
        sb.append("日期,类型,分类,账户,金额,备注\n")
        details.forEach { d ->
            val type = if (d.detailType == DetailEntity.TYPE_INCOME) "收入" else "支出"
            sb.append(fmt.format(java.util.Date(d.time))).append(',')
                .append(type).append(',')
                .append(d.typeName ?: "").append(',')
                .append(accountNames[d.accountId] ?: "").append(',')
                .append(AmountUtils.plain(d.amount)).append(',')
                .append((d.remark ?: "").replace(",", " ")).append('\n')
        }
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, getString(R.string.action_export))
            putExtra(android.content.Intent.EXTRA_TEXT, sb.toString())
        }
        startActivity(android.content.Intent.createChooser(intent, getString(R.string.action_export)))
    }

    private fun repo(db: AppDatabase) = LedgerRepository(db)

    /** 关联明细：给选中的多笔明细打上同一个 linkId（行内会显示关联图标）。 */
    private fun confirmLinkSelected() {
        val ids = selected.toList()
        if (ids.size < 2) return
        showLedgerMessage(getText(R.string.detail_link), getString(R.string.batch_link, ids.size)) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@DetailListActivity)
                val linkId = db.detailLinkDao().insert(
                    dev.shoreninth.rine.data.entity.DetailLinkEntity(
                        name = getString(R.string.detail_link_default_name)
                    )
                )
                ids.forEach { id ->
                    db.detailDao().findById(id)?.let { detail ->
                        detail.linkId = linkId
                        detail.lastUpdateTime = System.currentTimeMillis()
                        db.detailDao().update(detail)
                    }
                }
                toast(getString(R.string.batch_link_success))
                exitSelection()
                reload()
            }
        }
    }

    /** 批量编辑入口，对齐原版 `detail/base/i.java case 2`。 */
    private fun openBatchEdit() {
        val selectedIds = selected.toSet()
        if (selectedIds.isEmpty()) return
        val byType = loadedDetails.filter { selectedIds.contains(it.id) && it.detailType != DetailEntity.TYPE_SYSTEM }
            .groupBy { it.detailType }
        if (byType.isEmpty()) {
            toast(getString(R.string.batch_no_change))
            return
        }
        if (byType.size > 1) {
            val types = byType.keys.toList()
            val labels = types.map {
                    getString(R.string.batch_edit_item, byType.getValue(it).size, batchTypeLabel(it))
                }
            chooseOne(getString(R.string.batch_edit_dialog_title), labels, -1) { which ->
                val type = types[which]
                DetailBatchEditActivity.start(this, byType.getValue(type).map { it.id }.toLongArray(), type)
            }
            return
        }
        val entry = byType.entries.first()
        DetailBatchEditActivity.start(this, entry.value.map { it.id }.toLongArray(), entry.key)
    }

    private fun batchTypeLabel(type: Int): String = when (type) {
        DetailEntity.TYPE_INCOME -> "收入"
        DetailEntity.TYPE_TRANSFER -> "转账"
        DetailEntity.TYPE_BORROW -> "借贷"
        else -> "支出"
    }

    private fun matches(detail: DetailEntity, keyword: String): Boolean {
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

    private fun sortText(count: Int): String {
        val labels = resources.getStringArray(R.array.detail_list_sort)
        val label = labels.getOrElse(sortType) { labels.firstOrNull().orEmpty() }
        return getString(R.string.detail_sort_amount, count) + " " + label
    }

    // ---------------- 生命周期 ----------------

    override fun onResume() {
        super.onResume()
        if (firstResume) {
            firstResume = false
            return
        }
        if (initialized && bookId > 0L) reload()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val KEY_DATE_TIP = "tip_date_select_bottom_layout2"

        private const val EXTRA_FROM = "from"
        private const val EXTRA_CROSS_BOOK = "cross_book"
        private const val EXTRA_LIMIT = "limit"
        /** 原版 DetailQueryModel.D（导入批次明细页按批次过滤）。 */
        private const val EXTRA_IDS = "detail_ids"
        private const val EXTRA_EMPTY_TIP = "empty_tip"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_ALL_TIME = "all_time"
        private const val EXTRA_LINK_ID = "link_id"
        private const val EXTRA_LINK_DETAIL_ID = "INIT_LINK_DETAIL_ID"
        private const val EXTRA_CYCLE_ID = "cycle_id"
        private const val EXTRA_FILTER = "query_filter"
        private const val EXTRA_BATCH_DETAIL_ID = "batch_detail_id"

        /** 原版 DetailLinkActivity 里硬编码比较的两个组名。 */
        private const val LINK_NAME_REFUND = "退款关联"
        private const val LINK_NAME_BX = "报销关联"

        /** 关联组页入口（原版 DetailLinkActivity.start）。 */
        fun startLink(context: Context, linkId: Long, detailId: Long = -1L) {
            val intent = Intent(context, DetailListActivity::class.java)
                .putExtra(EXTRA_LINK_ID, linkId)
                .putExtra(EXTRA_LINK_DETAIL_ID, detailId)
                .putExtra(EXTRA_TITLE, context.getString(R.string.detail_link_default_name))
                .putExtra(EXTRA_EMPTY_TIP, R.string.detail_link_empty)
                .putExtra(EXTRA_ALL_TIME, true)
                .putExtra(EXTRA_CROSS_BOOK, true)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 周期明细入口（原版 setting/cycle/CycleListActivity.start(context, cycleId)）。 */
        fun startForCycle(context: Context, cycleId: Long, installment: Boolean = false) {
            val intent = Intent(context, DetailListActivity::class.java).apply {
                putExtra(EXTRA_CYCLE_ID, cycleId)
                putExtra(
                    EXTRA_TITLE,
                    context.getString(
                        if (installment) R.string.cycle_list_title_installment else R.string.cycle_list_title
                    )
                )
                putExtra(EXTRA_EMPTY_TIP, R.string.cycle_list_empty)
                putExtra(EXTRA_ALL_TIME, true)
            }
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 批量入口（原版 DetailListActivity.startForBatch(context, detailId)）。 */
        fun startForBatch(context: Context, detail: DetailEntity) {
            val intent = Intent(context, DetailListActivity::class.java)
                .putExtra(EXTRA_BATCH_DETAIL_ID, detail.id)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 明细列表入口（原版 DetailListActivity.start）。 */
        fun start(context: Context) {
            val intent = Intent(context, DetailListActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 带来源过滤的明细入口（原版 DetailQueryModel）。 */
        fun startFiltered(
            context: Context,
            from: Int,
            title: String? = null,
            crossBook: Boolean = false,
            limit: Int = 0,
            emptyTipRes: Int = R.string.detail_empty_tip,
            allTime: Boolean = false,
            ids: List<Long> = emptyList(),
            filter: dev.shoreninth.rine.extra.DetailFilter? = null
        ) {
            val intent = Intent(context, DetailListActivity::class.java).apply {
                putExtra(EXTRA_FROM, from)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_CROSS_BOOK, crossBook)
                putExtra(EXTRA_LIMIT, limit)
                putExtra(EXTRA_EMPTY_TIP, emptyTipRes)
                putExtra(EXTRA_ALL_TIME, allTime)
                if (ids.isNotEmpty()) putExtra(EXTRA_IDS, ids.toLongArray())
                if (filter != null) putExtra(EXTRA_FILTER, dev.shoreninth.rine.extra.DetailFilter.toJson(filter))
            }
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
