package dev.shoreninth.rine.account

import android.content.Intent
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.BalanceCard
import dev.shoreninth.rine.ui.LedgerTheme
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.ui.LedgerGroup
import dev.shoreninth.rine.ui.LedgerHolder
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import dev.shoreninth.rine.databinding.AccountFragmentHeaderBinding

/**
 * 账户首页列表（对应原版 AccountExpandListAdapter + AccountFragmentHeaderBinding）：
 * 顶部净资产卡 / 类型分组行 / 账户行。
 *
 * 金额口径与原版一致：分组/账户/净资产卡全部使用千分位（utils.b.e），
 * 隐身时行内金额留空（utils.b 的 hideAmount 分支），不再显示 "****"。
 */
class AccountListAdapter(
    private val onAccountClick: (AccountEntity) -> Unit,
    private val onGroupClick: (AccountGroup) -> Unit,
    private val onEyeClick: () -> Unit,
    /** 长按账户行：返回 true 表示已开始拖动排序。 */
    private val onRowLongClick: (Int) -> Boolean
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    /** 当前账本封面 key（原版 AccountFragment.updateCover 用 book.icon）。 */
    var bookCover: String? = null

    /** 当前账本 useCount == 1，封面文字与原版一致切深色。 */
    var bookTextDark: Boolean = false

    /** 当前账本币种表：账户行金额/副标题非本位币时追加币种代号（原版 utils.b.f）。 */
    var currencyTable: ExtraCurrencyTable? = null

    private sealed class Item {
        object Header : Item()
        class Group(val group: AccountGroup) : Item()
        class Row(val row: AccountRow, val group: AccountGroup) : Item()
    }

    private val items = mutableListOf<Item>()
    private var groups: List<AccountGroup> = emptyList()
    private var summary = AccountSummary()
    private var hideAmount = false

    /** 支付推荐掩码账户 id（原版 AccountFragmentViewModel.mMaskId）。 */
    private var maskId = 0L

    fun submit(
        groups: List<AccountGroup>,
        summary: AccountSummary,
        hideAmount: Boolean,
        maskId: Long
    ) {
        this.summary = summary
        this.hideAmount = hideAmount
        this.maskId = maskId
        this.groups = groups
        items.clear()
        items.add(Item.Header)
        groups.forEach { group ->
            if (group.rows.isEmpty()) return@forEach
            items.add(Item.Group(group))
            if (group.expanded) {
                group.rows.forEach { row ->
                    items.add(Item.Row(row, group))
                }
            }
        }
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is Item.Header -> TYPE_HEADER
        is Item.Group -> TYPE_GROUP
        is Item.Row -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_GROUP, TYPE_ROW -> LedgerHolder(parent)
            else -> HeaderHolder(AccountFragmentHeaderBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is Item.Header -> (holder as HeaderHolder).bind()
            is Item.Group -> {
                val group = item.group
                val expanded = group.expanded
                val total = amount(holder.itemView.context, group.sum)
                (holder as LedgerHolder).bind {
                    LedgerGroup(group.name, group.count, expanded, total) { onGroupClick(group) }
                }
            }
            is Item.Row -> {
                val account = item.row.account
                val hidden = hideAmount
                val masked = account.id == maskId
                val code = currencyTable?.codeSuffix(account.currency).orEmpty()
                val balance = amount(holder.itemView.context, item.row.balance, code)
                (holder as LedgerHolder).bind {
                    AccountCard(item.row, balance, code, hidden, masked, onClick = { onAccountClick(account) },
                        onLongClick = {
                            val index = holder.bindingAdapterPosition
                            if (index != RecyclerView.NO_POSITION) onRowLongClick(index)
                        })
                }
            }
        }
    }

    override fun getItemCount(): Int = items.size

    // ---------------- 拖动排序（原版 f0.java + base.adapter.a） ----------------

    /** 当前位置所属分组；不是账户行时返回 null。 */
    fun rowGroupAt(position: Int): AccountGroup? =
        (items.getOrNull(position) as? Item.Row)?.group

    /** 拖动结束后的分组快照（顺序即界面顺序）。 */
    fun groupsSnapshot(): List<AccountGroup> = groups

    /** 同组账户行互换（原版只允许同一分组内排序）。 */
    fun moveRow(from: Int, to: Int): Boolean {
        if (from == to) return false
        val fromItem = items.getOrNull(from) as? Item.Row ?: return false
        val toItem = items.getOrNull(to) as? Item.Row ?: return false
        if (fromItem.group !== toItem.group) return false
        val group = fromItem.group
        val rows = group.rows
        val fromRow = rows.indexOfFirst { it === fromItem.row }
        val toRow = rows.indexOfFirst { it === toItem.row }
        if (fromRow < 0 || toRow < 0) return false
        java.util.Collections.swap(rows, fromRow, toRow)
        java.util.Collections.swap(items, from, to)
        notifyItemMoved(from, to)
        return true
    }

    // ---------------- 金额与颜色 ----------------

    /** 行内/分组金额：隐身时留空（原版 b.java:42-47 / a.java:38-39），否则千分位；可带币种后缀。 */
    private fun amount(context: android.content.Context, value: Double, currencyCode: String = ""): String {
        if (hideAmount) return ""
        val code = currencyCode.trim().takeIf { it.isNotEmpty() }
        return AmountUtils.withCurrency(AmountUtils.grouped(value), code)
    }

    private fun color(view: View, attr: Int): Int =
        MaterialColors.getColor(view, attr, Color.BLACK)

    // ---------------- ViewHolder ----------------

    private inner class HeaderHolder(
        private val binding: AccountFragmentHeaderBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind() {
            val context = binding.root.context
            // 待报销卡（原版 account_fragment_header 的 card_bx）：
            // 开关打开且确有待报销笔数才显示；金额颜色随「待报销计入净资产」变化
            val settings = dev.shoreninth.rine.core.Settings.get(context)
            val bxCount = summary.bxCount
            val showBx = settings.bxShow && bxCount > 0
            binding.cardBx.root.visibility = if (showBx) View.VISIBLE else View.GONE
            if (showBx) {
                binding.cardBx.tvName.setText(R.string.bx_wait)
                binding.cardBx.tvCount.text = "($bxCount)"
                // 原版 AccountFragment.java:241-243：隐身时待报销卡金额留空（净资产卡仍是 ****）
                binding.cardBx.tvAmount.text =
                    if (hideAmount) "" else AmountUtils.grouped(summary.bxAmount)
                binding.cardBx.tvAmount.setTextColor(
                    color(binding.root, if (settings.bxInclude) R.attr.colorOnSurface else R.attr.colorOutline)
                )
                // 原版 account/e0.java case 2：带 init=true 打开待报销页；长按 account/r.java 进待报销设置
                binding.cardBx.root.setOnClickListener {
                    context.startActivity(
                        Intent(context, dev.shoreninth.rine.bx.BxActivity::class.java)
                            .putExtra("init", true)
                    )
                }
                binding.cardBx.root.setOnLongClickListener {
                    context.startActivity(
                        Intent(context, dev.shoreninth.rine.setting.BxSettingActivity::class.java)
                    )
                    true
                }
            }

            val current = summary
            val hidden = hideAmount
            val cover = bookCover
            val darkText = bookTextDark
            val values = listOf(
                R.string.account_balance to current.net,
                R.string.account_sum to current.total,
                R.string.account_borrow to current.debt
            ).map { (label, value) -> context.getString(label) to if (hidden) "••••" else amount(context, value) }
            binding.cardTop.setContent {
                LedgerTheme {
                    BalanceCard(values, hidden, onEyeClick, onOpen = {
                        if (settings.clickCoverToBook && !settings.hideBookBar) {
                            context.startActivity(dev.shoreninth.rine.manage.BookManageActivity.create(context))
                        } else onEyeClick()
                    }, cover = cover, darkText = darkText, artwork = R.drawable.oentap_savings)
                }
            }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_GROUP = 1
        private const val TYPE_ROW = 2
    }
}
