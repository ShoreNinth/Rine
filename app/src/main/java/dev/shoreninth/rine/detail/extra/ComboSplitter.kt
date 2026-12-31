package dev.shoreninth.rine.detail.extra

import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.main.entry.MultiAccountEntry
import kotlin.math.abs

/**
 * 组合账户拆行（复刻原版 c3.m.k）：
 *
 * 原版一条记账可以选多个账户，保存时把主实体按账户 clone 成多条明细，
 * 共用一条名称形如「组合支付 / 组合收款 / 组合转出 / 组合还款 / 组合借入」的关联组；
 * 只有第一条保留优惠金额，手续费/补贴/利息只落在第一条容得下它的明细上。
 */
internal object ComboSplitter {

    /** 原版 Utils.DOUBLE_EPSILON 口径。 */
    private const val EPS = 0.005

    /** 原版只要利息 >= 0.01 才拆行。 */
    private const val INTEREST_MIN = 0.01

    /** 关联组名（原版 c3.m.k:331-345）。 */
    fun linkName(detailType: Int, itemTypeName: String): String = when (detailType) {
        DetailEntity.TYPE_SPEEDING -> "组合支付"
        DetailEntity.TYPE_INCOME -> "组合收款"
        DetailEntity.TYPE_BORROW -> "组合" + itemTypeName
        else -> if (itemTypeName == "信用还款") "组合还款" else "组合转出"
    }

    /** 各账户金额合计（原版 detail.selector.e.a，保留两位小数）。 */
    fun sum(items: List<MultiAccountEntry>): Double = ExtraRounding.round(items.sumOf { it.amount })

    /**
     * 账户行文案（原版 detail.selector.e.b）：
     * 账户名超过 7 个字符截断加省略号，和金额用空格连接，多账户之间换行。
     * 没有组合账户时返回 null（调用方继续走单账户显示）。
     */
    fun accountText(items: List<MultiAccountEntry>, names: Map<Long, String>): String? {
        if (items.isEmpty()) return null
        return items.joinToString("\n") { item ->
            val name = names[item.accountId].orEmpty()
            val short = if (name.length > 7) name.take(7) + "…" else name
            short + " " + AmountUtils.display(item.amount, false)
        }
    }

    /**
     * 按账户拆行落库（原版 c3.m.k）。
     *
     * @return 需要重算余额的账户 id（含转账/借贷的收款方账户）。
     */
    suspend fun save(
        db: AppDatabase,
        template: DetailEntity,
        items: List<MultiAccountEntry>,
        fee: Double,
        outInclude: Boolean,
        interest: Double
    ): List<Long> {
        val linkId = db.detailLinkDao().insert(
            DetailLinkEntity(name = linkName(template.detailType, template.itemTypeName.orEmpty()))
        )
        val bookCurrency = ExtraDb.bookCurrency(db, template.bookId)
        val rates = CurrencySnapshot.load(db, bookCurrency)
        // 原版 clone.C(金额, detailEntity.currency)：金额按明细币种写入，再折成本位币
        val currency = template.currency
        val hasSplit = abs(fee) > EPS || interest >= INTEREST_MIN
        var splitApplied = false
        val used = mutableListOf<Long>()
        items.forEachIndexed { index, item ->
            val row = template.copy(
                id = 0,
                accountId = item.accountId,
                linkId = linkId,
                // 原版 i11 > 0 的 clone 把优惠金额清成 EPSILON
                preferentialAmount = if (index == 0) template.preferentialAmount else 0.0,
                lastUpdateTime = System.currentTimeMillis()
            )
            ExtraDetail.setCurrencyAmount(row, item.amount, currency, rates)
            val accountCurrency = db.accountDao().find(item.accountId)?.currency ?: bookCurrency
            ExtraDetail.applyAccountAmount(row, accountCurrency, rates)
            row.accountAmount2 = if (row.account2Id > 0L) {
                val currency2 = db.accountDao().find(row.account2Id)?.currency ?: bookCurrency
                ExtraRounding.round(
                    if (row.currency == currency2) row.currencyAmount
                    else rates.convert(row.currencyAmount, row.currency, currency2)
                )
            } else 0.0
            // 原版 c3.m.k:360-370：手续费/利息只落第一条容得下的明细，其余行传 EPSILON
            // 容得下与否按 DetailEntity.h() 比较（外币明细取 currencyAmount，本位币取 amount）
            val compareValue = if (currency == 0) row.amount else row.currencyAmount
            val absorb = hasSplit && !splitApplied &&
                compareValue >= abs(fee) && compareValue >= interest
            if (absorb) {
                val split = FeeSplitter.adjustAmounts(
                    db = db,
                    bookId = template.bookId,
                    amount = row.amount,
                    currency = row.currency,
                    currencyAmount = row.currencyAmount,
                    accountAmount = row.accountAmount,
                    accountAmount2 = row.accountAmount2,
                    accountId = row.accountId,
                    account2Id = row.account2Id,
                    fee = fee,
                    outInclude = outInclude,
                    interest = interest
                )
                row.amount = split[0]
                row.currencyAmount = split[1]
                row.accountAmount = split[2]
                row.accountAmount2 = split[3]
                splitApplied = true
            }
            row.id = db.detailDao().insert(row)
            if (absorb) FeeSplitter.createDerived(db, row, fee, interest)
            used += row.accountId
            if (row.account2Id > 0L) used += row.account2Id
        }
        return used.distinct()
    }
}
