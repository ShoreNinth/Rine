package dev.shoreninth.rine.core.util

import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountEntity

/** 账户图标映射（原版账户 icon 字段 → drawable）。 */
object AccountIcons {

    fun of(account: AccountEntity?): Int {
        if (account == null) return R.drawable.ot_wallet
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
            AccountEntity.TYPE_CASH -> R.drawable.ot_wallet
            AccountEntity.TYPE_CREDIT -> R.drawable.ot_card
            AccountEntity.TYPE_BORROW -> R.drawable.ot_swap
            AccountEntity.TYPE_INVEST -> R.drawable.ot_stats
            else -> R.drawable.ot_card
        }
    }

    private val named: Map<String, Int> = mapOf(
        "Cash" to R.drawable.ot_wallet,
        "Card" to R.drawable.ot_card,
        "Credit" to R.drawable.ot_card,
        "Borrow" to R.drawable.ot_swap,
        "Net" to R.drawable.ot_stats,
        "Alipay" to R.drawable.ic_account_alipay,
        "Cloud" to R.drawable.ot_cloud,
        "Chongdian" to R.drawable.ic_account_chongdian,
        "Jiayou" to R.drawable.ic_account_jiayou,
        "Car" to R.drawable.ot_car
    )
}
