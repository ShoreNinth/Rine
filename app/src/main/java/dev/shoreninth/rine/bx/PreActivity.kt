package dev.shoreninth.rine.bx

import android.os.Bundle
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
import dev.shoreninth.rine.data.entity.AppConfigEntity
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
import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.widget.BookSelectSheet
import kotlinx.coroutines.launch

/**
 * 应收应付（原版 com.cxincx.xxjz.detail.PreActivity + PreFragment 合并为单页）。
 *
 * - LedgerSegments 切「应收款 / 应付款」；带 BxRelinkParams（改记）时只显示源方向单列表
 * - 未结清（isPre=true）明细按月分组、可勾选；底部「全选 + 合计 + 笔数 + 收款/付款」→ [PreConfirmActivity]
 * - 菜单「添加」→ 主记账页预制模式；首次进入弹一次说明（pre_title / pre_income_tip），不可取消
 * - 点击标题旁的账本按钮切换账本（只切本页，不改全局当前账本）
 */
class PreActivity : LedgerPage() {

    private lateinit var repository: BxRepository

    private var bookId: Long = 0L

    /** 原版 BxParams：改记到应收/应付时仅显示来源明细对应方向的单列表。 */
    private var relink: BxRelinkParams? = null

    /** 当前筛选条件（原版 mFilterModel）。 */
    private var filter: DetailFilter? = null
    private var filterActive by mutableStateOf(false)

