package dev.shoreninth.rine.account

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.DayGroup
import dev.shoreninth.rine.detail.BatchSelectAdapter
import dev.shoreninth.rine.databinding.AccountDetailActivityHeaderBinding
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.databinding.MainHomeDayHeaderBinding
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailRowRenderer
import dev.shoreninth.rine.detail.styleDetailRow

/**
 * 账户详情列表：账户信息头 + 日分组标题 + 明细行。
 * 头部由 Activity 通过 [bindHeader] 绑定（金额/额度/卡号都是账户级数据）。
 */
class AccountDetailAdapter(
    private val bindHeader: (AccountDetailActivityHeaderBinding) -> Unit,
    private val onClick: (DetailEntity) -> Unit,
    private val onLongClick: (DetailEntity) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>(), BatchSelectAdapter {

    private sealed class Item {
        object Header : Item()
        class Day(val group: DayGroup) : Item()
        class Row(val detail: DetailEntity) : Item()
    }

    private val items = mutableListOf<Item>()
    private var compact = false
    private var hideAmount = false

    override var selectionMode: Boolean = false
    override val selected: MutableSet<Long> = mutableSetOf()
    override var onSelectionChanged: (() -> Unit)? = null
    val renderer = DetailRowRenderer()
    override val accountNames get() = renderer.accountNames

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
        // 批量条（DetailBatchBars）靠这个回调刷新「已选 N 笔 / 合计金额」；
        // 原版 account/vm/b 每次勾选都会 notifyItemChanged 并重算汇总，缺这一行会只亮选择框不更新计数。
        onSelectionChanged?.invoke()
    }

    fun submit(groups: List<DayGroup>, compact: Boolean, hideAmount: Boolean) {
        this.compact = compact
        this.hideAmount = hideAmount
        items.clear()
        items.add(Item.Header)
        groups.forEach { group ->
            items.add(Item.Day(group))
            group.items.forEach { items.add(Item.Row(it)) }
        }
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is Item.Header -> TYPE_HEADER
        is Item.Day -> TYPE_DAY
        is Item.Row -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderHolder(AccountDetailActivityHeaderBinding.inflate(inflater, parent, false))
            TYPE_DAY -> DayHolder(MainHomeDayHeaderBinding.inflate(inflater, parent, false))
            else -> RowHolder(DetailListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Header -> (holder as HeaderHolder).bind()
            is Item.Day -> (holder as DayHolder).bind(item.group)
            is Item.Row -> (holder as RowHolder).bind(item.detail, position)
        }
    }

    override fun getItemCount(): Int = items.size

    private fun amount(value: Double): String =
        if (hideAmount) DetailFormat.HIDE_TEXT
        else AmountUtils.display(value, compact)

    private inner class HeaderHolder(
        private val binding: AccountDetailActivityHeaderBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind() = bindHeader(binding)
    }

    private inner class DayHolder(
        private val binding: MainHomeDayHeaderBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(group: DayGroup) {
            val context = binding.root.context
            binding.tvDate.text = DateUtils.dayHeader(group.dayStart).replace("星期", "周")
            val expense = group.expense
            val income = group.income
            binding.tvDayExpense.text = amount(expense)
            binding.tvDayIncome.text = amount(income)
            binding.tvDayExpense.setTextColor(DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, 0, false))
            binding.tvDayIncome.setTextColor(DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, 0, false))
            binding.tvDayExpenseTitle.visibility = if (expense > 0) View.VISIBLE else View.GONE
            binding.tvDayIncomeTitle.visibility = if (income > 0) View.VISIBLE else View.GONE
            binding.tvDayExpense.visibility = if (expense > 0) View.VISIBLE else View.GONE
            binding.tvDayIncome.visibility = if (income > 0) View.VISIBLE else View.GONE
        }
    }

    private inner class RowHolder(
        private val binding: DetailListItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(detail: DetailEntity, position: Int) {
            styleDetailRow(binding, position)
            renderer.bind(binding, detail, selectable = selectionMode, checked = detail.id in selected)
            binding.ckb.setOnClickListener { toggleSelect(detail) }
            binding.root.setOnClickListener {
                if (selectionMode) toggleSelect(detail) else onClick(detail)
            }
            binding.root.setOnLongClickListener {
                if (selectionMode) toggleSelect(detail) else onLongClick(detail)
                true
            }
        }

    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_DAY = 1
        private const val TYPE_ROW = 2
    }
}
