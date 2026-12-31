package dev.shoreninth.rine.transfer.import

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.styleDetailRow
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.transfer.TransferUi

/**
 * 导入预览列表（原版 ImportDetailActivity 的选择列表：detail_list_item.xml + 勾选框）。
 *
 * 每行：类别图标 + 「大类-小类」+ 金额 + 时间 + 账户；右侧勾选框决定是否导入。
 * 点击行可改「关联类别」（原版 ImportTypeDialog）。
 */
class ImportPreviewAdapter(
    private val onClick: (Int) -> Unit,
    private val onSelectionChanged: () -> Unit
) : RecyclerView.Adapter<ImportPreviewAdapter.Holder>() {

    private val items = ArrayList<ParsedRow>()
    private val selected = HashSet<Int>()

    fun submit(list: List<ParsedRow>) {
        items.clear()
        items.addAll(list)
        selected.clear()
        notifyDataSetChanged()
    }

    fun rows(): List<ParsedRow> = items

    fun selectedRows(): List<ParsedRow> =
        items.indices.filter { selected.contains(it) }.map { items[it] }

    fun selectionCount(): Int = selected.size

    fun selectAll(checked: Boolean) {
        selected.clear()
        if (checked) items.indices.forEach { selected.add(it) }
        notifyDataSetChanged()
        onSelectionChanged()
    }

    fun toggle(position: Int) {
        if (selected.contains(position)) selected.remove(position) else selected.add(position)
        notifyItemChanged(position)
        onSelectionChanged()
    }

    fun replaceRow(position: Int, row: ParsedRow) {
        if (position !in items.indices) return
        items[position] = row
        notifyItemChanged(position)
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(DetailListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = items[position]
        val context = holder.binding.root.context
        val b = holder.binding
        b.ckb.visibility = View.VISIBLE
        b.ckb.isChecked = selected.contains(position)
        b.ckb.setOnClickListener { toggle(position) }

        styleDetailRow(b, position)
        b.imgIcon.visibility = View.GONE
        val typeText = when (row.detailType) {
            DetailEntity.TYPE_INCOME -> context.getString(R.string.income)
            DetailEntity.TYPE_TRANSFER -> context.getString(R.string.transfer)
            DetailEntity.TYPE_BORROW -> context.getString(R.string.borrow)
            else -> context.getString(R.string.speeding)
        }
        val name = if (row.itemName.isNotEmpty()) {
            if (row.categoryName.isNotEmpty() && row.categoryName != row.itemName) {
                row.categoryName + "-" + row.itemName
            } else {
                row.itemName
            }
        } else {
            row.categoryName.ifEmpty { typeText }
        }
        b.tvName.text = name
        b.tvAmount.text = AmountUtils.grouped(row.amount)
        b.tvAmount.setTextColor(DetailFormat.amountColor(context, row.detailType, DetailEntity.BX_NONE, false))
        b.tvDate.text = TransferUi.dateTimeText(row.time)
        val account = if (row.account2Name.isNotEmpty()) {
            row.accountName + " → " + row.account2Name
        } else {
            row.accountName
        }
        if (row.duplicate) {
            // 原版 detail/adapter/DetailSelectListAdapter.java:73-77：sameImport 行的账户栏显示「该账单已添加」
            b.tvAccount.text = context.getString(R.string.auto_widget_already_add)
            b.tvAccount.visibility = View.VISIBLE
        } else {
            b.tvAccount.text = account
            b.tvAccount.visibility = if (account.isBlank()) View.GONE else View.VISIBLE
        }
        b.tvRemark.text = row.remark
        b.tvRemark.visibility = if (row.remark.isBlank()) View.GONE else View.VISIBLE
        b.tvPreferential.visibility = View.GONE
        b.imgCycle.visibility = View.GONE
        b.imgMask.visibility = View.GONE
        b.imgLink.visibility = View.GONE
        b.imgReconciliation.visibility = View.GONE
        b.layoutImage.visibility = View.GONE
        b.tvTag.visibility = View.GONE
        b.tvBx.visibility = View.GONE
        b.tvRefund.visibility = View.GONE
        b.tvInclude.visibility = View.GONE
        // 分类未匹配到本地类别时，原版用红色提示（这里用类型前缀体现）
        b.tvName.setTextColor(
            com.google.android.material.color.MaterialColors.getColor(
                b.tvName,
                com.google.android.material.R.attr.colorOnSurface,
                0xFF1D1B20.toInt()
            )
        )
        b.root.setOnClickListener { onClick(position) }
    }

    class Holder(val binding: DetailListItemBinding) : RecyclerView.ViewHolder(binding.root)
}
