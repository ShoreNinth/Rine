package dev.shoreninth.rine.budget

import dev.shoreninth.rine.detail.extra.InstallmentPlanner
import dev.shoreninth.rine.detail.extra.InstallmentCustomCodec
import dev.shoreninth.rine.core.util.AmountUtils
import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.budget.cycle.CycleSchedule
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.CategoryIcon
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.ui.LedgerGroup
import dev.shoreninth.rine.ui.LedgerHolder
import dev.shoreninth.rine.databinding.CycleListItemBinding

/** 周期记账列表的一行。 */
sealed class CycleRow {
    data class GroupRow(val title: String, val count: Int, val expanded: Boolean) : CycleRow()
    data class ItemRow(
        val cycle: CycleEntity,
        val template: CycleDetailModel?,
        val itemTypeName: String,
        val accountName: String,
        /** 所属分组 key（拖动排序只允许同组内互换） */
        val groupKey: String = ""
    ) : CycleRow()
}

/**
 * 周期记账列表适配器（原版 setting/cycle/CycleActivity.CycleAdapter）。
 *
 * 行结构：分组标题（cycle_list_group）→ 任务卡（cycle_list_item）。
 * 分组为「进行中 / 已结束」（原版 CycleViewModel.postValue）。
 */
class CycleListAdapter(private val callbacks: Callbacks) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    interface Callbacks {
        fun onGroupClick(row: CycleRow.GroupRow)
        fun onItemClick(row: CycleRow.ItemRow)
        fun onItemLongClick(row: CycleRow.ItemRow)
        fun onPauseClick(row: CycleRow.ItemRow)
        /** 按住右上角排序把手，开始拖动 */
        fun onDragStart(holder: RecyclerView.ViewHolder)
    }

    private val rows = mutableListOf<CycleRow>()

    /** 排序模式（原版 CycleViewModel.mSortMode）：进入后每行显示排序把手。 */
    private var sortMode = false

    fun submit(list: List<CycleRow>) {
        rows.clear()
        rows.addAll(list)
        notifyDataSetChanged()
    }

    fun setSortMode(enabled: Boolean) {
        if (sortMode == enabled) return
        sortMode = enabled
        notifyDataSetChanged()
    }

    fun isSortMode(): Boolean = sortMode

    fun rowAt(position: Int): CycleRow? = rows.getOrNull(position)

    /** 拖动排序：只允许同一分组内的任务互换（原版 setting/cycle/g.java）。返回分组 key。 */
    fun moveItem(from: Int, to: Int): String? {
        val source = rows.getOrNull(from) as? CycleRow.ItemRow ?: return null
        val target = rows.getOrNull(to) as? CycleRow.ItemRow ?: return null
        if (source.groupKey != target.groupKey) return null
        // 原版 setting/cycle/g.java：交换两项 order，再把整组落库
        val order = source.cycle.order
        source.cycle.order = target.cycle.order
        target.cycle.order = order
        rows.add(to, rows.removeAt(from))
        notifyItemMoved(from, to)
        return source.groupKey
    }

    /** 某分组当前（拖动后）的任务顺序，用于落库。 */
    fun itemsOfGroup(groupKey: String): List<CycleEntity> =
        rows.filterIsInstance<CycleRow.ItemRow>()
            .filter { it.groupKey == groupKey }
            .map { it.cycle }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is CycleRow.GroupRow -> TYPE_GROUP
        is CycleRow.ItemRow -> TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_GROUP) {
            LedgerHolder(parent)
        } else {
            ItemHolder(CycleListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is CycleRow.GroupRow -> (holder as LedgerHolder).bind {
                LedgerGroup(row.title, row.count, row.expanded) { callbacks.onGroupClick(row) }
            }
            is CycleRow.ItemRow -> (holder as ItemHolder).bind(row)
        }
    }

    private inner class ItemHolder(private val binding: CycleListItemBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(row: CycleRow.ItemRow) {
            val context = binding.root.context
            val cycle = row.cycle
            val template = row.template
            val settings = Settings.get(context)
            val installment = CycleSchedule.isInstallment(cycle)

            binding.imgIcon.setImageResource(CategoryIcon.ofSubItem(row.itemTypeName))
            binding.tvName.text = if (row.itemTypeName.isNotEmpty()) {
                row.itemTypeName
            } else {
                context.getString(R.string.cycle_add_cycle)
            }

            val amount = template?.let { if (it.currencyAmount != 0.0) it.currencyAmount else it.amount } ?: 0.0
            val detailType = template?.detailType ?: 0
            binding.tvAmount.text = DetailFormat.amount(
                amount, detailType, settings.amountCompact, settings.hideAmount
            )
            binding.tvAmount.setTextColor(
                DetailFormat.amountColor(context, detailType, template?.bx ?: 0, template?.isNotInclude ?: false)
            )

            binding.tvInstallment.setText(
                if (installment) R.string.cycle_installment else R.string.cycle_normal
            )
            binding.tvBx.visibility = if (template?.bx == 1) View.VISIBLE else View.GONE
            binding.tvAccount.text = row.accountName

            bindStatus(context, cycle, template)
            // 原版 CycleActivity：只有进入排序模式后每行才显示排序把手
            binding.imgSort.visibility = if (sortMode) View.VISIBLE else View.GONE
            binding.imgSort.text = context.getString(R.string.home_order_setting_tip)
            binding.imgSort.setOnLongClickListener {
                if (!sortMode) return@setOnLongClickListener false
                callbacks.onDragStart(this)
                true
            }

            binding.root.setOnClickListener { callbacks.onItemClick(row) }
            binding.root.setOnLongClickListener {
                if (sortMode) return@setOnLongClickListener true
                callbacks.onItemLongClick(row)
                true
            }
            binding.tvPlay.setOnClickListener { callbacks.onPauseClick(row) }
        }

        private fun bindStatus(context: Context, cycle: CycleEntity, template: CycleDetailModel?) {
            val installment = CycleSchedule.isInstallment(cycle)
            val finished = CycleSchedule.isFinished(cycle)

            if (cycle.error) {
                binding.tvPlay.visibility = View.INVISIBLE
                binding.imgState.visibility = View.GONE
                binding.tvDate.text = if (cycle.errorMsg.isNullOrEmpty()) {
                    context.getString(R.string.cycle_error)
                } else {
                    cycle.errorMsg
                }
                binding.tvInfo.text = infoText(context, cycle)
                applyColor(context, COLOR_ERROR)
                return
            }
            if (finished) {
                binding.tvPlay.visibility = View.INVISIBLE
                binding.imgState.visibility = View.GONE
                binding.tvDate.setText(
                    if (installment) R.string.cycle_stop_installment else R.string.cycle_stop
                )
                binding.tvInfo.text = infoText(context, cycle)
                applyColor(context, COLOR_NORMAL)
                return
            }

            binding.tvPlay.visibility = View.VISIBLE
            binding.imgState.visibility = View.VISIBLE
            if (cycle.isPause) {
                binding.tvPlay.setText(R.string.cycle_pause)
                binding.imgState.setImageResource(R.drawable.ic_cycle_play)
            } else {
                binding.tvPlay.setText(R.string.cycle_play)
                binding.imgState.setImageResource(R.drawable.ic_cycle_pause)
            }

            binding.tvDate.text = statusText(context, cycle, template, installment)
            binding.tvInfo.text = infoText(context, cycle)
            applyColor(context, if (cycle.isPause) COLOR_NORMAL else COLOR_PRIMARY)
        }

        /** 下次生成时间文案（原版 CycleActivity.bindChildHolder 的 tvDate 分支）。 */
        private fun statusText(
            context: Context,
            cycle: CycleEntity,
            template: CycleDetailModel?,
            installment: Boolean
        ): String {
            val now = System.currentTimeMillis()
            if (cycle.nextCreateTime < now) {
                return context.getString(R.string.cycle_info3)
            }
            val days = CycleSchedule.dayDiff(now, cycle.nextCreateTime)
            if (installment) {
                if (cycle.isPause) return context.getString(R.string.cycle_installment_date_info_pause)
                val plan = InstallmentPlanner.generate(cycle, template, InstallmentCustomCodec.fromJson(cycle.customList))
                val next = plan.getOrNull(cycle.addCount) ?: return context.getString(R.string.cycle_stop_installment)
                val amount = if (Settings.get(context).hideAmount) DetailFormat.HIDE_TEXT else AmountUtils.grouped(next.total)
                val res = if (cycle.cycleType == CycleEntity.KIND_BILL_INSTALLMENT) {
                    R.string.cycle_installment_date_info2
                } else {
                    R.string.cycle_installment_date_info
                }
                return context.getString(res, days, amount)
            }
            val frequency = if (cycle.type == CycleEntity.CUSTOM) {
                context.getString(R.string.cycle_end_custom, cycle.num)
            } else {
                val array = context.resources.getStringArray(R.array.cycle_type)
                val index = CycleSchedule.frequencyIndex(cycle).coerceIn(0, array.size - 1)
                array[index]
            }
            if (cycle.isPause) {
                return context.getString(R.string.cycle_info2_pause, frequency)
            }
            return context.getString(R.string.cycle_info2, frequency, days, actionText(context, cycle, template))
        }

        private fun actionText(context: Context, cycle: CycleEntity, template: CycleDetailModel?): String {
            if (cycle.cycleType == CycleEntity.KIND_FAMILY) return "重置余额"
            val amount = template?.let { if (it.currencyAmount != 0.0) it.currencyAmount else it.amount } ?: 0.0
            val detailType = template?.detailType ?: 0
            val text = dev.shoreninth.rine.core.util.AmountUtils.grouped(amount)
            return when (detailType) {
                0 -> "支出" + text
                1 -> "收入" + text
                else -> ""
            }
        }

        /** 已执行次数 + 结束条件（原版 CycleEntity.b(context) + endText）。 */
        private fun infoText(context: Context, cycle: CycleEntity): String {
            val installment = CycleSchedule.isInstallment(cycle)
            val base = if (installment) {
                context.getString(R.string.cycle_installment_info, cycle.addCount)
            } else {
                context.getString(R.string.cycle_info, cycle.addCount)
            }
            val end = when (cycle.endMode) {
                CycleEntity.END_COUNT -> {
                    val remain = (cycle.executeCount - cycle.addCount).coerceAtLeast(0)
                    if (installment) {
                        context.getString(R.string.cycle_end_count_last_installment, remain)
                    } else {
                        context.getString(R.string.cycle_end_count_last, remain)
                    }
                }
                CycleEntity.END_DATE -> context.getString(
                    R.string.cycle_end_date,
                    DetailFormat.dayText(cycle.endTime, false)
                )
                else -> null
            }
            return if (end == null) base else base + "，" + end
        }

        private fun applyColor(context: Context, color: Int) {
            val tint = ContextCompat.getColor(context, color)
            binding.tvDate.setTextColor(tint)
            binding.tvInfo.setTextColor(tint)
            binding.tvDate.compoundDrawableTintList = ColorStateList.valueOf(tint)
            binding.tvInfo.compoundDrawableTintList = ColorStateList.valueOf(tint)
        }
    }

    companion object {
        private const val TYPE_GROUP = 0
        private const val TYPE_ITEM = 1

        private val COLOR_PRIMARY = R.color.md_theme_primary
        private val COLOR_NORMAL = R.color.md_theme_onSurfaceVariant
        private val COLOR_ERROR = R.color.md_theme_error
    }
}
