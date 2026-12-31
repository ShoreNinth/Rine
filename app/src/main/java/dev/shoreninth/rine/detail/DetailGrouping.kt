package dev.shoreninth.rine.detail

import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.entity.DetailEntity
import java.util.Calendar
import java.util.Locale

/** 明细分组（按日分组 / 按金额分组）。 */
data class DetailGroup(
    /** 分组标题：日分组为「11-08 周六」，金额排序为「由高到低」/「由低到高」，年账单为「yyyy-MM」。 */
    val title: String,
    /** 日分组起始时间，金额排序时为 0。 */
    val dayStart: Long,
    val items: List<DetailEntity>,
    val income: Double,
    val expense: Double,
    /** 年账单分组：年份标签（原版 o1.h.r，如「2026」），日分组/金额排序为 null。 */
    val yearLabel: String? = null,
    /** 年账单分组：月份标签（原版 o1.h.o，如「11月」），日分组/金额排序为 null。 */
    val monthLabel: String? = null
)

/** 顶部统计卡数据（本月收入 / 支出 / 结余 + 日均）。 */
data class DetailStats(
    val income: Double = 0.0,
    val expense: Double = 0.0,
    val balance: Double = 0.0,
    val avgIncome: Double = 0.0,
    val avgExpense: Double = 0.0,
    val avgBalance: Double = 0.0,
    /** 区间大于 1 天才显示日均。 */
    val showAvg: Boolean = false,
    val count: Int = 0,
    /** 「共 12 笔 时间最新优先」。 */
    val sortText: String = "",
    /** 优惠合计（仅优惠模式下使用，原版 SearchViewModel 的 fVar.d）。 */
    val preferential: Double = 0.0,
    /** 日均优惠（仅优惠模式下使用，原版 DetailListActivity.getAvgPreferential）。 */
    val avgPreferential: Double = 0.0,
    /** 是否处于优惠模式（原版 isPreferentialMode：筛选条件含「有优惠」）。 */
    val preferentialMode: Boolean = false
)

/**
 * 明细分组的构建与合计口径（复刻原版 DetailListViewModel.transformData）。
 *
 * 合计规则：
 * - 已报销（bx != 0）或「不计入收支」（isNotInclude）的明细不计入任何合计；
 * - 有成员分摊（memberSumAmount != -1）时用分摊金额，否则用「金额 - 已退款金额」。
 */
object DetailGrouping {

    const val SORT_DATE_DESC = 0
    const val SORT_DATE_ASC = 1
    const val SORT_AMOUNT_DESC = 2
    const val SORT_AMOUNT_ASC = 3

    fun isSortByAmount(sortType: Int): Boolean =
        sortType == SORT_AMOUNT_DESC || sortType == SORT_AMOUNT_ASC

    /** 单条明细参与合计的金额。 */
    fun sumAmount(detail: DetailEntity): Double =
        if (detail.memberSumAmount >= 0.0) detail.memberSumAmount else detail.amount - detail.refundAmount

    /** 是否计入合计。 */
    fun countsInTotal(detail: DetailEntity): Boolean =
        detail.bx == DetailEntity.BX_NONE && !detail.isNotInclude

    /** 时间降序 → id 降序（原版 detail/base/e.java:23-50 的 tie-break，升/降序都用这一支）。 */
    private val tieByTimeDesc: Comparator<DetailEntity> = Comparator { a, b ->
        val byTime = java.lang.Long.compare(b.time, a.time)
        if (byTime != 0) byTime else java.lang.Long.compare(b.id, a.id)
    }

    /**
     * 金额排序的比较口径（原版 detail/base/e.java:23-50）：
     * 两边都有成员分摊（memberSumAmount != -1）才比分摊金额，否则比「金额 - 已退款金额」；
     * 金额相同再按时间降序、id 降序（升序排序的 tie 也是降序）。
     */
    private fun compareAmount(a: DetailEntity, b: DetailEntity, desc: Boolean): Int {
        val result = if (a.memberSumAmount != -1.0 && b.memberSumAmount != -1.0) {
            java.lang.Double.compare(
                if (desc) b.memberSumAmount else a.memberSumAmount,
                if (desc) a.memberSumAmount else b.memberSumAmount
            )
        } else {
            val amountA = a.amount - a.refundAmount
            val amountB = b.amount - b.refundAmount
            java.lang.Double.compare(if (desc) amountB else amountA, if (desc) amountA else amountB)
        }
        return if (result != 0) result else tieByTimeDesc.compare(a, b)
    }

    fun sort(list: List<DetailEntity>, sortType: Int): List<DetailEntity> = when (sortType) {
        SORT_DATE_ASC -> list.sortedWith(compareBy<DetailEntity> { it.time }.thenBy { it.id })
        SORT_AMOUNT_DESC -> list.sortedWith(Comparator { a, b -> compareAmount(a, b, desc = true) })
        SORT_AMOUNT_ASC -> list.sortedWith(Comparator { a, b -> compareAmount(a, b, desc = false) })
        else -> list.sortedWith(tieByTimeDesc)
    }

    fun totalIncome(list: List<DetailEntity>): Double = DetailFormat.round(
        list.filter { it.detailType == DetailEntity.TYPE_INCOME && countsInTotal(it) }.sumOf { sumAmount(it) }
    )

