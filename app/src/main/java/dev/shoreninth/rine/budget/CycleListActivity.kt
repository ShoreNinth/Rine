package dev.shoreninth.rine.budget

import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.confirmWithOption
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.LedgerSegments
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.ui.showLedgerActions
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.budget.cycle.CycleExecutor
import dev.shoreninth.rine.budget.cycle.CycleSchedule
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.CycleActivityBinding
import dev.shoreninth.rine.detail.DetailListActivity
import dev.shoreninth.rine.detail.extra.FamilyCardActivity
import dev.shoreninth.rine.detail.extra.InstallmentCreateActivity
import dev.shoreninth.rine.detail.extra.InstallmentDetailActivity
import dev.shoreninth.rine.widget.BookSelectSheet
import kotlinx.coroutines.launch

/**
 * 周期记账列表（原版 setting/cycle/CycleActivity，Manifest label=cycle_title「周期记账」）。
 *
 * 布局：res/layout/cycle_activity.xml（AppBar + 全部/周期/分期 切换 + 列表 + FAB）。
 * 任务按「进行中 / 已结束」两组展示；行内可暂停/启动，长按可提前执行 / 编辑 / 删除。
 */
class CycleListActivity : BaseActivity() {

    private lateinit var binding: CycleActivityBinding
    private lateinit var adapter: CycleListAdapter

    private var bookId: Long = 0L
    /** 类型过滤：-1 全部 / 0 普通周期 / 1 分期（含消费分期与账单分期）。 */
    private var filterType: Int = FILTER_ALL
    private var groupExpanded: MutableMap<String, Boolean> = mutableMapOf()
    /** 搜索关键字。 */
    private var keyword: String = ""
    /** 排序模式（原版 CycleViewModel.mSortMode）：长按菜单「排序」进入，返回键退出。 */
    private var sortMode: Boolean = false
    private lateinit var touchHelper: ItemTouchHelper
    /** 正在拖动的分组 key */
    private var draggingGroup: String? = null
    /** 账户详情「分期管理」入口传入的账户 id（原版 CycleViewModel.mAccountId）；>0 即账户模式。 */
    private var accountId: Long = 0L

