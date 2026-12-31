package dev.shoreninth.rine.extra

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.UiUtils
import dev.shoreninth.rine.core.widget.CardCorners
import dev.shoreninth.rine.databinding.AccountIconListItemBinding
import dev.shoreninth.rine.databinding.AccountListActivityHeaderBinding
import dev.shoreninth.rine.databinding.AccountListGroupBinding
import dev.shoreninth.rine.databinding.AccountManageListItemBinding
import dev.shoreninth.rine.databinding.AccountSortGroupListItemBinding
import dev.shoreninth.rine.databinding.AccountSortTipBinding
import dev.shoreninth.rine.databinding.DetailIconListGroupItemBinding

/** 账户分组（[type] = 账户类型，-1 表示「隐藏账户」分组）。 */
data class ExtraAccountGroup(
    val type: Int,
    val name: String,
    val rows: List<ExtraAccountRow>,
    var expanded: Boolean = true
)

/** 账户分组视图的公共金额格式化：隐身留空（原版 b.java/a.java），否则千分位（原版 utils.b.e）。 */
internal fun amountText(view: View, amount: Double, hide: Boolean): String {
    if (hide) return ""
    return AmountUtils.grouped(amount)
}

/**
 * 账户列表（隐藏账户 / 账户选择），布局：account_list_activity_header + account_list_group +
 * account_manage_list_item，对应原版 AccountListAdapter + AccountExpandListAdapter。
 */
