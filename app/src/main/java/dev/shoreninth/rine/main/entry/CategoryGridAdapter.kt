package dev.shoreninth.rine.main.entry

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.databinding.ItemEntryCategoryBinding
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.core.util.CategoryIconBinder

/** 记一笔：一级分类九宫格。 */
class CategoryGridAdapter(
    private val onClick: (CategoryEntity) -> Unit
) : RecyclerView.Adapter<CategoryGridAdapter.Holder>() {

    private val items = mutableListOf<CategoryEntity>()
    private var selectedId: Long = 0

    fun submit(list: List<CategoryEntity>, selected: Long) {
        items.clear()
        items.addAll(list)
        selectedId = selected
        notifyDataSetChanged()
    }

    fun setSelected(id: Long) {
        selectedId = id
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemEntryCategoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position], items[position].id == selectedId)
    }

    override fun getItemCount(): Int = items.size

    inner class Holder(private val binding: ItemEntryCategoryBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(entity: CategoryEntity, selected: Boolean) {
            binding.tvName.text = entity.name
            val custom = CategoryIconBinder.bind(binding.imgIcon, entity.icon, CategoryIcon.of(entity.icon))
            binding.imgIcon.imageTintList = if (custom) null else android.content.res.ColorStateList.valueOf(
                if (selected) binding.root.context.getColor(R.color.md_theme_primary)
                else binding.root.context.getColor(R.color.md_theme_onSurfaceVariant)
            )
            binding.root.alpha = if (selected) 1f else 0.85f
            binding.root.setOnClickListener { onClick(entity) }
        }
    }
}
