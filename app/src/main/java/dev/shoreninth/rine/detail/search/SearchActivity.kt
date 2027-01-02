@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class
)

package dev.shoreninth.rine.detail.search

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.DetailBatchAction
import dev.shoreninth.rine.detail.DetailBatchBar
import dev.shoreninth.rine.detail.DetailBatchController
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailDayGroupHeader
import dev.shoreninth.rine.detail.DetailGroup
import dev.shoreninth.rine.detail.DetailGrouping
import dev.shoreninth.rine.detail.DetailOpen
import dev.shoreninth.rine.detail.DetailRow
import dev.shoreninth.rine.detail.DetailRowConfig
import dev.shoreninth.rine.detail.DetailStats
import dev.shoreninth.rine.detail.DetailStatsCard
import dev.shoreninth.rine.detail.DetailVisibility
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.SearchFilterActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.ui.ledgerContent
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 明细搜索页（原版 detail/search/SearchActivity 的裁剪版）。
 *
 * MD3E 化：迁移 [BaseActivity] + Compose 页面，删除 `main_search_activity.xml` 的布局依赖，
 * 搜索历史 Chip / 结果统计卡 / 分组 / 明细行 / 批量条全部走 Compose。
 *
 * - 工具栏内嵌搜索框 + 清空按钮 + 筛选菜单（图标随筛选条件切换）
 * - 搜索历史：点击回填、长按删除，可清空
 * - 批量模式：复用 [DetailBatchController] 与 [DetailBatchBar]，长按明细 →「批量操作」进入
 */
open class SearchActivity : BaseActivity() {

    private var bookId: Long = 0L
    private var sortType: Int = DetailGrouping.SORT_DATE_DESC
    private var lastKeyword: String = ""

    /** 当前搜索结果（全选 / 合计 / 批量操作的数据源）。 */
    private var loadedDetails: List<DetailEntity> = emptyList()

    /** 高级筛选条件（原版 SearchViewModel.mFilterModel）。 */
    private var filter: DetailFilter? = null

    /** 批量操作控制器。 */
    private lateinit var batchController: DetailBatchController

    private var searchJob: Job? = null

    /** 批量入口待预选的明细 id（原版 init3）。 */
    private var pendingBatchDetailId: Long = 0L

    private val settings: Settings get() = Settings.get(this)

    // ---------------- Compose 状态 ----------------

    private var keyword by mutableStateOf("")
    private var groups by mutableStateOf<List<DetailGroup>>(emptyList())
    private var stats by mutableStateOf(DetailStats())
    private var accountNames by mutableStateOf<Map<Long, String>>(emptyMap())
    private var subCategoryIcons by mutableStateOf<Map<Long, String?>>(emptyMap())
    private var history by mutableStateOf<List<String>>(emptyList())
    private var showResults by mutableStateOf(false)
    private var selected by mutableStateOf<Set<Long>>(emptySet())
    private var batchMode by mutableStateOf(false)
    private var sortMenuOpen by mutableStateOf(false)
    private var hasFilter by mutableStateOf(false)

    override fun initContentView() {
        setContentView(ComposeView(this).apply { ledgerContent { SearchScreen() } })
    }

    override fun initView(savedInstanceState: Bundle?) {
        bookId = settings.currentBookId
        // 原版 SearchActivity.java:52-57 startForBatch：进页即带筛选条件与待选明细
        filter = DetailFilter.fromJson(intent.getStringExtra(EXTRA_FILTER))
        pendingBatchDetailId = intent.getLongExtra(EXTRA_BATCH_DETAIL_ID, 0L)
        filter?.bookIds?.firstOrNull()?.takeIf { it > 0L }?.let { bookId = it }
        hasFilter = filter?.isEmpty == false
        batchController = DetailBatchController(
            activity = this,
            details = { loadedDetails },
            selected = { selected },
            setSelected = { ids ->
                selected = ids
                batchMode = batchController.selectionMode
            },
            bookId = { bookId },
            accountNames = { accountNames },
            onFinished = { searchNow(lastKeyword) }
        )
        loadHistory()

        lifecycleScope.launch {
            if (bookId <= 0L) {
                bookId = AppDatabase.get(this@SearchActivity).accountBookDao().all().firstOrNull()?.id ?: 1L
            }
            if (pendingBatchDetailId > 0L) {
                enterBatchWith(pendingBatchDetailId)
                pendingBatchDetailId = 0L
            } else if (hasFilter) {
                // 带筛选条件进入（原版 startForBatch）：没有关键字也按条件查
                searchNow("")
            }
        }
    }

    /** 原版 SearchViewModel.java:441-450：进页即进入批量模式并预选该笔。 */
    private fun enterBatchWith(detailId: Long) {
        searchNow("") {
            val detail = loadedDetails.firstOrNull { it.id == detailId }
            if (detail != null) {
                batchController.enter(detail)
                batchMode = batchController.selectionMode
                hideInput()
            }
        }
    }

