package dev.shoreninth.rine.budget

import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import java.util.Calendar
import java.util.Locale

/**
 * 预算总览（首页预算卡 / 预算页总预算卡共用）。
 *
 * 口径与 docs/spec/flows.md「8.3 额度与进度」一致：
 *  总额度 = Σ(amount + carryOverAmount + 本期转账 transferAmount)
 *  已用   = Σ(speeding)（命中预算过滤条件的明细）
 *  剩余   = 总额度 - 已用
 *  进度   = 已用 / 总额度
 */
data class BudgetSummary(
    /** 总额度（各预算额度 + 结转 + 本期转账） */
    val total: Double = 0.0,
    /** 已用（命中预算的明细合计；结余目标时为「收入 - 支出」） */
    val used: Double = 0.0,
    /** 剩余 = total - used */
    val remain: Double = 0.0,
    /** 进度 0..100 */
    val progress: Int = 0,
    /** 当前周期开始（含） */
    val start: Long = 0,
    /** 当前周期结束（不含） */
    val end: Long = 0,
    /** 周期文案，例如「2026年11月」「2026年」「11月02日-11月08日」 */
    val periodTitle: String = "",
    /** 剩余天数（含今天） */
    val dayRemain: Int = 0,
    /** 剩余日均 = 剩余 / 剩余天数 */
    val dayAvg: Double = 0.0,
    /** 参与的预算/目标数量 */
    val count: Int = 0
) {
    /** 是否超支（已用 > 总额度）。 */
    val overflow: Boolean get() = used > total

    /** 进度条游标位置（周期已过百分比，0..100）。 */
    val timeProgress: Int
        get() {
            if (end <= start) return 0
            val now = System.currentTimeMillis()
            if (now <= start) return 0
            if (now >= end) return 100
            return (((now - start).toDouble() / (end - start).toDouble()) * 100).toInt().coerceIn(0, 100)
        }
}

/** 预算分组（按周期类型分组，标题对应 budget_type_month / _year / _week / custom）。 */
data class BudgetGroup(
    /** 分组标题 */
    val title: String,
    /** 0 月 / 1 年 / 2 周 / -1 自定义（一次性） */
    val dateType: Int,
    val items: MutableList<BudgetItemEntity> = mutableListOf(),
    /** 是否展开 */
    var expanded: Boolean = true
) {
    companion object {
        /** 分组排序权重，对齐原版 s3.b.compareTo：周(0) < 月(1) < 年(2) < 自定义(100)。 */
        fun sortWeight(dateType: Int): Int = when (dateType) {
            BudgetItemEntity.TYPE_WEEK -> 0
            BudgetItemEntity.TYPE_MONTH -> 1
            BudgetItemEntity.TYPE_YEAR -> 2
            else -> 100
        }
    }
}

/** 预算条目在「某个月」下的展示数据（列表行用）。 */
data class BudgetItemSummary(
    val total: Double,
    val used: Double,
    val remain: Double,
    val progress: Int,
    val start: Long,
    val end: Long,
    /** 周期文案，例如「11月01日-11月30日」 */
    val dateText: String
)

/**
 * 预算周期换算（复刻原版 BudgetItemEntity.e() / b() / a()）：
 * - 月预算 → 当前月（受「每月起始日」设置影响）
 * - 年预算 → 当前自然年
 * - 周预算 → 当前周（受「每周起始日」设置影响）
 * - 自定义（isRepeat=false）→ 条目自身的 startDate / endDate
 */
object BudgetPeriod {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    /** 某年某月的周期区间 [start, endExclusive)。 */
    fun rangeOf(type: Int, year: Int, month: Int, monthStartDay: Int, weekStartDay: Int): LongRangeLike =
        when (type) {
            BudgetItemEntity.TYPE_YEAR -> {
                val cal = Calendar.getInstance()
                cal.clear()
                cal.set(year, Calendar.JANUARY, 1, 0, 0, 0)
                val start = cal.timeInMillis
                cal.add(Calendar.YEAR, 1)
                LongRangeLike(start, cal.timeInMillis)
            }
            BudgetItemEntity.TYPE_WEEK -> {
                val cal = Calendar.getInstance()
                cal.clear()
                cal.set(year, month, 1, 0, 0, 0)
                val start = startOfWeek(cal.timeInMillis, weekStartDay)
                LongRangeLike(start, start + 7 * DAY_MS)
            }
            else -> {
                val (start, next) = DateUtils.monthRange(year, month, monthStartDay)
                LongRangeLike(start, next)
            }
        }

