package dev.shoreninth.rine.detail.search

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.detail.DetailVisibility
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.MainSearchActivityBinding
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.DetailBatchBars
import dev.shoreninth.rine.detail.DetailGroup
import dev.shoreninth.rine.detail.DetailGrouping
import dev.shoreninth.rine.detail.DetailListAdapter
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.SearchFilterActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 明细搜索页（原版 detail/search/SearchActivity 的裁剪版）。
 *
 * 布局：res/layout/main_search_activity.xml
 * - 工具栏内嵌搜索框（edt）+ 清空按钮
 * - 结果列表：统计卡 + 按日分组 + 明细行（复用详情列表的适配器）
 * - 菜单：只有「筛选」一项（原版 common_action_menu_filter），图标随是否有筛选条件切换
 * - 搜索历史：layout_history / group_history / tv_clear_history（Chip 动态填充）
 * - 空态：未输入且无筛选时显示提示（tv_tip），无结果显示 EmptyView
 *
 * 批量模式：复用 detail/DetailBatchBars（等价原版 mBatchUiHelper），长按明细 →「批量操作」进入。
 */
open class SearchActivity : BaseActivity() {

    private lateinit var binding: MainSearchActivityBinding
    private lateinit var adapter: DetailListAdapter

    private var bookId: Long = 0L
    private var sortType: Int = DetailGrouping.SORT_DATE_DESC
    private var lastKeyword: String = ""

    /** 当前搜索结果（全选 / 合计 / 批量操作的数据源）。 */
    private var loadedDetails: List<DetailEntity> = emptyList()

    /** 批量操作条（原版 SearchActivity.mBatchUiHelper）。 */
    private lateinit var batchBars: DetailBatchBars

    /** 高级筛选条件（原版 SearchViewModel.mFilterModel）。 */
    private var filter: DetailFilter? = null

    /** 工具栏「筛选」菜单项，用于切换图标（原版 SearchActivity.mMenuItem）。 */
    private var filterMenuItem: MenuItem? = null

    private var searchJob: Job? = null

    /** 批量入口待预选的明细 id（原版 init3）。 */
    private var pendingBatchDetailId: Long = 0L

    private val settings: Settings get() = Settings.get(this)

    override fun initContentView() {
        binding = MainSearchActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // 原版 detail/search/SearchActivity.java:110-111：
        // u2.b.b(0, layoutEdit.getRoot()) / u2.b.b(has_batch_list_bottom_margin, mainList)
        // → 列表底部 = XML 里的批量条高度 + 导航栏 inset（layoutEdit 由 DetailBatchBars.setup 处理）。
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(binding.mainList)
    }

    override fun initView(savedInstanceState: Bundle?) {
        bookId = settings.currentBookId
        // 原版 SearchActivity.java:52-57 startForBatch：进页即带筛选条件与待选明细
        filter = DetailFilter.fromJson(intent.getStringExtra(EXTRA_FILTER))
        pendingBatchDetailId = intent.getLongExtra(EXTRA_BATCH_DETAIL_ID, 0L)
        filter?.bookIds?.firstOrNull()?.takeIf { it > 0L }?.let { bookId = it }
        setupActionBar()
        setupSearchBar()
        setupList()
        setupBatchBars()
        loadHistory()

        lifecycleScope.launch {
            if (bookId <= 0L) {
                bookId = AppDatabase.get(this@SearchActivity).accountBookDao().all().firstOrNull()?.id ?: 1L
            }
            if (pendingBatchDetailId > 0L) {
                enterBatchWith(pendingBatchDetailId)
                pendingBatchDetailId = 0L
            } else if (filter?.isEmpty == false) {
                // 带筛选条件进入（原版 startForBatch）：没有关键字也按条件查
                searchNow("")
            } else {
                focusInput()
            }
        }
    }

    /**
     * 原版 SearchViewModel.java:441-450：进页即进入批量模式并预选该笔。
     * 列表要先加载出来才能预选，因此等 [searchNow] 完成后再调用。
     */
    private fun enterBatchWith(detailId: Long) {
        searchNow("") {
            val detail = loadedDetails.firstOrNull { it.id == detailId }
            if (detail != null) {
                batchBars.enter(detail)
                hideInput()
            }
        }
    }

    // ---------------- 工具栏 ----------------

