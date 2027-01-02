@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package dev.shoreninth.rine.main

import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.BudgetActivity
import dev.shoreninth.rine.budget.BudgetCalc
import dev.shoreninth.rine.budget.BudgetCard
import dev.shoreninth.rine.budget.BudgetItemSummary
import dev.shoreninth.rine.budget.BudgetRepository
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.ComposeFragment
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailListActivity
import dev.shoreninth.rine.detail.DetailOpen
import dev.shoreninth.rine.detail.DetailRow
import dev.shoreninth.rine.detail.DetailRowConfig
import dev.shoreninth.rine.detail.DetailVisibility
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.main.home.BookDataConfig
import dev.shoreninth.rine.setting.SettingOptions
import dev.shoreninth.rine.transfer.TransferEntry
import dev.shoreninth.rine.transfer.TransferPrefs
import dev.shoreninth.rine.transfer.backup.BackupDialogSheet
import dev.shoreninth.rine.transfer.backup.BackupScheduler
import dev.shoreninth.rine.ui.BackupPrompt
import dev.shoreninth.rine.ui.BalanceCard
import dev.shoreninth.rine.ui.BookHeader
import dev.shoreninth.rine.ui.FirstEntry
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.RecentHeader
import dev.shoreninth.rine.ui.TodayCard
import dev.shoreninth.rine.ui.showLedgerActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * 首页：封面卡（三栏可配置）+ 最近明细 + 预算 + 快捷入口 + 今日日历卡 + 记一笔。
 *
 * MD3E 化：迁移 [ComposeFragment] + Compose `LazyColumn`，删除 `main_home_fragment.xml`、
 * `main_home_fragment_detail_list.xml`、`main_home_fragment_budget_item.xml`、
 * `main_home_fragment_quick_entry.xml`、`main_home_list_foot.xml` 的布局依赖与
 * `HomeDayAdapter` / `HomeBudgetAdapter` / `HomeQuickEntryAdapter` 的 RecyclerView 绑定。
 * 保留 `BudgetRow` / `QuickTile` 数据模型与全部业务口径。
 */
class HomeFragment : ComposeFragment() {

    private lateinit var repository: LedgerRepository

    private var year: Int = 0
    private var month: Int = 0
    private var bookId: Long = 0
    private var coverTextDark by mutableStateOf(false)
    private var coverKey: String? by mutableStateOf(null)
    private var bookName by mutableStateOf("日常账本")

    /** 首次加载是否已完成；用于避免 initView 与首个 onResume 各刷一次（P2-1）。 */
    private var initialLoadDone = false

    /** 最近一次首页三栏金额，进首页设置预览时带过去（原版 c4/a.java:184-185）。 */
    private var columnValues: List<Double> = listOf(0.0, 0.0, 0.0)

    /** 当前月的起止（按账本 monthStartDay 口径）。 */
    private var monthStart: Long = 0L
    private var monthEnd: Long = 0L

    // ---------------- Compose 状态 ----------------

    private var columns by mutableStateOf<List<Pair<String, Double>>>(emptyList())
    private var recentDetails by mutableStateOf<List<DetailEntity>>(emptyList())
    private var accountNames by mutableStateOf<Map<Long, String>>(emptyMap())
    private var subCategoryIcons by mutableStateOf<Map<Long, String?>>(emptyMap())
    private var subCategoryTints by mutableStateOf<Map<Long, Int>>(emptyMap())
    private var locationAddresses by mutableStateOf<Map<Long, String>>(emptyMap())
    private var budgetRows by mutableStateOf<List<BudgetRow>>(emptyList())
    private var budgetVisible by mutableStateOf(false)
    private var budgetShowMore by mutableStateOf(true)
    private var quickTiles by mutableStateOf<List<QuickTile>>(emptyList())
    private var quickVisible by mutableStateOf(false)
    private var quickTipVisible by mutableStateOf(false)
    private var todayCard by mutableStateOf<TodayCardData?>(null)
    private var backupGuide by mutableStateOf(false)
    private var recycleTip by mutableStateOf<String?>(null)
    private var draftTip by mutableStateOf<String?>(null)
    private var smsTip by mutableStateOf<String?>(null)
    private var homeOrder by mutableStateOf<List<Int>>(emptyList())
    private var isRefreshing by mutableStateOf(false)
    private var hideAmount by mutableStateOf(false)
    private var draggingTile by mutableStateOf<Int?>(null)
    private var dragOffsetX by mutableFloatStateOf(0f)
    private var dragOffsetY by mutableFloatStateOf(0f)

