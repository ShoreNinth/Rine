package dev.shoreninth.rine.misc

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListGroupBinding
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailRowRenderer
import dev.shoreninth.rine.detail.styleDetailRow

/**
 * 日历页下方的「选中日明细」列表（复用 detail_list_item.xml / detail_list_group.xml）。
 *
 * 结构（对齐原版 DetailMonthListAdapter 的 mCalendar 模式）：
 * - 首行是日标题，当天无数据时把「%s 没有记录数据」直接拼进标题串；
 * - 右侧固定显示「结余 + 当日结余金额」与排序图标；
 * - 之后是当日明细行。
 */
class CalendarDayAdapter(
    private val onItemClick: (DetailEntity) -> Unit,
    private val onItemLongClick: (DetailEntity) -> Unit,
    private val onSort: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>(), dev.shoreninth.rine.detail.BatchSelectAdapter {

    /** 明细行渲染（账户名 / 分类图标由页面注入）。 */
    val renderer = DetailRowRenderer(showDate = false)

    private var title = ""
    private var items: List<DetailEntity> = emptyList()
    private var income = 0.0
    private var expense = 0.0
    private var emptyText = ""

    /** 列表顶部固定的头部视图（月历卡、待还账户卡），替代原 SwipeRecyclerView 的 header 机制。 */
    private val headers = ArrayList<View>()

    fun addHeaderView(view: View) {
        if (view.parent is ViewGroup) (view.parent as ViewGroup).removeView(view)
        headers.add(view)
        notifyDataSetChanged()
    }

    /** 当前页的明细（批量条取全选/合计用）。 */
    val currentItems: List<DetailEntity> get() = items

    /** 批量选择模式（原版日历页同样用 mBatchUiHelper）。 */
    override var selectionMode: Boolean = false
        set(value) {
            field = value
            if (!value) selected.clear()
            notifyDataSetChanged()
        }

    override val selected = LinkedHashSet<Long>()

    override var onSelectionChanged: (() -> Unit)? = null

    override val accountNames: Map<Long, String> get() = renderer.accountNames

    override fun toggleSelect(detail: DetailEntity) {
        if (!selected.remove(detail.id)) selected.add(detail.id)
        notifyDataSetChanged()
        onSelectionChanged?.invoke()
    }

    override fun selectAll(details: List<DetailEntity>) {
        selected.clear()
        details.forEach { selected.add(it.id) }
        notifyDataSetChanged()
        onSelectionChanged?.invoke()
    }

    override fun clearSelection() {
        selected.clear()
        notifyDataSetChanged()
        onSelectionChanged?.invoke()
    }

    override fun notifySelectionChanged() = notifyDataSetChanged()

    fun submit(
        title: String,
        items: List<DetailEntity>,
        income: Double,
        expense: Double,
        emptyText: String
    ) {
        this.title = title
        this.items = items
        this.income = income
        this.expense = expense
        this.emptyText = emptyText
        notifyDataSetChanged()
    }

    fun clear() {
        items = emptyList()
        notifyDataSetChanged()
    }

    // 原版 DetailMonthListAdapter（mCalendar=true）：日期头一行 + 明细行；空数据时把「没有记录数据」拼进日期文本
    override fun getItemCount(): Int = headers.size + items.size + 1

    override fun getItemViewType(position: Int): Int = when {
        position < headers.size -> TYPE_HEADER_BASE + position
        position == headers.size -> TYPE_GROUP
        else -> TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when {
            viewType >= TYPE_HEADER_BASE -> {
                val view = headers[viewType - TYPE_HEADER_BASE]
                if (view.parent is ViewGroup) (view.parent as ViewGroup).removeView(view)
                HeaderHolder(view)
            }
            viewType == TYPE_GROUP -> GroupHolder(DetailListGroupBinding.inflate(inflater, parent, false))
            else -> ItemHolder(DetailListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is HeaderHolder) return
        val contentPosition = position - headers.size
        when (holder) {
            is GroupHolder -> bindGroup(holder.binding)
            is ItemHolder -> {
                val detail = items.getOrNull(contentPosition - 1) ?: return
                styleDetailRow(holder.binding, contentPosition)
                renderer.bind(holder.binding, detail, selectable = selectionMode, checked = detail.id in selected)
                holder.binding.ckb.setOnClickListener { toggleSelect(detail) }
                holder.binding.root.setOnClickListener {
                    if (selectionMode) toggleSelect(detail) else onItemClick(detail)
                }
                holder.binding.root.setOnLongClickListener {
                    // 原版 detail/j.java（日历适配器）：批量模式下长按等同点击（切换选中）。
                    if (selectionMode) {
                        holder.binding.root.performClick()
                    } else {
                        onItemLongClick(detail)
                    }
                    true
                }
            }
        }
    }

    private fun bindGroup(binding: DetailListGroupBinding) {
        val context = binding.root.context
        val settings = Settings.get(context)
        val compact = settings.amountCompact
        val hide = settings.hideAmount

        // 原版 onBindGroupViewHolder：mCalendar 时日期串里直接拼「没有记录数据」，右侧显示「结余 x」+ 排序图标
        binding.tvDate.text = if (items.isEmpty()) emptyText else title
        binding.imgSort.visibility = if (items.size > 1) View.VISIBLE else View.GONE
        binding.imgSort.contentDescription = "明细排序"
        binding.imgSort.setOnClickListener { onSort() }

        binding.tvIncomeTitle.visibility = View.GONE
        binding.tvIncome.visibility = View.GONE

        val balanceVisibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        binding.tvSpeedingTitle.visibility = balanceVisibility
        binding.tvSpeeding.visibility = balanceVisibility
        binding.tvSpeedingTitle.setText(R.string.balance)
        val balance = income - expense
        binding.tvSpeeding.text = if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(balance, compact)
        binding.tvSpeeding.setTextColor(
            DetailFormat.amountColor(
                binding.root.context,
                if (balance < 0) dev.shoreninth.rine.data.entity.DetailEntity.TYPE_SPEEDING
                else dev.shoreninth.rine.data.entity.DetailEntity.TYPE_INCOME,
                dev.shoreninth.rine.data.entity.DetailEntity.BX_NONE,
                false
            )
        )
    }

    private class HeaderHolder(view: View) : RecyclerView.ViewHolder(view)

    private class GroupHolder(val binding: DetailListGroupBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class ItemHolder(val binding: DetailListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private companion object {
        const val TYPE_GROUP = 0
        const val TYPE_ITEM = 1
        const val TYPE_HEADER_BASE = 100
    }
}
