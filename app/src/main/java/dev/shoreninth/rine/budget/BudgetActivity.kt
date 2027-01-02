package dev.shoreninth.rine.budget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.extra.HelpActivity
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerGroup
import dev.shoreninth.rine.ui.LedgerSegments
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * 预算首页（原版 main/budget/BudgetActivity，AndroidManifest label=budget_label_home「预算与目标」）。
 *
 * 迁移说明：原 ViewPager + 3 个 [BudgetFragment] 改为单页 Compose——顶部 LedgerSegments
 * 切换 支出预算 / 收入目标 / 结余目标（detailType 0/1/2），列表行直接复用
 * [BudgetCard] / [LedgerGroup] / [LedgerSegments]（与原 Adapter 渲染一致）；
 * 长按预算卡片同组内拖动排序（原版 ItemTouchHelper）。
 *
 * 菜单 activity_menu_budget：info → 帮助页 common/14.html；「隐藏项」→ 同页 showHide=true
 * （隐藏项模式下不显示菜单、标题为 budget_show_hide、隐藏新建入口）。
 * Tab 索引持久化键 budget_tab_index（原版 BudgetViewModel.KEY_TAB）。
 */
class BudgetActivity : LedgerPage() {

    private var showHide: Boolean = false
    private var requestTab: Int = TAB_NONE