    data class TodayCardData(
        val dateTitle: String,
        val count: Int,
        val incomeText: String,
        val expenseText: String,
        val incomeColor: Color,
        val expenseColor: Color
    )

    private data class BudgetRow(val item: BudgetItemEntity, val summary: BudgetItemSummary)

    private data class QuickTile(
        val defId: Int,
        val title: String,
        val iconRes: Int,
        val tint: Int,
        val onTint: Int,
        val onClick: () -> Unit
    )

    override fun initView(savedInstanceState: Bundle?) {
        repository = LedgerRepository(AppDatabase.get(requireContext()))
        val settings = Settings.get(requireContext())
        hideAmount = settings.hideAmount
        bookId = settings.currentBookId
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR)
        month = now.get(Calendar.MONTH)
        homeOrder = SettingOptions.parseHomeOrder(settings.homeOrder)

        viewLifecycleOwner.lifecycleScope.launch {
            if (bookId == 0L) {
                bookId = AppDatabase.get(requireContext()).accountBookDao().all().firstOrNull()?.id ?: 0L
                settings.currentBookId = bookId
            }
            loadBookName()
            reloadInternal()
        }
    }

    // ---------------- 页面组合 ----------------

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { onPullRefresh() },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                Modifier.fillMaxSize().background(colors.background),
                contentPadding = PaddingValues(bottom = 110.dp)
            ) {
                item(key = "book_header") {
                    BookHeader(
                        book = bookName,
                        onMenu = { (activity as? MainActivity)?.openDrawer() },
                        onBook = ::chooseBook,
                        onSearch = {
                            startActivity(
                                android.content.Intent(
                                    requireContext(),
                                    dev.shoreninth.rine.detail.search.SearchActivity::class.java
                                )
                            )
                        },
                        onBackup = {
                            Settings.get(requireContext()).homeBackupClicked = true
                            BackupDialogSheet.show(requireContext(), showMenu = true)
                        }
                    )
                }
                item(key = "cover") {
                    val hide = hideAmount
                    val values = columns.map { (title, value) ->
                        title to if (hide) "••••" else AmountUtils.grouped(value)
                    }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        BalanceCard(
                            values, hide,
                            onToggle = {
                                val settings = Settings.get(requireContext())
                                val next = !hideAmount
                                hideAmount = next
                                settings.hideAmount = next
                                dev.shoreninth.rine.core.widget.WidgetConfig.hideAmount = next
                                render(columns, recentDetails)
                            },
                            onOpen = ::openCover,
                            cover = coverKey,
                            darkText = coverTextDark
                        )
                    }
                }
                if (backupGuide) {
                    item(key = "backup_prompt") {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                            BackupPrompt { TransferEntry.openBackup(requireContext()) }
                        }
                    }
                }
                recycleTip?.let { tip ->
                    item(key = "tip_recycle") {
                        HomeTip(tip, onClick = { dev.shoreninth.rine.detail.RecycleActivity.start(requireContext()) })
                    }
                }
                draftTip?.let { tip ->
                    item(key = "tip_draft") {
                        var shown by remember { mutableStateOf(true) }
                        if (shown) {
                            HomeTip(tip, onClose = { shown = false },
                                onClick = { dev.shoreninth.rine.auto.AutoDraftActivity.start(requireContext()) })
                        }
                    }
                }
                smsTip?.let { tip ->
                    item(key = "tip_sms") {
                        var shown by remember { mutableStateOf(true) }
                        if (shown) {
                            HomeTip(tip, onClose = { shown = false },
                                onClick = { dev.shoreninth.rine.sms.SmsActivity.start(requireContext()) })
                        }
                    }
                }
                homeOrder.forEach { type ->
                    when (type) {
                        0 -> item(key = "module_details") { RecentModule() }
                        2 -> if (budgetVisible) item(key = "module_budget") { BudgetModule() }
                        3 -> if (quickVisible) item(key = "module_quick") { QuickEntryModule() }
                        8 -> todayCard?.let { data ->
                            item(key = "module_today") {
                                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    TodayCard(data.dateTitle, data.count, data.incomeText, data.expenseText,
                                        data.incomeColor, data.expenseColor, ::openCalendar)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun HomeTip(text: String, onClose: (() -> Unit)? = null, onClick: () -> Unit) {
        val colors = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(16.dp)).background(colors.surfaceContainer)
                .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text, Modifier.weight(1f),
                color = colors.onSurfaceVariant, fontSize = 13.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (onClose != null) {
                Icon(
                    painterResource(R.drawable.ic_clear), "关闭",
                    Modifier.padding(start = 8.dp).size(18.dp).clickable(onClick = onClose),
                    tint = colors.onSurfaceVariant
                )
            }
        }
    }

    /** 模块 0：最近明细（原版 main_home_fragment_detail_list）。 */
    @Composable
    private fun RecentModule() {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (recentDetails.isNotEmpty()) {
                RecentHeader {
                    startActivity(android.content.Intent(requireContext(), DetailListActivity::class.java))
                }
                val config = DetailRowConfig(
                    showDate = false,
                    accountNames = accountNames,
                    subCategoryIcons = subCategoryIcons,
                    subCategoryTints = subCategoryTints,
                    locationAddresses = locationAddresses
                )
                Column(Modifier.clip(RoundedCornerShape(20.dp))) {
                    recentDetails.forEachIndexed { index, detail ->
                        DetailRow(
                            detail = detail,
                            config = config,
                            cornerFirst = index == 0,
                            cornerLast = index == recentDetails.lastIndex,
                            modifier = Modifier.padding(horizontal = 0.dp),
                            onClick = { DetailOpen.open(requireContext(), detail) },
                            onLongClick = { showDetailActions(detail) }
                        )
                    }
                }
            } else {
                FirstEntry(
                    onCreate = { startActivity(android.content.Intent(requireContext(), DetailCreateActivity::class.java)) },
                    onImport = { TransferEntry.openImport(requireContext()) }
                )
            }
        }
    }

    /** 模块 2：首页预算列表（原版 main_home_fragment_budget_item + home_budget_list_foot）。 */
    @Composable
    private fun BudgetModule() {
        val colors = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (budgetRows.isEmpty()) {
                LedgerCard(Modifier.fillMaxWidth().clickable { BudgetActivity.start(requireContext()) }) {
                    Text(
                        stringResource(R.string.home_budget_list_foot),
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        color = colors.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center
                    )
                }
            } else {
                budgetRows.forEach { row ->
                    BudgetCard(row.item, row.summary,
                        onClick = { dev.shoreninth.rine.extra.BudgetDetailActivity.startForBudget(requireContext(), row.item.id) },
                        onLongClick = { showBudgetOp(row.item) })
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (budgetShowMore) {
                TextButton(onClick = { BudgetActivity.start(requireContext()) }) {
                    Text(stringResource(R.string.home_budget_list_foot), color = colors.onSurfaceVariant)
                }
            }
        }
    }

    /** 模块 3：快捷入口宫格（支持长按拖动换位，末尾「全部」不可拖）。 */
    @Composable
    private fun QuickEntryModule() {
        val context = LocalContext.current
        val colors = MaterialTheme.colorScheme
        val columnsCount = dev.shoreninth.rine.scheme.QuickEntryColumns.count(context)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val rowStepPx = with(density) { 72.dp.toPx() }
        val colStepPx = with(density) { 72.dp.toPx() }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            LedgerCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    quickTiles.chunked(columnsCount).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            row.forEach { tile ->
                                val dragging = draggingTile == tile.defId
                                Box(
                                    Modifier.weight(1f)
                                        .zIndex(if (dragging) 1f else 0f)
                                        .graphicsLayer {
                                            translationX = if (dragging) dragOffsetX else 0f
                                            translationY = if (dragging) dragOffsetY else 0f
                                        }
                                        .clickable { tile.onClick() }
                                        .pointerInput(tile.defId, columnsCount) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    if (tile.defId >= 0) {
                                                        draggingTile = tile.defId
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                    }
                                                },
                                                onDrag = { change, amount ->
                                                    if (draggingTile != tile.defId) return@detectDragGesturesAfterLongPress
                                                    val from = quickTiles.indexOfFirst { it.defId == tile.defId }
                                                    if (from < 0) return@detectDragGesturesAfterLongPress
                                                    change.consume()
                                                    dragOffsetX += amount.x
                                                    dragOffsetY += amount.y
                                                    val shiftX = (dragOffsetX / colStepPx).roundToInt()
                                                    val shiftY = (dragOffsetY / rowStepPx).roundToInt()
                                                    val shift = shiftY * columnsCount + shiftX
                                                    if (shift != 0) {
                                                        val delta = moveQuickTile(from, shift)
                                                        if (delta != 0) {
                                                            val to = from + delta
                                                            val colDelta = (to % columnsCount) - (from % columnsCount)
                                                            val rowDelta = (to / columnsCount) - (from / columnsCount)
                                                            dragOffsetX -= colDelta * colStepPx
                                                            dragOffsetY -= rowDelta * rowStepPx
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    if (draggingTile == tile.defId) persistQuickEntryOrder()
                                                    draggingTile = null
                                                    dragOffsetX = 0f
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingTile = null
                                                    dragOffsetX = 0f
                                                    dragOffsetY = 0f
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    ) {
                                        val icon = when (tile.defId) {
                                            4 -> R.drawable.ic_ui_cycle
                                            7 -> R.drawable.ic_ui_receipt
                                            6 -> R.drawable.ic_ui_wallet
                                            5 -> R.drawable.ic_ui_card
                                            -1 -> R.drawable.ic_ui_grid
                                            else -> tile.iconRes
                                        }
                                        Box(
                                            Modifier.size(40.dp).clip(CircleShape).background(Color(tile.tint)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painterResource(icon), null, Modifier.size(22.dp),
                                                tint = Color(tile.onTint)
                                            )
                                        }
                                        Text(
                                            tile.title,
                                            Modifier.padding(top = 4.dp),
                                            color = colors.onSurface,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (quickTipVisible) {
                Box(
                    Modifier.fillMaxWidth().clickable { quickTipVisible = false }
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.auto_widget_time),
                        color = colors.onSurfaceVariant, fontSize = 12.sp
                    )
                }
            }
        }
    }

    private fun moveQuickTile(index: Int, shift: Int): Int {
        val from = index
        val to = (from + shift).coerceIn(0, quickTiles.lastIndex)
        if (to == from || to < 0) return 0
        if (quickTiles[from].defId < 0 || quickTiles[to].defId < 0) return 0
        quickTiles = quickTiles.toMutableList().also {
            val moved = it.removeAt(from)
            it.add(to, moved)
        }
        return to - from
    }

    // ---------------- 交互 ----------------

    private fun onPullRefresh() {
        when (Settings.get(requireContext()).homeRefresh) {
            1 -> {
                isRefreshing = false
                BackupDialogSheet.show(requireContext(), showMenu = true)
            }
            2 -> runImmediateBackup()
            3 -> {
                isRefreshing = false
                startActivity(android.content.Intent(requireContext(), DetailCreateActivity::class.java))
            }
            4 -> {
                isRefreshing = false
                startActivity(android.content.Intent(requireContext(), DetailListActivity::class.java))
            }
            else -> {
                viewLifecycleOwner.lifecycleScope.launch { reloadInternal() }
            }
        }
    }

    /** 原版下拉「立即自动备份」。 */
    private fun runImmediateBackup() {
        val ctx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { BackupScheduler.runAutoBackup(ctx, force = true) }
                    .onFailure { android.util.Log.w("XxHomeBackup", "下拉自动备份失败", it) }
            }
            if (!isAdded) return@launch
            isRefreshing = false
        }
    }

    private fun chooseBook() {
        if (Settings.get(requireContext()).hideBookBar) {
            viewLifecycleOwner.lifecycleScope.launch {
                val count = AppDatabase.get(requireContext()).detailDao().count(bookId)
                toast(getString(R.string.home_book_no_open_tip2, count))
            }
        } else {
            startActivity(dev.shoreninth.rine.manage.BookManageActivity.create(requireContext()))
        }
    }

    private fun loadBookName() {
        viewLifecycleOwner.lifecycleScope.launch {
            val book = AppDatabase.get(requireContext()).accountBookDao().find(bookId)
            bookName = book?.name ?: "日常账本"
        }
    }

    private fun openCover() {
        val settings = Settings.get(requireContext())
        if (settings.clickCoverToBook && !settings.hideBookBar) {
            chooseBook()
        } else {
            startActivity(
                android.content.Intent(requireContext(), dev.shoreninth.rine.setting.HomeSettingActivity::class.java)
                    .putExtra("init", columnValues[0])
                    .putExtra("init2", columnValues[1])
                    .putExtra("init3", columnValues[2])
            )
        }
    }

    private fun applyCover() {
        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = requireContext()
            val dao = AppDatabase.get(ctx).accountBookDao()
            val book = dao.find(bookId)
            var icon = book?.icon?.takeIf { it.isNotEmpty() }
            if (icon == null) {
                val legacy = Settings.get(ctx).homeCover
                if (legacy.isNotEmpty() && book != null) {
                    book.icon = legacy
                    dao.update(book)
                    Settings.get(ctx).homeCover = ""
                    icon = legacy
                }
            }
            coverKey = icon
        }
    }

    /** 首页明细长按：走完整动态菜单；「批量操作」跳明细页批量模式。 */
    private fun showDetailActions(detail: DetailEntity) {
        val activity = requireActivity() as? androidx.appcompat.app.AppCompatActivity ?: return
        DetailActions.show(
            activity,
            detail,
            onBatch = { DetailListActivity.startForBatch(requireContext(), detail) }
        ) { reload() }
    }

    /** 预算长按（原版 main/home/c.java）。 */
    private fun showBudgetOp(item: BudgetItemEntity) {
        if (Settings.get(requireContext()).homeBudgetHideMore) {
            BudgetActivity.start(requireContext())
            return
        }
        val hide = resources.getStringArray(R.array.budget_op).first()
        requireActivity().showLedgerActions("预算", listOf(
            LedgerAction(hide, R.drawable.ic_ui_eye_off) {
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        BudgetRepository.get(requireContext()).setShowHome(item.id, false)
                    } catch (e: Exception) {
                        android.util.Log.w("XxHomeBudget", "取消首页显示失败", e)
                    }
                    refreshBudgetList()
                }
            }
        ))
    }

    /** 点日历卡 → 日历视图（DetailCalendarActivity）。 */
    private fun openCalendar() {
        dev.shoreninth.rine.misc.DetailCalendarActivity.start(requireContext())
    }

    // ---------------- 数据加载 ----------------

    private fun reload() {
        isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch { reloadInternal() }
    }

    private suspend fun reloadInternal() {
        val settings = Settings.get(requireContext())
        val db = AppDatabase.get(requireContext())
        coverTextDark = db.accountBookDao().find(bookId)?.useCount == 1L
        val range = DateUtils.monthRange(year, month, settings.monthStartDay)
        monthStart = range.first
        monthEnd = range.second

        val alive = DetailVisibility.filter(db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE), settings.hideSystemType)
        val normal = alive.filter { !it.isPre }

        val computed = computeHomeColumns(settings, db, normal)
        currentCoroutineContext().ensureActive()
        render(computed, normal)
        loadRowConfigs(db)
        refreshBudgetList()
        renderTodayCard(normal)
        applyCover()
        refreshHomeTips(normal)
        homeOrder = SettingOptions.parseHomeOrder(settings.homeOrder)
        isRefreshing = false
        initialLoadDone = true
    }

    private suspend fun loadRowConfigs(db: AppDatabase) {
        accountNames = db.accountDao().all().associate { it.id to it.name }
        val subCategories = db.subCategoryDao().all()
        subCategoryIcons = subCategories.associate { it.id to it.icon }
        subCategoryTints = subCategories.associate { it.id to it.tint }
        locationAddresses = applyLocationAddresses(db)
    }

    /** 按当前账本 dataConfig（h1/h2/h3）计算封面卡三栏：标题 + 金额（P0-3）。 */
    private suspend fun computeHomeColumns(
        settings: Settings,
        db: AppDatabase,
        details: List<DetailEntity>
    ): List<Pair<String, Double>> {
        val config = BookDataConfig.load(db, bookId, settings)
        val keys = intArrayOf(config.h1, config.h2, config.h3)
        val now = System.currentTimeMillis()
        val today = DateUtils.dayStart(now)
        val weekStart = dev.shoreninth.rine.budget.BudgetPeriod.startOfWeek(now, settings.weekStartDay)
        val weekEnd = weekStart + 7 * DAY_MS
        val yearStart = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.MONTH, 0)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yearEnd = Calendar.getInstance().apply {
            timeInMillis = yearStart
            add(Calendar.YEAR, 1)
        }.timeInMillis

        fun sum(type: Int, start: Long, end: Long): Double = details.asSequence()
            .filter {
                it.detailType == type && it.bx == DetailEntity.BX_NONE && !it.isNotInclude &&
                    it.time >= start && it.time < end
            }
            .sumOf { it.amount - it.refundAmount }

        val monthExpense = sum(DetailEntity.TYPE_SPEEDING, monthStart, monthEnd)
        val monthIncome = sum(DetailEntity.TYPE_INCOME, monthStart, monthEnd)
        val monthBalance = monthIncome - monthExpense
        val passedDays = passedDaysOfMonth(settings.monthStartDay, now).toDouble()
        val remainDays = remainDaysOfMonth(settings.monthStartDay, now).toDouble()

        val budget = if (keys.none { it == 9 || it == 10 || it == 23 }) null else try {
            BudgetRepository.get(requireContext()).loadBudgetSummary(
                bookId, year, month, detailType = 0, showHomeOnly = false,
                monthStartDay = settings.monthStartDay, weekStartDay = settings.weekStartDay
            )
        } catch (e: Exception) {
            null
        }

        var assets = 0.0
        var debts = 0.0
        if (keys.any { it in 13..15 }) {
            val accountRepo = dev.shoreninth.rine.account.AccountRepository(db)
            val accountDetails = accountRepo.allDetails()
            accountRepo.accounts().forEach { account ->
                val balance = dev.shoreninth.rine.account.AccountRepository.balanceOf(account.id, accountDetails)
                if (balance >= 0) assets += balance else debts += -balance
            }
        }

        val epsilon = 1e-10
        return keys.map { key ->
            val title = SettingOptions.homeColumnName(key)
            val value = when (key) {
                0 -> sum(DetailEntity.TYPE_SPEEDING, today, today + DAY_MS)
                1 -> sum(DetailEntity.TYPE_INCOME, today, today + DAY_MS)
                2 -> sum(DetailEntity.TYPE_INCOME, today, today + DAY_MS) - sum(DetailEntity.TYPE_SPEEDING, today, today + DAY_MS)
                16 -> sum(DetailEntity.TYPE_SPEEDING, weekStart, weekEnd)
                17 -> sum(DetailEntity.TYPE_INCOME, weekStart, weekEnd)
                18 -> sum(DetailEntity.TYPE_INCOME, weekStart, weekEnd) - sum(DetailEntity.TYPE_SPEEDING, weekStart, weekEnd)
                3 -> monthExpense
                4 -> monthIncome
                5 -> monthBalance
                6 -> sum(DetailEntity.TYPE_SPEEDING, yearStart, yearEnd)
                7 -> sum(DetailEntity.TYPE_INCOME, yearStart, yearEnd)
                8 -> sum(DetailEntity.TYPE_INCOME, yearStart, yearEnd) - sum(DetailEntity.TYPE_SPEEDING, yearStart, yearEnd)
                23 -> {
                    val remain = budget?.remain ?: 0.0
                    val perDay = (remain + monthExpense) / remainDays.coerceAtLeast(epsilon)
                    Math.max(epsilon, Math.max(epsilon, perDay) - monthExpense)
                }
                9 -> budget?.remain ?: 0.0
                10 -> Math.max(epsilon, budget?.remain ?: 0.0) / remainDays
                11 -> monthExpense / passedDays
                12 -> monthIncome / passedDays
                19 -> monthBalance / passedDays
                13 -> assets - debts
                14 -> assets
                15 -> debts
                20 -> sum(DetailEntity.TYPE_SPEEDING, 0L, Long.MAX_VALUE)
                21 -> sum(DetailEntity.TYPE_INCOME, 0L, Long.MAX_VALUE)
                else -> sum(DetailEntity.TYPE_INCOME, 0L, Long.MAX_VALUE) - sum(DetailEntity.TYPE_SPEEDING, 0L, Long.MAX_VALUE)
            }
            title to value
        }
    }

    /** 原版 q2/d.java j()：本月已过天数（按 monthStartDay 口径）。 */
    private fun passedDaysOfMonth(startDay: Int, now: Long): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        if (startDay <= 1) return day.coerceAtLeast(1)
        if (day >= startDay) return day - startDay + 1
        val prev = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.MONTH, -1)
        }
        val prevDays = prev.getActualMaximum(Calendar.DAY_OF_MONTH)
        return (prevDays - startDay + 1 + day).coerceAtLeast(1)
    }

    /** 原版 q2/d.java q()：本月剩余天数（含今天，按 monthStartDay 口径）。 */
    private fun remainDaysOfMonth(startDay: Int, now: Long): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        val monthDays = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        if (startDay <= 1) return (monthDays + 1 - day).coerceAtLeast(1)
        if (day < startDay) return (startDay - day).coerceAtLeast(1)
        return (monthDays - day + startDay).coerceAtLeast(1)
    }

    private fun render(cols: List<Pair<String, Double>>, details: List<DetailEntity>) {
        columnValues = cols.map { it.second }
        columns = cols
        val settings = Settings.get(requireContext())
        val count = settings.homeDetailCount.coerceIn(0, 6)
        recentDetails = details.take(count)
        viewLifecycleOwner.lifecycleScope.launch {
            locationAddresses = applyLocationAddresses(AppDatabase.get(requireContext()))
        }
    }

    /** P0-6：明细行地址按 location_show_detail 选 addressDetail / address。 */
    private suspend fun applyLocationAddresses(db: AppDatabase): Map<Long, String> {
        val showDetail = try {
            db.appConfigDao().get("location_show_detail")?.toBoolean() ?: false
        } catch (e: Exception) {
            false
        }
        return try {
            db.locationDao().all().associate { location ->
                val text = if (showDetail) {
                    location.addressDetail?.takeIf { it.isNotEmpty() } ?: location.address.orEmpty()
                } else {
                    location.address?.takeIf { it.isNotEmpty() } ?: location.addressDetail.orEmpty()
                }
                location.id to text
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** 重建首页预算列表；无「首页显示」预算时走空态（原版 home_budget_foot）。 */
    private fun refreshBudgetList() {
        val settings = Settings.get(requireContext())
        budgetVisible = settings.showBudget && settings.homeBudgetItem
        budgetShowMore = !settings.homeBudgetHideMore
        if (!budgetVisible) return
        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = context ?: return@launch
            val repo = BudgetRepository.get(ctx)
            val startDay = settings.monthStartDay
            val weekDay = settings.weekStartDay
            val rows = ArrayList<BudgetRow>()
            for (detailType in intArrayOf(0, 1, 2)) {
                val groups = try {
                    repo.loadGroups(bookId, detailType, BudgetRepository.DATE_TYPE_ALL, year, month, startDay, weekDay)
                } catch (e: Exception) {
                    emptyList()
                }
                groups.forEach { group ->
                    group.items.filter { it.showHome }.forEach { item ->
                        rows.add(
                            BudgetRow(
                                item = item,
                                summary = BudgetCalc.summaryWith(item, item.speeding, year, month, startDay, weekDay)
                            )
                        )
                    }
                }
            }
            budgetRows = rows
        }
    }

    private fun renderTodayCard(details: List<DetailEntity>) {
        val now = System.currentTimeMillis()
        val start = DateUtils.dayStart(now)
        val end = start + DAY_MS
        var income = 0.0
        var expense = 0.0
        var count = 0
        details.forEach { detail ->
            if (detail.time < start || detail.time >= end) return@forEach
            if (detail.isPre || detail.isNotInclude || detail.bx != DetailEntity.BX_NONE) return@forEach
            if (detail.detailType == DetailEntity.TYPE_INCOME) income += detail.amount - detail.refundAmount
            if (detail.detailType == DetailEntity.TYPE_SPEEDING) expense += detail.amount - detail.refundAmount
            count++
        }
        val context = requireContext()
        val hide = Settings.get(context).hideAmount
        fun amount(value: Double) = if (hide) "••••" else AmountUtils.display(value, true)
        fun color(type: Int) = Color(DetailFormat.amountColor(context, type, DetailEntity.BX_NONE, false))
        todayCard = TodayCardData(
            DateUtils.dayHeader(now), count, amount(income), amount(expense),
            color(DetailEntity.TYPE_INCOME), color(DetailEntity.TYPE_SPEEDING)
        )
    }

    private fun refreshQuickEntry() {
        val ctx = context ?: return
        if (view == null) return
        val settings = Settings.get(ctx)
        quickVisible = settings.homeShowQuickEntry
        if (!quickVisible) return
        viewLifecycleOwner.lifecycleScope.launch {
            val ids = try {
                dev.shoreninth.rine.scheme.QuickEntryStore.homeIds(ctx)
            } catch (e: Exception) {
                android.util.Log.w("XxHomeQuick", "读取快捷入口配置失败", e)
                emptyList()
            }
            val defs = ids.mapNotNull { dev.shoreninth.rine.scheme.QuickEntryDefs.find(it) }
            val counts = try {
                dev.shoreninth.rine.scheme.QuickEntryCounts.load(ctx)
            } catch (e: Exception) {
                dev.shoreninth.rine.scheme.QuickEntryCounts.Counts()
            }
            val tiles = ArrayList<QuickTile>(defs.size + 1)
            defs.forEach { def ->
                val title = dev.shoreninth.rine.scheme.QuickEntryCounts.title(ctx, def.id, counts)
                tiles.add(
                    QuickTile(
                        defId = def.id,
                        title = title,
                        iconRes = def.iconRes,
                        tint = ctx.getColor(def.tintRes),
                        onTint = ctx.getColor(def.onTintRes)
                    ) { dev.shoreninth.rine.scheme.QuickEntryDefs.open(ctx, def.id) }
                )
            }
            tiles.add(
                QuickTile(
                    defId = -1,
                    title = ctx.getString(R.string.detail_type_all),
                    iconRes = R.drawable.ic_photo_manage,
                    tint = ctx.getColor(R.color.type_10),
                    onTint = ctx.getColor(R.color.on_type_10)
                ) { dev.shoreninth.rine.scheme.QuickEntryActivity.start(ctx) }
            )
            quickTiles = tiles
            val useDayCache = try {
                AppDatabase.get(ctx).configDao().get()?.useDayCache ?: 0
            } catch (e: Exception) {
                0
            }
            quickTipVisible = useDayCache > 30 && System.currentTimeMillis() >= TIP_CUTOFF
        }
    }

    /** 落库首页快捷入口顺序（原版 main/entry/d.e：只存 id 数组，-1「全部」不入库）。 */
    private fun persistQuickEntryOrder() {
        val ids = quickTiles.map { it.defId }.filter { it > 0 }
        if (ids.isEmpty()) return
        val ctx = context ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                dev.shoreninth.rine.scheme.QuickEntryStore.save(ctx, ids)
            } catch (e: Exception) {
                android.util.Log.w("XxHomeQuick", "保存快捷入口顺序失败", e)
            }
        }
    }

    /** P1-8：备份引导 / 回收站 / 草稿 / 短信四条提示。 */
    private fun refreshHomeTips(details: List<DetailEntity>) {
        val ctx = requireContext()
        val prefs = TransferPrefs.get(ctx)
        backupGuide = details.size >= 3 && !prefs.autoBackupLocal && !prefs.autoBackupWeb

        val requestedBook = bookId
        viewLifecycleOwner.lifecycleScope.launch {
            val db = AppDatabase.get(ctx)
            val recycle = try {
                db.detailDao().listByBook(requestedBook).count { it.isDelete }
            } catch (e: Exception) {
                0
            }
            ensureActive()
            if (requestedBook != bookId) return@launch
            recycleTip = if (recycle > 500) getString(R.string.setting_recycle_tip_msg) else null
            val draft = try {
                db.autoDao().unreadCount()
            } catch (e: Exception) {
                0
            }
            ensureActive()
            draftTip = if (draft > 0) ctx.getString(R.string.auto_draft_home_tip, draft) else null
            val sms = try {
                dev.shoreninth.rine.sms.SmsStore.unreadCount(ctx)
            } catch (e: Exception) {
                0
            }
            ensureActive()
            smsTip = if (sms > 0) ctx.getString(R.string.sms_home_tip, sms) else null
        }
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onShow() {
        if (::repository.isInitialized) reload()
    }

    override fun onResume() {
        super.onResume()
        if (!::repository.isInitialized) return
        val settings = Settings.get(requireContext())
        hideAmount = settings.hideAmount
        val bookChanged = settings.currentBookId != bookId
        if (bookChanged) {
            bookId = settings.currentBookId
            loadBookName()
        }
        if (bookChanged || initialLoadDone) reload()
        refreshQuickEntry()
        homeOrder = SettingOptions.parseHomeOrder(settings.homeOrder)
    }

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L

        /** 原版快捷入口推广遮罩的截止日期 2026-03-05。 */
        val TIP_CUTOFF: Long = java.util.GregorianCalendar(2026, Calendar.MARCH, 5).timeInMillis
    }
}
