package dev.shoreninth.rine.core.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 日期/月份工具：账单月起始日、分组、格式化。 */
object DateUtils {

    private val weekNames = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")

    /** 某月（month 从 0 开始）的起止时间戳，考虑「每月起始日」。 */
    fun monthRange(year: Int, month: Int, startDay: Int): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(year, month, 1, 0, 0, 0)
        if (startDay > 1) cal.add(Calendar.DAY_OF_MONTH, startDay - 1)
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        return start to cal.timeInMillis
    }

    /** 月份标题：2026-10 */
    fun monthTitle(year: Int, month: Int): String = String.format(Locale.getDefault(), "%d-%02d", year, month + 1)

    /** 今天的月份标题 */
    fun currentMonthTitle(): String {
        val cal = Calendar.getInstance()
        return monthTitle(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
    }

    /** 日分组 key：当天 00:00 */
    fun dayStart(time: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** 日分组标题：10月28日 周二 */
    fun dayHeader(time: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val week = weekNames[cal.get(Calendar.DAY_OF_WEEK) - 1]
        // 原版首页日期卡文案：11-15 周日（MM-dd 周X）
        return String.format(Locale.getDefault(), "%d-%02d %s", month, day, week)
    }

    /** 明细行时间：HH:mm */
    fun timeOfDay(time: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

    /** 今天 / 昨天 / 日期 */
    fun relativeDay(time: Long): String {
        val today = dayStart(System.currentTimeMillis())
        val target = dayStart(time)
        val diff = (today - target) / (24 * 3600 * 1000L)
        // 原版 chip 文案形如「今天 周六」「昨天 周五」
        val cal0 = Calendar.getInstance().apply { timeInMillis = time }
        val weekday = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")[
            cal0.get(Calendar.DAY_OF_WEEK) - 1
        ]
        return when (diff) {
            0L -> "今天 $weekday"
            1L -> "昨天 $weekday"
            else -> {
                val cal = Calendar.getInstance()
                cal.timeInMillis = time
                String.format(Locale.getDefault(), "%d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
            }
        }
    }

    /**
     * 日期 chip 文案：开启「日期简写」时今天/昨天显示为「今天」「昨天」，
     * 关闭时一律显示完整日期（原版：对今天和昨天的日期进行简写，关闭则显示完整日期）。
     */
    fun dayChip(time: Long, shorten: Boolean): String {
        if (shorten) return relativeDay(time)
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        return String.format(
            Locale.getDefault(),
            "%d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /** 最近 n 个月（用于月份选择） */
    fun monthOffset(year: Int, month: Int, offset: Int): Pair<Int, Int> {
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(year, month, 1)
        cal.add(Calendar.MONTH, offset)
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }
}