    /** 预算条目的实际统计区间（周期预算按 year/month 对齐，自定义用条目自身日期）。 */
    fun effectiveRange(
        item: BudgetItemEntity,
        year: Int,
        month: Int,
        monthStartDay: Int,
        weekStartDay: Int
    ): LongRangeLike {
        if (!item.isRepeat && item.endDate > item.startDate) {
            return LongRangeLike(item.startDate, item.endDate)
        }
        return rangeOf(item.type, year, month, monthStartDay, weekStartDay)
    }

    /** 周期文案（列表行 tv_date）。 */
    fun titleOf(item: BudgetItemEntity, year: Int, month: Int, monthStartDay: Int, weekStartDay: Int): String {
        if (!item.isRepeat && item.endDate > item.startDate) {
            return formatRange(item.startDate, item.endDate)
        }
        return when (item.type) {
            BudgetItemEntity.TYPE_YEAR -> String.format(Locale.getDefault(), "%d年", year)
            BudgetItemEntity.TYPE_WEEK -> {
                val r = rangeOf(BudgetItemEntity.TYPE_WEEK, year, month, monthStartDay, weekStartDay)
                formatRange(r.start, r.end)
            }
            else -> String.format(Locale.getDefault(), "%d年%d月", year, month + 1)
        }
    }

    /** 起止日期文案（原版 o1/h.java:125-132 的口径：同年只显示月日）。 */
    fun formatRange(start: Long, end: Long): String {
        val s = Calendar.getInstance().apply { timeInMillis = start }
        val e = Calendar.getInstance().apply { timeInMillis = if (end > start) end - 1 else end }
        val sm = s.get(Calendar.MONTH) + 1
        val sd = s.get(Calendar.DAY_OF_MONTH)
        val em = e.get(Calendar.MONTH) + 1
        val ed = e.get(Calendar.DAY_OF_MONTH)
        return if (s.get(Calendar.YEAR) == e.get(Calendar.YEAR)) {
            String.format(Locale.getDefault(), "%02d月%02d日-%02d月%02d日", sm, sd, em, ed)
        } else {
            String.format(
                Locale.getDefault(), "%d-%02d-%02d-%d-%02d-%02d",
                s.get(Calendar.YEAR), sm, sd, e.get(Calendar.YEAR), em, ed
            )
        }
    }

    /** 一周起始日：weekStartDay 1=周一 … 7=周日。 */
    fun startOfWeek(time: Long, weekStartDay: Int): Long {
        val start = weekStartDay.coerceIn(1, 7)
        val cal = Calendar.getInstance()
        cal.timeInMillis = DateUtils.dayStart(time)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val current = if (dow == Calendar.SUNDAY) 7 else dow - 1
        var diff = current - start
        if (diff < 0) diff += 7
        cal.add(Calendar.DAY_OF_MONTH, -diff)
        return cal.timeInMillis
    }

    /** 剩余天数（含今天）。 */
    fun dayRemain(start: Long, end: Long, now: Long = System.currentTimeMillis()): Int {
        val todayStart = DateUtils.dayStart(now)
        val lastStart = DateUtils.dayStart(if (end > start) end - 1 else end)
        val diff = ((lastStart - todayStart) / DAY_MS).toInt()
        return diff.coerceAtLeast(0) + 1
    }

    /** 下一个周期的开始时间（「自动结转」记录的 nextCarryOverTime）。 */
    fun nextPeriodStart(item: BudgetItemEntity, now: Long): Long {
        return when (item.type) {
            BudgetItemEntity.TYPE_WEEK -> startOfWeek(now, 1) + 7 * DAY_MS
            BudgetItemEntity.TYPE_YEAR -> {
                val cal = Calendar.getInstance()
                cal.timeInMillis = now
                val year = cal.get(Calendar.YEAR)
                cal.clear()
                cal.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0)
                cal.timeInMillis
            }
            else -> {
                val cal = Calendar.getInstance()
                cal.timeInMillis = now
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.add(Calendar.MONTH, 1)
                cal.timeInMillis
            }
        }
    }

    /** 简单的闭开区间载体。 */
    data class LongRangeLike(val start: Long, val end: Long)
}
