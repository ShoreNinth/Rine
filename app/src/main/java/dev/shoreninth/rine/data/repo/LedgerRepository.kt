package dev.shoreninth.rine.data.repo

import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.appwidget.AppWidgetRefresher
import dev.shoreninth.rine.detail.DetailVisibility
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailEntity.Companion.TYPE_INCOME
import dev.shoreninth.rine.data.entity.DetailEntity.Companion.TYPE_SPEEDING
import dev.shoreninth.rine.data.entity.DetailEntity.Companion.TYPE_TRANSFER

/** 某一天的明细分组。 */
data class DayGroup(
    val dayStart: Long,
    val items: List<DetailEntity>
) {
    val expense: Double get() = items.filter { it.detailType == TYPE_SPEEDING }.sumOf { it.amount }
    val income: Double get() = items.filter { it.detailType == TYPE_INCOME }.sumOf { it.amount }
}

/** 某个月的账目数据。 */
data class MonthData(
    val year: Int,
    val month: Int,
    val start: Long,
    val end: Long,
    val details: List<DetailEntity>,
    val dayGroups: List<DayGroup>,
    val expense: Double,
    val income: Double,
    val balance: Double
)

/** 账目读写与统计（首页 / 明细页共用）。 */
class LedgerRepository(private val db: AppDatabase) {

    suspend fun loadMonth(
        bookId: Long,
        year: Int,
        month: Int,
        startDay: Int,
        hideSystemType: Boolean = true
    ): MonthData {
        val (start, end) = DateUtils.monthRange(year, month, startDay)
        return loadRange(bookId, start, end, hideSystemType).copy(year = year, month = month)
    }

    /**
     * 任意区间统计（报表的年账单 / 自定义区间用）。start/end 为左闭右开，
     * 与 DetailDao.listRange 的 `time >= start AND time < end` 一致。
     */
    suspend fun loadRange(
        bookId: Long,
        start: Long,
        end: Long,
        hideSystemType: Boolean = true
    ): MonthData {
        val list = DetailVisibility.filter(db.detailDao().listRange(bookId, start, end), hideSystemType)
        return aggregate(list, start, end)
    }

    /** 把一批明细汇总成区间统计（单本/多本共用）。 */
    private fun aggregate(list: List<DetailEntity>, start: Long, end: Long): MonthData {
        val groups = list.groupBy { DateUtils.dayStart(it.time) }
            .toSortedMap(compareByDescending { it })
            .map { (key, items) -> DayGroup(key, items) }
        val expense = list.filter { it.detailType == TYPE_SPEEDING && !it.isNotInclude && !it.isPre && it.bx == 0 }
            .sumOf { it.amount }
        val income = list.filter { it.detailType == TYPE_INCOME && !it.isNotInclude && !it.isPre && it.bx == 0 }
            .sumOf { it.amount }
        return MonthData(
            // 区间统计没有「月份」概念，year/month 由 loadMonth 补回
            year = 0,
            month = 0,
            start = start,
            end = end,
            details = list,
            dayGroups = groups,
            expense = expense,
            income = income,
            balance = income - expense
        )
    }

    /** 跨账本月度统计（报表「全部账本」/合并多个账本时使用）。 */
    suspend fun loadMonth(
        bookIds: List<Long>,
        year: Int,
        month: Int,
        startDay: Int,
        hideSystemType: Boolean = true
    ): MonthData {
        val (start, end) = DateUtils.monthRange(year, month, startDay)
        return loadRange(bookIds, start, end, hideSystemType).copy(year = year, month = month)
    }

    /** 跨账本区间统计：单本时走原查询，多本时按 bookId IN (...) 合并（原版 h3.b.a）。 */
    suspend fun loadRange(
        bookIds: List<Long>,
        start: Long,
        end: Long,
        hideSystemType: Boolean = true
    ): MonthData {
        if (bookIds.isEmpty()) return loadRange(0L, start, end, hideSystemType)
        val list = if (bookIds.size == 1) {
            db.detailDao().listRange(bookIds[0], start, end)
        } else {
            db.detailDao().listRangeBooks(bookIds, start, end)
        }
        return aggregate(DetailVisibility.filter(list, hideSystemType), start, end)
    }

    /** 最近 n 条明细（首页明细卡）。 */
    suspend fun latest(bookId: Long, limit: Int, hideSystemType: Boolean = true): List<DetailEntity> {
        // 直接用全量范围查最近记录
        val all = DetailVisibility.filter(db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE), hideSystemType)
        return all.take(limit)
    }

    suspend fun count(bookId: Long): Long = db.detailDao().count(bookId)

    suspend fun save(detail: DetailEntity): Long {
        val id = if (detail.id == 0L) {
            db.detailDao().insert(detail)
        } else {
            db.detailDao().update(detail)
            detail.id
        }
        AppWidgetRefresher.refresh()
        return id
    }

    suspend fun delete(id: Long) {
        db.detailDao().softDelete(id, System.currentTimeMillis())
        AppWidgetRefresher.refresh()
    }

    /** 重新计算账户余额（余额为派生值，由明细汇总；注意要跨全部账本聚合）。 */
    suspend fun recomputeAccountBalance(accountId: Long) {
        val account = db.accountDao().find(accountId) ?: return
        val details = db.accountBookDao().all().flatMap { book ->
            db.detailDao().listRange(book.id, 0L, Long.MAX_VALUE)
        }
        var balance = 0.0
        details.forEach { d ->
            if (d.isDelete || d.isPre) return@forEach
            when (d.detailType) {
                TYPE_INCOME -> if (d.accountId == accountId) balance += d.accountAmount
                TYPE_SPEEDING -> if (d.accountId == accountId) balance -= d.accountAmount
                TYPE_TRANSFER -> {
                    if (d.accountId == accountId) balance -= d.accountAmount
                    if (d.account2Id == accountId) balance += d.accountAmount2
                }
                DetailEntity.TYPE_BORROW -> {
                    if (d.accountId == accountId) balance -= d.accountAmount
                    if (d.account2Id == accountId) balance += d.accountAmount2
                }
                DetailEntity.TYPE_SYSTEM -> if (d.accountId == accountId) balance += d.accountAmount
            }
        }
        if (account.balance != balance) {
            db.accountDao().updateBalance(accountId, balance)
        }
    }
}