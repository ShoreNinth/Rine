package dev.shoreninth.rine.misc

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.compose.runtime.*
import dev.shoreninth.rine.ui.LedgerHeader
import dev.shoreninth.rine.ui.RoundAction
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.ui.showLedgerPicker
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.detail.DetailVisibility
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailCalendarActivityBinding
import dev.shoreninth.rine.databinding.DetailCalendarHeaderBinding
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailGrouping
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.account.AccountDetailActivity
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.account.AccountSubTitle
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.databinding.AccountManageListItemBinding
import dev.shoreninth.rine.databinding.DetailCalendarAccountHeaderBinding
import dev.shoreninth.rine.detail.DetailRepay
import dev.shoreninth.rine.detail.DetailDatePickerDialog
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.SearchFilterActivity
import dev.shoreninth.rine.voice.VoiceEntryActivity
import java.util.Calendar

/** 月历、信用账户提醒和当天明细共用同一份月度查询结果。 */
class DetailCalendarActivity : BaseActivity() {

    private lateinit var binding: DetailCalendarActivityBinding
    private lateinit var headerBinding: DetailCalendarHeaderBinding
    private lateinit var adapter: CalendarDayAdapter
    private lateinit var accountHeader: DetailCalendarAccountHeaderBinding
    private lateinit var accountAdapter: CalendarAccountAdapter
    private lateinit var batchBars: dev.shoreninth.rine.detail.DetailBatchBars

    private var bookId = 0L
    private var year by mutableIntStateOf(0)
    private var month by mutableIntStateOf(0)
    private var day by mutableIntStateOf(1)
    private var heatMode by mutableIntStateOf(0)
    private var weekStartConfig by mutableIntStateOf(7)
    private var lunarEnabled by mutableStateOf(true)
    private var marksEnabled by mutableStateOf(true)
    private var hideAmounts by mutableStateOf(false)
    private var monthData by mutableStateOf(CalendarMonth())
    private var sortOrder = DetailGrouping.SORT_DATE_DESC
    private var selectionReady = false
    private var monthJob: Job? = null

    /** 当前账本币种表：信用账户卡金额/副标题非本位币追加币种代号（原版 utils.b.f）。 */
    private var accountCurrencyTable: dev.shoreninth.rine.extra.ExtraCurrencyTable? = null

    /** 日历的筛选条件（原版 DetailCalendarViewModel.filterModel）。 */
    private var filterModel by mutableStateOf<DetailFilter?>(null)