    // ---------------- 页面组合 ----------------

    @Composable
    private fun SearchScreen() {
        val colors = MaterialTheme.colorScheme
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            if (pendingBatchDetailId <= 0L && !hasFilter) {
                runCatching { focusRequester.requestFocus() }
            }
        }
        Scaffold(
            topBar = { SearchTopBar(focusRequester) },
            bottomBar = {
                if (batchMode) {
                    DetailBatchBar(
                        count = selected.size,
                        totalText = batchTotalText(),
                        allSelected = selected.isNotEmpty() && selected.size == loadedDetails.size,
                        actions = batchActions(),
                        onSelectAll = { checked ->
                            if (checked) batchController.selectAll() else batchController.clearSelection()
                        }
                    )
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding)
                    .background(colors.background)
                    .imePadding()
            ) {
                if (sortMenuOpen) {
                    val labels = resources.getStringArray(R.array.detail_list_sort)
                    DropdownMenu(expanded = true, onDismissRequest = { sortMenuOpen = false }) {
                        labels.forEachIndexed { index, label ->
                            DropdownMenuItem(
                                text = { Text(label, color = colors.onSurface) },
                                onClick = {
                                    sortType = index
                                    sortMenuOpen = false
                                    searchNow(lastKeyword)
                                }
                            )
                        }
                    }
                }
                if (!showResults) {
                    SearchHintOrHistory()
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        item(key = "stats") {
                            DetailStatsCard(
                                stats = stats,
                                showStats = true,
                                showSortRow = true,
                                clickable = false,
                                listTitle = "",
                                onSortClick = { sortMenuOpen = true }
                            )
                        }
                        if (groups.isEmpty()) {
                            item(key = "empty") {
                                Text(
                                    stringResource(R.string.search_empty_tip),
                                    Modifier.fillMaxWidth().padding(vertical = 96.dp),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 15.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            val rowConfig = DetailRowConfig(
                                showDate = true,
                                accountNames = accountNames,
                                subCategoryIcons = subCategoryIcons
                            )
                            groups.forEach { group ->
                                item(key = "day_${group.dayStart}_${group.title}") {
                                    DetailDayGroupHeader(group) { createNewOnDay(group) }
                                }
                                items(group.items, key = { "d_${it.id}" }) { detail ->
                                    DetailRow(
                                        detail = detail,
                                        config = rowConfig,
                                        selectable = batchMode,
                                        checked = detail.id in selected,
                                        onClick = {
                                            if (batchMode) batchController.toggleSelect(detail) else openDetail(detail)
                                        },
                                        onLongClick = {
                                            if (batchMode) {
                                                batchController.toggleSelect(detail)
                                            } else {
                                                DetailActions.show(this@SearchActivity, detail,
                                                    onBatch = {
                                                        batchController.enter(detail)
                                                        batchMode = batchController.selectionMode
                                                    }) { searchNow(lastKeyword) }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SearchTopBar(focusRequester: FocusRequester) {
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
            OutlinedTextField(
                value = keyword,
                onValueChange = {
                    keyword = it
                    scheduleSearch(it)
                },
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                singleLine = true,
                placeholder = {
                    Text(
                        stringResource(R.string.detail_filter_remark_hint),
                        color = colors.onSurfaceVariant, fontSize = 15.sp
                    )
                }
            )
            if (keyword.isNotEmpty()) {
                IconButton(onClick = { keyword = ""; scheduleSearch("") }) {
                    Icon(
                        painterResource(R.drawable.ic_clear), stringResource(R.string.action_clear),
                        Modifier.size(20.dp), tint = colors.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = { openFilter() }) {
                Icon(
                    painterResource(
                        if (hasFilter) R.drawable.ic_action_filter_check else R.drawable.ic_action_filter
                    ),
                    stringResource(R.string.action_filter),
                    Modifier.size(22.dp),
                    tint = if (hasFilter) colors.primary else colors.onSurface
                )
            }
        }
    }

    @Composable
    private fun SearchHintOrHistory() {
        val colors = MaterialTheme.colorScheme
        if (history.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 120.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    stringResource(R.string.search_hint),
                    color = colors.onSurfaceVariant,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.search_hint1), color = colors.onSurfaceVariant, fontSize = 14.sp)
                    Icon(
                        painterResource(R.drawable.ic_action_filter), null,
                        Modifier.padding(horizontal = 4.dp).size(18.dp),
                        tint = colors.onSurfaceVariant
                    )
                    Text(stringResource(R.string.search_hint2), color = colors.onSurfaceVariant, fontSize = 14.sp)
                }
            }
            return
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(
                stringResource(R.string.search_history),
                color = colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                history.forEach { text ->
                    Box(
                        Modifier.clip(RoundedCornerShape(18.dp))
                            .background(colors.surfaceContainer)
                            .combinedClickable(
                                onClick = {
                                    keyword = text
                                    searchNow(text)
                                },
                                onLongClick = { removeHistory(text) }
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text,
                            color = colors.onSurface,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { clearHistory() }) {
                Text(stringResource(R.string.search_clear_history), color = colors.onSurfaceVariant)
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
                onClick = { batchController.migrateSelected() }),
            DetailBatchAction(getString(R.string.action_edit), R.drawable.ic_ui_edit, enabled,
                onClick = { batchController.openBatchEdit() }),
            DetailBatchAction(getString(R.string.detail_merge), R.drawable.ic_merge, multi,
                onClick = { batchController.mergeSelected() }),
            DetailBatchAction(getString(R.string.detail_link), R.drawable.ic_link, multi,
                onClick = { batchController.linkSelected() }),
            DetailBatchAction(getString(R.string.action_check), R.drawable.ic_check_circle_outline, enabled,
                onClick = { batchController.markSelectedChecked() }),
            DetailBatchAction(getString(R.string.action_delete), R.drawable.ic_ui_trash, enabled,
                destructive = true, onClick = { batchController.confirmDeleteSelected() }),
            DetailBatchAction(getString(R.string.action_export), R.drawable.ic_export, enabled,
                onClick = { batchController.exportSelected() })
        )
    }

    // ---------------- 筛选回调 ----------------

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
            hasFilter = filter?.isEmpty == false
            // 原版：设置筛选条件后直接 loadData()（没有关键字也会按条件查）
            searchNow(lastKeyword)
        }
    }

    /** 条目点击：进入编辑页（原版 DetailCreateStarter）。 */
    protected open fun openDetail(detail: DetailEntity) {
        DetailOpen.open(this, detail)
    }

    /** 原版 j0.java:80-94：点日分组标题按该日新建一笔。 */
    private fun createNewOnDay(group: DetailGroup) {
        if (DetailGrouping.isSortByAmount(sortType)) return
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

    // ---------------- 搜索历史 ----------------

    /** 原版 SearchActivity.java:84-99：把历史搜索词填成 Chip（点击回填、长按删除）。 */
    private fun loadHistory() {
        history = historyList()
        showResults = false
        groups = emptyList()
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

    private fun scheduleSearch(input: String) {
        searchJob?.cancel()
        val kw = input.trim()
        if (kw.isEmpty()) {
            lastKeyword = ""
            // 关键字清空后如果还有筛选条件，仍按条件展示结果（原版 loadData 不看关键字）
            if (hasFilter) {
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

    private fun searchNow(input: String, onDone: (() -> Unit)? = null) {
        val kw = input.trim()
        lastKeyword = kw
        val filterModel = filter
        val hasFilterNow = filterModel?.isEmpty == false
        if (kw.isEmpty() && !hasFilterNow) {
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
            if (filterModel != null && hasFilterNow) {
                // 原版 detail/search/vm/SearchViewModel.java:267-280：起止日期非空时按
                // DetailEntity_.time 加条件（只设起 → >=，只设止 → <=，都设 → 闭区间）。
                if (filterModel.dateStart > 0L) {
                    val start = DateUtils.dayStart(filterModel.dateStart)
                    list = list.filter { it.time >= start }
                }
                if (filterModel.dateEnd > 0L) {
                    val end = DateUtils.dayStart(filterModel.dateEnd) + 24 * 60 * 60 * 1000L
                    list = list.filter { it.time < end }
                }
                list = list.filter { filterModel.matches(it) }
            }
            loadedDetails = list
            val built = DetailGrouping.build(list, sortType)
            // 原版 SearchActivity.java:282-291：优惠模式下左卡显示「优惠」合计
            val builtStats = DetailGrouping.stats(
                list,
                false,
                1,
                sortText(list),
                preferentialMode = filterModel?.preferential == true
            )
            accountNames = db.accountDao().all().associate { it.id to it.name }
            subCategoryIcons = db.subCategoryDao().all().associate { it.id to it.icon }
            groups = built
            stats = builtStats
            showResults = true
            // 原版 SearchActivity.java:293-295：结果为空时退出批量模式
            if (list.isEmpty() && batchMode) {
                batchController.exit()
                batchMode = batchController.selectionMode
            }
            onDone?.invoke()
        }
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

    // ---------------- 返回键 / 输入法 ----------------

    /** 原版 SearchActivity.java:128-137：返回时记录搜索词。 */
    override fun onBackPressedCompat(): Boolean {
        if (batchMode) {
            batchController.exit()
            batchMode = batchController.selectionMode
            return true
        }
        addHistory(keyword)
        return super.onBackPressedCompat()
    }

    private fun hideInput() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(currentFocus?.windowToken ?: window.decorView.windowToken, 0)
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

        /** 从长按菜单进入批量模式（原版 detail/search/SearchActivity.java:52-57 startForBatch）。 */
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
