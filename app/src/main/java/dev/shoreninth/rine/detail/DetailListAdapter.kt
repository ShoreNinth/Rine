package dev.shoreninth.rine.detail

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.UiUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListGroupBinding
import dev.shoreninth.rine.databinding.DetailListGroupYearBinding
import dev.shoreninth.rine.databinding.DetailListHeaderBinding
import dev.shoreninth.rine.databinding.DetailListItemBinding

/**
 * 明细列表适配器：统计卡（detail_list_header）+ 日分组标题（detail_list_group）+ 明细行（detail_list_item）。
 *
 * 原版把统计卡作为 RecyclerView 的 header、分组用 GroupRecyclerAdapter 展开；
 * 本工程的 EmptySwipeRecyclerView 没有 header 能力，这里统一用多种 itemViewType 表达。
 */
class DetailListAdapter(
    private val onItemClick: (DetailEntity) -> Unit,
    private val onItemLongClick: (DetailEntity) -> Unit,
    private val onStatsClick: (Int) -> Unit = {},
    /** 点「共 N 笔 时间最新优先」：原版弹锚定在该行上的 PopupMenu。 */
    private val onSortClick: (View) -> Unit = {},
    /** 点日分组标题：原版按该日新建一笔（金额排序 / 批量模式不响应）。 */
    private val onGroupClick: (DetailGroup) -> Unit = {}
) : RecyclerView.Adapter<RecyclerView.ViewHolder>(), BatchSelectAdapter {

    /** 行渲染（账户名、分类图标由页面注入）。 */
    val renderer = DetailRowRenderer(showDate = false)

    /** 是否显示顶部统计卡。 */
    var showStats: Boolean = true

    /** 是否显示「共 N 笔 + 排序」行。 */
    var showSortRow: Boolean = true

    /** 统计卡是否可点（原版 isTopCardClickable：仅主入口 / 批量入口为 true，查询页不可点）。 */
    var statsClickable: Boolean = true

    /**
     * 年账单模式（原版 DetailYearListAdapter）：按「年+月」分组、分组可展开收起、明细行内显示日期。
     * 切换模式时清空展开状态，下次 submit 会重新展开第一个分组（原版 expandFirstParent）。
     */
    var yearMode: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            expandedGroups.clear()
        }

    /** 已展开的月份分组（key = 分组起始时间）。 */
    private val expandedGroups = LinkedHashSet<Long>()

    /** 统计卡左侧列表标题，null 表示保持布局默认文案。 */
    var listTitle: CharSequence? = null

    /** 批量选择模式（原版长按明细进入）。 */
    override var selectionMode: Boolean = false
        set(value) {
            field = value
            if (!value) selected.clear()
            notifyDataSetChanged()
        }

    /** 已选明细 id。 */
    override val selected = LinkedHashSet<Long>()

    /** 选择变化回调。 */
    override var onSelectionChanged: (() -> Unit)? = null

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

    override val accountNames: Map<Long, String> get() = renderer.accountNames

    private val rows = mutableListOf<Row>()
    private var stats = DetailStats()
    private var groups: List<DetailGroup> = emptyList()

    /** 列表行：统计卡 / 日分组标题 / 年账单分组标题 / 明细行。 */
    sealed class Row {
        object Stats : Row()
        data class Group(val group: DetailGroup) : Row()
        data class YearGroup(val group: DetailGroup) : Row()
        data class Item(val detail: DetailEntity) : Row()
    }

    fun submit(groups: List<DetailGroup>, stats: DetailStats) {
        this.stats = stats
        this.groups = groups
        // 原版 DetailListActivity.java:257：新建年账单适配器后 expandFirstParent()
        if (yearMode && expandedGroups.isEmpty() && groups.isNotEmpty()) {
            expandedGroups.add(groups.first().dayStart)
        }
        rebuildRows()
        notifyDataSetChanged()
    }

    /** 按当前分组与展开状态重建行（展开/收起月份分组时复用）。 */
    private fun rebuildRows() {
        rows.clear()
        // 原版 DetailQueryModel.d/g：统计卡与排序行可各自独立显示。
        // 导入批次明细页（setting/export/q.java:33）d=false 但 g=true → 只有排序行，没有统计卡。
        if (showStats || showSortRow) rows.add(Row.Stats)
        if (yearMode) {
            groups.forEach { group ->
                rows.add(Row.YearGroup(group))
                if (expandedGroups.contains(group.dayStart)) {
                    group.items.forEach { rows.add(Row.Item(it)) }
                }
            }
        } else {
            groups.forEach { group ->
                rows.add(Row.Group(group))
                group.items.forEach { rows.add(Row.Item(it)) }
            }
        }
    }

    fun clear() {
        rows.clear()
        stats = DetailStats()
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Stats -> TYPE_STATS
        is Row.Group -> TYPE_GROUP
        is Row.YearGroup -> TYPE_YEAR_GROUP
        else -> TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_STATS -> StatsHolder(DetailListHeaderBinding.inflate(inflater, parent, false))
            TYPE_GROUP -> GroupHolder(DetailListGroupBinding.inflate(inflater, parent, false))
            TYPE_YEAR_GROUP ->
                YearGroupHolder(DetailListGroupYearBinding.inflate(inflater, parent, false))
            else -> ItemHolder(DetailListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Stats -> bindStats(holder as StatsHolder)
            is Row.Group -> bindGroup(holder as GroupHolder, row.group)
            is Row.YearGroup -> bindYearGroup(holder as YearGroupHolder, row.group)
            is Row.Item -> {
                holder as ItemHolder
                styleDetailRow(holder.binding, position)
                bindItem(holder, row.detail)
            }
        }
    }

    // ---------------- 统计卡 ----------------

    private fun bindStats(holder: StatsHolder) {
        val binding = holder.binding
        val context = binding.root.context
        val settings = Settings.get(context)
        val hide = settings.hideAmount
        val compact = settings.amountCompact
        val avgPrefix = context.getString(R.string.avg_day)

        // 原版 DetailListActivity.java:221-233：优惠模式左卡换成「优惠」，并隐藏右侧结余卡。
        if (stats.preferentialMode) {
            binding.tvLeftTitle.setText(R.string.detail_create_preferential_title)
        } else {
            binding.tvLeftTitle.setText(R.string.income)
        }
        binding.tvCenterTitle.setText(R.string.speeding)
        binding.tvRightTitle.setText(R.string.balance)
        // 原版 DetailListActivity.java:225-231：颜色取 DetailEntity.q(ctx, 1/0, 0, false)
        binding.tvLeftValue.setTextColor(
            DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false)
        )
        binding.tvCenterValue.setTextColor(
            DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false)
        )
        binding.tvRightValue.setTextColor(
            MaterialColors.getColor(context, R.attr.colorOnSurface, 0xFF000000.toInt())
        )

        binding.tvLeftValue.text = amountText(
            if (stats.preferentialMode) stats.preferential else stats.income, hide, compact
        )
        binding.tvCenterValue.text = amountText(stats.expense, hide, compact)
        binding.tvRightValue.text = amountText(stats.balance, hide, compact)

        binding.tvLeftValue2.text = avgText(
            avgPrefix,
            if (stats.preferentialMode) stats.avgPreferential else stats.avgIncome,
            hide,
            compact
        )
        binding.tvCenterValue2.text = avgText(avgPrefix, stats.avgExpense, hide, compact)
        binding.tvRightValue2.text = avgText(avgPrefix, stats.avgBalance, hide, compact)
        val avgVisibility = if (stats.showAvg) View.VISIBLE else View.GONE
        binding.tvLeftValue2.visibility = avgVisibility
        binding.tvCenterValue2.visibility = avgVisibility
        binding.tvRightValue2.visibility = avgVisibility

        // 日均金额单独占一行。
        val params = binding.layoutCard.layoutParams
        params.height = UiUtils.dp(context, if (stats.showAvg) 86f else 65f)
        binding.layoutCard.layoutParams = params

        // 优惠模式下不显示结余卡（原版 layoutRight.setVisibility(8)）
        binding.layoutRight.visibility = if (stats.preferentialMode) View.GONE else View.VISIBLE

        binding.layoutCard.visibility = if (showStats) View.VISIBLE else View.GONE
        binding.layoutSort.visibility = if (showSortRow) View.VISIBLE else View.GONE
        listTitle?.let { binding.tvListTitle.text = it }
        binding.tvSort.text = stats.sortText
        binding.tvSort.setOnClickListener { onSortClick(binding.tvSort) }
        if (statsClickable) {
            binding.layoutLeft.setOnClickListener { onStatsClick(0) }
            binding.layoutCenter.setOnClickListener { onStatsClick(1) }
            binding.layoutRight.setOnClickListener { onStatsClick(2) }
        } else {
            binding.layoutLeft.setOnClickListener(null)
            binding.layoutCenter.setOnClickListener(null)
            binding.layoutRight.setOnClickListener(null)
        }
    }

    private fun amountText(value: Double, hide: Boolean, compact: Boolean): String =
        if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(value, compact)

    private fun avgText(prefix: String, value: Double, hide: Boolean, compact: Boolean): String =
        if (hide) DetailFormat.HIDE_TEXT else prefix + " " + AmountUtils.display(value, compact)

    // ---------------- 分组标题 ----------------

    private fun bindGroup(holder: GroupHolder, group: DetailGroup) {
        val binding = holder.binding
        val settings = Settings.get(binding.root.context)
        val hide = settings.hideAmount
        val compact = settings.amountCompact

        binding.tvDate.text = group.title
        binding.imgSort.visibility = View.GONE

        // 原版 j0.java:80-94：点日分组标题按该日新建一笔；金额排序与批量模式下不响应。
        binding.root.setOnClickListener {
            if (!selectionMode) onGroupClick(group)
        }

        if (group.income > 0.0) {
            binding.tvIncomeTitle.visibility = View.VISIBLE
            binding.tvIncome.visibility = View.VISIBLE
            binding.tvIncome.text = if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(group.income, compact)
            binding.tvIncome.setTextColor(
                DetailFormat.amountColor(
                    binding.root.context, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false
                )
            )
        } else {
            binding.tvIncomeTitle.visibility = View.GONE
            binding.tvIncome.visibility = View.GONE
        }
        if (group.expense > 0.0) {
            binding.tvSpeedingTitle.visibility = View.VISIBLE
            binding.tvSpeeding.visibility = View.VISIBLE
            binding.tvSpeeding.text = if (hide) DetailFormat.HIDE_TEXT else AmountUtils.display(group.expense, compact)
            binding.tvSpeeding.setTextColor(
                DetailFormat.amountColor(
                    binding.root.context, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false
                )
            )
        } else {
            binding.tvSpeedingTitle.visibility = View.GONE
            binding.tvSpeeding.visibility = View.GONE
        }
    }

    // ---------------- 年账单分组标题 ----------------

    /**
     * 原版 DetailYearListAdapter.ParentHolder.setData：
     * tv_month = o1.h.o(time)（「11月」）、tv_year = o1.h.r(time)（「2026」），
     * 右侧月份结余（展开时次要色、收起时主色），中间始终显示收/支合计。
     */
    private fun bindYearGroup(holder: YearGroupHolder, group: DetailGroup) {
        val binding = holder.binding
        val context = binding.root.context
        val settings = Settings.get(context)
        val hide = settings.hideAmount
        val compact = settings.amountCompact
        val expanded = expandedGroups.contains(group.dayStart)

        binding.tvMonth.text = group.monthLabel ?: group.title
        val yearLabel = group.yearLabel
        if (yearLabel.isNullOrEmpty()) {
            binding.tvYear.visibility = View.GONE
        } else {
            binding.tvYear.visibility = View.VISIBLE
            binding.tvYear.text = yearLabel
        }
        binding.imgArrow.setImageResource(
            if (expanded) R.drawable.ic_group_arrow_bottom else R.drawable.ic_group_arrow_right
        )
        // 原版 q2.c.j（展开）/ q2.c.i（收起）
        binding.tvMonthBalance.setTextColor(
            MaterialColors.getColor(
                context,
                if (expanded) android.R.attr.textColorSecondary else android.R.attr.textColorPrimary,
                0xFF000000.toInt()
            )
        )
        binding.tvMonthBalance.text = amountText(
            DetailFormat.round(group.income - group.expense), hide, compact
        )
        binding.tvBalanceTitle.visibility = View.VISIBLE
        binding.tvBalanceTitle.setText(R.string.balance)
        binding.tvIncomeTitle.visibility = View.VISIBLE
        binding.tvIncome.visibility = View.VISIBLE
        binding.tvIncomeTitle.setText(R.string.income_sample)
        binding.tvIncome.text = amountText(group.income, hide, compact)
        binding.tvIncome.setTextColor(
            DetailFormat.amountColor(context, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false)
        )
        binding.tvSpeedingTitle.visibility = View.VISIBLE
        binding.tvSpeeding.visibility = View.VISIBLE
        binding.tvSpeedingTitle.setText(R.string.speeding_sample)
        binding.tvSpeeding.text = amountText(group.expense, hide, compact)
        binding.tvSpeeding.setTextColor(
            DetailFormat.amountColor(context, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false)
        )
        // 原版 ExpandableAdapter：点分组标题展开 / 收起。
        binding.root.setOnClickListener {
            if (!expandedGroups.remove(group.dayStart)) expandedGroups.add(group.dayStart)
            rebuildRows()
            notifyDataSetChanged()
        }
        // 原版 detail/i0.java:34-36 / :52-54：批量模式下长按 = 点击；年账单父项在非批量
        // 模式下长按同样是点击（展开 / 收起）。
        binding.root.setOnLongClickListener {
            binding.root.performClick()
            true
        }
    }

    // ---------------- 明细行 ----------------

    private fun bindItem(holder: ItemHolder, detail: DetailEntity) {
        renderer.bind(holder.binding, detail, selectable = selectionMode, checked = detail.id in selected)
        holder.binding.ckb.setOnClickListener { toggleSelect(detail) }
        holder.binding.root.setOnClickListener {
            if (selectionMode) toggleSelect(detail) else onItemClick(detail)
        }
        holder.binding.root.setOnLongClickListener {
            // 原版 detail/i0.java:24-26：批量模式下长按等同点击（切换选中），
            // 否则才弹明细操作菜单。
            if (selectionMode) {
                holder.binding.root.performClick()
            } else {
                onItemLongClick(detail)
            }
            true
        }
    }

    private class StatsHolder(val binding: DetailListHeaderBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class GroupHolder(val binding: DetailListGroupBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class YearGroupHolder(val binding: DetailListGroupYearBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class ItemHolder(val binding: DetailListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    companion object {
        private const val TYPE_STATS = 0
        private const val TYPE_GROUP = 1
        private const val TYPE_ITEM = 2
        private const val TYPE_YEAR_GROUP = 3
    }
}