    override fun initContentView() {
        binding = DetailCalendarActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        val now = Calendar.getInstance()
        if (savedInstanceState != null) {
            now.timeInMillis = savedInstanceState.getLong("selectedDay", now.timeInMillis)
            sortOrder = savedInstanceState.getInt("sortOrder", DetailGrouping.SORT_DATE_DESC)
            filterModel = DetailFilter.fromJson(savedInstanceState.getString("filter"))
        }
        year = now.get(Calendar.YEAR)
        month = now.get(Calendar.MONTH)
        day = now.get(Calendar.DAY_OF_MONTH)

        setupToolbar()
        setupList()
        setupCalendar()
        setupActions()
        lifecycleScope.launch { loadConfigAndSelect() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("selectedDay", dayStartOf(year, month, day))
        outState.putInt("sortOrder", sortOrder)
        outState.putString("filter", DetailFilter.toJson(filterModel))
    }

    private fun setupToolbar() {
        binding.layoutEdit.root.visibility = View.GONE
        binding.toolbar.ledgerContent {
            LedgerHeader(DetailFormat.monthTitle(year, month), ::finish, ::showMonthPicker, back = true) {
                val active = filterModel?.isEmpty == false
                RoundAction(if (active) R.drawable.ic_ui_filter_active else R.drawable.ic_ui_filter, "筛选") {
                    SearchFilterActivity.startForResult(this@DetailCalendarActivity, filterModel, REQUEST_FILTER, SearchFilterActivity.FROM_CALENDAR)
                }
                RoundAction(R.drawable.ic_ui_tune, "日历设置", ::showSettingDialog)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_FILTER || resultCode != Activity.RESULT_OK || data == null) return
        filterModel = DetailFilter.fromJson(data.getStringExtra(SearchFilterActivity.RESULT_FILTER))
        reloadCurrent()
    }

    private fun setupCalendar() {
        headerBinding = DetailCalendarHeaderBinding.inflate(layoutInflater)
        headerBinding.root.layoutParams = RecyclerView.LayoutParams(
            RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT
        )
        headerBinding.calendar.ledgerContent {
            CalendarCard(year, month, day, monthData, heatMode, weekStartConfig, lunarEnabled,
                marksEnabled && !hideAmounts, hideAmounts, ::changeHeatMode, ::shiftMonth) { selected ->
                selectDate(year, month, selected)
            }
        }
        adapter.addHeaderView(headerBinding.root)
        setupAccountHeader()
    }

    private fun setupList() {
        adapter = CalendarDayAdapter(
            onItemClick = { detail ->
                if (::batchBars.isInitialized && batchBars.selectionMode) {
                    adapter.toggleSelect(detail)
                } else {
                    DetailCreateActivity.startEdit(this, detail.id)
                }
            },
            onItemLongClick = { detail ->
                DetailActions.show(this, detail, onBatch = {
                    if (::batchBars.isInitialized) batchBars.enter(detail)
                }) { reloadCurrent() }
            },
            onSort = {
                chooseOne("明细排序", listOf("时间从新到旧", "时间从旧到新", "金额从高到低", "金额从低到高"), sortOrder) {
                    sortOrder = it
                    showDay()
                }
            }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.adapter = adapter
        binding.rvList.itemAnimator = null
        setupBatchBars()
    }

    /** 底部批量操作条（原版 DetailCalendarActivity.java:371-373 mBatchUiHelper）。 */
    private fun setupBatchBars() {
        batchBars = dev.shoreninth.rine.detail.DetailBatchBars(
            this,
            binding.layoutEdit,
            adapter,
            { adapter.currentItems },
            { bookId },
            { reloadCurrent() },
            onChrome = { inBatch -> applyBatchChrome(inBatch) }
        )
        batchBars.setup()
    }

    /** 批量模式隐藏「今天」按钮与 FAB（原版由 MainActivity 让位）。 */
    private fun applyBatchChrome(inBatch: Boolean) {
        binding.fab.visibility = if (inBatch) View.GONE else View.VISIBLE
        if (inBatch) {
            binding.btnToday.visibility = View.GONE
        } else {
            updateTodayButton()
        }
    }

    /** 批量模式下返回键先退出批量（同 DetailListActivity），不直接关闭页面。 */
    override fun onBackPressedCompat(): Boolean {
        if (::batchBars.isInitialized && batchBars.selectionMode) {
            batchBars.exit()
            return true
        }
        return super.onBackPressedCompat()
    }

    private fun setupActions() {
        binding.fab.setOnClickListener {
            val time = Calendar.getInstance().apply { set(year, month, day) }.timeInMillis
            DetailCreateActivity.startAt(this, time)
        }
        // 原版 initView: mVoiceRecordHelper.d(this, fab) —— 长按「记一笔」进语音记账
        binding.fab.setOnLongClickListener {
            VoiceEntryActivity.start(this)
            true
        }
        binding.btnToday.setOnClickListener { goToday() }
        applyInsets()
    }

    /** 导航栏内边距（原版 u2.b）：列表底部让出批量条高度 + 导航栏，FAB / 今天按钮同样抬高。 */
    private fun applyInsets() {
        val baseBottom = dev.shoreninth.rine.core.util.UiUtils.dp(this, 84f)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.rvList) { view, insets ->
            val bottom =
                insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, baseBottom + bottom)
            insets
        }
        // 原版 detail/h.java:87：u2.b.b(0, layoutEdit.root)，批量条底部 padding = 导航栏 inset。
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(binding.layoutEdit.root)
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarMargin(
            binding.fab,
            resources.getDimensionPixelSize(R.dimen.fab_margin)
        )
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarMargin(
            binding.btnToday,
            dev.shoreninth.rine.core.util.UiUtils.dp(this, 16f)
        )
    }

    private suspend fun loadConfigAndSelect() {
        val db = AppDatabase.get(this@DetailCalendarActivity)
        val settings = Settings.get(this@DetailCalendarActivity)
        bookId = settings.currentBookId.takeIf { it > 0L }
            ?: db.accountBookDao().all().firstOrNull()?.id
            ?: 1L
        if (settings.currentBookId != bookId) settings.currentBookId = bookId

        heatMode = settings.calendarHeatMap.coerceIn(0, 3)
        weekStartConfig = readConfigInt(db, KEY_WEEK_START, 7).takeIf { it == 1 || it == 6 } ?: 7
        lunarEnabled = settings.calendarLunar
        marksEnabled = readConfigBool(db, KEY_MARKS, true)
        selectionReady = true
        reloadCurrent()
    }

    private fun selectDate(y: Int, m: Int, d: Int) {
        if (!selectionReady || y !in 1970..3000) return
        val changed = year != y || month != m
        if (batchBars.selectionMode) batchBars.exit()
        year = y
        month = m
        day = d
        updateTodayButton()
        if (changed) {
            monthData = CalendarMonth()
            adapter.clear()
            updateAccountHeader(null)
            reloadCurrent()
        } else showDay()
    }

    private fun shiftMonth(offset: Int) {
        val date = Calendar.getInstance().apply { clear(); set(year, month, day); add(Calendar.MONTH, offset) }
        selectDate(date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH))
    }

