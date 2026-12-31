package dev.shoreninth.rine.main.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.DayGroup
import dev.shoreninth.rine.databinding.DetailListItemBinding
import dev.shoreninth.rine.databinding.MainHomeDayHeaderBinding
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.DetailRowRenderer

/** 首页明细列表：日分组标题 + 明细行。 */
class HomeDayAdapter(
    private val onClick: (DetailEntity) -> Unit,
    private val onLongClick: (DetailEntity) -> Unit,
    private val onHeaderClick: (DayGroup) -> Unit = {}
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    /** 明细行渲染器（与原版一样，首页与明细列表共用同一套渲染逻辑）。 */
    private val renderer = DetailRowRenderer(showDate = true)

    /** 账户 id → 名称，用于明细行显示账户名。 */
    var accountNames: Map<Long, String>
        get() = renderer.accountNames
        set(value) {
            renderer.accountNames = value
            notifyDataSetChanged()
        }

    /** 二级分类 id → 图标 key。 */
    var subCategoryIcons: Map<Long, String?>
        get() = renderer.subCategoryIcons
        set(value) {
            renderer.subCategoryIcons = value
        }

    /** 二级分类 id → tint 色板序号。 */
    var subCategoryTints: Map<Long, Int>
        get() = renderer.subCategoryTints
        set(value) {
            renderer.subCategoryTints = value
        }

    /** 位置 id → 地址文本（按 location_show_detail 口径选好）。 */
    var locationAddresses: Map<Long, String>
        get() = renderer.locationAddresses
        set(value) {
            renderer.locationAddresses = value
            notifyDataSetChanged()
        }

    private val items = mutableListOf<Item>()

    sealed class Item {
        data class Header(val group: DayGroup) : Item()
        data class Row(val detail: DetailEntity) : Item()
    }

    /**
     * @param limit 首页「最近明细数量」上限。**只截断行，不截断日汇总**——
     *   日汇总头仍按整天合计（原版的日头来自查询结果，不是截断后的列表）。
     */
    fun submit(groups: List<DayGroup>, limit: Int = Int.MAX_VALUE) {
        items.clear()
        var remain = limit
        groups.forEach { g ->
            if (remain <= 0) return@forEach
            items.add(Item.Header(g))
            val take = g.items.take(remain)
            take.forEach { items.add(Item.Row(it)) }
            remain -= take.size
        }
        notifyDataSetChanged()
    }

    /**
     * 首页「最近明细」：原版 loadRecentList（main/home/HomeViewModel.java:166-186）是**扁平列表**，
     * 无日分组头，因此这里只放明细行。图表页仍用 [submit]（带日头的分组版）。
     */
    fun submitDetails(details: List<DetailEntity>, limit: Int = Int.MAX_VALUE) {
        items.clear()
        details.take(limit).forEach { items.add(Item.Row(it)) }
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is Item.Header -> TYPE_HEADER
        is Item.Row -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderHolder(MainHomeDayHeaderBinding.inflate(inflater, parent, false))
        } else {
            RowHolder(DetailListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Header -> (holder as HeaderHolder).bind(item.group)
            is Item.Row -> (holder as RowHolder).bind(item.detail)
        }
    }

    override fun getItemCount(): Int = items.size

    private inner class HeaderHolder(private val binding: MainHomeDayHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(group: DayGroup) {
            binding.root.setOnClickListener { onHeaderClick(group) }
            binding.tvDate.text = DateUtils.dayHeader(group.dayStart).replace("星期", "周")
            // 原版页面级金额恒用千分位（utils.b.g），不受明细行的 itemShowMicrometer 影响
            binding.tvDayExpense.text = AmountUtils.compactGrouped(group.expense)
            binding.tvDayIncome.text = AmountUtils.compactGrouped(group.income)
            // 原版 HomeFragment.java:396/398 用 DetailEntity.q(ctx, 0/1, 0, false)：
            // 日汇总的支出/收入颜色同样跟随「收支配色互换」开关，不能写死红/绿
            val ctx = binding.root.context
            binding.tvDayExpense.setTextColor(
                DetailFormat.amountColor(ctx, DetailEntity.TYPE_SPEEDING, DetailEntity.BX_NONE, false)
            )
            binding.tvDayIncome.setTextColor(
                DetailFormat.amountColor(ctx, DetailEntity.TYPE_INCOME, DetailEntity.BX_NONE, false)
            )
        }
    }

    /**
     * 明细行直接复用 [DetailRowRenderer]。
     *
     * 原版首页列表就是用 `detail/adapter/b` 这同一个渲染器（HomeFragment.java:136-144），
     * 所以第二行内容、标签、角标、图片区都应与明细列表完全一致；此前这里是第二套手写实现，
     * 一旦加了新的行内设置就必须改两处，且容易走样。
     */
    private inner class RowHolder(private val binding: DetailListItemBinding) :
        RecyclerView.ViewHolder(binding.root) {
        init {
            // 外层卡片负责整个最近明细列表的圆角和分隔线。
            (binding.root.layoutParams as ViewGroup.MarginLayoutParams).setMargins(0, 0, 0, 0)
            binding.root.radius = 0f
        }

        fun bind(detail: DetailEntity) {
            renderer.bind(binding, detail)
            binding.root.setOnClickListener { onClick(detail) }
            binding.root.setOnLongClickListener { onLongClick(detail); true }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ROW = 1
    }
}
