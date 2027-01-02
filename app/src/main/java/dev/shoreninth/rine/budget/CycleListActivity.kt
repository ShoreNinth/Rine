package dev.shoreninth.rine.budget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlin.math.abs
import kotlin.math.roundToInt
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.budget.cycle.CycleExecutor
import dev.shoreninth.rine.budget.cycle.CycleSchedule
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailListActivity
import dev.shoreninth.rine.detail.extra.FamilyCardActivity
import dev.shoreninth.rine.detail.extra.InstallmentCreateActivity
import dev.shoreninth.rine.detail.extra.InstallmentDetailActivity
import dev.shoreninth.rine.detail.extra.InstallmentPlanner
import dev.shoreninth.rine.detail.extra.InstallmentCustomCodec
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.LedgerGroup
import dev.shoreninth.rine.ui.LedgerSegments
import dev.shoreninth.rine.ui.confirmWithOption
import dev.shoreninth.rine.ui.showLedgerActions
import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.widget.BookSelectSheet
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

/** 周期记账列表的一行（自原版 CycleListAdapter.kt 迁入）。 */
sealed class CycleRow {
    data class GroupRow(val title: String, val count: Int, val expanded: Boolean) : CycleRow()
    data class ItemRow(
        val cycle: CycleEntity,
        val template: CycleDetailModel?,
        val itemTypeName: String,
        val accountName: String,
        /** 所属分组 key（拖动排序只允许同组内互换） */
        val groupKey: String = ""
    ) : CycleRow()
}

/**
 * 周期记账列表（原版 setting/cycle/CycleActivity，Manifest label=cycle_title「周期记账」）。
 *
 * 任务按「进行中 / 已结束」两组展示；行内可暂停/启动，长按可提前执行 / 编辑 / 删除；
 * 长按菜单「排序」进入排序模式，按住行内遮罩拖动可组内换序，返回键退出排序。
 */
class CycleListActivity : LedgerPage() {

    private var bookId: Long = 0L
    /** 类型过滤：-1 全部 / 0 普通周期 / 1 分期（含消费分期与账单分期）。 */
    private var filterType: Int = FILTER_ALL
    private val groupExpanded = mutableStateMapOf<String, Boolean>()
    /** 搜索关键字。 */
    private var keyword by mutableStateOf("")
    private var searchOpen by mutableStateOf(false)
    /** 排序模式（原版 CycleViewModel.mSortMode）：长按菜单「排序」进入，返回键退出。 */
    private var sortMode by mutableStateOf(false)
    /** 账户详情「分期管理」入口传入的账户 id（原版 CycleViewModel.mAccountId）；>0 即账户模式。 */
    private var accountId: Long = 0L

    private val running = mutableStateListOf<CycleRow.ItemRow>()
    private val finished = mutableStateListOf<CycleRow.ItemRow>()
    private val rows = mutableStateListOf<CycleRow>()

