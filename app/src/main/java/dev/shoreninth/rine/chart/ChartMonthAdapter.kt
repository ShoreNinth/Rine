package dev.shoreninth.rine.chart

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.ChartListMonthItemBinding
import dev.shoreninth.rine.core.util.CategoryCircleIcon
import dev.shoreninth.rine.detail.DetailFormat
import kotlin.math.roundToInt

/**
 * 逐月报表的一行（原版 i3.a 在 ChartListAdapter 里的 TYPE_NORMAL_MONTH=4 分支）。
 *
 * 与原版一致：左侧圆底里是月份数字，主行是「yyyy-MM + 金额 + N笔」，
 * 下面一条进度条表示该月金额占最大月的比例，右侧一列是环比文案（↑/↓ + 百分比）并按涨跌染色。
 *
 * @param start 该账单月的起始时间（含），点击行按这个范围下钻明细
 * @param end   该账单月的结束时间（不含）
 */
data class ChartMonthRow(
    val title: String,
    val amount: Double,
    /** 该月笔数（原版 a.f6815e）。 */
    val count: Int,
    /** 环比文案（原版 a.f6821l）：空串表示不显示；含「↑」红、含「↓」绿。 */
    val ring: String,
    val start: Long,
    val end: Long,
    /** 该行的收支方向（0 支出 / 1 收入），决定金额与进度条颜色。 */
    val detailType: Int,
    /** 月份数字（圆底里的文字，原版就是 calendar.get(2)+1）。 */
    val monthLabel: String
)

/**
 * 逐月列表适配器（原版 ChartListAdapter 的 TYPE_NORMAL_MONTH 分支）。
 *
 * 原版把环图/逐月/收支差都塞在同一个适配器里用 itemViewType 区分；本工程按视图拆成
 * 独立适配器，避免一个类里堆三套绑定逻辑。
 */
class ChartMonthAdapter(
    private val format: (Double) -> String,
    private val onItemClick: (ChartMonthRow) -> Unit
) : RecyclerView.Adapter<ChartMonthAdapter.Holder>() {

    private val items = ArrayList<ChartMonthRow>()
    private var highestAmount = 0.0

    fun submit(rows: List<ChartMonthRow>) {
        items.clear()
        items.addAll(rows)
        highestAmount = rows.maxOfOrNull { it.amount } ?: 0.0
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(
            ChartListMonthItemBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = items[position]
        val context = holder.itemView.context
        val speeding = row.detailType != DetailEntity.TYPE_INCOME
        val red = speeding == Settings.get(context).amountColorRed
        val tint = ContextCompat.getColor(context, if (red) R.color.pie_chart_1 else R.color.pie_chart_7)
        holder.binding.progressBar.apply {
            progressTintList = ColorStateList.valueOf(tint)
            progress = if (highestAmount > 0.0) (row.amount / highestAmount * max).roundToInt() else 0
        }

        holder.binding.tvIcon.text = row.monthLabel
        holder.binding.tvIcon.setTextColor(DetailFormat.amountColor(context, row.detailType, DetailEntity.BX_NONE, false))
        holder.binding.tvIcon.background = circleBackground(context, row.detailType)

        holder.binding.tvName.text = row.title
        holder.binding.tvAmount.text = format(row.amount)
        holder.binding.tvAmount.setTextColor(
            DetailFormat.amountColor(context, row.detailType, DetailEntity.BX_NONE, false)
        )
        holder.binding.tvPercent.text = context.getString(R.string.chart_item_count_tag, row.count)

        holder.binding.tvCount.text = row.ring
        holder.binding.tvCount.setTextColor(
            when {
                row.ring.contains("↑") -> ContextCompat.getColor(context, R.color.amount_red)
                row.ring.contains("↓") -> ContextCompat.getColor(context, R.color.amount_green)
                else -> MaterialColors.getColor(
                    context,
                    com.google.android.material.R.attr.colorOnSurfaceVariant,
                    0x80000000.toInt()
                )
            }
        )
        holder.itemView.setOnClickListener { onItemClick(row) }
    }

    private fun circleBackground(context: Context, detailType: Int) =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(
                CategoryCircleIcon.circleColor(
                    context,
                    detailType,
                    DetailEntity.BX_NONE,
                    false,
                    0
                )
            )
        }

    class Holder(val binding: ChartListMonthItemBinding) :
        RecyclerView.ViewHolder(binding.root)
}
