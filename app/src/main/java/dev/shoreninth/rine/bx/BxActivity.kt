package dev.shoreninth.rine.bx

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.DetailRow
import dev.shoreninth.rine.detail.DetailRowConfig
import dev.shoreninth.rine.detail.search.SearchActivity
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.SearchFilterActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerSegments
import dev.shoreninth.rine.widget.BookSelectSheet
import kotlinx.coroutines.launch

/**
 * 报销管理（原版 com.cxincx.xxjz.setting.bx.BxActivity）。
 *
 * 原 ViewPager + BxWaitFragment/BxFinishFragment 结构合并为单页：
 * - LedgerSegments 切「待报销 / 已报销」，列表按月分组、分组头可展开收起
 * - 待报销页可勾选，底部「全选 + 合计 + 笔数 + 报销」→ [BxConfirmActivity]
 * - 筛选条件由本页持有（原版 BxFragment 从 Activity 的 mFilterModel 取值）
 * - 点击标题旁的账本按钮切换账本（只切本页，不改全局当前账本）
 */
class BxActivity : LedgerPage() {

    private lateinit var repository: BxRepository

    private var bookId: Long = 0L

    /** 原版 BxParams：改记到报销时携带（账本/金额/账户/日期）。 */
    private var relink: BxRelinkParams? = null

    /** 当前筛选条件（原版 mFilterModel）。 */
    private var filter: DetailFilter? = null
    private var filterActive by mutableStateOf(false)

    // ---- UI state ----
    private var bookName by mutableStateOf("")
    private var tab by mutableStateOf(0)
    private var loaded by mutableStateOf(false)
    private val rows = mutableStateListOf<BxRow>()
    private val selectedIds = mutableStateListOf<Long>()

    // 非 state 数据（变化后经 rebuildRows 刷新）
    private var groups: List<BxGroup> = emptyList()
    private val expandedKeys = LinkedHashSet<String>()
    private val amounts = HashMap<Long, Double>()
    private var rowConfig = DetailRowConfig()

    private val hideBookBar by lazy { Settings.get(this).hideBookBar }

