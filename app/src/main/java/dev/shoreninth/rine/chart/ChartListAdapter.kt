package dev.shoreninth.rine.chart

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.core.util.TextTileDrawable
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.manage.ManageIcons
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 报表统计列表的聚合行（原版 chart/adapter/ChartListAdapter 的 itemViewType 0/3）：
 * 图标 + 名称 + 金额 + 笔数 + 进度条 + 占比。
 *
 * 原版把分组结果（i3.a）交给适配器渲染；这里用 [ChartGroup] 承载同样的字段，
 * 图标按当前聚合维度从各实体表里取。
 */
class ChartListAdapter(
    private val percentOf: (Double) -> Double,
    private val onClick: (ChartGroup) -> Unit
) : RecyclerView.Adapter<ChartListAdapter.Holder>() {

    private val rows = mutableListOf<ChartGroup>()
    private var detailType: Int = 0
    private var dimension: ChartDimension = ChartDimension.ITEM_TYPE
    /** 隐藏标签时，标签维度的行不显示「N笔」（原版 type3 隐藏 tvCount）。 */
    private var hideCount: Boolean = false
    private var pieItemMaxCount: Int = 4

    var subCategories: Map<Long, SubCategoryEntity> = emptyMap()
    var categories: Map<Long, CategoryEntity> = emptyMap()
    var accounts: Map<Long, AccountEntity> = emptyMap()
    var members: Map<Long, MemberEntity> = emptyMap()
    var shops: Map<Long, ShopEntity> = emptyMap()
    var tags: Map<Long, dev.shoreninth.rine.data.entity.TagEntity> = emptyMap()

    fun submit(
        rows: List<ChartGroup>,
        detailType: Int,
        dimension: ChartDimension,
        hideCount: Boolean,
        pieItemMaxCount: Int
    ) {
        this.rows.clear()
        this.rows.addAll(rows)
        this.detailType = detailType
        this.dimension = dimension
        this.hideCount = hideCount
        this.pieItemMaxCount = pieItemMaxCount
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.chart_list_item, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        val context = holder.itemView.context
        val percent = percentOf(row.amount)
        holder.tvName.text = row.name
        holder.tvAmount.text = if (Settings.get(context).hideAmount) "••••" else AmountUtils.grouped(row.amount)
        holder.tvAmount.setTextColor(
            DetailFormat.amountColor(context, detailType, 0, false)
        )
        val expense = detailType != DetailEntity.TYPE_INCOME
        val colors = ChartStyles.pieColors(context, expense == Settings.get(context).amountColorRed)
        val tint = colors[minOf(position, pieItemMaxCount, colors.lastIndex)]
        holder.progressBar.progressTintList = ColorStateList.valueOf(tint)
        holder.progressBar.progress = (percent / 100 * holder.progressBar.max).roundToInt()
        holder.tvPercent.text = String.format(Locale.getDefault(), "%.2f%%", percent)
        holder.tvCount.text = context.getString(R.string.chart_item_count, row.count)
        if (hideCount) {
            // 原版 itemViewType 3（标签）：右列显示「N笔」，不再显示占比与笔数
            holder.tvPercent.text = context.getString(R.string.chart_item_count_tag, row.count)
            holder.tvCount.visibility = View.GONE
        } else {
            holder.tvCount.visibility = View.VISIBLE
        }
        holder.tvPercent.setTextColor(
            MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0)
        )
        bindIcon(holder.imgIcon, row)
        holder.itemView.setOnClickListener { onClick(row) }
    }

    private fun bindIcon(view: ImageView, row: ChartGroup) {
        val context = view.context
        val detail = row.sample
        view.background = null
        view.setPadding(0, 0, 0, 0)
        view.imageTintList = null
        view.setImageDrawable(null)
        when (dimension) {
            ChartDimension.ITEM_TYPE -> {
                val sub = detail?.itemTypeId?.let { subCategories[it] }
                if (sub != null) {
                    ManageIcons.applySubCategory(view, sub)
                } else {
                    view.setPadding(
                        dp(context, 8f), dp(context, 8f), dp(context, 8f), dp(context, 8f)
                    )
                    view.setImageResource(dev.shoreninth.rine.core.util.CategoryIcon.of(null))
                }
            }

            ChartDimension.TYPE -> {
                val category = detail?.typeId?.let { categories[it] }
                if (category != null) {
                    ManageIcons.applyCategory(view, category)
                } else {
                    view.setPadding(
                        dp(context, 8f), dp(context, 8f), dp(context, 8f), dp(context, 8f)
                    )
                    view.setImageResource(dev.shoreninth.rine.core.util.CategoryIcon.of(null))
                }
            }

            ChartDimension.ACCOUNT -> {
                val account = detail?.accountId?.let { accounts[it] }
                AccountIconBinder.bind(view, account)
            }

            ChartDimension.MEMBER -> {
                // 角色维度按组名反查成员（样本明细里可能挂着多个角色）
                val member = members.values.firstOrNull { it.name == row.name }
                if (member != null) {
                    ManageIcons.applyMember(view, member.icon)
                } else {
                    view.setImageResource(R.drawable.bg_circle)
                }
            }

            ChartDimension.SHOP -> {
                // 商家维度按组名反查商家，才能拿到商家自己的图标
                val shop = shops.values.firstOrNull { it.name == row.name }
                if (shop != null && !CategoryIconBinder.bind(view, shop.icon)) {
                    view.setPadding(
                        dp(context, 8f), dp(context, 8f), dp(context, 8f), dp(context, 8f)
                    )
                    view.setImageResource(dev.shoreninth.rine.core.util.CategoryIcon.of(null))
                }
            }

            ChartDimension.TAG -> {
                // 原版标签行用「首字文字圆」，底色取标签自己的颜色（TagEntity.color）
                val tagName = row.name
                val tag = tags.values.firstOrNull { it.name == tagName }
                val color = dev.shoreninth.rine.manage.ManageColors.tagColor(context, tag?.color ?: 0)
                view.setImageDrawable(
                    TextTileDrawable(
                        color,
                        tagName.take(1),
                        android.graphics.Color.WHITE,
                        13.5f,
                        context.resources.getDimensionPixelSize(R.dimen.icon_bg_size)
                    )
                )
                view.setPadding(0, 0, 0, 0)
                view.background = null
            }
        }
    }

    private fun dp(context: android.content.Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt()

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val imgIcon: ImageView = view.findViewById(R.id.img_icon)
        val tvName: TextView = view.findViewById(R.id.tv_name)
        val tvAmount: TextView = view.findViewById(R.id.tv_amount)
        val tvCount: TextView = view.findViewById(R.id.tv_count)
        val tvPercent: TextView = view.findViewById(R.id.tv_percent)
        val progressBar: ProgressBar = view.findViewById(R.id.progress_bar)
    }
}
