package dev.shoreninth.rine.extra

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.detail.DetailRowRenderer
import dev.shoreninth.rine.detail.styleDetailRow

/**
 * 对账明细列表：布局 detail_list_item（复用 [DetailRowRenderer]，打开勾选框）。
 *
 * 勾选状态存在 DetailEntity.refundAccountId（-100 = 已核对），见 [ExtraReconciliation]。
 */
class ExtraReconcileAdapter(
    private val renderer: DetailRowRenderer,
    private val onCheck: (DetailEntity, Boolean) -> Unit,
    private val onClick: (DetailEntity) -> Unit,
    private val onLongClick: (DetailEntity) -> Unit
) : RecyclerView.Adapter<ExtraReconcileAdapter.Holder>() {

    class Holder(val binding: DetailListItemBinding) : RecyclerView.ViewHolder(binding.root)

    private var items: List<DetailEntity> = emptyList()

    fun submit(list: List<DetailEntity>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(DetailListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val detail = items[position]
        styleDetailRow(holder.binding, position)
        val checked = ExtraReconciliation.isChecked(detail)
        renderer.bind(holder.binding, detail, selectable = true, checked = checked)
        holder.binding.ckb.visibility = View.VISIBLE
        holder.binding.ckb.isChecked = checked
        holder.binding.ckb.setOnClickListener {
            onCheck(detail, holder.binding.ckb.isChecked)
        }
        holder.binding.root.setOnClickListener { onClick(detail) }
        holder.binding.root.setOnLongClickListener {
            onLongClick(detail)
            true
        }
    }

    override fun getItemCount(): Int = items.size
}