    // ---- UI state ----
    private var bookName by mutableStateOf("")
    private var tab by mutableStateOf(0) // 0=应收(收入) 1=应付(支出)
    private var loaded by mutableStateOf(false)
    private val rows = mutableStateListOf<PreRow>()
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
            if (relink == null) {
                // 原版 EXTRA_TAB：0=应付、1=应收
                tab = if (intent.getIntExtra(EXTRA_TAB, 1) == 0) 1 else 0
            }
            bookName = repository.bookName(bookId)
            reload()
            showFirstTipIfNeeded()
        }
    }

    override fun onResume() {
        super.onResume()
        if (loaded) reload()
    }

    private fun isSpeeding(): Boolean = tab == 1

    // ---------------- 数据 ----------------

    private fun reload() {
        lifecycleScope.launch {
            if (bookId <= 0L) bookId = repository.resolveBookId()
            bookName = repository.bookName(bookId)
            val raw = repository.preList(bookId, detailType())
            val list = filter?.filter(raw) ?: raw
            submit(repository.groupPre(list), repository.accountNames(), repository.subIcons())
        }
    }

    /** 当前 Tab 对应的明细类型（原版 detail/PreActivity.java:101-105）。 */
    private fun detailType(): Int {
        relink?.let {
            return if (it.detailType == DetailEntity.TYPE_SPEEDING) DetailEntity.TYPE_SPEEDING else DetailEntity.TYPE_INCOME
        }
        return if (tab == 0) DetailEntity.TYPE_INCOME else DetailEntity.TYPE_SPEEDING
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
                amounts[detail.id] = BxFormat.preRemain(detail)
            }
        }
        selectedIds.retainAll(validIds)
        if (expandedKeys.isEmpty() && groups.isNotEmpty()) expandedKeys.add(groups.first().key)
        expandedKeys.retainAll(groups.map { it.key }.toSet())
        rebuildRows()
        loaded = true
    }

    private fun rebuildRows() {
        rows.clear()
        groups.forEach { group ->
            rows.add(PreRow.Group(group))
            if (expandedKeys.contains(group.key)) {
                group.items.forEach { rows.add(PreRow.Item(it)) }
            }
        }
    }

    // ---------------- 勾选 ----------------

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
        val singleMode = relink != null
        Page(
            bookName.ifEmpty { getString(R.string.pre_title) },
            actions = {
                // 筛选（原版 menu/activity_menu_bx 的 action_filter）
                IconButton(onClick = {
                    val base = filter ?: DetailFilter()
                    filterLauncher.launch(
                        SearchFilterActivity.create(
                            this@PreActivity,
                            base.copy(bookIds = longArrayOf(bookId)),
                            SearchFilterActivity.FROM_PRE_INCOME,
                            3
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
                // 新增（预制模式）
                IconButton(onClick = {
                    if (detailType() == DetailEntity.TYPE_SPEEDING) {
                        DetailCreateActivity.startForPreSpeeding(this@PreActivity)
                    } else {
                        DetailCreateActivity.startForPreIncome(this@PreActivity, bookId)
                    }
                }) {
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
                if (groups.isNotEmpty()) WaitBottomBar()
            }
        ) {
            if (!singleMode) {
                item {
                    LedgerSegments(
                        tabs = listOf(getString(R.string.pre_income), getString(R.string.pre_speeding)),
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
            }
            if (rows.isEmpty()) {
                item {
                    Text(
                        getString(if (isSpeeding()) R.string.pre_speeding_empty else R.string.pre_income_empty),
                        Modifier.fillMaxWidth().padding(vertical = 64.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                itemsIndexed(rows) { index, row ->
                    when (row) {
                        is PreRow.Group -> GroupHeader(row.group)
                        is PreRow.Item -> DetailRow(
                            detail = row.detail,
                            config = rowConfig,
                            selectable = true,
                            checked = selectedIds.contains(row.detail.id),
                            cornerFirst = index == 0 || rows[index - 1] !is PreRow.Item,
                            cornerLast = index == rows.lastIndex || rows[index + 1] !is PreRow.Item,
                            onClick = {
                                // 原版 detail/c2.java:38-46 明细点击 → 主记账页编辑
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

    /** 底部栏：全选 + 合计/笔数 + 收款/付款（原版 pre_income_activity 的 layout_button）。 */
    @Composable
    private fun WaitBottomBar() {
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
                onClick = { openConfirm() },
                enabled = count > 0,
                modifier = Modifier.padding(start = 16.dp)
            ) {
                Text(getString(if (isSpeeding()) R.string.pre_speeding_confirm else R.string.pre_income_confirm))
            }
        }
    }

    /** 分组头：月份 + 合计 + 箭头 + 复选框（原版 detail_list_group_year_select）。 */
    @Composable
    private fun GroupHeader(group: BxGroup) {
        val colors = MaterialTheme.colorScheme
        val expanded = expandedKeys.contains(group.key)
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
            Checkbox(
                checked = groupState(group) == 1,
                onCheckedChange = { toggleGroup(group) },
                modifier = Modifier.size(36.dp)
            )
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

    private fun openConfirm() {
        val ids = selectedIds.toLongArray()
        if (ids.isEmpty()) return
        PreConfirmActivity.start(this, ids, isSpeeding(), relink)
    }

    /**
     * 长按明细：复用明细页的通用长按菜单（原版 detail/PreFragment.java:31-34）。
     * 批量进搜索页批量模式，条件锁本账本 + 应收应付 + 当前类型。
     */
    private fun showItemMenu(detail: DetailEntity) {
        DetailActions.show(
            this,
            detail,
            onBatch = {
                SearchActivity.startForBatch(
                    this,
                    DetailFilter(
                        preFlags = intArrayOf(PRE_FLAG_PRE),
                        bookIds = longArrayOf(bookId),
                        detailTypes = intArrayOf(detailType())
                    ),
                    detail.id
                )
            }
        ) { reload() }
    }

    /** 切换账本（原版 main/home/f.java:304-314：只切本页账本，不改全局当前账本）。 */
    private fun showBookPicker() {
        lifecycleScope.launch {
            val books = AppDatabase.get(this@PreActivity).accountBookDao().all()
            if (books.isEmpty()) return@launch
            BookSelectSheet.show(this@PreActivity, books, bookId) { book ->
                if (book == null) return@show
                bookId = book.id
                reload()
            }
        }
    }

    /** 首次进入弹一次说明（原版 entity/AppConfigEntity.java:14-16 布尔语义）。 */
    private suspend fun showFirstTipIfNeeded() {
        val dao = AppDatabase.get(this@PreActivity).appConfigDao()
        if (dao.get(KEY_PRE_TIP)?.toBoolean() == true) return
        showLedgerMessage(
            getText(R.string.pre_title), getText(R.string.pre_income_tip),
            getText(R.string.tip_confirm), cancelable = false
        )
        dao.put(AppConfigEntity(key = KEY_PRE_TIP, value = "true"))
    }

    /** 列表行：分组头 / 明细行。 */
    private sealed class PreRow {
        class Group(val group: BxGroup) : PreRow()
        class Item(val detail: DetailEntity) : PreRow()
    }

    companion object {
        const val EXTRA_TAB = "init"

        /** 原版 DetailFilterModel.f1773t = {2}：只看应收应付明细。 */
        private const val PRE_FLAG_PRE = 2
        private const val KEY_PRE_TIP = "show_pre_income_tip"

        /** 原版 PreActivity.start(context, tab)：tab=0 应付、1 应收。 */
        fun start(context: android.content.Context, tab: Int = 1) {
            val intent = android.content.Intent(context, PreActivity::class.java)
                .putExtra(EXTRA_TAB, tab)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        /**
         * 原版 detail/widget/q.java case 1/5：带 BxParams 启动 PreActivity。
         * 按源明细类型只显示应收（收入）或应付（支出）单列表，确认页预填源明细金额/账户/日期。
         */
        fun startRelink(context: android.content.Context, detail: DetailEntity, ownAmount: Double) {
            val params = BxRelinkParams.of(detail, ownAmount)
            val intent = android.content.Intent(context, PreActivity::class.java)
            BxRelinkParams.put(intent, params)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
