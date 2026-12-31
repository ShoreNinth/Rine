package dev.shoreninth.rine.bx

import android.content.Intent
import android.os.Bundle
import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 改记到报销/预收预支时携带的参数（对应原版 `setting/bx/vm/BxParams.java`）。
 *
 * 原版字段：
 * - `f2444a` amount：源明细自身币种金额 `DetailEntity.h()`
 * - `f2445b` accountId：源明细账户 id（无账户为 -1）
 * - `c` time：源明细时间
 * - `d` bookId：源明细账本 id（`detail.f().id`）
 * - `f2446e` detailType：源明细类型（0 支出 / 1 收入）；报销分支固定 0
 *
 * 原版使用：`BxActivity`/`PreActivity` 按 bookId 打开并隐藏预收页 Tab；
 * `BxConfirmViewModel` 用 time 作默认日期、accountId 作默认账户、amount 作初始报销金额、
 * `getCurrency()` 在带参数时固定返回 0；`PreIncomeConfirmViewModel` 用 time/amount/accountId 预填确认页。
 */
data class BxRelinkParams(
    val amount: Double,
    val accountId: Long,
    val time: Long,
    val bookId: Long,
    val detailType: Int
) {
    companion object {
        const val EXTRA_FLAG = "bx_relink_flag"
        const val EXTRA_AMOUNT = "bx_relink_amount"
        const val EXTRA_ACCOUNT = "bx_relink_account"
        const val EXTRA_TIME = "bx_relink_time"
        const val EXTRA_BOOK = "bx_relink_book"
        const val EXTRA_TYPE = "bx_relink_type"

        fun of(detail: DetailEntity, ownAmount: Double): BxRelinkParams = BxRelinkParams(
            amount = ownAmount,
            accountId = if (detail.accountId > 0L) detail.accountId else -1L,
            time = detail.time,
            bookId = detail.bookId,
            detailType = detail.detailType
        )

        fun put(target: Intent, params: BxRelinkParams?): Intent {
            if (params == null) return target
            return target
                .putExtra(EXTRA_FLAG, true)
                .putExtra(EXTRA_AMOUNT, params.amount)
                .putExtra(EXTRA_ACCOUNT, params.accountId)
                .putExtra(EXTRA_TIME, params.time)
                .putExtra(EXTRA_BOOK, params.bookId)
                .putExtra(EXTRA_TYPE, params.detailType)
        }

        fun put(bundle: Bundle, params: BxRelinkParams?): Bundle {
            if (params == null) return bundle
            bundle.putBoolean(EXTRA_FLAG, true)
            bundle.putDouble(EXTRA_AMOUNT, params.amount)
            bundle.putLong(EXTRA_ACCOUNT, params.accountId)
            bundle.putLong(EXTRA_TIME, params.time)
            bundle.putLong(EXTRA_BOOK, params.bookId)
            bundle.putInt(EXTRA_TYPE, params.detailType)
            return bundle
        }

        fun from(intent: Intent?): BxRelinkParams? {
            if (intent == null || !intent.getBooleanExtra(EXTRA_FLAG, false)) return null
            return BxRelinkParams(
                amount = intent.getDoubleExtra(EXTRA_AMOUNT, 0.0),
                accountId = intent.getLongExtra(EXTRA_ACCOUNT, -1L),
                time = intent.getLongExtra(EXTRA_TIME, 0L),
                bookId = intent.getLongExtra(EXTRA_BOOK, 0L),
                detailType = intent.getIntExtra(EXTRA_TYPE, 0)
            )
        }

        fun from(bundle: Bundle?): BxRelinkParams? {
            if (bundle == null || !bundle.getBoolean(EXTRA_FLAG, false)) return null
            return BxRelinkParams(
                amount = bundle.getDouble(EXTRA_AMOUNT, 0.0),
                accountId = bundle.getLong(EXTRA_ACCOUNT, -1L),
                time = bundle.getLong(EXTRA_TIME, 0L),
                bookId = bundle.getLong(EXTRA_BOOK, 0L),
                detailType = bundle.getInt(EXTRA_TYPE, 0)
            )
        }
    }
}
