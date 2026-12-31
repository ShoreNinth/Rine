package dev.shoreninth.rine.detail

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.DetailListItemBinding

/**
 * 回收站明细适配器：item 布局复用 detail_list_item.xml，左侧显示复选框，点击整行切换选中。
 */
class RecycleDetailAdapter(
    private val onSelectionChanged: (Set<Long>) -> Unit
) : RecyclerView.Adapter<RecycleDetailAdapter.Holder>() {

    private val items = mutableListOf<DetailEntity>()
    private val selected = LinkedHashSet<Long>()
    private val renderer = DetailRowRenderer(showDate = true)

    var accountNames: Map<Long, String>
        get() = renderer.accountNames
        set(value) {
            renderer.accountNames = value
        }

    var subCategoryIcons: Map<Long, String?>
        get() = renderer.subCategoryIcons
        set(value) {
            renderer.subCategoryIcons = value
        }

    fun submit(list: List<DetailEntity>) {
        items.clear()
        items.addAll(list)
        selected.retainAll(list.map { it.id }.toSet())
        notifyDataSetChanged()
        onSelectionChanged(selected.toSet())
    }

    fun selectAll(checked: Boolean) {
        selected.clear()
        if (checked) items.forEach { selected.add(it.id) }
        notifyDataSetChanged()
        onSelectionChanged(selected.toSet())
    }

    fun clearSelection() {
        selected.clear()
        notifyDataSetChanged()
        onSelectionChanged(emptySet())
    }

    fun selectedDetails(): List<DetailEntity> = items.filter { selected.contains(it.id) }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(DetailListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val detail = items[position]
        styleDetailRow(holder.binding, position)
        holder.binding.ckb.isClickable = false
        holder.binding.ckb.isFocusable = false
        renderer.bind(holder.binding, detail, selectable = true, checked = selected.contains(detail.id))
        holder.binding.root.setOnClickListener { toggle(detail) }
        holder.binding.root.setOnLongClickListener {
            toggle(detail)
            true
        }
    }

    private fun toggle(detail: DetailEntity) {
        if (!selected.remove(detail.id)) selected.add(detail.id)
        val index = items.indexOfFirst { it.id == detail.id }
        if (index >= 0) notifyItemChanged(index)
        onSelectionChanged(selected.toSet())
    }

    class Holder(val binding: DetailListItemBinding) : RecyclerView.ViewHolder(binding.root)
}
