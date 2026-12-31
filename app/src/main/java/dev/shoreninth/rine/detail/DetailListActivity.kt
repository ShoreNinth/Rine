package dev.shoreninth.rine.detail

import dev.shoreninth.rine.ui.inputLedgerText
import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.chooseOne
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.appcompat.widget.SearchView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.databinding.DetailListActivityBinding
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.chart.DetailPeriodBar
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 明细列表页（原版 detail/DetailListActivity）。
 *
 * 布局：res/layout/detail_list_activity.xml
 * - 顶部工具栏：返回 + 月份标题（可点开切月）+ 搜索菜单（排序入口在统计卡下方 tvSort）
 * - 列表：统计卡（detail_list_header）+ 按日分组（detail_list_group）+ 明细行（detail_list_item）
 * - 底部日期条：左右箭头切月、可左右滑动切月、点标题选月
 * - 空态 EmptyView、FAB 记一笔
 *
 * 批量模式（DetailBatchBars）、高级筛选（SearchFilterActivity）、报表下钻均已接入；
 * 「年视图」按原版归到明细日历页与报表页，本页保持月/日列表。
 */
open class DetailListActivity : BaseActivity() {

    private lateinit var binding: DetailListActivityBinding
    private lateinit var adapter: DetailListAdapter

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
    private var showDateTip by mutableStateOf(false)
    private var periodLabel by mutableStateOf("")
    private var canShift by mutableStateOf(true)

    private var loadJob: Job? = null
    private var firstResume = true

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
    private var selectionMode: Boolean = false
    private var loadedDetails: List<dev.shoreninth.rine.data.entity.DetailEntity> = emptyList()
    /** 不限月份（原版 DetailQueryModel 时间区间为空）。 */
    private var allTime: Boolean = false

    /** 关联组模式（原版 DetailLinkActivity）：只看这一组的明细，0 = 普通列表。 */
    private var linkId: Long = 0L
    /** 关联组页：从记一笔页的关联图标进来时底部条要显示「当前明细」（原版 INIT_LINK_DETAIL_ID）。 */
    private var linkDetailId: Long = -1L
    /** 关联组名（原版 DetailLinkActivity.mLinkEntity.name）。 */
    private var linkName: String? = null
    private var linkBottom: dev.shoreninth.rine.databinding.WidgetLinkBottomLayoutBinding? = null
    /** 周期明细模式（原版 CycleListActivity extends DetailListActivity）：只看该周期任务生成的明细。 */
    private var cycleId: Long = 0L

    /** 通用筛选（原版 DetailQueryModel.H）：管理页「查看明细」按分类/商家/标签/角色过滤。 */
    private var queryFilter: dev.shoreninth.rine.extra.DetailFilter? = null

    /** startForBatch 传入的待预选明细；等首次加载完成后再进入批量模式。 */
    private var pendingBatchDetail: DetailEntity? = null

    private val settings: Settings get() = Settings.get(this)

    override fun initContentView() {
        binding = DetailListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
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

        setupActionBar()
        setupDateBar()
        setupList()
        setupFab()
        setupLinkBar()
        applyWindowInsets()
        // 原版 searchModel.f1848e：关联组页 DetailLinkActivity.java:84、周期页 CycleListActivity.java:28、
        // 自动记账明细 o.java:86、导入批次明细 export/q.java:33 都为 false → 这些查询页不显示 FAB。
        binding.fab.visibility = if (hasDateBar) View.VISIBLE else View.GONE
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
    }

    // ---------------- 工具栏 ----------------

    private fun setupActionBar() {
        setupToolbar(binding.toolbar)
        // 走 supportActionBar 设置标题：onCreate 里直接改 toolbar.title 会在 onPostCreate 被 Activity 标签覆盖。
        customTitle?.let { setActionBarTitle(it) }
        binding.toolbar.setNavigationOnClickListener { finish() }
        // 菜单必须在 onCreateOptionsMenu 里声明：setupToolbar() 之后直接 inflateMenu 会被 ActionBar 覆盖。
        binding.toolbar.setOnMenuItemClickListener { item: MenuItem ->
            when (item.itemId) {
                R.id.action_search_all -> {
                    SearchActivity.start(this)
                    true
                }
                MENU_EDIT -> {
                    openCycleEdit()
                    true
                }
                else -> false
            }
        }
        updateDateTitle()
    }