    fun totalExpense(list: List<DetailEntity>): Double = DetailFormat.round(
        list.filter { it.detailType == DetailEntity.TYPE_SPEEDING && countsInTotal(it) }.sumOf { sumAmount(it) }
    )

    /** 分组：按日分组（时间/金额排序都在组内生效），金额排序时只有一组。 */
    fun build(list: List<DetailEntity>, sortType: Int): List<DetailGroup> {
        if (list.isEmpty()) return emptyList()
        val sorted = sort(list, sortType)
        if (isSortByAmount(sortType)) {
            // 原版 SearchViewModel:103-107 金额排序只有一组，标题「由高到低」/「由低到高」；
            // :160-164 金额排序时不写组头合计（保持 0），合计只出现在顶部统计卡。
            return listOf(
                DetailGroup(
                    title = if (sortType == SORT_AMOUNT_DESC) "由高到低" else "由低到高",
                    dayStart = 0L,
                    items = sorted,
                    income = 0.0,
                    expense = 0.0
                )
            )
        }
        val groups = LinkedHashMap<Long, MutableList<DetailEntity>>()
        sorted.forEach { detail ->
            val key = DateUtils.dayStart(detail.time)
            groups.getOrPut(key) { mutableListOf() }.add(detail)
        }
        return groups.map { (day, items) ->
            DetailGroup(
                title = DetailFormat.dayTitle(day),
                dayStart = day,
                items = items,
                income = totalIncome(items),
                expense = totalExpense(items)
            )
        }
    }

    /**
     * 年账单分组（原版 DetailYearListAdapter + DetailListViewModel.transformData 的年份分支）：
     * 按「年+月」分组，tv_year = o1.h.r(time)（yyyy），tv_month = o1.h.o(time)（M月），
     * 组头显示收/支/结余；明细行内显示日期（原版 ChildHolder 固定 showDate = true）。
     */
    fun buildMonths(list: List<DetailEntity>): List<DetailGroup> {
        if (list.isEmpty()) return emptyList()
        val sorted = sort(list, SORT_DATE_DESC)
        val groups = LinkedHashMap<String, MutableList<DetailEntity>>()
        sorted.forEach { detail ->
            val cal = Calendar.getInstance()
            cal.timeInMillis = detail.time
            val key = String.format(
                Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1
            )
            groups.getOrPut(key) { mutableListOf() }.add(detail)
        }
        return groups.map { (key, items) ->
            val cal = Calendar.getInstance()
            cal.timeInMillis = items.first().time
            val groupYear = cal.get(Calendar.YEAR)
            val groupMonth = cal.get(Calendar.MONTH) + 1
            DetailGroup(
                title = key,
                dayStart = DateUtils.monthRange(groupYear, groupMonth - 1, 1).first,
                items = items,
                income = totalIncome(items),
                expense = totalExpense(items),
                yearLabel = groupYear.toString(),
                monthLabel = "${groupMonth}月"
            )
        }
    }

    /**
     * 优惠合计：支出明细的 preferentialAmount 之和。
     * 原版 SearchViewModel.java:151-153 对 detailType == 0 的明细累加 preferentialAmount（与报销/不计入收支无关）。
     */
    fun totalPreferential(list: List<DetailEntity>): Double = DetailFormat.round(
        list.filter { it.detailType == DetailEntity.TYPE_SPEEDING }.sumOf { it.preferentialAmount }
    )

    /** 统计卡数据。 */
    fun stats(
        list: List<DetailEntity>,
        showAvg: Boolean,
        days: Int,
        sortText: String,
        preferentialMode: Boolean = false
    ): DetailStats {
        val income = totalIncome(list)
        val expense = totalExpense(list)
        val balance = DetailFormat.round(income - expense)
        val dayCount = if (days > 0) days else 1
        val preferential = if (preferentialMode) totalPreferential(list) else 0.0
        return DetailStats(
            income = income,
            expense = expense,
            balance = balance,
            avgIncome = DetailFormat.round(income / dayCount),
            avgExpense = DetailFormat.round(expense / dayCount),
            avgBalance = DetailFormat.round(balance / dayCount),
            showAvg = showAvg,
            count = list.size,
            sortText = sortText,
            preferential = preferential,
            avgPreferential = DetailFormat.round(preferential / dayCount),
            preferentialMode = preferentialMode
        )
    }

    /**
     * 日均分母：区间天数（不含未来），至少 1 天。
     * 原版：days = m.j(start, min(end, today))。
     */
    fun daysOf(start: Long, end: Long): Int {
        // 原版 DetailListViewModel.calAvg：n10 = min(end, 今天 23:59:59.999)，
        // days = ceil(|日首(n10) - 日首(start)| / 天) + 1（含首尾，故 +1）。
        val todayEnd = DateUtils.dayStart(System.currentTimeMillis()) + DetailFormat.DAY - 1
        val limit = if (end < todayEnd) end else todayEnd
        if (limit <= start) return 1
        val days = ((DateUtils.dayStart(limit) - DateUtils.dayStart(start)) / DetailFormat.DAY).toInt() + 1
        return if (days < 1) 1 else days
    }
}
