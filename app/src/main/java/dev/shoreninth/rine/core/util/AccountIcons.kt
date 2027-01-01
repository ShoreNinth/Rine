package dev.shoreninth.rine.core.util

import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountEntity

/** 账户图标映射（原版账户 icon 字段 → drawable）。 */
object AccountIcons {

    fun of(account: AccountEntity?): Int {
        if (account == null) return R.drawable.ic_ui_wallet
        // 银行图标选择结果存的是 drawable 资源 id（AccountBankSelectActivity → EXTRA_RESULT_ICON）
        if (account.iconRes != 0) return account.iconRes
        val key = account.icon
        if (!key.isNullOrEmpty()) {
            // 允许 icon 直接存 drawable 资源名
            val id = R.drawable::class.java.fields.firstOrNull { it.name == key }?.getInt(null) ?: 0
            if (id != 0) return id
            named[key]?.let { return it }
        }
        return when (account.type) {
            AccountEntity.TYPE_CASH -> R.drawable.ic_ui_wallet
            AccountEntity.TYPE_CREDIT -> R.drawable.ic_ui_card
            AccountEntity.TYPE_BORROW -> R.drawable.ic_ui_swap
            AccountEntity.TYPE_INVEST -> R.drawable.ic_ui_stats
            else -> R.drawable.ic_ui_card
        }
    }

    private val named: Map<String, Int> = mapOf(
        "Cash" to R.drawable.ic_ui_wallet,
        "Card" to R.drawable.ic_ui_card,
        "Credit" to R.drawable.ic_ui_card,
        "Borrow" to R.drawable.ic_ui_swap,
        "Net" to R.drawable.ic_ui_stats,
        "Alipay" to R.drawable.ic_account_alipay,
        "Cloud" to R.drawable.ic_ui_cloud,
        "Chongdian" to R.drawable.ic_account_chongdian,
        "Jiayou" to R.drawable.ic_account_jiayou,
        "Car" to R.drawable.ic_ui_car
    )
}