    private var tab by mutableIntStateOf(0)
    /** 上次 Tab 恢复完成前不写回，避免初始化时覆盖已保存值。 */
    private var tabRestored: Boolean = false
    private var dateType by mutableIntStateOf(BudgetRepository.DATE_TYPE_ALL)
    private val groups = mutableStateListOf<BudgetGroup>()
    /** expanded / 拖拽等组内可变状态变化后递增，驱动行列表重组。 */
    private var tick by mutableIntStateOf(0)
    private var year: Int = 0
    private var month: Int = 0
    private var bookId: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHide = intent.getBooleanExtra(EXTRA_SHOW_HIDE, false)
        requestTab = intent.getIntExtra(EXTRA_TAB, TAB_NONE)
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR)
        month = now.get(Calendar.MONTH)
        bookId = Settings.get(this).currentBookId
        lifecycleScope.launch {
            if (requestTab >= 0) {
                tab = requestTab
                tabRestored = true
            } else {
                val value = try {
                    AppDatabase.get(applicationContext).appConfigDao().get(KEY_TAB)
                } catch (e: Exception) {
                    null
                }
                tab = value?.toIntOrNull()?.coerceIn(0, 2) ?: 0
                tabRestored = true
            }
            reload()
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { reload() }
    }

    /** 数据重新加载（切 Tab / 切周期过滤 / 从编辑页返回）。 */
    private suspend fun reload() {
        val settings = Settings.get(this)
        bookId = settings.currentBookId
        val loaded = BudgetRepository.get(this).loadGroups(
            bookId = bookId,
            detailType = tab,
            dateType = dateType,
            year = year,
            month = month,
            monthStartDay = settings.monthStartDay,
            weekStartDay = settings.weekStartDay,
            showHideOnly = showHide
        )
        groups.clear()
        groups.addAll(loaded)
        tick++
    }

    private fun onDateTypeChanged(value: Int) {
        dateType = value
        lifecycleScope.launch { reload() }
    }

    /** 当前 Tab 对应的 detailType（0 支出 / 1 收入 / 2 结余）。 */
    private fun currentDetailType(): Int = tab.coerceIn(0, 2)

    private fun selectTab(position: Int) {
        tab = position.coerceIn(0, 2)
        dateType = BudgetRepository.DATE_TYPE_ALL
        lifecycleScope.launch { reload() }
        if (tabRestored) saveTabIndex(tab)
    }

    /** Tab 索引持久化（原版 budget_tab_index）。 */
    private fun saveTabIndex(position: Int) {
        lifecycleScope.launch {
            try {
                AppDatabase.get(applicationContext).appConfigDao()
                    .put(AppConfigEntity(key = KEY_TAB, value = position.toString()))
            } catch (e: Exception) {
                // 配置写入失败不影响主流程
            }
        }
    }

    @Composable
    override fun Content() {
        val settings = Settings.get(this)
        val title = stringResource(if (showHide) R.string.budget_show_hide else R.string.budget_label_home)
        // 读取 tick：组内 expanded / 拖拽排序变化后重建行
        @Suppress("UNUSED_VARIABLE") val t = tick
        val rows = buildRows(settings)
        val density = LocalDensity.current
        // 预算卡高度不固定，按典型卡高估算步长（卡约 150dp + 间距 2dp）
        val stepPx = with(density) { 152.dp.toPx() }
        var draggingId by remember { mutableLongStateOf(0L) }
        var draggingGroupIndex by remember { mutableIntStateOf(-1) }
        var dragOffset by remember { mutableFloatStateOf(0f) }

        Page(title = title, actions = {
            if (!showHide) {
                // 原版 FAB 新建预算 → 顶栏加号（MD3 风格替代）
                IconButton(onClick = { BudgetEditActivity.startCreate(this@BudgetActivity, currentDetailType()) }) {
                    Icon(
                        painterResource(R.drawable.ic_ui_add), "创建预算项目",
                        Modifier.padding(1.dp), tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = {
                    // 原版 BudgetActivity：action_info → 帮助页 common/14.html
                    HelpActivity.start(this@BudgetActivity, "file:///android_asset/support/common/14.html")
                }) {
                    Icon(painterResource(R.drawable.ic_action_info), null, Modifier.padding(1.dp),
                        tint = MaterialTheme.colorScheme.onSurface)
                }
                // 原版 action_show_hidden
                IconButton(onClick = { start(this@BudgetActivity, 0, true) }) {
                    Icon(painterResource(R.drawable.ic_ui_eye), "隐藏项", Modifier.padding(1.dp),
                        tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }) {
            item {
                LedgerSegments(
                    listOf(
                        stringResource(R.string.budget_speeding),
                        stringResource(R.string.budget_income),
                        stringResource(R.string.budget_balance)
                    ),
                    tab,
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    onSelect = ::selectTab
                )
            }
            if (groups.isEmpty()) {
                item {
                    androidx.compose.material3.Text(
                        stringResource(R.string.budget_empty),
                        Modifier.fillMaxWidth().padding(vertical = 64.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                rows.forEach { row ->
                    item(key = row.key) {
                        when (row) {
                            is BudgetRow.Toggle -> PeriodToggle(row.dateType)
                            is BudgetRow.GroupRow -> GroupLine(row.group)
                            is BudgetRow.ItemRow -> BudgetItemLine(
                                row = row,
                                dragging = row.item.id == draggingId,
                                dragOffset = if (row.item.id == draggingId) dragOffset else 0f,
                                onDragStart = {
                                    val gIdx = groups.indexOfFirst { g -> g.items.any { it.id == row.item.id } }
                                    if (gIdx >= 0) {
                                        draggingId = row.item.id
                                        draggingGroupIndex = gIdx
                                        dragOffset = 0f
                                    }
                                },
                                onDragDelta = { deltaY ->
                                    if (draggingId != row.item.id) return@BudgetItemLine
                                    val items = groups.getOrNull(draggingGroupIndex)?.items ?: return@BudgetItemLine
                                    val from = items.indexOfFirst { it.id == draggingId }
                                    if (from < 0) return@BudgetItemLine
                                    dragOffset += deltaY
                                    val shift = (dragOffset / stepPx).roundToInt()
                                    if (shift != 0) {
                                        val target = (from + shift).coerceIn(0, items.size - 1)
                                        if (target != from) {
                                            val sourceItem = items[from]
                                            val destItem = items[target]
                                            val order = sourceItem.order
                                            sourceItem.order = destItem.order
                                            destItem.order = order
                                            items.add(target, items.removeAt(from))
                                            dragOffset -= (target - from) * stepPx
                                            tick++
                                        }
                                    }
                                },
                                onDragEnd = { commit ->
                                    val gIdx = draggingGroupIndex
                                    draggingId = 0L
                                    draggingGroupIndex = -1
                                    dragOffset = 0f
                                    if (commit && gIdx >= 0) persistGroupOrder(gIdx)
                                },
                                onClick = {
                                    // 原版点预算条目进「预算详情」；编辑走详情页里的「编辑」按钮
                                    dev.shoreninth.rine.extra.BudgetDetailActivity.startForBudget(
                                        this@BudgetActivity, row.item.id
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    /** 周期过滤行（原版 budget_fragment_header，无总预算卡）。 */
    @Composable
    private fun PeriodToggle(dateType: Int) {
        val labels = if (tab == 0) listOf("全部", "月预算", "年预算", "周预算", "自定义")
        else listOf("全部", "月目标", "年目标", "周目标", "自定义")
        LedgerSegments(labels, periods.indexOf(dateType).coerceAtLeast(0),
            Modifier.fillMaxWidth().padding(top = 8.dp)) {
            if (periods[it] != dateType) onDateTypeChanged(periods[it])
        }
    }

    /** 分组标题行。 */
    @Composable
    private fun GroupLine(group: BudgetGroup) {
        LedgerGroup(group.title, group.items.size, group.expanded) {
            group.expanded = !group.expanded
            tick++
        }
    }

    /** 预算项行：长按同组内拖动排序（原版 ItemTouchHelper + main/budget/j.java）。 */
    @Composable
    private fun BudgetItemLine(
        row: BudgetRow.ItemRow,
        dragging: Boolean,
        dragOffset: Float,
        onDragStart: () -> Unit,
        onDragDelta: (Float) -> Unit,
        onDragEnd: (commit: Boolean) -> Unit,
        onClick: () -> Unit
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { translationY = dragOffset }
                .pointerInput(row.item.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { onDragStart() },
                        onDrag = { change, drag ->
                            change.consume()
                            onDragDelta(drag.y)
                        },
                        onDragEnd = { onDragEnd(true) },
                        onDragCancel = { onDragEnd(false) }
                    )
                }
        ) {
            BudgetCard(row.item, row.summary, onClick = onClick)
        }
    }

    /** 行列表：周期过滤 + 分组 + 展开的预算项（与原 Adapter submit 逻辑一致）。 */
    private fun buildRows(settings: Settings): List<BudgetRow> {
        val rows = mutableListOf<BudgetRow>()
        rows.add(BudgetRow.Toggle(dateType))
        groups.forEachIndexed { groupIndex, group ->
            rows.add(BudgetRow.GroupRow(group))
            if (group.expanded) {
                group.items.forEachIndexed { itemIndex, item ->
                    rows.add(
                        BudgetRow.ItemRow(
                            groupIndex = groupIndex,
                            itemIndex = itemIndex,
                            item = item,
                            summary = BudgetCalc.summaryWith(
                                item = item,
                                used = item.speeding,
                                year = year,
                                month = month,
                                monthStartDay = settings.monthStartDay,
                                weekStartDay = settings.weekStartDay
                            )
                        )
                    )
                }
            }
        }
        return rows
    }

    /** 拖动结束：把该分组的新顺序写回数据库（原版 onStateChanged IDLE 分支）。 */
    private fun persistGroupOrder(groupIndex: Int) {
        val items = groups.getOrNull(groupIndex)?.items ?: return
        if (items.isEmpty()) return
        lifecycleScope.launch {
            BudgetRepository.get(this@BudgetActivity).saveOrder(items)
            reload()
        }
    }

    /** 预算列表的一行（周期过滤 / 分组标题 / 预算项）。 */
    private sealed class BudgetRow {
        abstract val key: String

        data class Toggle(val dateType: Int) : BudgetRow() {
            override val key: String = "toggle"
        }

        data class GroupRow(val group: BudgetGroup) : BudgetRow() {
            override val key: String = "group:" + group.title
        }

        data class ItemRow(
            val groupIndex: Int,
            val itemIndex: Int,
            val item: BudgetItemEntity,
            val summary: BudgetItemSummary
        ) : BudgetRow() {
            override val key: String = "item:" + item.id
        }
    }

    companion object {
        private val periods = listOf(BudgetRepository.DATE_TYPE_ALL, BudgetItemEntity.TYPE_MONTH,
            BudgetItemEntity.TYPE_YEAR, BudgetItemEntity.TYPE_WEEK, BudgetRepository.DATE_TYPE_CUSTOM)

        private const val EXTRA_TAB = "init"
        private const val EXTRA_SHOW_HIDE = "init2"
        private const val TAB_NONE = -1
        private const val KEY_TAB = "budget_tab_index"

        /** 打开预算页（tab: 0 支出预算 / 1 收入目标 / 2 结余目标；-1 表示沿用上次的 Tab）。 */
        fun start(context: Context) {
            start(context, TAB_NONE, false)
        }

        fun start(context: Context, tab: Int, showHide: Boolean) {
            val intent = Intent(context, BudgetActivity::class.java)
            intent.putExtra(EXTRA_TAB, tab)
            intent.putExtra(EXTRA_SHOW_HIDE, showHide)
            context.startActivity(intent)
        }
    }
}