    /**
     * 原版 DetailListActivity.onCreateOptionsMenu：只有搜索 + 全局搜索两项，
     * 没有「排序 / 筛选」（排序入口是统计卡下方的 tvSort，筛选入口在搜索页）。
     */
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // 原版 setting/cycle/CycleListActivity.java:56-82：周期明细页的菜单只有 common_action_menu_edit
        // （f1849f=false，没有搜索与全局搜索），非分期任务的周期明细页右上角才有「编辑」
        if (cycleId > 0L) {
            menu.add(Menu.NONE, MENU_EDIT, MENU_EDIT_ORDER, R.string.action_edit)
            return true
        }
        menuInflater.inflate(R.menu.activity_menu_detail_list, menu)
        val searchItem = menu.findItem(R.id.action_search)
        val searchView = searchItem?.actionView as? SearchView
        searchView?.queryHint = getString(R.string.action_search)
        // 原版 DetailListActivity.java:101：searchView.setMaxWidth(f1.b.m())（屏幕短边）
        searchView?.maxWidth = minOf(
            resources.displayMetrics.widthPixels,
            resources.displayMetrics.heightPixels
        )
        searchView?.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false

            override fun onQueryTextChange(newText: String?): Boolean {
                keyword = newText.orEmpty()
                reload()
                return true
            }
        })
        // 原版 showSearchAll()：关联组页（DetailLinkActivity）返回 false → 隐藏「全局搜索」
        if (linkId > 0L) menu.findItem(R.id.action_search_all)?.isVisible = false
        return true
    }

    // ---------------- 底部日期条 ----------------

    private fun setupDateBar() {
        binding.layoutTime.visibility = if (hasDateBar) View.VISIBLE else View.GONE
        if (!hasDateBar) return
        binding.layoutTime.ledgerContent {
            DetailPeriodBar(periodLabel, canShift, showDateTip,
                onDate = {
                    hideDateTip()
                    showMonthPicker()
                },
                onShift = { offset ->
                    hideDateTip()
                    shiftDate(offset)
                })
        }
        lifecycleScope.launch {
            val dismissed = AppDatabase.get(this@DetailListActivity).appConfigDao()
                .get(KEY_DATE_TIP)?.toBoolean() ?: false
            if (!dismissed && !dateTipDismissed) showDateTip = true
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
        setActionBarTitle(fullTitle)
        periodLabel = fullTitle
        canShift = dateMode != 2 || (customStart > 0L && customEnd > 0L)
        // 工具栏标题也可点击切月（原版的切月入口在底部日期条，这里额外补一个入口）；
        // 关联组页的标题点击是「重命名」（见 bindLinkTitleClick），不装切月。
        if (linkId > 0L) return
        binding.toolbar.post {
            val titleView = (0 until binding.toolbar.childCount)
                .map { binding.toolbar.getChildAt(it) }
                .filterIsInstance<android.widget.TextView>()
                .firstOrNull { it.text?.toString() == fullTitle }
            titleView?.setOnClickListener { showMonthPicker() }
        }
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

    // ---------------- 列表 ----------------

    private fun setupList() {
        adapter = DetailListAdapter(
            onItemClick = { detail -> if (selectionMode) adapter.toggleSelect(detail) else openDetail(detail) },
            // 原版：长按明细弹出操作菜单（批量操作/复制/拆分/退款/更多/删除），
            // 不是直接进批量选择模式
            onItemLongClick = { detail -> showDetailActionMenu(detail) },
            // 原版 detail/e0.java:34-37 + DetailListActivity.java:56-58：
            // 左卡(收入)→chart_type_income，中卡(支出)→chart_type_speeding_item，右卡(结余)→chart_type_balance_day
            onStatsClick = { index -> openStatsChart(index) },
            onSortClick = { anchor -> showSortPopup(anchor) },
            onGroupClick = { group -> createNewOnDay(group) }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.adapter = adapter
        setupBatchBar()
        // 原版 DetailListActivity.java:320 setHasFixedSize(true)；
        // :322-323 只关变更动画，保留插入/删除动画
        binding.rvList.setHasFixedSize(true)
        (binding.rvList.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)
            ?.supportsChangeAnimations = false
        binding.emptyView.setText(R.string.detail_empty_tip)
    }

    /**
     * 统计卡点击进报表（原版 detail/e0.java:26-37 + DetailListActivity.java:50-58）：
     * index 0=左卡（收入）、1=中卡（支出）、2=右卡（结余）；
     * 原版 e0 把左卡映射到 startChart(1)=chart_type_income，中卡映射到 startChart(0)=chart_type_speeding_item。
     */
    private fun openStatsChart(index: Int) {
        // 原版 DetailListActivity.java:50-58 startChart：把 isYearDate()/isCustomDate()/
        // getStartDate()/getEndDate() 原样传给报表页。
        // 注意 year/month 里 month 已是 0 基，旧代码又 set(year, month - 1, 1) 再取 MONTH，
        // 导致所有月份都被多减了 1；年账单/自定义区间也被丢弃。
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
                this, getString(R.string.chart_type_income), dev.shoreninth.rine.data.entity.DetailEntity.TYPE_INCOME,
                chartYear, chartMonth, dateType = dateType, rangeStart = rangeStart, rangeEnd = rangeEnd,
                from = 5
            )
            1 -> dev.shoreninth.rine.chart.ChartListActivity.start(
                this, getString(R.string.chart_type_speeding_item), dev.shoreninth.rine.data.entity.DetailEntity.TYPE_SPEEDING,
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

    private fun setupFab() {
        binding.fab.setOnClickListener {
            startActivity(Intent(this, DetailCreateActivity::class.java))
        }
        // 原版 DetailListActivity.java:41/350：mVoiceRecordHelper.d(this, fab) → 长按 FAB 语音记账
        binding.fab.setOnLongClickListener {
            dev.shoreninth.rine.voice.VoiceEntryActivity.start(this)
            true
        }
    }

    // ---------------- 关联组页底部操作条 ----------------

    /**
     * 关联组页底部操作条，对齐原版 detail/DetailLinkActivity.java:179-198 initView：
     * 当前明细入口 + 重命名 / 取消关联 / 整体复制 / 批量，底部条 paddingBottom = 导航栏 inset
     * （原版 u2.b.b(0, mBottomBinding.bottomBar)）。
     */
    private fun setupLinkBar() {
        if (linkId <= 0L) return
        val bottom = dev.shoreninth.rine.databinding.WidgetLinkBottomLayoutBinding.inflate(layoutInflater)
        linkBottom = bottom
        bottom.tvLinkOff.setOnClickListener { linkOff() }
        bottom.tvCopy.setOnClickListener { copyAll() }
        // 原版 c0.java case 0 → mBatchUiHelper.d(null)：进批量模式但不预选任何明细
        bottom.tvBatch.setOnClickListener { enterSelection(null) }
        bottom.tvRename.setOnClickListener { showRenameDialog() }
        binding.customBottomLayout.visibility = View.VISIBLE
        binding.customBottomLayout.addView(bottom.root)
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(bottom.bottomBar)
        updateCurrentDetail()
    }

    /** 原版 DetailLinkActivity:188-192：组名是「退款关联」时隐藏重命名按钮。 */
    private fun updateLinkBar() {
        val bottom = linkBottom ?: return
        bottom.tvRename.visibility = if (linkName == LINK_NAME_REFUND) View.GONE else View.VISIBLE
    }

    /** 原版 DetailLinkActivity.updateCurrentDetail:98-106：底部条显示当前明细分类，点击进编辑页。 */
    private fun updateCurrentDetail() {
        val bottom = linkBottom ?: return
        if (linkDetailId <= 0L) {
            bottom.tvDetail.visibility = View.GONE
            return
        }
        lifecycleScope.launch {
            val detail = AppDatabase.get(this@DetailListActivity).detailDao().findById(linkDetailId)
            if (detail == null) {
                bottom.tvDetail.visibility = View.GONE
                return@launch
            }
            bottom.tvDetail.visibility = View.VISIBLE
            bottom.tvDetail.text = detail.itemTypeName
            bottom.tvDetail.setOnClickListener { DetailOpen.open(this@DetailListActivity, detail) }
        }
    }

    /** 原版 DetailLinkActivity.setupToolbarTitleAutoSize + showRenameDialog:50-75：点标题重命名。 */
    private fun bindLinkTitleClick() {
        if (linkName == LINK_NAME_REFUND) return
        val title = binding.toolbar.title?.toString() ?: return
        binding.toolbar.post {
            (0 until binding.toolbar.childCount)
                .map { binding.toolbar.getChildAt(it) }
                .filterIsInstance<android.widget.TextView>()
                .firstOrNull { it.text?.toString() == title }
                ?.setOnClickListener { showRenameDialog() }
        }
    }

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
                binding.toolbar.title = name
                reload()
            }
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
        // 原版 DetailLinkEntity.a()：退款关联取 refundAmount>0 ? refundAmount : amount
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

    /**
     * 长按明细的操作菜单，对齐原版 `account/vm/b.java:532-568 u(activity, detail, true, callback)`：
     * 动态菜单（批量操作/复制/拆分/退款/分期/取消关联/更多操作/删除），删除走逻辑删除。
     */
    private fun showDetailActionMenu(detail: DetailEntity) {
        DetailActions.show(this, detail, onBatch = { enterSelection(detail) }) { reload() }
    }

    /**
     * 条目点击，复刻原版 `DetailCreateStarter`：
     * 「优先查看关联明细」开启且该笔属于有效关联组（未删除 ≥2 笔）时进关联组页，否则进编辑页。
     */
    protected open fun openDetail(detail: DetailEntity) {
        // 原版 detail/DetailLinkActivity.java:139-141 startEdit：
        // 关联组页里点某一笔直接进编辑页，而不是再次进同一个关联组页。
        if (linkId > 0L) {
            DetailCreateActivity.startEditFromLink(this, detail.id)
            return
        }
        DetailOpen.open(this, detail)
    }

    /** 原版 h0.java case 2 + widget.dialog.d.q：锚定 tvSort 的 PopupMenu，无标题、无选中标记。 */
    private fun showSortPopup(anchor: View) {
        val labels = resources.getStringArray(R.array.detail_list_sort)
        val popup = androidx.appcompat.widget.PopupMenu(this, anchor, android.view.Gravity.RIGHT)
        labels.forEachIndexed { index, label -> popup.menu.add(0, 1000 + index, index, label) }
        popup.setOnMenuItemClickListener { item ->
            sortType = item.order
            reload()
            true
        }
        popup.show()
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

    private fun applyWindowInsets() {
        // 批量选择时日期栏收起，操作栏直接贴近系统导航区。
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(binding.layoutEdit.root)
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(binding.rvList)
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarMargin(binding.fab, dp(12))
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
        // 原版 DetailListViewModel.isTopCardClickable()：只有主入口（含批量入口）可点，查询页展示但不可点。
        adapter.statsClickable = hasDateBar
        when {
            hasDateBar || linkId > 0L || queryFilter != null -> {
                adapter.showStats = true
                adapter.showSortRow = true
            }
            cycleId > 0L -> {
                adapter.showStats = true
                adapter.showSortRow = false
            }
            filterFrom == DetailEntity.FROM_AUTO -> {
                adapter.showStats = false
                adapter.showSortRow = false
            }
            else -> {
                adapter.showStats = false
                adapter.showSortRow = true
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
                binding.toolbar.title = linkName
                binding.toolbar.subtitle = linkSubtitle(db, link)
                updateLinkBar()
                bindLinkTitleClick()
                updateCurrentDetail()
            }
            // 原版 DetailListViewModel.transformData：年账单按「年+月」分组（DetailYearListAdapter），
            // 其余按月内按日分组。
            adapter.yearMode = dateMode == 1
            val groups =
                if (dateMode == 1) DetailGrouping.buildMonths(list)
                else DetailGrouping.build(list, sortType)
            // 原版 needShowAvg()：开始日期有效且区间大于 1 天才显示日均（「全部」区间不显示）
            val days = if (start > 0L) DetailGrouping.daysOf(start, end) else 1
            val stats = DetailGrouping.stats(list, start > 0L && days > 1, days, sortText(list.size))
            adapter.renderer.apply {
                // 原版 DetailListViewModel.showItemDate() = isSortByAmount() || searchModel.f1866y：
                // 金额排序时行内显示日期；自动记账明细页（setting/auto/o.java:86）f1866y=true 恒显示日期
                // 年账单模式下分组成员是月份，行内必须带日期（原版 DetailYearListAdapter.ChildHolder 固定 true）
                showDate = DetailGrouping.isSortByAmount(sortType) ||
                    filterFrom == DetailEntity.FROM_AUTO || dateMode == 1
                accountNames = loadAccountNames()
                subCategoryIcons = loadSubCategoryIcons()
            }
            adapter.submit(groups, stats)
            renderEmpty(list.isEmpty())
            pendingBatchDetail?.let { target ->
                pendingBatchDetail = null
                if (loadedDetails.any { it.id == target.id }) enterSelection(target)
            }
        }
    }

    /** 原版底部批量操作条（detail_batch_edit_layout）。 */
    private fun setupBatchBar() {
        binding.layoutEdit.root.visibility = View.GONE
        adapter.onSelectionChanged = { updateBatchBar() }
        binding.layoutEdit.ckbAll.setOnClickListener {
            if (binding.layoutEdit.ckbAll.isChecked) {
                adapter.selectAll(loadedDetails)
            } else {
                adapter.clearSelection()
            }
        }
        binding.layoutEdit.tvRemove.setOnClickListener { confirmDeleteSelected() }
        binding.layoutEdit.tvCheck.setOnClickListener { markSelectedChecked() }
        binding.layoutEdit.tvEdit.setOnClickListener { openBatchEdit() }
        binding.layoutEdit.tvMigrate.setOnClickListener { migrateSelected() }
        binding.layoutEdit.tvMerge.setOnClickListener { confirmMergeSelected() }
        binding.layoutEdit.tvLink.setOnClickListener { confirmLinkSelected() }
        binding.layoutEdit.tvExport.setOnClickListener { exportSelected() }
    }

    /** 长按明细进入批量模式（原版行为）；detail 为 null 表示关联组页「批量」按钮进入（不预选）。 */
    private fun enterSelection(detail: dev.shoreninth.rine.data.entity.DetailEntity?) {
        if (selectionMode) return
        selectionMode = true
        adapter.selectionMode = true
        detail?.let { adapter.selected.add(it.id) }
        adapter.notifyDataSetChanged()
        binding.layoutEdit.root.visibility = View.VISIBLE
        applyBatchChrome()
        // 导航栏内边距已在 applyWindowInsets() 里按绝对值设好，这里不再累加（原版 u2.b.a 幂等）
        updateBatchBar()
    }

    private fun exitSelection() {
        selectionMode = false
        adapter.selectionMode = false
        binding.layoutEdit.root.visibility = View.GONE
        binding.fab.visibility = if (hasDateBar) View.VISIBLE else View.GONE
        binding.layoutTime.visibility = if (hasDateBar) View.VISIBLE else View.GONE
        if (linkId > 0L) {
            // 原版 DetailLinkActivity.onHideBatch：批量条退出后底部操作条滑入
            binding.customBottomLayout.visibility = View.VISIBLE
            binding.customBottomLayout.startAnimation(
                android.view.animation.AnimationUtils.loadAnimation(this, R.anim.batch_edit_in)
            )
        }
        updateBatchBar()
    }

    /** 批量模式隐藏 FAB 与底部日期条（原版由 MainActivity 底部栏让位）。 */
    private fun applyBatchChrome() {
        binding.fab.visibility = View.GONE
        binding.layoutTime.visibility = View.GONE
        if (linkId > 0L) {
            // 原版 DetailLinkActivity.onShowBatch(true)：底部操作条隐藏并滑出
            binding.customBottomLayout.visibility = View.GONE
            binding.customBottomLayout.startAnimation(
                android.view.animation.AnimationUtils.loadAnimation(this, R.anim.batch_edit_out)
            )
        }
    }

    private fun updateBatchBar() {
        if (!selectionMode) return
        val count = adapter.selected.size
        binding.layoutEdit.tvCount.text = getString(R.string.batch_count, count)
        val total = loadedDetails.filter { adapter.selected.contains(it.id) }
            .filter { it.detailType == dev.shoreninth.rine.data.entity.DetailEntity.TYPE_SPEEDING }
            .sumOf { it.amount }
        binding.layoutEdit.tvAmount.text = if (settings.hideAmount) DetailFormat.HIDE_TEXT else AmountUtils.display(total, settings.amountCompact)
        binding.layoutEdit.ckbAll.isChecked = count > 0 && count == loadedDetails.size
        val enabled = count > 0
        binding.layoutEdit.tvRemove.isEnabled = enabled
        binding.layoutEdit.tvCheck.isEnabled = enabled
        binding.layoutEdit.tvEdit.isEnabled = enabled
        binding.layoutEdit.tvExport.isEnabled = enabled
        binding.layoutEdit.tvMigrate.isEnabled = enabled
        binding.layoutEdit.tvMerge.isEnabled = count >= 2
        binding.layoutEdit.tvLink.isEnabled = count >= 2
    }

    private fun confirmDeleteSelected() {
        val ids = adapter.selected.toList()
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
        val ids = adapter.selected.toList()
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
        val ids = adapter.selected.toList()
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
        val ids = adapter.selected.toList()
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
        val details = loadedDetails.filter { adapter.selected.contains(it.id) }
        if (details.isEmpty()) return
        val accounts = adapter.renderer.accountNames
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
        val sb = StringBuilder()
        sb.append("日期,类型,分类,账户,金额,备注\n")
        details.forEach { d ->
            val type = if (d.detailType == dev.shoreninth.rine.data.entity.DetailEntity.TYPE_INCOME) "收入" else "支出"
            sb.append(fmt.format(java.util.Date(d.time))).append(',')
                .append(type).append(',')
                .append(d.typeName ?: "").append(',')
                .append(accounts[d.accountId] ?: "").append(',')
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
        val ids = adapter.selected.toList()
        if (ids.size < 2) return
        showLedgerMessage(getText(R.string.detail_link), getString(R.string.batch_link, ids.size)) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@DetailListActivity)
                // 原版 batch/base.a：先建 DetailLinkEntity("关联明细") 拿新组 id，再把这几笔挂上去。
                // 不能用 ids.min()：detail 与 detail_link 是两张表的自增 id，会互相撞号。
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


    /**
     * 批量编辑入口，对齐原版 `detail/base/i.java case 2`：
     * 按 detailType 分组（跳过系统明细 4），单一类型直接进页面，多类型先弹类型选择。
     */
    private fun openBatchEdit() {
        val selected = adapter.selected.toSet()
        if (selected.isEmpty()) return
        val byType = loadedDetails.filter { selected.contains(it.id) && it.detailType != DetailEntity.TYPE_SYSTEM }
            .groupBy { it.detailType }
        if (byType.isEmpty()) {
            toast(getString(R.string.batch_no_change))
            return
        }
        if (byType.size > 1) {
            val types = byType.keys.toList()
            // 原版 DetailBatchEditDialog：标题 batch_edit_dialog_title，每项 batch_edit_item(%d笔%s)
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

    private suspend fun loadAccountNames(): Map<Long, String> =
        AppDatabase.get(this).accountDao().all().associate { it.id to it.name }

    private suspend fun loadSubCategoryIcons(): Map<Long, String?> =
        AppDatabase.get(this).subCategoryDao().all().associate { it.id to it.icon }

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

    private fun renderEmpty(empty: Boolean) {
        binding.rvList.visibility = if (empty) View.GONE else View.VISIBLE
        binding.emptyLayout.visibility = if (empty) View.VISIBLE else View.GONE
        if (empty) binding.emptyView.setText(emptyTipRes)
    }

    // ---------------- 生命周期 ----------------

    override fun onResume() {
        super.onResume()
        if (firstResume) {
            firstResume = false
            return
        }
        if (::adapter.isInitialized && bookId > 0L) reload()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val MENU_EDIT = 1003
        private const val MENU_EDIT_ORDER = 130

        /** 原版 AppConfig 键 tip_date_select_bottom_layout2（明细页与图表明细页共用）。 */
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
                // 原版 searchModel.f1847b = detail_link_empty：空态「暂无关联明细」
                .putExtra(EXTRA_EMPTY_TIP, R.string.detail_link_empty)
                // 原版 DetailLinkActivity.java:77-96：F=true 跨账本、G=true 全类型、
                // 起止日期为 null → 全时段。关联组页不能沿用「当前账本 + 当前月」。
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

        /**
         * 批量入口（原版 DetailListActivity.startForBatch(context, detailId)）：
         * 定位到明细所在记账月并预选该明细进入批量模式。
         */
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

        /**
         * 带来源过滤的明细入口（原版 DetailQueryModel：from 来源、跨账本、上限、标题、空态文案）。
         * 供自动记账「已保存的明细」等页面使用。
         */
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