class ExtraAccountListAdapter(
    private val onClick: (ExtraAccountRow) -> Unit,
    private val onGroupClick: ((ExtraAccountGroup) -> Unit)?
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class Line {
        object Header : Line()
        class Group(val group: ExtraAccountGroup) : Line()
        class Row(
            val row: ExtraAccountRow,
            val group: ExtraAccountGroup,
            val isLastInGroup: Boolean
        ) : Line()
    }

    private val lines = mutableListOf<Line>()
    private var headerText = ""
    private var hideAmount = false

    fun submit(groups: List<ExtraAccountGroup>, headerText: String, hideAmount: Boolean) {
        this.headerText = headerText
        this.hideAmount = hideAmount
        lines.clear()
        lines.add(Line.Header)
        groups.forEach { group ->
            if (group.rows.isEmpty()) return@forEach
            lines.add(Line.Group(group))
            if (group.expanded) {
                group.rows.forEachIndexed { index, row ->
                    lines.add(Line.Row(row, group, index == group.rows.lastIndex))
                }
            }
        }
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (lines[position]) {
        is Line.Header -> TYPE_HEADER
        is Line.Group -> TYPE_GROUP
        is Line.Row -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_HEADER -> HeaderHolder(AccountListActivityHeaderBinding.inflate(inflater, parent, false))
            TYPE_GROUP -> GroupHolder(AccountListGroupBinding.inflate(inflater, parent, false))
            else -> RowHolder(AccountManageListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val line = lines[position]) {
            is Line.Header -> (holder as HeaderHolder).bind()
            is Line.Group -> (holder as GroupHolder).bind(line.group)
            is Line.Row -> (holder as RowHolder).bind(line.row, line.isLastInGroup)
        }
    }

    override fun getItemCount(): Int = lines.size

    private inner class HeaderHolder(
        private val binding: AccountListActivityHeaderBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind() {
            binding.tvPreview.text = headerText
        }
    }

    private inner class GroupHolder(
        private val binding: AccountListGroupBinding
    ) : RecyclerView.ViewHolder(binding.card) {
        fun bind(group: ExtraAccountGroup) {
            binding.tvName.text = group.name
            // 原版 account/adapter/a.java:48：展开时为空，收起才显示条数
            binding.tvCount.text = if (group.expanded) "" else "(" + group.rows.size + ")"
            binding.tvAmount.text = amountText(binding.card, AccountRepositorySum.of(group.rows), hideAmount)
            binding.imgArrow.setImageResource(
                if (group.expanded) R.drawable.ic_group_arrow_bottom else R.drawable.ic_group_arrow_right
            )
            CardCorners.groupCard(binding.card, group.expanded)
            // 原版隐藏账户页只注册子项点击，组头不可折叠；普通账户页仍可折叠。
            binding.card.isClickable = onGroupClick != null
            binding.card.setOnClickListener(
                onGroupClick?.let { click -> { _: android.view.View -> click(group) } }
            )
        }
    }

    private inner class RowHolder(
        private val binding: AccountManageListItemBinding
    ) : RecyclerView.ViewHolder(binding.card) {
        fun bind(row: ExtraAccountRow, isLastInGroup: Boolean) {
            val account = row.account
            AccountIconBinder.bind(binding.imgIcon, account)
            binding.tvName.text = account.name
            binding.tvRemark.text = account.remark.orEmpty()
            binding.tvRemark.visibility = if (account.remark.isNullOrEmpty()) View.GONE else View.VISIBLE
            binding.tvSubName.visibility = View.GONE
            binding.tvAccount.visibility = View.GONE
            binding.imgSort.visibility = View.GONE
            binding.tvPayMask.visibility = View.GONE
            binding.tvCreditFee.visibility = View.GONE
            binding.tvAmount.text = amountText(binding.card, row.balance, hideAmount)
            CardCorners.rowCard(binding.card, isLastInGroup)
            binding.card.setOnClickListener { onClick(row) }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_GROUP = 1
        private const val TYPE_ROW = 2
    }
}

/** 分组金额合计（只累加计入净资产的账户）。 */
internal object AccountRepositorySum {
    fun of(rows: List<ExtraAccountRow>): Double =
        dev.shoreninth.rine.account.AccountRepository.round(
            rows.filter { it.account.isRecordNetAssets }.sumOf { it.balance }
        )
}

/**
 * 自定义账户顺序（AccountSortActivity），布局：account_manage_list_item（显示拖动把手）
 * + account_sort_tip，对应原版 AccountListAdapter.setShowSortButton(true, listener)。
 */
class ExtraAccountSortAdapter(
    private val onClick: (ExtraAccountRow) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class Line {
        class Group(val type: Int, val name: String, val count: Int) : Line()
        class Row(val row: ExtraAccountRow, val type: Int) : Line()
        object Tip : Line()
    }

    private val lines = mutableListOf<Line>()

    /** 拖动把手被按下时回调（Activity 里调 ItemTouchHelper.startDrag）。 */
    var onHandleTouch: ((RecyclerView.ViewHolder) -> Unit)? = null

    fun submit(groups: List<ExtraAccountGroup>) {
        lines.clear()
        groups.forEach { group ->
            lines.add(Line.Group(group.type, group.name, group.rows.size))
            group.rows.forEach { lines.add(Line.Row(it, group.type)) }
        }
        lines.add(Line.Tip)
        notifyDataSetChanged()
    }

    fun hasAccounts(): Boolean = lines.any { it is Line.Row }

    /** 该位置是否可拖动（只有账户行可拖，分组标题与提示行不可拖）。 */
    fun canDrag(position: Int): Boolean = lines.getOrNull(position) is Line.Row

    /** 拖动交换：只允许同一分组内移动。 */
    fun moveRow(from: Int, to: Int): Boolean {
        val source = lines.getOrNull(from) as? Line.Row ?: return false
        val target = lines.getOrNull(to) as? Line.Row ?: return false
        if (source.type != target.type) return false
        lines.removeAt(from)
        lines.add(to, source)
        notifyItemMoved(from, to)
        return true
    }

    /** 拖动结束后的账户顺序（按分组、组内按行序展平）。 */
    fun orderedAccounts(): List<ExtraAccountRow> =
        lines.filterIsInstance<Line.Row>().map { it.row }

    override fun getItemViewType(position: Int): Int = when (lines[position]) {
        is Line.Group -> TYPE_GROUP
        is Line.Row -> TYPE_ROW
        else -> TYPE_TIP
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_GROUP -> GroupHolder(TextView(parent.context, null, 0, R.style.Text_Category).apply {
                val pad = UiUtils.dp(parent.context, 8f)
                setPadding(pad, pad, pad, pad)
                gravity = Gravity.CENTER_VERTICAL
            })
            TYPE_ROW -> RowHolder(AccountManageListItemBinding.inflate(inflater, parent, false))
            else -> TipHolder(AccountSortTipBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val line = lines[position]) {
            is Line.Group -> (holder as GroupHolder).bind(line)
            is Line.Row -> (holder as RowHolder).bind(line)
            else -> Unit
        }
    }

    override fun getItemCount(): Int = lines.size

    private class GroupHolder(private val view: TextView) : RecyclerView.ViewHolder(view) {
        fun bind(line: Line.Group) {
            view.text = line.name + " (" + line.count + ")"
        }
    }

    private inner class RowHolder(
        private val binding: AccountManageListItemBinding
    ) : RecyclerView.ViewHolder(binding.card) {
        fun bind(line: Line.Row) {
            val account = line.row.account
            AccountIconBinder.bind(binding.imgIcon, account)
            binding.tvName.text = account.name
            binding.tvRemark.text = account.remark.orEmpty()
            binding.tvRemark.visibility = if (account.remark.isNullOrEmpty()) View.GONE else View.VISIBLE
            binding.tvSubName.visibility = View.GONE
            binding.tvAccount.visibility = View.GONE
            binding.tvPayMask.visibility = View.GONE
            binding.tvCreditFee.visibility = View.GONE
            binding.tvAmount.text = amountText(binding.card, line.row.balance, false)
            binding.imgSort.visibility = View.VISIBLE
            binding.imgSort.setOnTouchListener { _, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                    onHandleTouch?.invoke(this)
                }
                false
            }
            binding.card.setOnClickListener { onClick(line.row) }
        }
    }

    private class TipHolder(binding: AccountSortTipBinding) : RecyclerView.ViewHolder(binding.root)

    companion object {
        private const val TYPE_GROUP = 0
        private const val TYPE_ROW = 1
        private const val TYPE_TIP = 2
    }
}

/**
 * 账户类型排序（AccountGroupSortActivity），布局：account_sort_group_list_item + account_sort_tip。
 */
class ExtraGroupSortAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class Line {
        class Row(val type: Int, var name: String, val icon: Int) : Line()
        object Tip : Line()
    }

    private val lines = mutableListOf<Line>()

    var onHandleTouch: ((RecyclerView.ViewHolder) -> Unit)? = null

    fun submit(groups: List<Pair<Int, String>>) {
        lines.clear()
        groups.forEach { (type, name) ->
            lines.add(Line.Row(type, name, ExtraAccountTypes.groupIcon(type)))
        }
        lines.add(Line.Tip)
        notifyDataSetChanged()
    }

    fun moveRow(from: Int, to: Int): Boolean {
        val source = lines.getOrNull(from) as? Line.Row ?: return false
        if (lines.getOrNull(to) !is Line.Row) return false
        lines.removeAt(from)
        lines.add(to, source)
        notifyItemMoved(from, to)
        return true
    }

    fun orderedTypes(): List<Int> = lines.filterIsInstance<Line.Row>().map { it.type }

    /** 该位置是否可拖动（只有类型行可拖）。 */
    fun canDrag(position: Int): Boolean = lines.getOrNull(position) is Line.Row

    override fun getItemViewType(position: Int): Int =
        if (lines[position] is Line.Row) TYPE_ROW else TYPE_TIP

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_ROW) {
            RowHolder(AccountSortGroupListItemBinding.inflate(inflater, parent, false))
        } else {
            TipHolder(AccountSortTipBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val line = lines[position]
        if (line is Line.Row && holder is RowHolder) holder.bind(line)
    }

    override fun getItemCount(): Int = lines.size

    private inner class RowHolder(
        private val binding: AccountSortGroupListItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(line: Line.Row) {
            binding.imgIcon.setImageResource(line.icon)
            binding.tvName.text = line.name
            binding.imgSort.setOnTouchListener { _, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                    onHandleTouch?.invoke(this)
                }
                false
            }
        }
    }

    private class TipHolder(binding: AccountSortTipBinding) : RecyclerView.ViewHolder(binding.root)

    companion object {
        private const val TYPE_ROW = 0
        private const val TYPE_TIP = 1
    }
}

