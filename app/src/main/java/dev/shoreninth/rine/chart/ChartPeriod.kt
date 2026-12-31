package dev.shoreninth.rine.chart

import dev.shoreninth.rine.core.util.DateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 报表时间维度（原版 ChartViewModel.dateType：0 月账单 / 1 年账单 / 2 自定义区间）。
 *
 * start/end 是左闭右开区间（与 DetailDao.listRange 的 `time >= start AND time < end` 一致），
 * year/month 只在月账单时有意义，供「月份平移 / 月份选择」使用。
 */
data class ChartPeriod(
    val type: Int,
    val start: Long,
    val end: Long,
    val year: Int = 0,
    val month: Int = 0
) {

    val isCustom: Boolean get() = type == TYPE_CUSTOM
    val isYear: Boolean get() = type == TYPE_YEAR

    fun pickerTitle(): String = when (type) {
        TYPE_MONTH -> "${year}年${month + 1}月"
        TYPE_YEAR -> "${year}年"
        else -> title()
    }

    /**
     * 标题：月 2026-11 / 年 2026 / 自定义 2026.11.01 - 11.19。
     * 对齐原版 ChartViewModel.getTitle()（o1.h.t / o1.h.r）与 widget/datepicker/h.a(start,end)。
     */
    fun title(): String = when (type) {
        TYPE_YEAR -> SimpleDateFormat("yyyy", Locale.getDefault()).format(Date(start))
        TYPE_CUSTOM -> customTitle(start, end)
        else -> DateUtils.monthTitle(year, month)
    }

    /**
     * 左右箭头平移一个周期：月 ±1 月、年 ±1 年。
     * 自定义区间按区间长度整体平移（原版 ChartListViewModel.updateDate：
     * `j3 = m.j(start, end) * i10; start = add(days, j3); end = add(days, j3)`）。
     */
    fun shift(offset: Int, startDay: Int): ChartPeriod = when (type) {
        TYPE_YEAR -> {
            val cal = Calendar.getInstance().apply { timeInMillis = start }
            cal.add(Calendar.YEAR, offset)
            ofYear(cal.get(Calendar.YEAR), startDay)
        }

        TYPE_CUSTOM -> if (start <= 0L || end <= start) {
            this
        } else {
            val days = ((end - start) / DAY_MILLIS).coerceAtLeast(1L) * offset
            val shiftMillis = days * DAY_MILLIS
            ofCustomRange(start + shiftMillis, end + shiftMillis)
        }

        else -> {
            val (y, m) = DateUtils.monthOffset(year, month, offset)
            ofMonth(y, m, startDay)
        }
    }

    /** 月报回看最近几个月，年报展示全年；自定义范围按账单月切分，最多展示最近 24 个月。 */
    fun trendMonths(monthCount: Int, startDay: Int = 1, earliestEntry: Long? = null): List<Pair<Int, Int>> = when (type) {
        TYPE_YEAR -> (0..11).map { year to it }
        TYPE_CUSTOM -> {
            // 每月起始日为 10 日时，3 月 1 日至 9 日仍属于 2 月账单。
            fun billingMonth(time: Long): Int {
                val date = Calendar.getInstance().apply { timeInMillis = time }
                val monthIndex = date.get(Calendar.YEAR) * 12 + date.get(Calendar.MONTH)
                return if (date.get(Calendar.DAY_OF_MONTH) < startDay) monthIndex - 1 else monthIndex
            }
            val last = billingMonth(end - 1)
            val first = billingMonth(if (start > 0) start else earliestEntry ?: (end - 1))
                .coerceIn(last - MAX_TREND_MONTHS + 1, last)
            (first..last).map { it / 12 to it % 12 }
        }
        else -> lastMonths(monthCount)
    }

    /** 小结 key（原版按标题 + 账本存一条）；自定义区间原版不加载小结，返回 null。 */
    fun summaryKey(): String? = if (type == TYPE_CUSTOM) null else title()

    private fun lastMonths(count: Int): List<Pair<Int, Int>> {
        val cal = Calendar.getInstance().apply {
            clear()
            set(if (year > 0) year else 2026, month, 1)
        }
        val result = ArrayList<Pair<Int, Int>>(count)
        for (i in (count - 1) downTo 0) {
            val copy = cal.clone() as Calendar
            copy.add(Calendar.MONTH, -i)
            result.add(copy.get(Calendar.YEAR) to copy.get(Calendar.MONTH))
        }
        return result
    }

    companion object {
        const val TYPE_MONTH = 0
        const val TYPE_YEAR = 1
        const val TYPE_CUSTOM = 2

        private const val MAX_TREND_MONTHS = 24

        private const val DAY_MILLIS = 24L * 60 * 60 * 1000

        fun ofMonth(year: Int, month: Int, startDay: Int): ChartPeriod {
            val (start, end) = DateUtils.monthRange(year, month, startDay)
            return ChartPeriod(TYPE_MONTH, start, end, year, month)
        }

        /** 年账单：1 月 1 日 ~ 12 月末（沿用「每月起始日」，与原版 q2.d.w / q2.d.u 一致）。 */
        fun ofYear(year: Int, startDay: Int): ChartPeriod {
            val (start, _) = DateUtils.monthRange(year, 0, startDay)
            val (_, end) = DateUtils.monthRange(year, 11, startDay)
            return ChartPeriod(TYPE_YEAR, start, end, year, 0)
        }

        /** 自定义区间：入参是弹窗给出的「闭区间」（end 为当天 23:59:59.999），这里转成左闭右开。 */
        fun ofCustomPicked(start: Long, endInclusive: Long): ChartPeriod {
            val safeStart = if (start > 0L) start else 0L
            val safeEnd = when {
                endInclusive >= safeStart && endInclusive < Long.MAX_VALUE -> endInclusive + 1
                endInclusive > 0L -> endInclusive
                else -> todayEnd()
            }
            return ofCustomRange(safeStart, safeEnd)
        }

        /** 自定义区间：入参已是左闭右开（ChartListActivity 从 intent 读回时用）。 */
        fun ofCustomRange(start: Long, endExclusive: Long): ChartPeriod {
            val safeEnd = if (endExclusive > start) endExclusive else start + DAY_MILLIS
            val cal = Calendar.getInstance().apply {
                timeInMillis = if (start > 0L) start else safeEnd
            }
            return ChartPeriod(
                TYPE_CUSTOM,
                start,
                safeEnd,
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH)
            )
        }

        /**
         * 自定义区间标题（原版 widget/datepicker/h.a）：
         * 同年省年份「2026.11.01 - 11.19」，跨年「2025.12.01 - 2026.01.05」，
         * 「全部」这种无起始日期的显示「截止 2026.11.19」。
         */
        fun customTitle(start: Long, endExclusive: Long): String {
            val end = if (endExclusive > start) endExclusive - 1 else endExclusive
            val full = SimpleDateFormat("yyyy.MM.dd", Locale.getDefault())
            val monthDay = SimpleDateFormat("MM.dd", Locale.getDefault())
            val endText = full.format(Date(end))
            if (start <= 0L) return "截止 $endText"
            val sc = Calendar.getInstance().apply { timeInMillis = start }
            val ec = Calendar.getInstance().apply { timeInMillis = end }
            val startText = full.format(Date(start))
            // 原版同年时省略的是结束日期的年份（yyyy.MM.dd - MM.dd），不是起始日期
            if (sc.get(Calendar.YEAR) == ec.get(Calendar.YEAR)) {
                return "$startText - " + monthDay.format(Date(end))
            }
            return "$startText - $endText"
        }

        private fun todayEnd(): Long {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            return cal.timeInMillis + 1
        }
    }
}