    /** 正在拖动的行 key（拖动把手遮罩；state 以驱动遮罩高亮重组） */
    private var draggingKey by mutableStateOf<String?>(null)
    private var draggingGroup: String? = null
    private var dragOffset by mutableFloatStateOf(0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L)
        bookId = Settings.get(this).currentBookId
        super.onCreate(savedInstanceState)
        // 排序模式下按返回键先退出排序（原版 onBackPressedCompat）
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (sortMode) exitSortMode() else finish()
            }
        })
        reload()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    @Composable
    override fun Content() {
        Page(
            title = getString(if (accountId > 0L) R.string.cycle_add_installment_manage else R.string.cycle_title),
            actions = {
                // 原版 activity_menu_cycle：搜索 + 选择账本
                androidx.compose.material3.IconButton(onClick = { searchOpen = !searchOpen }) {
                    Icon(painterResource(R.drawable.ic_ui_search), contentDescription = getString(R.string.action_search))
                }
                androidx.compose.material3.IconButton(onClick = { showBookPicker() }) {
                    Icon(painterResource(R.drawable.ic_action_book), contentDescription = getString(R.string.book_title))
                }
            }
        ) {
            if (accountId <= 0L) {
                // 原版 toggle：全部 / 周期 / 分期；账户模式隐藏
                item {
                    val labels = listOf(R.string.budget_type_all, R.string.cycle_normal, R.string.cycle_installment)
                        .map { getString(it) }
                    val selected = when (filterType) {
                        FILTER_CYCLE -> 1
                        FILTER_INSTALLMENT -> 2
                        else -> 0
                    }
                    LedgerSegments(labels, selected, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        filterType = when (it) {
                            1 -> FILTER_CYCLE
                            2 -> FILTER_INSTALLMENT
                            else -> FILTER_ALL
                        }
                        reload()
                    }
                }
            }
            if (searchOpen) {
                item {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it; reload() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                        placeholder = { Text(getString(R.string.action_search), fontSize = 14.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp)
                    )
                }
            }
            if (rows.isEmpty()) {
                item {
                    // 原版 EmptyView：账户模式改 cycle_empty_installment
                    Text(
                        getString(if (accountId > 0L) R.string.cycle_empty_installment else R.string.cycle_empty),
                        Modifier.fillMaxWidth().padding(vertical = 64.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                itemsIndexed(rows, key = { _, row -> rowKey(row) }) { _, row ->
                    when (row) {
                        is CycleRow.GroupRow -> LedgerGroup(row.title, row.count, row.expanded) {
                            groupExpanded[row.title] = !row.expanded
                            rebuildRows()
                        }
                        is CycleRow.ItemRow -> CycleItem(row)
                    }
                }
            }
        }
    }

    private fun rowKey(row: CycleRow): String = when (row) {
        is CycleRow.GroupRow -> row.title
        is CycleRow.ItemRow -> "item-" + row.cycle.id
    }

    @Composable
    private fun CycleItem(row: CycleRow.ItemRow) {
        val colors = MaterialTheme.colorScheme
        val cycle = row.cycle
        val template = row.template
        val settings = Settings.get(this)
        val installment = CycleSchedule.isInstallment(cycle)
        val finishedRow = CycleSchedule.isFinished(cycle)

        val statusColor = when {
            cycle.error -> colors.error
            !finishedRow && !cycle.isPause -> colors.primary
            else -> colors.onSurfaceVariant
        }
        val dragging = draggingKey == rowKey(row)
        val stepPx = with(LocalDensity.current) { 120.dp.toPx() }

        Box(
            Modifier
                .padding(horizontal = 12.dp)
                .padding(bottom = 4.dp)
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
        ) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(Modifier.combinedClickable(
                    onClick = { openItem(cycle) },
                    onLongClick = { if (!sortMode) showItemMenu(cycle) }
                )) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
                    ) {
                        Icon(
                            painterResource(CategoryIcon.ofSubItem(row.itemTypeName)),
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = colors.primary
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (row.itemTypeName.isNotEmpty()) row.itemTypeName
                                    else getString(R.string.cycle_add_cycle),
                                    Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold
                                )
                                // 运行中显示状态小图标（原版 img_state）
                                if (!cycle.error && !finishedRow) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        painterResource(if (cycle.isPause) R.drawable.ic_cycle_play else R.drawable.ic_cycle_pause),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = statusColor
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                val amount = template?.let { if (it.currencyAmount != 0.0) it.currencyAmount else it.amount } ?: 0.0
                                val detailType = template?.detailType ?: 0
                                Text(
                                    DetailFormat.amount(amount, detailType, settings.amountCompact, settings.hideAmount),
                                    color = Color(
                                        DetailFormat.amountColor(this@CycleListActivity, detailType, template?.bx ?: 0, template?.isNotInclude ?: false)
                                    ),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                Text(
                                    getString(if (installment) R.string.cycle_installment else R.string.cycle_normal),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                                if (template?.bx == 1) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        getString(R.string.bx_wait),
                                        color = Color(ContextCompat.getColor(this@CycleListActivity, R.color.bx_wait)),
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Text(
                                    row.accountName,
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 24.dp, end = 16.dp, bottom = 16.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            InfoLine(statusText(cycle, template, installment), statusColor)
                            InfoLine(infoText(cycle), statusColor)
                        }
                        // 运行中显示暂停/启动按钮（原版 tv_play）
                        if (!cycle.error && !finishedRow) {
                            Button(
                                onClick = { togglePause(cycle) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = statusColor),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(
                                    getString(if (cycle.isPause) R.string.cycle_pause else R.string.cycle_play),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
            // 原版 img_sort：排序模式下整卡半透明遮罩，按住拖动换序
            if (sortMode) {
                Surface(
                    Modifier.matchParentSize()
                        .pointerInput(rowKey(row)) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingKey = rowKey(row)
                                    draggingGroup = row.groupKey
                                    dragOffset = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    if (draggingKey != rowKey(row)) return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    dragOffset += dragAmount.y
                                    val shift = (dragOffset / stepPx).roundToInt()
                                    if (shift != 0) {
                                        val delta = moveDraggedBy(shift)
                                        if (delta != 0) dragOffset -= delta * stepPx
                                    }
                                },
                                onDragEnd = {
                                    val group = draggingGroup
                                    draggingKey = null
                                    draggingGroup = null
                                    dragOffset = 0f
                                    if (group != null) persistGroupOrder(group)
                                },
                                onDragCancel = {
                                    draggingKey = null
                                    draggingGroup = null
                                    dragOffset = 0f
                                }
                            )
                        },
                    shape = MaterialTheme.shapes.medium,
                    color = Color(0x80000000)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            getString(R.string.home_order_setting_tip),
                            color = Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier.graphicsLayer {
                                alpha = if (dragging) 0.9f else 1f
                            }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun InfoLine(text: String, color: Color) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_circle_small),
                contentDescription = null,
                modifier = Modifier.size(10.dp),
                tint = color
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                Modifier.weight(1f),
                color = color,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    // ---------------- 数据 ----------------

    private fun reload() {
        lifecycleScope.launch {
            bookId = Settings.get(this@CycleListActivity).currentBookId
            val db = AppDatabase.get(applicationContext)
            val all = db.cycleDao().list(bookId)
            // 原版 chart/g.java:97-162 case25：账户模式下只取
            // cycleType ∈ {消费分期, 账单分期} 且 accountId 命中该账户的周期
            val accountFiltered = if (accountId > 0L) {
                all.filter { cycle ->
                    CycleSchedule.isInstallment(cycle) &&
                        (CycleDetailModel.from(cycle.data)?.accountId ?: cycle.accountId) == accountId
                }
            } else {
                all
            }
            val filtered = accountFiltered.filter {
                when (filterType) {
                    FILTER_CYCLE -> !CycleSchedule.isInstallment(it)
                    FILTER_INSTALLMENT -> CycleSchedule.isInstallment(it)
                    else -> true
                }
            }
            val subNames = db.subCategoryDao().all().associate { it.id to it.name }
            val accountNames = db.accountDao().all().associate { it.id to it.name }
            val categoryNames = db.categoryDao().all().associate { it.id to it.name }
            val tagNames = db.tagDao().all().associate { it.id to it.name }
            val shopNames = db.shopDao().all().associate { it.id to it.name }

            val runningList = mutableListOf<CycleRow.ItemRow>()
            val finishedList = mutableListOf<CycleRow.ItemRow>()
            filtered.forEach { cycle ->
                val template = CycleDetailModel.from(cycle.data)
                val row = CycleRow.ItemRow(
                    cycle = cycle,
                    template = template,
                    itemTypeName = subNames[template?.itemTypeId] ?: "",
                    accountName = accountNames[template?.accountId] ?: accountNames[cycle.accountId] ?: ""
                )
                if (CycleSchedule.isFinished(cycle)) finishedList.add(row) else runningList.add(row)
            }
            // 原版 setting/cycle/vm/CycleViewModel.java:34-73：备注、金额（含退款与本金）、
            // 收支类型名、大类/小类名、标签名、店铺名都可搜索
            val kw = keyword.trim()
            fun matches(row: CycleRow.ItemRow): Boolean {
                if (kw.isEmpty()) return true
                val template = row.template ?: return row.itemTypeName.contains(kw, ignoreCase = true) ||
                    row.accountName.contains(kw, ignoreCase = true)
                val typeName = categoryNames[template.typeId] ?: ""
                val typeLabel = when (template.detailType) {
                    DetailEntity.TYPE_INCOME -> "收入"
                    DetailEntity.TYPE_SPEEDING -> "支出"
                    else -> ""
                }
                val tagText = (template.tagIds ?: emptyList()).mapNotNull { tagNames[it] }.joinToString(",")
                val shopName = shopNames[template.shopId] ?: ""
                return row.itemTypeName.contains(kw, ignoreCase = true) ||
                    row.accountName.contains(kw, ignoreCase = true) ||
                    typeName.contains(kw, ignoreCase = true) ||
                    typeLabel.contains(kw) ||
                    (template.remark?.contains(kw, ignoreCase = true) ?: false) ||
                    plainAmount(template.amount).contains(kw) ||
                    plainAmount(template.currencyAmount).contains(kw) ||
                    plainAmount(template.accountAmount).contains(kw) ||
                    tagText.contains(kw, ignoreCase = true) ||
                    shopName.contains(kw, ignoreCase = true)
            }
            running.clear(); running.addAll(runningList.filter { matches(it) })
            finished.clear(); finished.addAll(finishedList.filter { matches(it) })
            rebuildRows()
        }
    }

    /** 原版 utils/b.java:34 `b.a(double)`：两位小数纯文本，供搜索匹配金额。 */
    private fun plainAmount(value: Double): String =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString()

    /** 原版 CycleViewModel.java:104-105：两组恒显示；「进行中」默认展开、「已结束」默认折叠。 */
    private fun rebuildRows() {
        rows.clear()
        addGroup(rows, "进行中", running, defaultExpanded = true)
        addGroup(rows, "已结束", finished, defaultExpanded = false)
    }

    private fun addGroup(
        rows: MutableList<CycleRow>,
        title: String,
        items: List<CycleRow.ItemRow>,
        defaultExpanded: Boolean
    ) {
        // 以标题为展开 key（原版读写 key 不一致导致展开态不生效，此处修正）
        val expanded = groupExpanded[title] ?: defaultExpanded
        rows.add(CycleRow.GroupRow(title = title, count = items.size, expanded = expanded))
        if (expanded) rows.addAll(items.map { it.copy(groupKey = title) })
    }

    // ---------------- 操作 ----------------

    private fun togglePause(cycle: CycleEntity) {
        lifecycleScope.launch {
            AppDatabase.get(applicationContext).cycleDao().setPause(cycle.id, !cycle.isPause)
            reload()
        }
    }

    /**
     * 新建入口（原版 CycleActivity 的 FAB → c4/a case 13）：
     * 弹「周期任务 / 信用卡消费分期 / 信用卡账单分期 / 亲情卡余额重置」选择框。
     */
    private fun showCreateMenu() {
        val accountMode = accountId > 0L
        val items = resources.getStringArray(if (accountMode) R.array.cycle_create2 else R.array.cycle_create)
        val icons = if (accountMode) listOf(R.drawable.ic_ui_card, R.drawable.ic_ui_receipt)
            else listOf(R.drawable.ic_ui_cycle, R.drawable.ic_ui_card, R.drawable.ic_ui_receipt, R.drawable.ic_ui_heart)
        showLedgerActions(getString(R.string.action_create), items.mapIndexed { index, name ->
            LedgerAction(name, icons.getOrElse(index) { R.drawable.ic_ui_add }) {
                when {
                    accountMode -> InstallmentCreateActivity.startForAccount(this, accountId, index == 1)
                    index == 0 -> CycleEditActivity.startCreate(this)
                    index == 1 || index == 2 -> InstallmentCreateActivity.startForAccount(this, 0L, index == 2)
                    else -> FamilyCardActivity.startCreate(this, 0L)
                }
            }
        })
    }

    /** 条目点击分流（原版 CycleActivity.startListActivityOrEditActivity）。 */
    private fun openItem(cycle: CycleEntity) {
        when {
            CycleSchedule.isInstallment(cycle) -> InstallmentDetailActivity.start(this, cycle.id)
            cycle.addCount > 0 -> DetailListActivity.startForCycle(this, cycle.id)
            cycle.cycleType == CycleEntity.KIND_FAMILY -> FamilyCardActivity.start(this, cycle.id)
            else -> CycleEditActivity.start(this, cycle.id)
        }
    }

    /**
     * 长按菜单（原版 setting/cycle/f.java）：无标题；
     * 普通任务 cycle_op（提前执行 / 编辑 / 排序 / 删除），亲情卡 cycle_op2（编辑 / 排序 / 删除）。
     */
    private fun showItemMenu(cycle: CycleEntity) {
        if (sortMode) return
        val family = cycle.cycleType == CycleEntity.KIND_FAMILY
        val actions = buildList {
            if (!family) add(LedgerAction("提前执行", R.drawable.ic_ui_play) { preExecute(cycle) })
            add(LedgerAction("编辑", R.drawable.ic_ui_edit) {
                when {
                    family -> FamilyCardActivity.start(this@CycleListActivity, cycle.id)
                    CycleSchedule.isInstallment(cycle) -> InstallmentCreateActivity.startEdit(this@CycleListActivity, cycle.id)
                    else -> CycleEditActivity.start(this@CycleListActivity, cycle.id)
                }
            })
            add(LedgerAction("排序", R.drawable.ic_ui_tune, run = ::enterSortMode))
            add(LedgerAction("删除", R.drawable.ic_ui_trash, destructive = true) { confirmDelete(cycle) })
        }
        showLedgerActions("任务操作", actions)
    }

    private fun enterSortMode() {
        sortMode = true
        // 原版进入排序模式时展开两组便于拖动
        groupExpanded["进行中"] = true
        groupExpanded["已结束"] = true
        rebuildRows()
    }

    private fun exitSortMode() {
        sortMode = false
        draggingKey = null
        draggingGroup = null
        dragOffset = 0f
        rebuildRows()
    }

    /**
     * 拖动换序（原版 setting/cycle/g.java）：只允许同一分组内互换。
     * 按步数逐格移动，遇组标题或跨组立即停止，返回实际移动的带符号格数。
     */
    private fun moveDraggedBy(shift: Int): Int {
        val key = draggingKey ?: return 0
        val step = if (shift > 0) 1 else -1
        var moved = 0
        repeat(abs(shift)) {
            val from = rows.indexOfFirst { rowKey(it) == key }
            if (from < 0) return moved
            val to = from + step
            val source = rows.getOrNull(from) as? CycleRow.ItemRow ?: return moved
            val target = rows.getOrNull(to) as? CycleRow.ItemRow ?: return moved
            if (source.groupKey != target.groupKey) return moved
            // 原版 setting/cycle/g.java：交换两项 order，松手后整组落库
            val order = source.cycle.order
            source.cycle.order = target.cycle.order
            target.cycle.order = order
            rows.add(to, rows.removeAt(from))
            moved += step
        }
        return moved
    }

    /** 拖动结束：把分组内的新顺序写回数据库（原版 setting/cycle/h.java）。 */
    private fun persistGroupOrder(groupKey: String) {
        val items = rows.filterIsInstance<CycleRow.ItemRow>()
            .filter { it.groupKey == groupKey }
            .map { it.cycle }
        if (items.isEmpty()) return
        lifecycleScope.launch {
            val dao = AppDatabase.get(applicationContext).cycleDao()
            items.forEach { dao.update(it) }
            reload()
        }
    }

    private fun preExecute(cycle: CycleEntity) {
        if (cycle.isPause) {
            toast(getString(R.string.cycle_pre_execute_tip))
            return
        }
        showLedgerMessage(getText(R.string.cycle_pre_execute_title), getText(R.string.cycle_pre_execute)) {
            lifecycleScope.launch {
                val ok = CycleExecutor(AppDatabase.get(applicationContext)).executeOnce(cycle.id)
                if (!ok) toast(getString(R.string.cycle_error))
                reload()
            }
        }
    }

    private fun confirmDelete(cycle: CycleEntity) {
        confirmWithOption(getString(R.string.cycle_delete_normal), getString(R.string.cycle_delete_bill2),
            positive = "删除") { deleteDetails ->
            lifecycleScope.launch {
                val db = AppDatabase.get(applicationContext)
                if (deleteDetails) {
                    val now = System.currentTimeMillis()
                    db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE)
                        .filter { it.cycleId == cycle.id && !it.isDelete }
                        .forEach { db.detailDao().softDelete(it.id, now) }
                }
                db.cycleDao().delete(cycle.id)
                reload()
            }
        }
    }

    /** 原版「选择账本」：切换当前账本并重载周期列表（BookSelectDialog 底部弹窗）。 */
    private fun showBookPicker() {
        lifecycleScope.launch {
            val books = AppDatabase.get(applicationContext).accountBookDao().all()
            if (books.isEmpty()) return@launch
            val current = Settings.get(this@CycleListActivity).currentBookId
            BookSelectSheet.show(this@CycleListActivity, books, current) { book ->
                if (book == null) return@show
                Settings.get(this@CycleListActivity).currentBookId = book.id
                bookId = book.id
                reload()
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    // ---------------- 行内文案（自原版 CycleListAdapter.ItemHolder 提取为顶层逻辑） ----------------

    /** 下次生成时间文案（原版 CycleActivity.bindChildHolder 的 tvDate 分支）。 */
    private fun statusText(cycle: CycleEntity, template: CycleDetailModel?, installment: Boolean): String {
        val now = System.currentTimeMillis()
        if (cycle.error) {
            return if (cycle.errorMsg.isNullOrEmpty()) getString(R.string.cycle_error) else cycle.errorMsg!!
        }
        if (CycleSchedule.isFinished(cycle)) {
            return getString(if (installment) R.string.cycle_stop_installment else R.string.cycle_stop)
        }
        if (cycle.nextCreateTime < now) {
            return getString(R.string.cycle_info3)
        }
        val days = CycleSchedule.dayDiff(now, cycle.nextCreateTime)
        if (installment) {
            if (cycle.isPause) return getString(R.string.cycle_installment_date_info_pause)
            val plan = InstallmentPlanner.generate(cycle, template, InstallmentCustomCodec.fromJson(cycle.customList))
            val next = plan.getOrNull(cycle.addCount) ?: return getString(R.string.cycle_stop_installment)
            val amount = if (Settings.get(this).hideAmount) DetailFormat.HIDE_TEXT else AmountUtils.grouped(next.total)
            val res = if (cycle.cycleType == CycleEntity.KIND_BILL_INSTALLMENT) {
                R.string.cycle_installment_date_info2
            } else {
                R.string.cycle_installment_date_info
            }
            return getString(res, days, amount)
        }
        val frequency = if (cycle.type == CycleEntity.CUSTOM) {
            getString(R.string.cycle_end_custom, cycle.num)
        } else {
            val array = resources.getStringArray(R.array.cycle_type)
            val index = CycleSchedule.frequencyIndex(cycle).coerceIn(0, array.size - 1)
            array[index]
        }
        if (cycle.isPause) {
            return getString(R.string.cycle_info2_pause, frequency)
        }
        return getString(R.string.cycle_info2, frequency, days, actionText(cycle, template))
    }

    private fun actionText(cycle: CycleEntity, template: CycleDetailModel?): String {
        if (cycle.cycleType == CycleEntity.KIND_FAMILY) return "重置余额"
        val amount = template?.let { if (it.currencyAmount != 0.0) it.currencyAmount else it.amount } ?: 0.0
        val detailType = template?.detailType ?: 0
        val text = AmountUtils.grouped(amount)
        return when (detailType) {
            0 -> "支出" + text
            1 -> "收入" + text
            else -> ""
        }
    }

    /** 已执行次数 + 结束条件（原版 CycleEntity.b(context) + endText）。 */
    private fun infoText(cycle: CycleEntity): String {
        val installment = CycleSchedule.isInstallment(cycle)
        val base = if (installment) {
            getString(R.string.cycle_installment_info, cycle.addCount)
        } else {
            getString(R.string.cycle_info, cycle.addCount)
        }
        val end = when (cycle.endMode) {
            CycleEntity.END_COUNT -> {
                val remain = (cycle.executeCount - cycle.addCount).coerceAtLeast(0)
                if (installment) {
                    getString(R.string.cycle_end_count_last_installment, remain)
                } else {
                    getString(R.string.cycle_end_count_last, remain)
                }
            }
            CycleEntity.END_DATE -> getString(
                R.string.cycle_end_date,
                DetailFormat.dayText(cycle.endTime, false)
            )
            else -> null
        }
        return if (end == null) base else base + "，" + end
    }

    companion object {
        private const val FILTER_ALL = -1
        private const val FILTER_CYCLE = 0
        private const val FILTER_INSTALLMENT = 1

        const val EXTRA_ACCOUNT_ID = "init"

        /** 原版 CycleActivity.start(context, accountId)；accountId>0 为账户详情的「分期管理」模式。 */
        fun start(context: Context, accountId: Long = 0L) {
            context.startActivity(
                Intent(context, CycleListActivity::class.java)
                    .putExtra(EXTRA_ACCOUNT_ID, accountId)
            )
        }
    }
}
