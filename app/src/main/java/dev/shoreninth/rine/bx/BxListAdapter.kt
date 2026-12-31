package dev.shoreninth.rine.bx

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListGroupYearBinding
import dev.shoreninth.rine.databinding.DetailListGroupYearSelectBinding
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.detail.DetailRowRenderer
import dev.shoreninth.rine.detail.styleDetailRow

/**
 * 报销 / 预收预支列表（对应原版 DetailSelectYearListAdapter / DetailYearListAdapter）。
 *
 * 结构：月份分组头（detail_list_group_year_select / detail_list_group_year）+ 明细行（detail_list_item，
 * 复用 [DetailRowRenderer]），分组头可展开 / 收起；可勾选模式下分组头与明细行都带复选框。
 *
 * 与使用方的约定：
 * - [amountOf] 决定合计口径（待报销用 bx 余额、已报销用金额-退款、预收预支用币种金额）；
 * - [flatten] 为 true 时不显示分组头（新建报销单的候选列表、报销详情页）；
 * - [clickSelects] 为 true 时点击整行就是勾选（新建报销单），否则点击整行走 [onItemClick]（查看 / 编辑）。
 */
class BxListAdapter(
    private val selectable: Boolean,
    private val flatten: Boolean = false,
    private val clickSelects: Boolean = false,
    private val amountOf: (DetailEntity) -> Double,
    private val onItemClick: (DetailEntity) -> Unit = {},
    private val onItemLongClick: (DetailEntity) -> Unit = {},
    private val onSelectionChanged: () -> Unit = {}
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val renderer = DetailRowRenderer(showDate = false)
    private val rows = mutableListOf<Row>()
    private val groups = mutableListOf<BxGroup>()
    private val expandedKeys = LinkedHashSet<String>()
    private val selectedIds = LinkedHashSet<Long>()
    private val amounts = HashMap<Long, Double>()

    /** 列表行：分组头 / 明细行。 */
    sealed class Row {
        class Group(val group: BxGroup) : Row()
        class Item(val detail: DetailEntity) : Row()
    }

    // ---------------- 数据 ----------------

    fun submit(newGroups: List<BxGroup>, accountNames: Map<Long, String>, subIcons: Map<Long, String?>) {
        renderer.accountNames = accountNames
        renderer.subCategoryIcons = subIcons
        groups.clear()
        groups.addAll(newGroups)

        val validIds = HashSet<Long>()
        amounts.clear()
        groups.forEach { group ->
            group.items.forEach { detail ->
                validIds.add(detail.id)
                amounts[detail.id] = amountOf(detail)
            }
        }
        selectedIds.retainAll(validIds)
        if (!flatten) {
            if (expandedKeys.isEmpty() && groups.isNotEmpty()) expandedKeys.add(groups.first().key)
            expandedKeys.retainAll(groups.map { it.key }.toSet())
        }
        rebuild()
        notifyDataSetChanged()
    }

    /** 取回当前数据（用于「全选」后统计）。 */
    fun currentGroups(): List<BxGroup> = groups

    fun isEmpty(): Boolean = groups.isEmpty()

    private fun rebuild() {
        rows.clear()
        groups.forEach { group ->
            if (!flatten) rows.add(Row.Group(group))
            if (flatten || expandedKeys.contains(group.key)) {
                group.items.forEach { rows.add(Row.Item(it)) }
            }
        }
    }

    // ---------------- 勾选 ----------------

    fun allItems(): List<DetailEntity> = groups.flatMap { it.items }

    fun selectedIds(): List<Long> = selectedIds.toList()

    fun selectedDetails(): List<DetailEntity> = allItems().filter { selectedIds.contains(it.id) }

    fun selectedTotal(): Double = selectedDetails().sumOf { amounts[it.id] ?: amountOf(it) }

    fun isAllSelected(): Boolean {
        val items = allItems()
        return items.isNotEmpty() && items.all { selectedIds.contains(it.id) }
    }

    fun setSelection(ids: Collection<Long>) {
        selectedIds.clear()
        selectedIds.addAll(ids)
        notifyDataSetChanged()
        onSelectionChanged()
    }

    fun selectAll() {
        selectedIds.clear()
        allItems().forEach { selectedIds.add(it.id) }
        notifyDataSetChanged()
        onSelectionChanged()
    }

    fun clearSelection() {
        selectedIds.clear()
        notifyDataSetChanged()
        onSelectionChanged()
    }

    fun toggle(detail: DetailEntity) {
        if (selectedIds.contains(detail.id)) selectedIds.remove(detail.id) else selectedIds.add(detail.id)
        notifyDataSetChanged()
        onSelectionChanged()
    }

    /** 分组勾选状态：0 全不选 / 1 全选 / 2 部分选中。 */
    fun groupState(group: BxGroup): Int {
        if (group.items.isEmpty()) return 0
        val count = group.items.count { selectedIds.contains(it.id) }
        return when (count) {
            0 -> 0
            group.items.size -> 1
            else -> 2
        }
    }

    fun toggleGroup(group: BxGroup) {
        if (groupState(group) == 1) {
            group.items.forEach { selectedIds.remove(it.id) }
        } else {
            group.items.forEach { selectedIds.add(it.id) }
        }
        notifyDataSetChanged()
        onSelectionChanged()
    }

    // ---------------- 适配器 ----------------

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Group -> if (selectable) TYPE_GROUP_SELECT else TYPE_GROUP
        is Row.Item -> TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_GROUP_SELECT -> GroupSelectHolder(
                DetailListGroupYearSelectBinding.inflate(inflater, parent, false)
            )
            TYPE_GROUP -> GroupHolder(
                DetailListGroupYearBinding.inflate(inflater, parent, false)
            )
            else -> ItemHolder(DetailListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Group -> {
                if (holder is GroupSelectHolder) bindGroupSelect(holder, row.group)
                if (holder is GroupHolder) bindGroup(holder, row.group)
            }
            is Row.Item -> {
                holder as ItemHolder
                styleDetailRow(holder.binding, position)
                bindItem(holder, row.detail)
            }
        }
    }

    private fun bindGroupSelect(holder: GroupSelectHolder, group: BxGroup) {
        val binding = holder.binding
        val context = binding.root.context
        val settings = Settings.get(context)
        binding.tvMonth.text = group.key
        binding.tvYear.visibility = View.GONE
        binding.tvMonthBalance.text = groupTotalText(group.total, settings.hideAmount)
        binding.imgArrow.setImageResource(
            if (expandedKeys.contains(group.key)) R.drawable.ic_group_arrow_bottom
            else R.drawable.ic_group_arrow_right
        )
        binding.ckb.isChecked = groupState(group) == 1
        binding.ckb.alpha = if (groupState(group) == 2) 0.6f else 1f
        binding.ckb.setOnClickListener { toggleGroup(group) }
        binding.root.setOnClickListener { toggleExpanded(group) }
    }

    private fun bindGroup(holder: GroupHolder, group: BxGroup) {
        val binding = holder.binding
        val context = binding.root.context
        val settings = Settings.get(context)
        binding.tvMonth.text = group.key
        binding.tvYear.visibility = View.GONE
        binding.tvMonthBalance.text = groupTotalText(group.total, settings.hideAmount)
        // 报销 / 预收预支列表不分收支，隐藏收入支出两行
        binding.layoutIncome.visibility = View.GONE
        binding.layoutSpeeding.visibility = View.GONE
        binding.tvBalanceTitle.visibility = View.GONE
        binding.imgArrow.setImageResource(
            if (expandedKeys.contains(group.key)) R.drawable.ic_group_arrow_bottom
            else R.drawable.ic_group_arrow_right
        )
        binding.root.setOnClickListener { toggleExpanded(group) }
    }

    private fun bindItem(holder: ItemHolder, detail: DetailEntity) {
        val binding = holder.binding
        renderer.bind(binding, detail, selectable, selectedIds.contains(detail.id))
        binding.root.setOnClickListener {
            if (selectable && clickSelects) toggle(detail) else onItemClick(detail)
        }
        if (selectable) {
            binding.ckb.setOnClickListener { toggle(detail) }
        }
        binding.root.setOnLongClickListener {
            onItemLongClick(detail)
            true
        }
    }

    private fun toggleExpanded(group: BxGroup) {
        if (!expandedKeys.remove(group.key)) expandedKeys.add(group.key)
        rebuild()
        notifyDataSetChanged()
    }

    private fun groupTotalText(value: Double, hide: Boolean): String =
        if (hide) HIDE_TEXT else BxFormat.groupTotalText(value)

    private class GroupSelectHolder(val binding: DetailListGroupYearSelectBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class GroupHolder(val binding: DetailListGroupYearBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class ItemHolder(val binding: DetailListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private companion object {
        const val TYPE_GROUP_SELECT = 0
        const val TYPE_GROUP = 1
        const val TYPE_ITEM = 2
        const val HIDE_TEXT = "****"
    }
}