    private fun updateTodayButton() {
        val today = DateUtils.dayStart(System.currentTimeMillis()) == dayStartOf(year, month, day)
        binding.btnToday.visibility = if (today || batchBars.selectionMode) View.GONE else View.VISIBLE
    }

    private fun goToday() {
        val now = Calendar.getInstance()
        selectDate(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
        binding.rvList.scrollToPosition(0)
    }

    private fun showMonthPicker() {
        DetailDatePickerDialog.show(this, 0, year, month, allowTabs = false) { _, y, m, _, _ ->
            if (y != year || m != month) selectDate(y, m, 1)
            binding.rvList.scrollToPosition(0)
        }
    }

    /** 应用高级筛选（原版 DetailCalendarViewModel.filter(list)）。 */
    private fun applyFilter(list: List<DetailEntity>): List<DetailEntity> {
        val filter = filterModel ?: return list
        if (filter.isEmpty) return list
        var result = list
        // 原版 detail/search/vm/SearchViewModel.java:267-280：起止日期按 time 过滤
        // （只设起 → >=，只设止 → <=，都设 → 闭区间）。
        if (filter.dateStart > 0L) {
            val start = DateUtils.dayStart(filter.dateStart)
            result = result.filter { it.time >= start }
        }
        if (filter.dateEnd > 0L) {
            val end = Calendar.getInstance().apply {
                timeInMillis = DateUtils.dayStart(filter.dateEnd)
                add(Calendar.DAY_OF_MONTH, 1)
            }.timeInMillis
            result = result.filter { it.time < end }
        }
        return result.filter { filter.matches(it) }
    }

    private fun reloadCurrent() {
        if (!selectionReady) return
        monthJob?.cancel()
        monthJob = lifecycleScope.launch {
            val db = AppDatabase.get(this@DetailCalendarActivity)
            val settings = Settings.get(this@DetailCalendarActivity)
            hideAmounts = settings.hideAmount
            updateTodayButton()
            val (start, end) = DateUtils.monthRange(year, month, 1)
            val raw = db.detailDao().listRange(bookId, start, end)
            val rows = applyFilter(DetailVisibility.filter(raw, settings.hideSystemType))
            val accounts = db.accountDao().all()
            val credit = DetailRepay.creditAccounts(accounts)
            val due = if (credit.isEmpty()) emptyMap() else DetailRepay.dueDayMap(
                credit, AccountRepository(db).allDetails(), db.cycleDao().all()
            )
            accountCurrencyTable = dev.shoreninth.rine.extra.ExtraCurrencyTable.of(db, db.accountBookDao().find(bookId)?.currency ?: 0)
            adapter.renderer.accountNames = accounts.associate { it.id to it.name }
            adapter.renderer.subCategoryIcons = db.subCategoryDao().all().associate { it.id to it.icon }
            val work = dev.shoreninth.rine.budget.cycle.LegalWorkDay.load(db)
            monthData = CalendarMonth(
                rows.groupBy { DateUtils.dayStart(it.time) }.mapValues { (_, items) -> CalendarDay(items) },
                due, work, DetailGrouping.totalIncome(rows), DetailGrouping.totalExpense(rows),
                DetailRepay.totalInMonth(due, year, month)
            )
            showDay()
        }
    }

    private fun showDay() {
        val start = dayStartOf(year, month, day)
        val data = monthData.days[start]
        val title = DetailFormat.dayTitle(start)
        adapter.submit(title, DetailGrouping.sort(data?.items.orEmpty(), sortOrder), data?.income ?: 0.0,
            data?.expense ?: 0.0, getString(R.string.detail_calendar_empty, title))
        updateAccountHeader(monthData.due[start])
    }

    private fun setupAccountHeader() {
        // 让月历容器自身测量待还卡，隐藏时不再由 RecyclerView 单独预留一行。
        accountHeader = DetailCalendarAccountHeaderBinding.inflate(layoutInflater, headerBinding.root, true)
        accountHeader.root.visibility = View.GONE
        accountHeader.tvName.setText(R.string.cycle_installment_repay_account)
        accountHeader.rvAccount.layoutManager = LinearLayoutManager(this)
        accountHeader.rvAccount.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        accountAdapter = CalendarAccountAdapter()
        accountHeader.rvAccount.adapter = accountAdapter
    }

    /** 原版 DetailCalendarActivity:68-81：选中日有待还账户才显示卡片并刷新合计。 */
    private fun updateAccountHeader(day: DetailRepay.Day?) {
        val accounts = day?.accounts.orEmpty()
        if (accounts.isEmpty()) {
            accountHeader.root.visibility = View.GONE
            accountAdapter.submit(emptyList())
            return
        }
        accountHeader.root.visibility = View.VISIBLE
        accountHeader.tvAmount.text = if (hideAmounts) DetailFormat.HIDE_TEXT else AmountUtils.grouped(day!!.total)
        accountAdapter.submit(accounts, day?.amounts.orEmpty())
    }

    /** 待还卡里的账户行（account_manage_list_item.xml，与原版 AccountAdapter 同一套布局）。 */
    private inner class CalendarAccountAdapter : RecyclerView.Adapter<CalendarAccountAdapter.Holder>() {

        private val items = ArrayList<AccountEntity>()
        private var sumRepays: Map<Long, Double> = emptyMap()

        fun submit(list: List<AccountEntity>, sumRepay: Map<Long, Double> = emptyMap()) {
            items.clear()
            items.addAll(list)
            sumRepays = sumRepay
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): Holder =
            Holder(AccountManageListItemBinding.inflate(layoutInflater, parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.bind(items[position])
        }

        private inner class Holder(
            private val itemBinding: AccountManageListItemBinding
        ) : RecyclerView.ViewHolder(itemBinding.card) {

            fun bind(account: AccountEntity) {
                val context = itemBinding.card.context
                AccountIconBinder.bind(itemBinding.imgIcon, account)
                itemBinding.tvName.text = account.name
                itemBinding.tvRemark.text = account.remark.orEmpty()
                itemBinding.tvRemark.visibility =
                    if (account.remark.isNullOrEmpty()) View.GONE else View.VISIBLE
                itemBinding.imgSort.visibility = View.GONE
                itemBinding.tvPayMask.visibility = View.GONE
                itemBinding.tvCreditFee.visibility = View.GONE
                val currencyCode = accountCurrencyTable?.codeSuffix(account.currency).orEmpty()
                itemBinding.tvAmount.text = if (hideAmounts) DetailFormat.HIDE_TEXT else AmountUtils.withCurrency(
                    AmountUtils.grouped(account.balance),
                    currencyCode.trim().takeIf { it.isNotEmpty() }
                )
                itemBinding.tvAmount.setTextColor(
                    MaterialColors.getColor(
                        itemBinding.card,
                        if (account.isRecordNetAssets) R.attr.colorOnSurface
                        else R.attr.colorOnSurfaceVariant,
                        0xFF1D1B20.toInt()
                    )
                )
                itemBinding.tvAccount.visibility = if (hideAmounts) View.GONE else View.VISIBLE
                itemBinding.tvAccount.text =
                    AccountSubTitle.creditAvailable(context, account, account.balance, currencyCode)
                itemBinding.tvSubName.visibility = if (hideAmounts) View.GONE else View.VISIBLE
                itemBinding.tvSubName.text = AccountSubTitle.credit(
                    context,
                    account,
                    sumRepays[account.id] ?: 0.0,
                    currencyCode,
                    MaterialColors.getColor(itemBinding.card, R.attr.colorError, 0xFFB3261E.toInt())
                )
                itemBinding.card.setOnClickListener {
                    AccountDetailActivity.start(context, account)
                }
            }
        }
    }

    private fun dayStartOf(year: Int, month: Int, day: Int): Long {
        val calendar = Calendar.getInstance()
        calendar.clear()
        calendar.set(year, month, day, 0, 0, 0)
        return calendar.timeInMillis
    }

    // ===== 显示设置 =====

    private fun showSettingDialog() {
        if (!selectionReady) return
        showLedgerPicker { close ->
            CalendarOptions(weekStartConfig, lunarEnabled, marksEnabled, close) { week, lunar, marks ->
                weekStartConfig = week
                lunarEnabled = lunar
                marksEnabled = marks
                Settings.get(this).calendarLunar = lunar
                saveConfig(KEY_WEEK_START, week.toString())
                saveConfig(KEY_LUNAR, lunar.toString())
                saveConfig(KEY_MARKS, marks.toString())
            }
        }
    }

    private fun changeHeatMode(mode: Int) {
        if (heatMode == mode) return
        heatMode = mode
        Settings.get(this).calendarHeatMap = mode
        saveConfig(KEY_HEAT_MAP, mode.toString())
    }

    private fun saveConfig(key: String, value: String) {
        lifecycleScope.launch {
            AppDatabase.get(this@DetailCalendarActivity)
                .appConfigDao()
                .put(AppConfigEntity(key = key, value = value))
        }
    }

    private suspend fun readConfigInt(db: AppDatabase, key: String, default: Int): Int =
        db.appConfigDao().get(key)?.toIntOrNull() ?: default

    private suspend fun readConfigBool(db: AppDatabase, key: String, default: Boolean): Boolean {
        val value = db.appConfigDao().get(key) ?: return default
        return when (value) {
            "true", "1" -> true
            "false", "0" -> false
            else -> default
        }
    }

    // ===== 生命周期 =====

    override fun onResume() {
        super.onResume()
        reloadCurrent()
    }

    companion object {
        private const val REQUEST_FILTER = 11
        private const val KEY_HEAT_MAP = "calendar_heat_map"
        private const val KEY_WEEK_START = "calendar_week_start"
        private const val KEY_MARKS = "calendar_show_amounts"
        private const val KEY_LUNAR = "calendar_lunar"

        fun start(context: Context) {
            val intent = Intent(context, DetailCalendarActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