    /** 筛选页返回（原版 startActivityForResult + REQUEST_FILTER）。 */
    private val filterLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val value = DetailFilter.fromJson(
                result.data?.getStringExtra(SearchFilterActivity.RESULT_FILTER)
            )
            filter = value
            filterActive = value != null && !value.isEmpty
            reload()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        repository = BxRepository(this)
        relink = BxRelinkParams.from(intent)
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            bookId = relink?.bookId?.takeIf { it > 0L } ?: repository.resolveBookId()
            bookName = repository.bookName(bookId)
            reload()
        }
    }

    override fun onResume() {
        super.onResume()
        if (loaded) reload()
    }

    // ---------------- 数据 ----------------

    private fun reload() {
        lifecycleScope.launch {
            if (bookId <= 0L) bookId = repository.resolveBookId()
            bookName = repository.bookName(bookId)
            val status = if (tab == 0) DetailEntity.BX_WAIT else DetailEntity.BX_FINISH
            val raw = repository.bxList(bookId, status)
            val list = filter?.filter(raw) ?: raw
            submit(repository.groupBx(list, status), repository.accountNames(), repository.subIcons())
        }
    }

    /** 对齐原 BxListAdapter.submit：重建金额表、维护勾选与展开态。 */
    private fun submit(newGroups: List<BxGroup>, accountNames: Map<Long, String>, subIcons: Map<Long, String?>) {
        groups = newGroups
        rowConfig = DetailRowConfig(accountNames = accountNames, subCategoryIcons = subIcons)
        amounts.clear()
        val validIds = HashSet<Long>()
        groups.forEach { group ->
            group.items.forEach { detail ->
                validIds.add(detail.id)
                amounts[detail.id] = amountOf(detail)
            }
        }
        selectedIds.retainAll(validIds)
        if (expandedKeys.isEmpty() && groups.isNotEmpty()) expandedKeys.add(groups.first().key)
        expandedKeys.retainAll(groups.map { it.key }.toSet())
        rebuildRows()
        loaded = true
    }

    private fun amountOf(detail: DetailEntity): Double =
        if (tab == 0) BxFormat.bxRemain(detail) else BxFormat.bxFinished(detail)

    private fun rebuildRows() {
        rows.clear()
        groups.forEach { group ->
            rows.add(BxRow.Group(group))
            if (expandedKeys.contains(group.key)) {
                group.items.forEach { rows.add(BxRow.Item(it)) }
            }
        }
    }

    // ---------------- 勾选（仅待报销页） ----------------

    private fun allItems(): List<DetailEntity> = groups.flatMap { it.items }

    private fun toggle(detail: DetailEntity) {
        if (selectedIds.contains(detail.id)) selectedIds.remove(detail.id) else selectedIds.add(detail.id)
    }

    /** 分组勾选状态：0 全不选 / 1 全选 / 2 部分选中。 */
    private fun groupState(group: BxGroup): Int {
        if (group.items.isEmpty()) return 0
        val count = group.items.count { selectedIds.contains(it.id) }
        return when {
            count == 0 -> 0
            count == group.items.size -> 1
            else -> 2
        }
    }

    private fun toggleGroup(group: BxGroup) {
        if (groupState(group) == 1) {
            group.items.forEach { selectedIds.remove(it.id) }
        } else {
            group.items.forEach { if (!selectedIds.contains(it.id)) selectedIds.add(it.id) }
        }
    }

    // ---------------- UI ----------------

    @Composable
    override fun Content() {
        val context = LocalContext.current
        Page(
            bookName.ifEmpty { getString(R.string.bx) },
            actions = {
                // 筛选（原版 menu/activity_menu_bx 的 action_filter，图标随筛选态切换）
                IconButton(onClick = {
                    val base = filter ?: DetailFilter()
                    filterLauncher.launch(
                        SearchFilterActivity.create(
                            this@BxActivity,
                            base.copy(bookIds = longArrayOf(bookId)),
                            SearchFilterActivity.FROM_BX,
                            1
                        )
                    )
                }) {
                    Icon(
                        painterResource(
                            if (filterActive) R.drawable.ic_action_filter_check else R.drawable.ic_action_filter
                        ),
                        getString(R.string.action_filter),
                        Modifier.size(22.dp)
                    )
                }
                // 新增报销明细（原版 action_add 在两个 Tab 都显示）
                IconButton(onClick = { DetailCreateActivity.startForBx(this@BxActivity, bookId) }) {
                    Icon(
                        painterResource(R.drawable.ic_ui_add),
                        getString(R.string.action_create),
                        Modifier.size(22.dp)
                    )
                }
                // 切换账本（原版点击标题，hideBookBar 时隐藏标题栏）
                if (!hideBookBar) {
                    IconButton(onClick = { showBookPicker() }) {
                        Icon(
                            painterResource(R.drawable.ic_ui_book),
                            getString(R.string.book_title),
                            Modifier.size(22.dp)
                        )
                    }
                }
            },
            bottomBar = {
                if (tab == 0 && groups.isNotEmpty()) WaitBottomBar()
            }
        ) {
            item {
                LedgerSegments(
                    tabs = listOf(getString(R.string.bx_wait), getString(R.string.bx_finish)),
                    selectedMode = tab,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                ) { which ->
                    if (which != tab) {
                        tab = which
                        selectedIds.clear()
                        reload()
                    }
                }
            }
            if (rows.isEmpty()) {
                item {
                    Text(
                        getString(if (tab == 0) R.string.bx_wait_empty else R.string.bx_finish_empty),
                        Modifier.fillMaxWidth().padding(vertical = 64.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                itemsIndexed(rows) { index, row ->
                    when (row) {
                        is BxRow.Group -> GroupHeader(row.group)
                        is BxRow.Item -> DetailRow(
                            detail = row.detail,
                            config = rowConfig,
                            selectable = tab == 0,
                            checked = selectedIds.contains(row.detail.id),
                            cornerFirst = index == 0 || rows[index - 1] !is BxRow.Item,
                            cornerLast = index == rows.lastIndex || rows[index + 1] !is BxRow.Item,
                            onClick = {
                                // 原版两页都是整行点击 = 进「记一笔」编辑（setting/bx/g.java:38-47 / f.java:39-59）
                                DetailCreateActivity.startEdit(context, row.detail.id)
                            },
                            onLongClick = { showItemMenu(row.detail) },
                            onCheckedChange = { toggle(row.detail) }
                        )
                    }
                }
            }
        }
    }

    /** 底部栏：全选 + 合计/笔数 + 报销（原版 bx_wait_fragment 的 layout_button）。 */
    @Composable
    private fun WaitBottomBar() {
        val context = LocalContext.current
        val count = selectedIds.size
        val total = selectedIds.sumOf { amounts[it] ?: 0.0 }
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
                .navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = count > 0 && allItems().all { selectedIds.contains(it.id) },
                onCheckedChange = { checked ->
                    if (checked) {
                        selectedIds.clear()
                        allItems().forEach { selectedIds.add(it.id) }
                    } else {
                        selectedIds.clear()
                    }
                }
            )
            Text(getString(R.string.action_select_all), fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                // 原版待报销/预收预付底栏合计不套用 hideAmount 遮罩，始终显示数值
                Text(BxFormat.plain(total), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                if (count > 0) {
                    Text(
                        getString(R.string.account_bx, count),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
            Button(
                onClick = { openCreate() },
                enabled = count > 0,
                modifier = Modifier.padding(start = 16.dp)
            ) {
                Text(getString(R.string.bx))
            }
        }
    }

    /** 分组头：月份 + 合计 + 箭头；可勾选模式带复选框（原版 detail_list_group_year[_select]）。 */
    @Composable
    private fun GroupHeader(group: BxGroup) {
        val colors = MaterialTheme.colorScheme
        val expanded = expandedKeys.contains(group.key)
        val selectable = tab == 0
        val state = if (selectable) groupState(group) else 0
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    if (!expandedKeys.remove(group.key)) expandedKeys.add(group.key)
                    rebuildRows()
                }
                .height(46.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (selectable) {
                Checkbox(
                    checked = state == 1,
                    onCheckedChange = { toggleGroup(group) },
                    modifier = Modifier.size(36.dp)
                )
            }
            Text(
                group.key,
                Modifier.widthIn(max = 140.dp),
                color = colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            Text(
                groupTotalText(group.total),
                color = colors.onSurfaceVariant,
                fontSize = 15.sp
            )
            Icon(
                painterResource(if (expanded) R.drawable.ic_ui_down else R.drawable.ic_ui_arrow),
                if (expanded) "收起" else "展开",
                Modifier.size(16.dp),
                tint = colors.onSurfaceVariant
            )
        }
    }

    private fun groupTotalText(value: Double): String =
        if (Settings.get(this).hideAmount) "****" else BxFormat.groupTotalText(value)

    // ---------------- 操作 ----------------

    /** 勾选后点「报销」直接进金额确认页（原版 c4/a.java:249-256 → BxConfirmActivity.start）。 */
    private fun openCreate() {
        val ids = selectedIds.toLongArray()
        if (ids.isEmpty()) return
        BxConfirmActivity.start(
            this,
            ids,
            relink?.amount ?: selectedIds.sumOf { amounts[it] ?: 0.0 },
            relink?.accountId?.takeIf { it > 0L } ?: 0L,
            relink?.time?.takeIf { it > 0L } ?: System.currentTimeMillis(),
            relink = relink
        )
    }

    /**
     * 长按明细：复用明细页的通用长按菜单（原版两 Fragment 调 account/vm/b.java:532-568 u(..., z4=true)）。
     * 批量进搜索页批量模式，条件锁本账本 + 当前状态。
     */
    private fun showItemMenu(detail: DetailEntity) {
        val status = if (tab == 0) DetailEntity.BX_WAIT else DetailEntity.BX_FINISH
        DetailActions.show(
            this,
            detail,
            onBatch = {
                SearchActivity.startForBatch(
                    this,
                    DetailFilter(
                        bx = intArrayOf(status),
                        bookIds = longArrayOf(bookId),
                        detailTypes = intArrayOf(DetailEntity.TYPE_SPEEDING)
                    ),
                    detail.id
                )
            }
        ) { reload() }
    }

    /** 切换账本（原版 main/home/f.java:304-314：只切本页账本，不改全局当前账本）。 */
    private fun showBookPicker() {
        lifecycleScope.launch {
            val books = AppDatabase.get(this@BxActivity).accountBookDao().all()
            if (books.isEmpty()) return@launch
            BookSelectSheet.show(this@BxActivity, books, bookId) { book ->
                if (book == null) return@show
                bookId = book.id
                reload()
            }
        }
    }

    /** 列表行：分组头 / 明细行。 */
    private sealed class BxRow {
        class Group(val group: BxGroup) : BxRow()
        class Item(val detail: DetailEntity) : BxRow()
    }

    companion object {
        /** 原版 detail/widget/q.java case 0：带 BxParams 启动报销页（账本取源明细账本）。 */
        fun startRelink(context: android.content.Context, detail: DetailEntity, ownAmount: Double) {
            val params = BxRelinkParams.of(detail, ownAmount).copy(detailType = DetailEntity.TYPE_SPEEDING)
            val intent = android.content.Intent(context, BxActivity::class.java)
            BxRelinkParams.put(intent, params)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
