package dev.shoreninth.rine.budget

import android.view.ViewGroup
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.ui.LedgerGroup
import dev.shoreninth.rine.ui.LedgerHolder
import dev.shoreninth.rine.ui.LedgerSegments

/** 预算列表的一行（周期过滤 / 分组标题 / 预算项）。 */
sealed class BudgetRow {
    data class Toggle(val dateType: Int) : BudgetRow()
    data class GroupRow(val group: BudgetGroup) : BudgetRow()
    data class ItemRow(
        val item: BudgetItemEntity,
        val summary: BudgetItemSummary,
        /** 所属分组在 groups 中的下标（拖动排序只允许同组内互换） */
        val groupIndex: Int
    ) : BudgetRow()
}

class BudgetListAdapter(
    private val detailType: Int,
    private val callbacks: Callbacks
) : RecyclerView.Adapter<LedgerHolder>() {

    interface Callbacks {
        fun onDateTypeChanged(dateType: Int)
        fun onGroupClick(group: BudgetGroup)
        fun onItemClick(item: BudgetItemEntity)
    }

    private val rows = mutableListOf<BudgetRow>()

    fun submit(list: List<BudgetRow>) {
        rows.clear()
        rows.addAll(list)
        notifyDataSetChanged()
    }

    fun rowAt(position: Int): BudgetRow? = rows.getOrNull(position)

    /**
     * 拖动排序：只允许同一分组内的预算项互换位置（原版 main/budget/i.java）。
     *
     * @return 受影响的分组下标；不同组 / 非预算项时返回 null
     */
    fun moveItem(from: Int, to: Int): Int? {
        val source = rows.getOrNull(from) as? BudgetRow.ItemRow ?: return null
        val target = rows.getOrNull(to) as? BudgetRow.ItemRow ?: return null
        if (source.groupIndex != target.groupIndex) return null
        // 原版 budget/i.java：交换两项 order，再把整组落库
        val order = source.item.order
        source.item.order = target.item.order
        target.item.order = order
        rows.add(to, rows.removeAt(from))
        notifyItemMoved(from, to)
        return source.groupIndex
    }

    /** 某分组当前（拖动后）的条目顺序，用于落库。 */
    fun itemsOfGroup(groupIndex: Int): List<BudgetItemEntity> =
        rows.filterIsInstance<BudgetRow.ItemRow>()
            .filter { it.groupIndex == groupIndex }
            .map { it.item }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = LedgerHolder(parent)

    override fun onBindViewHolder(holder: LedgerHolder, position: Int) {
        when (val row = rows[position]) {
            is BudgetRow.Toggle -> holder.bind {
                val labels = if (detailType == 0) listOf("全部", "月预算", "年预算", "周预算", "自定义")
                    else listOf("全部", "月目标", "年目标", "周目标", "自定义")
                LedgerSegments(labels, periods.indexOf(row.dateType).coerceAtLeast(0), Modifier.padding(top = 8.dp)) {
                    if (periods[it] != row.dateType) callbacks.onDateTypeChanged(periods[it])
                }
            }
            is BudgetRow.GroupRow -> {
                val group = row.group
                val expanded = group.expanded
                holder.bind { LedgerGroup(group.title, group.items.size, expanded) { callbacks.onGroupClick(group) } }
            }
            is BudgetRow.ItemRow -> holder.bind {
                BudgetCard(row.item, row.summary, onClick = { callbacks.onItemClick(row.item) })
            }
        }
    }

    companion object {
        private val periods = listOf(BudgetRepository.DATE_TYPE_ALL, BudgetItemEntity.TYPE_MONTH,
            BudgetItemEntity.TYPE_YEAR, BudgetItemEntity.TYPE_WEEK, BudgetRepository.DATE_TYPE_CUSTOM)

        /** 预算图标：原版 icon 存的是图标 key（如 iw7c_155），先按资源名查，再退回分类图标表。 */
        fun budgetIcon(icon: String?): Int {
            if (icon.isNullOrEmpty()) return R.drawable.ic_type_speeding
            val direct = try {
                R.drawable::class.java.fields.firstOrNull { it.name == icon }?.getInt(null) ?: 0
            } catch (e: Exception) {
                0
            }
            if (direct != 0) return direct
            return CategoryIcon.of(icon)
        }
    }
}