/**
 * 账户图标选择（AccountIconActivity），布局：detail_icon_list_group_item（分组标题）
 * + account_icon_list_item（图标）。
 */
class ExtraIconAdapter(
    private val groups: List<ExtraIconGroup>,
    private val onClick: (ExtraIcon) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class Line {
        class Title(val name: String) : Line()
        class Icon(val icon: ExtraIcon) : Line()
    }

    private val lines = mutableListOf<Line>().apply {
        groups.forEach { group ->
            if (group.icons.isEmpty()) return@forEach
            add(Line.Title(group.name))
            group.icons.forEach { add(Line.Icon(it)) }
        }
    }

    fun isTitle(position: Int): Boolean = lines.getOrNull(position) is Line.Title

    override fun getItemViewType(position: Int): Int =
        if (lines[position] is Line.Title) TYPE_TITLE else TYPE_ICON

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_TITLE) {
            TitleHolder(DetailIconListGroupItemBinding.inflate(inflater, parent, false))
        } else {
            IconHolder(AccountIconListItemBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val line = lines[position]) {
            is Line.Title -> (holder as TitleHolder).bind(line)
            is Line.Icon -> (holder as IconHolder).bind(line)
        }
    }

    override fun getItemCount(): Int = lines.size

    private class TitleHolder(
        private val binding: DetailIconListGroupItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(line: Line.Title) {
            binding.tvName.text = line.name
        }
    }

    private inner class IconHolder(
        private val binding: AccountIconListItemBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(line: Line.Icon) {
            val key = line.icon.key
            if (key == ExtraAccountIcons.BUTTON_MORE) {
                com.bumptech.glide.Glide.with(binding.imgIcon).clear(binding.imgIcon)
                binding.imgIcon.setImageResource(line.icon.res)
                binding.tvName.visibility = View.GONE
            } else {
                val file = AccountIconBinder.resolveImageFile(binding.root.context, key)
                if (file != null) {
                    val round = dev.shoreninth.rine.core.Settings.get(binding.root.context).roundAccountIcon
                    com.bumptech.glide.Glide.with(binding.imgIcon)
                        .load(file)
                        .transform(
                            if (round) com.bumptech.glide.load.resource.bitmap.CircleCrop()
                            else com.bumptech.glide.load.resource.bitmap.CenterCrop()
                        )
                        .into(binding.imgIcon)
                    binding.tvName.visibility = View.GONE
                } else {
                    com.bumptech.glide.Glide.with(binding.imgIcon).clear(binding.imgIcon)
                    binding.imgIcon.setImageResource(line.icon.res)
                    binding.tvName.visibility = View.VISIBLE
                    binding.tvName.text = key
                }
            }
            binding.root.setOnClickListener { onClick(line.icon) }
        }
    }

    companion object {
        private const val TYPE_TITLE = 0
        private const val TYPE_ICON = 1
    }
}
