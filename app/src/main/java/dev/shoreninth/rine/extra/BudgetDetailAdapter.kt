package dev.shoreninth.rine.extra

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.budget.BudgetSummary
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.BudgetDetailHeaderBinding
import dev.shoreninth.rine.databinding.DetailListGroupBinding
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.detail.BatchSelectAdapter
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailGroup
import dev.shoreninth.rine.detail.DetailRowRenderer
import dev.shoreninth.rine.detail.styleDetailRow

/**
 * 预算详情列表适配器（原版把 budget_detail_header 作为 SwipeRecyclerView 的 header 加入）。
 *
 * 新工程的 EmptySwipeRecyclerView 没有 header 能力，这里用多种 itemViewType 表达：
 *   预算进度头（budget_detail_header.xml） + 日分组标题（detail_list_group.xml） + 明细行（detail_list_item.xml）。
 */
internal class BudgetDetailAdapter(
    private val bindHeader: (BudgetDetailHeaderBinding) -> Unit,
    private val onItemClick: (DetailEntity) -> Unit,
    private val onItemLongClick: (DetailEntity) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>(), BatchSelectAdapter {

    val renderer = DetailRowRenderer(showDate = false)

    private val rows = mutableListOf<Row>()
    private val currentDetails = mutableListOf<DetailEntity>()

    override var selectionMode: Boolean = false
    override val selected: MutableSet<Long> = mutableSetOf()
    override var onSelectionChanged: (() -> Unit)? = null
    override val accountNames: Map<Long, String> get() = renderer.accountNames

    override fun toggleSelect(detail: DetailEntity) {
        if (!selected.add(detail.id)) selected.remove(detail.id)
        notifySelectionChanged()
    }

    override fun selectAll(details: List<DetailEntity>) {
        selected.clear()
        selected.addAll(details.map { it.id })
        notifySelectionChanged()
    }

    override fun clearSelection() {
        selected.clear()
        notifySelectionChanged()
    }

    override fun notifySelectionChanged() {
        notifyDataSetChanged()
        onSelectionChanged?.invoke()
    }

    /** 当前列表已加载的明细（批量条全选 / 合计 / 操作数据源）。 */
    fun details(): List<DetailEntity> = currentDetails

    private sealed class Row {
        object Header : Row()
        data class Group(val group: DetailGroup) : Row()
        data class Item(val detail: DetailEntity) : Row()
    }

    fun submit(groups: List<DetailGroup>) {
        rows.clear()
        currentDetails.clear()
        rows.add(Row.Header)
        groups.forEach { group ->
            rows.add(Row.Group(group))
            group.items.forEach {
                rows.add(Row.Item(it))
                currentDetails.add(it)
            }
        }
        selected.retainAll(currentDetails.map { it.id }.toSet())
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Header -> TYPE_HEADER
        is Row.Group -> TYPE_GROUP
        else -> TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderHolder(BudgetDetailHeaderBinding.inflate(inflater, parent, false))
            TYPE_GROUP -> GroupHolder(DetailListGroupBinding.inflate(inflater, parent, false))
            else -> ItemHolder(DetailListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Header -> bindHeader((holder as HeaderHolder).binding)
            is Row.Group -> bindGroup(holder as GroupHolder, row.group)
            is Row.Item -> {
                holder as ItemHolder
                styleDetailRow(holder.binding, position)
                bindItem(holder, row.detail)
            }
        }
    }

    private fun bindGroup(holder: GroupHolder, group: DetailGroup) {
        val binding = holder.binding
        val settings = Settings.get(binding.root.context)
        val hide = settings.hideAmount
        val compact = settings.amountCompact
        binding.tvDate.text = group.title
        binding.tvIncome.setTextColor(DetailFormat.amountColor(binding.root.context, DetailEntity.TYPE_INCOME, 0, false))
        binding.tvSpeeding.setTextColor(DetailFormat.amountColor(binding.root.context, DetailEntity.TYPE_SPEEDING, 0, false))
        binding.imgSort.visibility = View.GONE
        binding.tvIncomeTitle.visibility = if (group.income > 0.0) View.VISIBLE else View.GONE
        binding.tvIncome.visibility = if (group.income > 0.0) View.VISIBLE else View.GONE
        binding.tvIncome.text =
            if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(group.income, compact)
        binding.tvSpeedingTitle.visibility = if (group.expense > 0.0) View.VISIBLE else View.GONE
        binding.tvSpeeding.visibility = if (group.expense > 0.0) View.VISIBLE else View.GONE
        binding.tvSpeeding.text =
            if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(group.expense, compact)
    }

    private fun bindItem(holder: ItemHolder, detail: DetailEntity) {
        renderer.bind(
            holder.binding,
            detail,
            selectable = selectionMode,
            checked = selected.contains(detail.id)
        )
        holder.binding.ckb.setOnClickListener { toggleSelect(detail) }
        holder.binding.root.setOnClickListener {
            if (selectionMode) toggleSelect(detail) else onItemClick(detail)
        }
        holder.binding.root.setOnLongClickListener {
            if (selectionMode) toggleSelect(detail) else onItemLongClick(detail)
            true
        }
    }

    private class HeaderHolder(val binding: BudgetDetailHeaderBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class GroupHolder(val binding: DetailListGroupBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class ItemHolder(val binding: DetailListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_GROUP = 1
        private const val TYPE_ITEM = 2
    }
}

/** 预算详情头部的展示数据（由页面算好交给适配器绑定）。 */
internal data class BudgetDetailUi(
    val summary: BudgetSummary = BudgetSummary(),
    /** 0 支出预算 / 1 收入目标 / 2 结余目标 */
    val detailType: Int = 0,
    /** 今日已用（今日额度提示用） */
    val todayUsed: Double = 0.0,
    /** 剩余天数（含今天） */
    val dayRemain: Int = 1,
    /** 已过天数（日均提示用） */
    val dayPassed: Int = 1,
    /** 周期文案 */
    val dateText: String = ""
)
