package dev.shoreninth.rine.main.home

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.databinding.MainHomeQuickEntryItemBinding
import dev.shoreninth.rine.R

/**
 * 首页快捷入口磁贴（原版 t3.c：id 对应 d()、名字 e()、图标 c()、配色 a()/b()）。
 *
 * [defId] 为 -1 表示末尾固定的「全部」入口（原版 t3.a case 0），它不可拖动。
 */
internal data class QuickTile(
    val defId: Int,
    val title: String,
    val iconRes: Int,
    val tint: Int,
    val onTint: Int,
    val onClick: () -> Unit
)

/**
 * 首页快捷入口宫格适配器（原版 main/entry/QuickEntryAdapter 的首页用途子集）。
 *
 * 只负责渲染与拖动交换；落库由 HomeFragment 在拖拽结束时调
 * [dev.shoreninth.rine.scheme.QuickEntryStore.save] 完成（原版 main/entry/d.e）。
 */
internal class HomeQuickEntryAdapter :
    RecyclerView.Adapter<HomeQuickEntryAdapter.Holder>() {

    private val items = mutableListOf<QuickTile>()

    fun submit(list: List<QuickTile>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun tileAt(position: Int): QuickTile? = items.getOrNull(position)

    /** 当前入口 id 序列（含末尾「全部」的 -1，与原版 d.e 落库口径一致）。 */
    fun currentIds(): List<Int> = items.map { it.defId }

    /** 拖动交换（原版 d.d：Collections.swap + notifyItemMoved）。 */
    fun move(from: Int, to: Int) {
        if (from !in items.indices || to !in items.indices) return
        val item = items.removeAt(from)
        items.add(to, item)
        notifyItemMoved(from, to)
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(MainHomeQuickEntryItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val tile = items.getOrNull(position) ?: return
        holder.binding.tvName.text = tile.title
        val icon = when (tile.defId) {
            4 -> R.drawable.ic_ui_cycle
            7 -> R.drawable.ic_ui_receipt
            6 -> R.drawable.ic_ui_wallet
            5 -> R.drawable.ic_ui_card
            -1 -> R.drawable.ic_ui_grid
            else -> tile.iconRes
        }
        holder.binding.imgIcon.setImageResource(icon)
        holder.binding.imgIcon.imageTintList = ColorStateList.valueOf(tile.onTint)
        holder.binding.imgIcon.backgroundTintList = ColorStateList.valueOf(tile.tint)
        // 首页非编辑态不显示减号遮罩（原版 QuickEntryAdapter 的 mEditMode=false 分支）
        holder.binding.imgMask.visibility = android.view.View.GONE
        holder.binding.root.setOnClickListener { tile.onClick() }
    }

    class Holder(val binding: MainHomeQuickEntryItemBinding) : RecyclerView.ViewHolder(binding.root)
}