    override fun initContentView() {
        binding = CycleActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        accountId = intent.getLongExtra(EXTRA_ACCOUNT_ID, 0L)
        val accountMode = accountId > 0L
        setupToolbar(binding.toolbar)
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarMargin(
            binding.fab, resources.getDimensionPixelSize(R.dimen.fab_margin)
        )
        setActionBarTitle(getString(if (accountMode) R.string.cycle_add_installment_manage else R.string.cycle_title))
        bookId = Settings.get(this).currentBookId
        if (accountMode) {
            // 原版 CycleActivity.initView：账户模式改空态文案并隐藏「全部/周期/分期」切换
            binding.emptyView.setText(R.string.cycle_empty_installment)
            binding.toggle.visibility = View.GONE
        }

        adapter = CycleListAdapter(object : CycleListAdapter.Callbacks {
            override fun onGroupClick(row: CycleRow.GroupRow) {
                groupExpanded[row.title] = !row.expanded
                rebuildRows()
            }

            override fun onItemClick(row: CycleRow.ItemRow) {
                openItem(row.cycle)
            }

            override fun onItemLongClick(row: CycleRow.ItemRow) {
                showItemMenu(row.cycle)
            }

            override fun onPauseClick(row: CycleRow.ItemRow) {
                togglePause(row.cycle)
            }

            override fun onDragStart(holder: RecyclerView.ViewHolder) {
                if (sortMode) touchHelper.startDrag(holder)
            }
        })

        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        (binding.rvList.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        binding.rvList.setHasFixedSize(true)
        binding.rvList.setEmptyView(binding.emptyView)
        binding.rvList.adapter = adapter
        attachDragSort()

        if (!accountMode) {
            val selected = androidx.compose.runtime.mutableIntStateOf(0)
            val filters = listOf(FILTER_ALL, FILTER_CYCLE, FILTER_INSTALLMENT)
            val labels = listOf(R.string.budget_type_all, R.string.cycle_normal, R.string.cycle_installment).map { getString(it) }
            binding.toggle.ledgerContent {
                LedgerSegments(labels, selected.intValue, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    selected.intValue = it
                    filterType = filters[it]
                    reload()
                }
            }
        }

        binding.fab.setOnClickListener { showCreateMenu() }
        reload()
    }

    override fun onResume() {
        super.onResume()
        if (::adapter.isInitialized) reload()
    }

    override fun onBackPressedCompat(): Boolean {
        // 原版：排序模式下按返回键先退出排序
        if (sortMode) {
            exitSortMode()
            return true
        }
        return super.onBackPressedCompat()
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

            val running = mutableListOf<CycleRow.ItemRow>()
            val finished = mutableListOf<CycleRow.ItemRow>()
            filtered.forEach { cycle ->
                val template = CycleDetailModel.from(cycle.data)
                val row = CycleRow.ItemRow(
                    cycle = cycle,
                    template = template,
                    itemTypeName = subNames[template?.itemTypeId] ?: "",
                    accountName = accountNames[template?.accountId] ?: accountNames[cycle.accountId] ?: ""
                )
                if (CycleSchedule.isFinished(cycle)) finished.add(row) else running.add(row)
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
            val runningFiltered = running.filter { matches(it) }
            val finishedFiltered = finished.filter { matches(it) }
            currentRows = runningFiltered to finishedFiltered
            rebuildRows()
        }
    }

    /** 原版 utils/b.java:34 `b.a(double)`：两位小数纯文本，供搜索匹配金额。 */
    private fun plainAmount(value: Double): String =
        java.math.BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()

    private var currentRows: Pair<List<CycleRow.ItemRow>, List<CycleRow.ItemRow>> =
        emptyList<CycleRow.ItemRow>() to emptyList()

    private fun rebuildRows() {
        val (running, finished) = currentRows
        val rows = mutableListOf<CycleRow>()
        // 原版 CycleViewModel.java:104-105：两组恒显示；「进行中」默认展开、「已结束」默认折叠
        addGroup(rows, "进行中", running, RUNNING_TITLE, defaultExpanded = true)
        addGroup(rows, "已结束", finished, FINISHED_TITLE, defaultExpanded = false)

        val empty = running.isEmpty() && finished.isEmpty()
        binding.emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        binding.rvList.visibility = if (empty) View.GONE else View.VISIBLE
        adapter.submit(rows)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.activity_menu_cycle, menu)
        val searchView = menu.findItem(R.id.action_search)?.actionView
            as? androidx.appcompat.widget.SearchView
        searchView?.setOnQueryTextListener(object : androidx.appcompat.widget.SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false

            override fun onQueryTextChange(newText: String?): Boolean {
                keyword = newText.orEmpty()
                reload()
                return true
            }
        })
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        if (item.itemId == R.id.action_book) {
            showBookPicker()
            return true
        }
        return super.onOptionsItemSelected(item)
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
    private fun addGroup(
        rows: MutableList<CycleRow>,
        title: String,
        items: List<CycleRow.ItemRow>,
        key: String,
        defaultExpanded: Boolean
    ) {
        // 原版两组恒显示（即使为空），首次进入时按 defaultExpanded 决定展开态
        val expanded = groupExpanded[key] ?: defaultExpanded
        rows.add(CycleRow.GroupRow(title = title, count = items.size, expanded = expanded))
        if (expanded) rows.addAll(items.map { it.copy(groupKey = key) })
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
        adapter.setSortMode(true)
    }

    private fun exitSortMode() {
        sortMode = false
        adapter.setSortMode(false)
    }

    /**
     * 长按排序把手拖动（原版 setting/cycle/j.java + g/h.java）：
     * 仅同组内互换，松手后按新顺序落库。
     */
    private fun attachDragSort() {
        val callback = object : ItemTouchHelper.Callback() {

            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int {
                if (!sortMode) return 0
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return 0
                return if (adapter.rowAt(position) is CycleRow.ItemRow) {
                    makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)
                } else {
                    0
                }
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false
                draggingGroup = adapter.moveItem(from, to) ?: return false
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = false

            override fun isItemViewSwipeEnabled(): Boolean = false

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_IDLE) {
                    val group = draggingGroup
                    draggingGroup = null
                    if (group != null) persistGroupOrder(group)
                }
            }
        }
        touchHelper = ItemTouchHelper(callback)
        touchHelper.attachToRecyclerView(binding.rvList)
    }

    /** 拖动结束：把分组内的新顺序写回数据库（原版 setting/cycle/h.java）。 */
    private fun persistGroupOrder(groupKey: String) {
        val items = adapter.itemsOfGroup(groupKey)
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

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val FILTER_ALL = -1
        private const val FILTER_CYCLE = 0
        private const val FILTER_INSTALLMENT = 1

        private const val RUNNING_TITLE = "running"
        private const val FINISHED_TITLE = "finished"

        private const val ACTION_PRE_EXECUTE = 0
        private const val ACTION_EDIT = 1
        private const val ACTION_DELETE = 2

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
