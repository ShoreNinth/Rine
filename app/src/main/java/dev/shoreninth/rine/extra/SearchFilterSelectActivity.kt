package dev.shoreninth.rine.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.SearchView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.MainSearchSelectActivityBinding
import kotlinx.coroutines.launch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import dev.shoreninth.rine.ui.LedgerHolder
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected

/**
 * 筛选条件选择（原版 detail/search/SearchFilterSelectActivity）。
 *
 * 分组与子项通过 LedgerHolder 渲染。
 *
 * 入参：维度 kind（[KIND_TYPE] 等）、已选 id、明细类型模式（0 全部 / 1 仅支出 / 2 仅收入 / 3 收支）。
 * 出参（RESULT_OK）：[RESULT_IDS]（LongArray，空数组表示「全部」）。
 *
 * 分组行按原版行为：默认收起，点标题展开/收起并同步整组勾选（o3.a.d = !d 且整组 f8229e 同步），
 * 点勾选框只切换整组选中、不动展开状态；搜索时自动摊开命中的分组与子项。
 */
class SearchFilterSelectActivity : XxActivity() {

    private lateinit var binding: MainSearchSelectActivityBinding
    private lateinit var adapter: SelectAdapter

    private var kind: Int = KIND_TYPE
    private var detailTypeMode: Int = 0
    private var bookId: Long = 0L
    private var allMode: Boolean = true

    private val selected = LinkedHashSet<Long>()
    private val rows = mutableListOf<SelectRow>()

    override fun getAppBarLiftTargetView(view: View?): View? = binding.rvList

