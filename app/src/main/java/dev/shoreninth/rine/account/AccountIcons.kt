package dev.shoreninth.rine.account

import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountEntity

/** 图标选择项：key 存进 AccountEntity.icon，res 用于展示。 */
data class AccountIconItem(val key: String, val res: Int)

/**
 * 账户图标映射，对应原版 c3.a.l(AccountEntity, ImageView) / c3.a.k(type, iconRes)：
 * 1. icon 字段是图标 key，命中图标表则用表里的 drawable；
 * 2. 否则用 iconRes（原版银行图标编号，存款/信用/网络账户选机构时写入）；
 * 3. 再否则按账户类型取默认图标。
 */
object AccountIcons {

    private val items: List<AccountIconItem> = listOf(
        AccountIconItem("现金", R.drawable.ic_account_cash),
        AccountIconItem("储蓄卡", R.drawable.ic_account_card),
        AccountIconItem("信用卡", R.drawable.ic_account_card2),
        AccountIconItem("储值卡", R.drawable.ic_account_card3),
        AccountIconItem("网络账户", R.drawable.ic_account_net),
        AccountIconItem("投资账户", R.drawable.ic_account_card4),
        AccountIconItem("虚拟账户", R.drawable.ic_account_cloud),
        AccountIconItem("债务", R.drawable.ic_account_borrow),
        AccountIconItem("加油", R.drawable.ic_account_jiayou),
        AccountIconItem("充电", R.drawable.ic_account_chongdian),
        AccountIconItem("NFC", R.drawable.ic_account_car),
        AccountIconItem("公积金", R.drawable.ic_bank_gjj),
        AccountIconItem("医保", R.drawable.ic_bank_ylbz),
        AccountIconItem("交通联合", R.drawable.ic_bank_jtlh),
        AccountIconItem("中国石油", R.drawable.bank_shiyou),
        AccountIconItem("中国石化", R.drawable.ic_zgsh)
    )

    private val byKey: Map<String, Int> = items.associate { it.key to it.res }

    /** 图标选择弹窗用的列表。 */
    val picker: List<AccountIconItem> get() = items

    /** 默认图标（原版 c3.a.k 的 default 分支）。 */
    fun defaultOfType(type: Int): Int = when (type) {
        AccountEntity.TYPE_CASH -> R.drawable.ic_account_cash
        AccountEntity.TYPE_DEBIT -> R.drawable.ic_account_card
        AccountEntity.TYPE_CREDIT -> R.drawable.ic_account_card2
        AccountEntity.TYPE_NET -> R.drawable.ic_account_net
        AccountEntity.TYPE_INVEST -> R.drawable.ic_account_card4
        AccountEntity.TYPE_STORED -> R.drawable.ic_account_card3
        AccountEntity.TYPE_VIRTUAL -> R.drawable.ic_account_cloud
        AccountEntity.TYPE_BORROW -> R.drawable.ic_account_borrow
        else -> R.drawable.ic_account_custom
    }

    /** 账户实际展示的图标。 */
    fun of(account: AccountEntity): Int {
        val key = account.icon
        if (!key.isNullOrEmpty()) {
            byKey[key]?.let { return it }
        }
        if (account.iconRes != 0) return account.iconRes
        return defaultOfType(account.type)
    }
}
