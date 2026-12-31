package dev.shoreninth.rine.bx

import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 报销 / 预收预支列表的月份分组（对应原版 com.cxincx.xxjz.detail.vm.f）。
 *
 * 原版按 `o1.h.t(time)`（yyyy-MM）分组，组头显示「2026-11」+ 合计；
 * 展开/收起状态由适配器维护（见 [BxListAdapter]）。
 */
data class BxGroup(
    /** 分组标题，yyyy-MM。 */
    val key: String,
    val items: MutableList<DetailEntity>,
    /** 组内合计，口径由调用方决定（待报销 / 已报销 / 预收预支）。 */
    val total: Double
)

/** 分类引用（一级分类 + 二级分类），用于生成「报销款」等系统明细。 */
data class BxItemRef(
    val typeId: Long,
    val itemTypeId: Long,
    val typeName: String,
    val itemTypeName: String
)

/** 报销保存结果。 */
data class BxSaveResult(
    val success: Boolean,
    val message: String? = null,
    /** 生成的「报销款」收入明细 id，0 表示失败。 */
    val incomeDetailId: Long = 0L
)

/** 预收预支结算结果。 */
data class PreSaveResult(
    val success: Boolean,
    val message: String? = null
)

/**
 * 报销 / 预收预支的金额与时间格式化（复刻原版 utils.b + o1.h）。
 *
 * 口径与原版一致：
 * - 待报销金额 = (金额 - 退款金额) - 已报销金额（BxWaitViewModel.transformData）；
 * - 已报销/预收预支列表金额 = 币种金额 - 币种退款金额（DetailEntity.h()/m()）；
 * - 金额四舍五入两位小数（q2.d.A）。
 */
object BxFormat {

    /** 两位小数四舍五入（原版 q2.d.A）。 */
    fun round(value: Double): Double =
        BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP).toDouble()

    /** 明细金额（原版 DetailEntity.h()：有币种金额时优先）。 */
    fun currencyAmount(detail: DetailEntity): Double =
        if (detail.currencyAmount != 0.0) detail.currencyAmount else detail.amount

    /** 明细退款金额（原版 DetailEntity.m()）。 */
    fun currencyRefund(detail: DetailEntity): Double =
        if (detail.refundCurrencyAmount != 0.0) detail.refundCurrencyAmount else detail.refundAmount

    /** 待报销余额 =（金额 - 退款）- 已报销。 */
    fun bxRemain(detail: DetailEntity): Double =
        round((detail.amount - detail.refundAmount) - detail.bxAmount)

    /** 预收预支金额 = 币种金额 - 币种退款。 */
    fun preRemain(detail: DetailEntity): Double =
        round(currencyAmount(detail) - currencyRefund(detail))

    /**
     * 预收预支确认页的合计口径（原版 PreIncomeConfirmViewModel.java:92,102）：
     * 只按币种金额求和，不减退款；列表/结算金额仍用 [preRemain]。
     */
    fun preAmount(detail: DetailEntity): Double =
        round(currencyAmount(detail))

    /** 已报销口径（原版 transformData 中 bx != 1 的分支）。 */
    fun bxFinished(detail: DetailEntity): Double =
        round(detail.amount - detail.refundAmount)

    /** 分组头合计（原版 utils.b.g：千分位 + 万/亿缩写）。 */
    fun groupTotalText(value: Double): String = AmountUtils.compactGrouped(value)

    /** 两位小数（无千分位）。 */
    fun plain(value: Double): String = AmountUtils.plain(value)

    /** yyyy年M月d日（原版 o1.h.v）。 */
    fun dateText(time: Long): String =
        SimpleDateFormat("yyyy年M月d日", Locale.getDefault()).format(Date(time))

    /** HH:mm（原版 o1.h.n）。 */
    fun timeText(time: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

    /** yyyy-MM（原版 o1.h.t，列表分组标题）。 */
    fun monthKey(time: Long): String =
        SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date(time))

    /** yyyy年M月d日 HH:mm（原版 o1.h.x）。 */
    fun dateTimeText(time: Long): String =
        SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.getDefault()).format(Date(time))

    /** yyyy年M月d日（原版 o1.h.w，用于报销备注）。 */
    fun dayTitle(time: Long): String =
        SimpleDateFormat("yyyy年M月d日", Locale.getDefault()).format(Date(time))

    /** 解析用户输入金额（原版 q2.d.B）。 */
    fun parseAmount(text: String?): Double {
        if (text.isNullOrBlank()) return 0.0
        return try {
            round(text.trim().toDouble())
        } catch (e: NumberFormatException) {
            0.0
        }
    }

    /** 选中明细 id 数组（Intent 传递用）。 */
    fun ids(list: List<DetailEntity>): LongArray = list.map { it.id }.toLongArray()
}
