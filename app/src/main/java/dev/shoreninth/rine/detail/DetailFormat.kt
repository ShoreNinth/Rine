package dev.shoreninth.rine.detail

import android.content.Context
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 明细模块的格式化工具（复刻原版 DetailEntity.p/q + utils.b + o1.h）。
 *
 * 约定：
 * - 支出金额红色 [COLOR_EXPENSE]、收入金额绿色 [COLOR_INCOME]，
 *   跟随「收支配色」设置（Settings.amountColorRed）自动互换；
 * - 金额缩写跟随 [Settings.amountCompact]；
 * - [Settings.hideAmount] 打开时统一显示 [HIDE_TEXT]。
 */
object DetailFormat {

    /**
     * 支出金额红色（仅账户/预算等暂未接资源色的页面用；明细页请用 [expenseColor]，
     * 原版 DetailEntity.q 取的是 R.color.amount_red，深色模式由 values-night 覆盖）。
     */
    val COLOR_EXPENSE: Int = 0xFFBA1A1A.toInt()

    /** 收入金额绿色（同上，明细页请用 [incomeColor]）。 */
    val COLOR_INCOME: Int = 0xFF0D7A5F.toInt()

    /** 支出金额颜色：R.color.amount_red（原版 DetailEntity.q:139-141）。 */
    fun expenseColor(context: Context): Int = ContextCompat.getColor(context, R.color.amount_red)

    /** 收入金额颜色：R.color.amount_green（原版 DetailEntity.q:139-141）。 */
    fun incomeColor(context: Context): Int = ContextCompat.getColor(context, R.color.amount_green)

    const val HIDE_TEXT = "****"

    const val DAY = 24L * 60L * 60L * 1000L

    private val WEEK_NAMES = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")

    /** 两位小数（HALF_UP），与原版 q2.d.A 一致。 */
    fun round(value: Double): Double =
        BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP).toDouble()

    /**
     * 带正负号的金额，对齐原版 DetailEntity.p(amount, detailType)：
     * 支出前缀「-」、收入前缀「+」，系统明细（余额变更）正数带「+」。
     */
    fun signedAmount(amount: Double, detailType: Int, compact: Boolean): String {
        val value = if (detailType == DetailEntity.TYPE_SYSTEM || amount >= 0.0) amount else 0.0
        val text = AmountUtils.display(value, compact)
        return when (detailType) {
            DetailEntity.TYPE_SPEEDING -> "-$text"
            DetailEntity.TYPE_INCOME -> "+$text"
            DetailEntity.TYPE_SYSTEM -> if (value > 0.0) "+$text" else text
            else -> text
        }
    }

    /** 明细行金额：隐身开关打开时显示 ****。 */
    fun amount(amount: Double, detailType: Int, compact: Boolean, hide: Boolean): String =
        if (hide) HIDE_TEXT else signedAmount(amount, detailType, compact)

    /**
     * 金额颜色，对齐原版 DetailEntity.q：
     * 未报销且计入收支时，支出用红、收入用绿（「收支配色」关闭时互换），其它情况用正文色。
     */
    fun amountColor(context: Context, detailType: Int, bx: Int, isNotInclude: Boolean): Int {
        if (bx == DetailEntity.BX_NONE && !isNotInclude) {
            val redFirst = Settings.get(context).amountColorRed
            when (detailType) {
                DetailEntity.TYPE_SPEEDING -> return if (redFirst) expenseColor(context) else incomeColor(context)
                DetailEntity.TYPE_INCOME -> return if (redFirst) incomeColor(context) else expenseColor(context)
                else -> Unit
            }
        }
        return MaterialColors.getColor(context, R.attr.colorOnSurface, 0xFF000000.toInt())
    }

    /**
     * 日期短语：今天 / 昨天 / MM-dd / yyyy-MM-dd（对齐原版 o1.h.h）。
     * @param shortFormat 「日期简写」设置，关闭后不再显示今天/昨天。
     */
    fun dayText(time: Long, shortFormat: Boolean = true): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        val dayStart = DateUtils.dayStart(time)
        val todayStart = DateUtils.dayStart(System.currentTimeMillis())
        if (shortFormat) {
            when (dayStart) {
                todayStart -> return "今天"
                todayStart - DAY -> return "昨天"
            }
        }
        val now = Calendar.getInstance()
        return if (cal.get(Calendar.YEAR) == now.get(Calendar.YEAR)) {
            String.format(
                Locale.getDefault(), "%02d-%02d",
                cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
            )
        } else {
            String.format(
                Locale.getDefault(), "%d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
            )
        }
    }

    /** 日分组标题：今天 周六 / 昨天 周六 / 11-08 周六 / 2025-11-08 周六。 */
    fun dayTitle(time: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        return dayText(time) + " " + WEEK_NAMES[cal.get(Calendar.DAY_OF_WEEK) - 1]
    }

    /** 工具栏标题：2026年11月（原版 o1.h.u）。 */
    fun monthTitle(year: Int, month: Int): String =
        String.format(Locale.getDefault(), "%d年%d月", year, month + 1)

    /** 日期条标题：2026-11（原版 o1.h.t）。 */
    fun monthKey(year: Int, month: Int): String =
        String.format(Locale.getDefault(), "%d-%02d", year, month + 1)

    /** 年视图工具栏标题：2026年（原版 o1.h.s）。 */
    fun yearTitle(year: Int): String =
        String.format(Locale.getDefault(), "%d年", year)

    /** 年视图日期条标题：2026（原版 o1.h.r）。 */
    fun yearKey(year: Int): String =
        String.format(Locale.getDefault(), "%d", year)

    /**
     * 自定义区间标题（原版 widget/datepicker/h.a）：
     * 不限开始 → 「截止2026.11.16」；同年 → 「2026.11.01 - 11.16」；跨年 → 「2025.12.01 - 2026.01.31」。
     */
    fun rangeTitle(start: Long, end: Long): String {
        val format = SimpleDateFormat("yyyy.MM.dd", Locale.getDefault())
        val endText = format.format(Date(if (end > 0L) end else System.currentTimeMillis()))
        if (start <= 0L) return "截止$endText"
        val startText = format.format(Date(start))
        val endPart =
            if (startText.substring(0, 4) == endText.substring(0, 4)) endText.substring(5) else endText
        return "$startText - $endPart"
    }

    /** 时间：HH:mm。 */
    fun clockText(time: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

    /** 日期 + 时间：MM-dd HH:mm。 */
    fun dateTimeText(time: Long): String =
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(time))

    /** 仅日期：MM-dd。 */
    fun dateText(time: Long): String =
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(time))

    /** 标签展示：#吃饭 #出游（原版 TagEntity.h 的纯文本版）。 */
    fun tagText(tagName: String?): String {
        if (tagName.isNullOrBlank()) return ""
        return tagName.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ") { "#$it" }
    }

    /** 明细标题：二级分类名 → 一级分类名 → 「未选择」。 */
    fun itemTitle(detail: DetailEntity, context: Context): String =
        detail.itemTypeName?.takeIf { it.isNotEmpty() }
            ?: detail.typeName?.takeIf { it.isNotEmpty() }
            ?: context.getString(R.string.new_detail_no_type)
}