    private fun setupActionBar() {
        setupToolbar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        // 菜单必须在 onCreateOptionsMenu 里声明：setupToolbar() 后直接 inflateMenu 会被 ActionBar 覆盖。
        binding.toolbar.setOnMenuItemClickListener { item: MenuItem ->
            when (item.itemId) {
                R.id.action_filter -> {
                    openFilter()
                    true
                }
                else -> false
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // 原版 SearchActivity.java:145-150 只 inflate common_action_menu_filter
        menuInflater.inflate(R.menu.common_action_menu_filter, menu)
        filterMenuItem = menu.findItem(R.id.action_filter)
        updateFilterIcon()
        return true
    }

    /** 原版 SearchActivity.java:121-124：有筛选条件时图标换成 ic_action_filter_check。 */
    private fun updateFilterIcon() {
        val hasFilter = filter?.isEmpty == false
        filterMenuItem?.setIcon(if (hasFilter) R.drawable.ic_action_filter_check else R.drawable.ic_action_filter)
    }

    /** 原版 SearchActivity.java:203-215：跳高级筛选并等待结果。 */
    @Suppress("DEPRECATION")
    private fun openFilter() {
        SearchFilterActivity.startForResult(this, filter, REQUEST_FILTER, SearchFilterActivity.FROM_SEARCH)
    }

    @Deprecated("原版 SearchActivity.onActivityResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_FILTER && resultCode == Activity.RESULT_OK) {
            filter = DetailFilter.fromJson(data?.getStringExtra(SearchFilterActivity.RESULT_FILTER))
            updateFilterIcon()
            // 原版：设置筛选条件后直接 loadData()（没有关键字也会按条件查）
            searchNow(lastKeyword)
        }
    }

    private fun setupSearchBar() {
        binding.imgClear.visibility = View.GONE
        binding.edt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.imgClear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                scheduleSearch(s?.toString().orEmpty())
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })
        binding.edt.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideInput()
                searchNow(binding.edt.text.toString())
                true
            } else {
                false
            }
        }
        binding.imgClear.setOnClickListener { binding.edt.setText("") }
    }

    // ---------------- 列表 ----------------

    private fun setupList() {
        adapter = DetailListAdapter(
            onItemClick = { detail ->
                if (::batchBars.isInitialized && batchBars.selectionMode) adapter.toggleSelect(detail) else openDetail(detail)
            },
            onItemLongClick = { detail ->
                DetailActions.show(this, detail, onBatch = {
                    if (::batchBars.isInitialized) batchBars.enter(detail)
                }) { searchNow(lastKeyword) }
            },
            // 原版 SearchActivity 的统计卡没有点击监听（只有排序行可点），这里保持一致。
            onStatsClick = { _ -> Unit },
            onSortClick = { anchor -> showSortPopup(anchor) },
            onGroupClick = { group -> createNewOnDay(group) }
        )
        adapter.listTitle = ""
        adapter.renderer.showDate = true
        binding.mainList.layoutManager = LinearLayoutManager(this)
        binding.mainList.adapter = adapter
        // 原版 SearchActivity.java:244 setHasFixedSize(true)；只关变更动画，保留增删动画
        binding.mainList.setHasFixedSize(true)
        (binding.mainList.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)
            ?.supportsChangeAnimations = false
        binding.emptyView.setText(R.string.search_empty_tip)
        binding.emptyView.visibility = View.GONE
        // 原版 SearchActivity.java:262 清空历史
        binding.tvClearHistory.setOnClickListener { clearHistory() }
    }

    /** 批量操作条（原版 SearchActivity.java:263-265 mBatchUiHelper）；进入批量模式后隐藏搜索历史。 */
    private fun setupBatchBars() {
        batchBars = DetailBatchBars(
            this,
            binding.layoutEdit,
            adapter,
            { loadedDetails },
            { bookId },
            { searchNow(lastKeyword) }
        )
        batchBars.setup()
    }

    /** 条目点击：进入编辑页（原版 DetailCreateStarter）。 */
    protected open fun openDetail(detail: DetailEntity) {
        dev.shoreninth.rine.detail.DetailOpen.open(this, detail)
    }

    /** 原版 widget.dialog.d.q：锚定 tvSort 的 PopupMenu（无标题、无选中标记）。 */
    private fun showSortPopup(anchor: View) {
        val labels = resources.getStringArray(R.array.detail_list_sort)
        val popup = androidx.appcompat.widget.PopupMenu(this, anchor, android.view.Gravity.RIGHT)
        labels.forEachIndexed { index, label -> popup.menu.add(0, 1000 + index, index, label) }
        popup.setOnMenuItemClickListener { item ->
            sortType = item.order
            searchNow(lastKeyword)
            true
        }
        popup.show()
    }

    /** 原版 j0.java:80-94：点日分组标题按该日新建一笔。 */
    private fun createNewOnDay(group: DetailGroup) {
        if (DetailGrouping.isSortByAmount(sortType)) return
        val first = group.items.firstOrNull() ?: return
        val source = java.util.Calendar.getInstance().apply { timeInMillis = first.time }
        val target = java.util.Calendar.getInstance()
        target.set(
            source.get(java.util.Calendar.YEAR),
            source.get(java.util.Calendar.MONTH),
            source.get(java.util.Calendar.DAY_OF_MONTH)
        )
        DetailCreateActivity.startAt(this, target.timeInMillis)
    }

    // ---------------- 搜索历史 ----------------

    /**
     * 原版 SearchActivity.java:84-99：把历史搜索词填成 Chip（点击回填、长按删除）。
     *
     * 原版用 Room 的 search_history 表（SearchHistoryEntity）；这里用 SharedPreferences 持久化，
     * 界面行为一致，避免为搜索历史改动数据库版本。
     */
    private fun loadHistory() {
        binding.groupHistory.removeAllViews()
        if (historyList().isEmpty()) {
            showTip()
            return
        }
        historyList().forEach { text ->
            val chip = Chip(this)
            chip.text = text
            chip.setOnClickListener {
                binding.edt.setText(text)
                binding.edt.setSelection(text.length)
                searchNow(text)
            }
            chip.setOnLongClickListener {
                removeHistory(text)
                true
            }
            binding.groupHistory.addView(chip)
        }
        binding.layout.visibility = View.GONE
        binding.tvTip.visibility = View.GONE
        binding.layoutHistory.visibility = View.VISIBLE
    }

    private fun historyList(): List<String> {
        val raw = historyPrefs().getString(KEY_HISTORY, "").orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split("\n").filter { it.isNotBlank() }
    }

    /** 原版 SearchViewModel.addHistory：去重后插到最前。 */
    private fun addHistory(keyword: String) {
        val text = keyword.trim()
        if (text.isEmpty()) return
        val list = historyList().toMutableList()
        list.remove(text)
        list.add(0, text)
        while (list.size > HISTORY_MAX) list.removeAt(list.size - 1)
        historyPrefs().edit().putString(KEY_HISTORY, list.joinToString("\n")).apply()
    }

    private fun removeHistory(text: String) {
        val list = historyList().toMutableList()
        list.remove(text)
        historyPrefs().edit().putString(KEY_HISTORY, list.joinToString("\n")).apply()
        loadHistory()
    }

    /** 原版 SearchViewModel.clearHistory。 */
    private fun clearHistory() {
        historyPrefs().edit().remove(KEY_HISTORY).apply()
        loadHistory()
    }

    private fun historyPrefs() = getSharedPreferences("search_history", Context.MODE_PRIVATE)

    // ---------------- 搜索 ----------------

    private fun scheduleSearch(keyword: String) {
        searchJob?.cancel()
        val kw = keyword.trim()
        if (kw.isEmpty()) {
            lastKeyword = ""
            // 关键字清空后如果还有筛选条件，仍按条件展示结果（原版 loadData 不看关键字）
            if (filter?.isEmpty == false) {
                searchNow("")
            } else {
                loadHistory()
            }
            return
        }
        // 原版 SearchActivity.java:234 的 TextWatcher 直接 setKeyWord()+loadData()，无防抖延时
        searchJob = lifecycleScope.launch {
            searchNow(kw)
        }
    }

    private fun searchNow(keyword: String, onDone: (() -> Unit)? = null) {
        val kw = keyword.trim()
        lastKeyword = kw
        val filterModel = filter
        val hasFilter = filterModel?.isEmpty == false
        if (kw.isEmpty() && !hasFilter) {
            loadHistory()
            onDone?.invoke()
            return
        }
        lifecycleScope.launch {
            val db = AppDatabase.get(this@SearchActivity)
            val all = if (kw.isEmpty()) {
                db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE)
            } else {
                db.detailDao().search(bookId, "%" + kw + "%")
            }
            var list = DetailVisibility.filter(all, settings.hideSystemType)
            if (filterModel != null && hasFilter) {
                // 原版 detail/search/vm/SearchViewModel.java:267-280：起止日期非空时按
                // DetailEntity_.time 加条件（只设起 → >=，只设止 → <=，都设 → 闭区间）。
                if (filterModel.dateStart > 0L) {
                    val start = dev.shoreninth.rine.core.util.DateUtils.dayStart(filterModel.dateStart)
                    list = list.filter { it.time >= start }
                }
                if (filterModel.dateEnd > 0L) {
                    val end = dev.shoreninth.rine.core.util.DateUtils.dayStart(filterModel.dateEnd) + 24 * 60 * 60 * 1000L
                    list = list.filter { it.time < end }
                }
                list = list.filter { filterModel.matches(it) }
            }
            loadedDetails = list
            val groups = DetailGrouping.build(list, sortType)
            // 原版 SearchActivity.java:282-291：优惠模式下左卡显示「优惠」合计
            val stats = DetailGrouping.stats(
                list,
                false,
                1,
                sortText(list),
                preferentialMode = filterModel?.preferential == true
            )
            adapter.renderer.accountNames = db.accountDao().all().associate { it.id to it.name }
            adapter.renderer.subCategoryIcons = db.subCategoryDao().all().associate { it.id to it.icon }
            adapter.submit(groups, stats)

            binding.layout.visibility = View.VISIBLE
            binding.tvTip.visibility = View.GONE
            binding.layoutHistory.visibility = View.GONE
            val empty = list.isEmpty()
            binding.mainList.visibility = if (empty) View.GONE else View.VISIBLE
            binding.emptyView.visibility = if (empty) View.VISIBLE else View.GONE
            // 原版 SearchActivity.java:293-295：结果为空时退出批量模式
            if (empty && batchBars.selectionMode) batchBars.exit()
            if (batchBars.selectionMode) batchBars.update()
            onDone?.invoke()
        }
    }

    private fun showTip() {
        adapter.clear()
        binding.layout.visibility = View.GONE
        binding.layoutHistory.visibility = View.GONE
        binding.tvTip.visibility = View.VISIBLE
        binding.emptyView.visibility = View.GONE
    }

    /**
     * 原版 SearchViewModel.getSortText：mSum 存在时用 detail_sort_amount_search
     * （合计 %s · 共%d笔 按%s），mSum 是所有结果的绝对金额之和。
     */
    private fun sortText(list: List<DetailEntity>): String {
        val labels = resources.getStringArray(R.array.detail_list_sort)
        val label = labels.getOrElse(sortType) { labels.firstOrNull().orEmpty() }
        val sum = list.sumOf { kotlin.math.abs(DetailGrouping.sumAmount(it)) }
        return getString(R.string.detail_sort_amount_search, AmountUtils.grouped(sum), list.size, label)
    }

    // ---------------- 返回键 ----------------

    /** 原版 SearchActivity.java:128-137：返回时记录搜索词。 */
    override fun onBackPressedCompat(): Boolean {
        // 原版批量模式返回键先退出批量
        if (::batchBars.isInitialized && batchBars.selectionMode) {
            batchBars.exit()
            return true
        }
        addHistory(binding.edt.text.toString())
        return super.onBackPressedCompat()
    }

    // ---------------- 输入法 ----------------

    private fun focusInput() {
        binding.edt.requestFocus()
        binding.edt.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(binding.edt, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideInput() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.edt.windowToken, 0)
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        /** 高级筛选请求码（原版 startActivityForResult(..., 0)）。 */
        private const val REQUEST_FILTER = 0

        private const val KEY_HISTORY = "items"
        private const val HISTORY_MAX = 20

        /** 批量入口附带的筛选条件（原版 "init2"）。 */
        private const val EXTRA_FILTER = "init2"

        /** 批量入口待预选的明细 id（原版 "init3"）。 */
        private const val EXTRA_BATCH_DETAIL_ID = "init3"

        /** 明细搜索入口（原版 SearchActivity.start）。 */
        fun start(context: Context) {
            context.startActivity(intentOf(context))
        }

        /**
         * 从长按菜单进入批量模式（原版 detail/search/SearchActivity.java:52-57 startForBatch）：
         * 携带筛选条件进入，列表加载后预选 [detailId]，直接处于批量模式。
         */
        fun startForBatch(context: Context, filterModel: DetailFilter?, detailId: Long) {
            val intent = intentOf(context).putExtra(
                EXTRA_FILTER,
                if (filterModel == null) null else DetailFilter.toJson(filterModel)
            )
            if (detailId > 0L) intent.putExtra(EXTRA_BATCH_DETAIL_ID, detailId)
            context.startActivity(intent)
        }

        private fun intentOf(context: Context): Intent {
            val intent = Intent(context, SearchActivity::class.java)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return intent
        }
    }
}
