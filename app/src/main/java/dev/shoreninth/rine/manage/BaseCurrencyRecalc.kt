package dev.shoreninth.rine.manage

import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import kotlin.math.abs

/**
 * 改本位币 / 切到本位币不同的账本后，按新本位币重算历史明细金额。
 *
 * 原版 n4.a（CurrencyManageViewModel.updateBaseCurrency 投递的 Runnable）：
 * 1) currencyAmount 未记录（原版用 DOUBLE_EPSILON 当空值）时用 amount 兜底；
 * 2) amount = c.h(新本位币, detail)：明细币种 / 基准币种 / 付款账户币种 / 收款账户币种能对上就取
 *    对应金额，都对不上才按汇率从本位币换算；
 * 3) 退款 refundAmount = refundCurrencyAmount × amount ÷ currencyAmount
 *    （明细币种等于新本位币时直接取 refundCurrencyAmount）；
 * 4) 报销 bxAmount 同上。
 *
 * 与原版的差异：原版对全库明细重算，本工程每个账本各自持有本位币（AccountBookEntity.currency），
 * 因此只重算发生变更的那个账本的明细，避免把其它本位币不同的账本一起改掉。
 */
internal object BaseCurrencyRecalc {

    private const val EPS = 1e-6

    /** 本位币是否真的变了（没变就不用重算）。 */
    fun needed(oldCurrency: Int, newCurrency: Int): Boolean = oldCurrency != newCurrency

    /** 重算 [bookId] 账本下所有明细（含回收站里的软删明细，恢复时金额才正确）。 */
    suspend fun recalc(db: AppDatabase, bookId: Long, currency: Int) {
        val rows = db.detailDao().listByBook(bookId)
        if (rows.isEmpty()) return
        val table = ExtraCurrencyTable.of(db, currency)
        val accountCurrency = db.accountDao().all().associate { it.id to it.currency }
        rows.forEach { detail ->
            recalcOne(
                table,
                currency,
                detail,
                accountCurrency[detail.accountId] ?: 0,
                accountCurrency[detail.account2Id] ?: 0
            )
        }
        db.detailDao().updateAll(rows)
    }

    private fun recalcOne(
        table: ExtraCurrencyTable,
        currency: Int,
        detail: DetailEntity,
        accountCurrency: Int,
        account2Currency: Int
    ) {
        if (abs(detail.currencyAmount) <= EPS && abs(detail.amount) > EPS) {
            detail.currencyAmount = detail.amount
        }
        detail.amount = table.detailAmount(currency, detail, accountCurrency, account2Currency)
        if (detail.refundAmount > EPS && detail.currencyAmount > EPS) {
            if (abs(detail.refundCurrencyAmount) <= EPS) {
                detail.refundCurrencyAmount = detail.refundAmount
            }
            detail.refundAmount =
                if (detail.currency == currency) {
                    detail.refundCurrencyAmount
                } else {
                    ExtraCurrencyTable.round(detail.refundCurrencyAmount * detail.amount / detail.currencyAmount)
                }
        }
        if (detail.bxAmount > EPS && detail.currencyAmount > EPS) {
            if (abs(detail.bxCurrencyAmount) <= EPS) {
                detail.bxCurrencyAmount = detail.bxAmount
            }
            detail.bxAmount =
                if (detail.currency == currency) {
                    detail.bxCurrencyAmount
                } else {
                    ExtraCurrencyTable.round(detail.bxCurrencyAmount * detail.amount / detail.currencyAmount)
                }
        }
    }
}
