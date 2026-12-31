package dev.shoreninth.rine.main.home

import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.budget.BudgetCard
import dev.shoreninth.rine.budget.BudgetItemSummary
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.ui.LedgerHolder

internal class HomeBudgetAdapter(
    private val onItemClick: (BudgetItemEntity) -> Unit,
    private val onItemLongClick: (BudgetItemEntity) -> Unit,
) : RecyclerView.Adapter<LedgerHolder>() {

    private val items = mutableListOf<Row>()

    data class Row(val item: BudgetItemEntity, val summary: BudgetItemSummary)

    fun submit(rows: List<Row>) {
        items.clear()
        items.addAll(rows)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = LedgerHolder(parent)

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: LedgerHolder, position: Int) {
        val row = items[position]
        holder.bind {
            BudgetCard(row.item, row.summary, onClick = { onItemClick(row.item) },
                onLongClick = { onItemLongClick(row.item) })
        }
    }
}
