package dev.shoreninth.rine.detail.extra

import android.content.Context
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleSchedule
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 明细操作菜单里的「退款 / 分期 / 拆分」入口（原版 c0/b.o + account/vm/b 的裁剪版）。
 *
 * 用法（其它包接明细操作弹窗时只需调这三个静态方法）：
 * - [refund]：有退款记录 → 退款记录页；否则 → 单笔退款页（直接落库）；
 * - [installment]：已有分期任务 → 分期详情；否则 → 创建消费分期；
 * - [split]：拆分页。
 */
object ExtraEntries {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /**
     * 「退款」。
     *
     * [onLaunched] 在目标页确实被拉起后回调（校验失败提前 return 时不回调），
     * 供「删除并改记为退款」在原明细软删前先打开退款页，对齐原版
     * `detail/widget/q.java` case 4/default：先 startActivity 再 `c3.m.g(detail, true)`。
     */
    fun refund(
        context: Context,
        detail: DetailEntity,
        params: RefundParams? = null,
        onLaunched: (() -> Unit)? = null
    ) {
        scope.launch {
            val db = AppDatabase.get(context.applicationContext)
            val bookId = ExtraDb.bookId(context, db)
            val bookCurrency = ExtraDb.bookCurrency(db, bookId)
            // 原版 c0/b.java o()：detail.h() <= DOUBLE_EPSILON 时提示金额需大于 0
            val ownAmount = if (detail.currency == bookCurrency) detail.amount else detail.currencyAmount
            if (ownAmount <= 1e-10) {
                ExtraUi.toast(context, R.string.detail_refund_amount_error)
                return@launch
            }
            val records = RefundStore.records(db, detail)
            if (records.isNotEmpty()) {
                // 原版 DetailRefundListActivity.create(..., detail.h(), accountId, currency, true, detail.id, params)
                context.startActivity(
                    DetailRefundListActivity.create(
                        context,
                        detail.detailType,
                        records,
                        ownAmount,
                        detail.accountId,
                        detail.currency,
                        true,
                        detail.id,
                        params
                    )
                )
            } else {
                val record = RefundRecord(
                    amount = ExtraDetail.currencyAmount(detail),
                    currency = detail.currency,
                    time = System.currentTimeMillis(),
                    accountId = detail.accountId
                )
                DetailRefundActivity.start(
                    context,
                    detail.detailType,
                    record,
                    editMode = false,
                    saveDb = true,
                    detailId = detail.id,
                    params = params
                )
            }
            onLaunched?.invoke()
        }
    }

    /** 「分期」。 */
    fun installment(context: Context, detail: DetailEntity) {
        scope.launch {
            val db = AppDatabase.get(context.applicationContext)
            val cycle = if (detail.cycleId > 0L) db.cycleDao().find(detail.cycleId) else null
            if (cycle != null && CycleSchedule.isInstallment(cycle)) {
                InstallmentDetailActivity.start(context, cycle.id)
            } else {
                InstallmentCreateActivity.start(context, detail.id)
            }
        }
    }

    /** 「拆分」。 */
    fun split(context: Context, detailId: Long) {
        DetailSplitActivity.start(context, detailId)
    }

    /** 退款原单搜索（选中原单后直接进入退款页/退款记录页，不通过 onActivityResult 返回）。 */
    fun searchRefundSource(context: Context, params: RefundParams? = null) {
        RefundSearchActivity.start(context, params)
    }
}