    override fun initContentView() {
        binding = MainSearchSelectActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        kind = intent.getIntExtra(EXTRA_KIND, KIND_TYPE)
        detailTypeMode = intent.getIntExtra(EXTRA_MODE, 0)
        bookId = extraBookId(this)
        intent.getLongArrayExtra(EXTRA_SELECTED)?.let {
            selected.clear()
            selected.addAll(it.toList())
            allMode = it.isEmpty()
        }

        setActionBarTitle(getString(titleResOf(kind)))

        adapter = SelectAdapter(
            onAllClick = { clickAll() },
            onGroupRowClick = { row -> clickGroupRow(row) },
            onGroupCheckClick = { row -> clickGroup(row) },
            onItemClick = { id -> clickItem(id) }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        // 原版 o1.a.f(context, 2dp)：条目上下各留 2dp（统一补齐）
        binding.rvList.addItemDecoration(
            dev.shoreninth.rine.core.util.ListSpacing(dev.shoreninth.rine.core.util.UiUtils.dp(this, 2f))
        )
        binding.rvList.setHasFixedSize(true)
        binding.rvList.itemAnimator = null
        binding.rvList.adapter = adapter

        loadData()
    }

    // setSupportActionBar 之后再调 toolbar.inflateMenu 会被 ActionBar 覆盖（同 misc/DetailPhotoActivity 的坑），
    // 所以搜索菜单必须走 onCreateOptionsMenu。
    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.common_action_menu_search_view, menu)
        setupSearch(menu)
        return true
    }

    private fun setupSearch(menu: android.view.Menu) {
        val item = menu.findItem(R.id.action_search) ?: return
        val searchView = item.actionView as? SearchView ?: return
        searchView.queryHint = getString(R.string.action_search)
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false
            override fun onQueryTextChange(newText: String?): Boolean {
                adapter.filter(newText.orEmpty())
                return true
            }
        })
    }

    // ---------------- 选择逻辑 ----------------

    private fun clickAll() {
        allMode = true
        selected.clear()
        adapter.notifyDataSetChanged()
    }

    /** 点分组标题：展开/收起（原版 s.java 的 group.d = !group.d，同时整组同步选中）。 */
    private fun clickGroupRow(group: SelectRow.Group) {
        allMode = false
        group.expanded = !group.expanded
        // 原版：展开时整组按新的展开状态同步（收起=全选，展开=全不选），与点勾选框等价
        if (group.expanded) {
            group.ids.forEach { selected.remove(it) }
        } else {
            selected.addAll(group.ids)
        }
        // 展开/收起会改变可见行集合，必须走 rebuild() 而不是 notifyDataSetChanged()
        adapter.rebuild()
    }

    /** 点分组勾选框：只切换整组选中，不动展开状态。 */
    private fun clickGroup(group: SelectRow.Group) {
        allMode = false
        val allSelected = group.ids.isNotEmpty() && group.ids.all { selected.contains(it) }
        if (allSelected) {
            group.ids.forEach { selected.remove(it) }
        } else {
            selected.addAll(group.ids)
        }
        adapter.notifyDataSetChanged()
    }

    private fun clickItem(id: Long) {
        allMode = false
        if (!selected.remove(id)) selected.add(id)
        adapter.notifyDataSetChanged()
    }

    private fun submit() {
        val ids = if (allMode || selected.isEmpty()) longArrayOf() else selected.toLongArray()
        setResult(Activity.RESULT_OK, Intent().putExtra(RESULT_IDS, ids))
        finish()
    }

    // ---------------- 数据 ----------------

    private fun loadData() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@SearchFilterSelectActivity)
            rows.clear()
            rows.add(SelectRow.All)

            when (kind) {
                KIND_TYPE -> {
                    val allowed = allowedDetailTypes()
                    val categories = db.categoryDao().all().filter { it.detailType in allowed }
                    val subs = db.subCategoryDao().all()
                    categories.forEach { category ->
                        val children = subs.filter { it.categoryId == category.id }
                        if (children.isEmpty()) {
                            rows.add(SelectRow.Group(category.name, listOf(category.id)))
                        } else {
                            rows.add(
                                SelectRow.Group(category.name, children.map { it.id })
                            )
                            children.forEach { rows.add(SelectRow.Item(it.id, it.name)) }
                        }
                    }
                }
                KIND_ACCOUNT -> db.accountDao().all().forEach {
                    rows.add(SelectRow.Item(it.id, it.name))
                }
                KIND_TAG -> {
                    val groups = db.tagGroupDao().all()
                    val tags = db.tagDao().all()
                    val groupIds = groups.map { it.id }.toSet()
                    tags.filter { it.groupId !in groupIds }.forEach { rows.add(SelectRow.Item(it.id, it.name)) }
                    groups.forEach { group ->
                        val children = tags.filter { it.groupId == group.id }
                        if (children.isEmpty()) return@forEach
                        rows.add(SelectRow.Group(group.name, children.map { it.id }))
                        children.forEach { rows.add(SelectRow.Item(it.id, it.name)) }
                    }
                }
                KIND_SHOP -> {
                    val groups = db.shopGroupDao().all()
                    val shops = db.shopDao().all()
                    val groupIds = groups.map { it.id }.toSet()
                    shops.filter { it.groupId !in groupIds }.forEach { rows.add(SelectRow.Item(it.id, it.name)) }
                    groups.forEach { group ->
                        val children = shops.filter { it.groupId == group.id }
                        if (children.isEmpty()) return@forEach
                        rows.add(SelectRow.Group(group.name, children.map { it.id }))
                        children.forEach { rows.add(SelectRow.Item(it.id, it.name)) }
                    }
                }
                KIND_MEMBER -> db.memberDao().all().forEach {
                    rows.add(SelectRow.Item(it.id, it.name))
                }
                KIND_CURRENCY -> {
                    rows.add(SelectRow.Item(0L, BASE_CURRENCY_NAME))
                    db.currencyDao().all().forEach {
                        rows.add(SelectRow.Item(it.id.toLong(), it.name))
                    }
                }
                KIND_BOOK -> db.accountBookDao().all().forEach {
                    rows.add(SelectRow.Item(it.id, it.name))
                }
                KIND_FROM -> addFixedRows(FROM_VALUES, fromNames())
                KIND_BX -> addFixedRows(
                    intArrayOf(0, 1, 2),
                    arrayOf(
                        getString(R.string.bx_none),
                        getString(R.string.bx_wait),
                        getString(R.string.bx_finish)
                    )
                )
                KIND_BUDGET -> addFixedRows(
                    intArrayOf(1, 2),
                    arrayOf(
                        getString(R.string.budget_include_budget),
                        getString(R.string.budget_not_include)
                    )
                )
                KIND_PRE -> addFixedRows(
                    intArrayOf(1, 2),
                    arrayOf(PRE_NORMAL, getString(R.string.pre_title))
                )
                KIND_CHECK -> addFixedRows(
                    intArrayOf(1, 2),
                    arrayOf(
                        getString(R.string.account_reconciliation_checked),
                        getString(R.string.account_reconciliation_uncheck)
                    )
                )
            }
            adapter.submit(rows)
        }
    }

    private fun addFixedRows(values: IntArray, names: Array<String>) {
        values.forEachIndexed { index, value ->
            rows.add(SelectRow.Item(value.toLong(), names.getOrElse(index) { value.toString() }))
        }
    }

    private fun fromNames(): Array<String> = FROM_VALUES.map { value ->
        when (value) {
            DetailEntity.FROM_NORMAL -> getString(R.string.detail_filter_from_normal)
            DetailEntity.FROM_VOICE -> "语音记账"
            DetailEntity.FROM_AUTO -> "自动记账"
            DetailEntity.FROM_CYCLE -> "周期记账"
            DetailEntity.FROM_IMPORT -> "导入"
            DetailEntity.FROM_TEMPLATE -> "模板记账"
            DetailEntity.FROM_ACCOUNT_CHANGE -> getString(R.string.detail_filter_from_account_change)
            else -> "快捷记账"
        }
    }.toTypedArray()

    private fun allowedDetailTypes(): List<Int> = when (detailTypeMode) {
        1 -> listOf(0)
        2 -> listOf(1)
        3 -> listOf(0, 1)
        else -> listOf(0, 1, 2, 3)
    }

    private fun titleResOf(kind: Int): Int = when (kind) {
        KIND_TYPE -> R.string.detail_filter_type
        KIND_ACCOUNT -> R.string.detail_filter_account
        KIND_TAG -> R.string.detail_filter_tag
        KIND_MEMBER -> R.string.detail_filter_member
        KIND_SHOP -> R.string.detail_shop_title
        KIND_CURRENCY -> R.string.detail_filter_currency
        KIND_BOOK -> R.string.book
        KIND_FROM -> R.string.detail_filter_from
        KIND_BX -> R.string.detail_filter_bx
        KIND_BUDGET -> R.string.budget_label
        KIND_PRE -> R.string.pre_state
        else -> R.string.account_reconciliation_state
    }

    override fun onBackPressedCompat(): Boolean {
        submit()
        return true
    }

    // ---------------- 列表 ----------------

    private sealed class SelectRow {
        object All : SelectRow()

        /** 分组行：默认收起，点标题或勾选框切换展开并同步整组选中（原版 o3.a.d / f8227e）。 */
        class Group(val title: String, val ids: List<Long>) : SelectRow() {
            var expanded: Boolean = false
        }

        data class Item(val id: Long, val name: String) : SelectRow()
    }

    private inner class SelectAdapter(
        private val onAllClick: () -> Unit,
        private val onGroupRowClick: (SelectRow.Group) -> Unit,
        private val onGroupCheckClick: (SelectRow.Group) -> Unit,
        private val onItemClick: (Long) -> Unit
    ) : RecyclerView.Adapter<LedgerHolder>() {

        private val allRows = mutableListOf<SelectRow>()
        private val visible = mutableListOf<SelectRow>()

        fun submit(list: List<SelectRow>) {
            allRows.clear()
            allRows.addAll(list)
            // 走 rebuild()：分组默认收起，只显示标题行（原版 o3.a.d 默认 false）
            rebuild()
        }

        private var keyword: String = ""

        /** 关键字过滤（原版 SearchFilterSelectViewModel.search）；「全部」行始终保留。 */
        fun filter(query: String) {
            keyword = query
            rebuild()
        }

        /**
         * 按「是否展开」重建可见行：收起的分组只显示标题行，展开的才跟子项。
         * 有关键字时忽略展开状态，把命中的分组与子项都摊开（否则搜到的子项被收起的分组藏起来）。
         */
        fun rebuild() {
            visible.clear()
            val searching = keyword.isNotBlank()
            allRows.forEach { row ->
                when (row) {
                    is SelectRow.All -> visible.add(row)
                    is SelectRow.Group -> {
                        val groupHit = searching && row.title.contains(keyword, true)
                        if (!searching || groupHit) {
                            visible.add(row)
                        } else {
                            // 分组标题没命中，但可能有子项命中，标题照样要显示
                            visible.add(row)
                        }
                    }
                    is SelectRow.Item -> {
                        val parent = parentOf(row)
                        val shown = if (searching) {
                            row.name.contains(keyword, true) ||
                                (parent != null && parent.title.contains(keyword, true))
                        } else {
                            parent == null || parent.expanded
                        }
                        if (shown) visible.add(row)
                    }
                }
            }
            notifyDataSetChanged()
        }

        /** 子项所属分组（Item 只存 id，用 ids 反查；找不到返回 null 表示是顶层项）。 */
        private fun parentOf(item: SelectRow.Item): SelectRow.Group? {
            var result: SelectRow.Group? = null
            allRows.forEach { row ->
                if (row is SelectRow.Group && result == null && row.ids.contains(item.id) && row.expanded) {
                    result = row
                }
            }
            if (result != null) return result
            // 收起的分组也要认得出来（用于关键字过滤时判断归属）
            allRows.forEach { row ->
                if (row is SelectRow.Group && result == null && row.ids.contains(item.id)) result = row
            }
            return result
        }

        override fun getItemCount(): Int = visible.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = LedgerHolder(parent)

        override fun onBindViewHolder(holder: LedgerHolder, position: Int) {
            when (val row = visible[position]) {
                SelectRow.All -> {
                    val checked = allMode || selected.isEmpty()
                    holder.bind { FilterRow("全部", checked, onAllClick) }
                }
                is SelectRow.Group -> {
                    val checked = !allMode && row.ids.isNotEmpty() && row.ids.all { it in selected }
                    val open = row.expanded || keyword.isNotBlank()
                    holder.bind {
                        FilterRow(row.title, checked, { onGroupRowClick(row) }, open) { onGroupCheckClick(row) }
                    }
                }
                is SelectRow.Item -> {
                    val checked = allMode || row.id in selected
                    holder.bind { FilterRow(row.name, checked, { onItemClick(row.id) }) }
                }
            }
        }
    }

    @Composable
    private fun FilterRow(title: String, checked: Boolean, click: () -> Unit, expanded: Boolean? = null,
        toggle: (() -> Unit)? = null) {
        val colors = MaterialTheme.colorScheme
        val tint = if (checked) colors.primary else colors.onSurface
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (checked && expanded == null) colors.primary.copy(.08f) else colors.surfaceContainer)
            .clickable(onClick = click).padding(start = 16.dp, end = 4.dp).heightIn(min = 54.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (expanded != null) Icon(painterResource(if (expanded) R.drawable.ic_ui_down else R.drawable.ic_ui_arrow),
                if (expanded) "收起" else "展开", Modifier.size(17.dp), tint = colors.onSurfaceVariant)
            Text(title, Modifier.weight(1f), fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = tint, fontWeight = if (expanded == null) FontWeight.Normal else FontWeight.SemiBold)
            Box(Modifier.size(48.dp).semantics { this.selected = checked }.clickable(onClick = toggle ?: click),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(22.dp).background(if (checked) colors.primary else colors.onSurface.copy(.08f),
                    RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                    if (checked) Icon(painterResource(R.drawable.ic_ui_check), "已选中", Modifier.size(16.dp), tint = colors.onPrimary)
                }
            }
        }
    }

    companion object {
        const val KIND_TYPE = 0
        const val KIND_ACCOUNT = 1
        const val KIND_TAG = 2
        const val KIND_MEMBER = 3
        const val KIND_SHOP = 4
        const val KIND_CURRENCY = 5
        const val KIND_BOOK = 6
        const val KIND_FROM = 7
        const val KIND_BX = 8
        const val KIND_BUDGET = 9
        const val KIND_PRE = 10
        const val KIND_CHECK = 11

        private const val EXTRA_KIND = "init2"
        private const val EXTRA_SELECTED = "init"
        private const val EXTRA_MODE = "init4"

        /** 出参：选中的 id（空数组表示全部）。 */
        const val RESULT_IDS = "result"

        private val FROM_VALUES = intArrayOf(
            DetailEntity.FROM_NORMAL,
            DetailEntity.FROM_VOICE,
            DetailEntity.FROM_AUTO,
            DetailEntity.FROM_CYCLE,
            DetailEntity.FROM_IMPORT,
            DetailEntity.FROM_TEMPLATE,
            DetailEntity.FROM_ACCOUNT_CHANGE,
            DetailEntity.FROM_SCHEME
        )

        private const val PRE_NORMAL = "正常（非应收应付）"
        private const val BASE_CURRENCY_NAME = "人民币"

        fun create(
            context: Context,
            kind: Int,
            selectedIds: LongArray? = null,
            detailTypeMode: Int = 0
        ): Intent = Intent(context, SearchFilterSelectActivity::class.java)
            .putExtra(EXTRA_KIND, kind)
            .putExtra(EXTRA_SELECTED, selectedIds)
            .putExtra(EXTRA_MODE, detailTypeMode)

        @Suppress("DEPRECATION")
        fun startForResult(
            activity: Activity,
            kind: Int,
            selectedIds: LongArray?,
            detailTypeMode: Int,
            requestCode: Int
        ) {
            activity.startActivityForResult(
                create(activity, kind, selectedIds, detailTypeMode),
                requestCode
            )
        }

        fun start(context: Context, kind: Int, selectedIds: LongArray? = null, detailTypeMode: Int = 0) {
            val intent = create(context, kind, selectedIds, detailTypeMode)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
