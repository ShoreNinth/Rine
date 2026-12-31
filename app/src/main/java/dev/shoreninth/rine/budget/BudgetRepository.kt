package dev.shoreninth.rine.budget

import android.content.Context
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import java.util.Calendar

/**
 * 预算读写与统计（原版 s3.c + BudgetViewModel + c3.q 的预算部分）。
 *
 * 数据表：data/entity/BudgetEntity.kt 里的 [BudgetItemEntity]（原版 BudgetItemEntity）。
 * 口径：见 docs/spec/flows.md「8 预算」。
 */
class BudgetRepository(
    private val db: AppDatabase,
    private val context: Context
) {

    // ---------------- 基础读写 ----------------

    suspend fun all(bookId: Long): List<BudgetItemEntity> = db.budgetDao().list(bookId)

    suspend fun find(id: Long): BudgetItemEntity? = db.budgetDao().find(id)

    /** 保存预算（新建 / 编辑）；speeding / todaySpeeding 是运行时值，不落库。 */
    suspend fun save(item: BudgetItemEntity): Long {
        val now = System.currentTimeMillis()
        item.speeding = 0.0
        item.todaySpeeding = 0.0
        if (item.isCarryOver) {
            item.nextCarryOverTime = BudgetPeriod.nextPeriodStart(item, now)
        } else {
            item.nextCarryOverTime = 0
        }
        val id = if (item.id == 0L) db.budgetDao().insert(item) else {
            db.budgetDao().update(item)
            item.id
        }
        // 原版 o1.a.java:641 / setting/v0.java:30：预算变更后立刻刷新桌面小组件
        runCatching { dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh() }
        return id
    }

    suspend fun delete(id: Long) {
        db.budgetDao().delete(id)
        runCatching { dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh() }
    }

    /** 拖动排序后整组落库（原版 budget/i.java 的 onStateChanged；order 值已在适配器内互换）。 */
    suspend fun saveOrder(items: List<BudgetItemEntity>) {
        items.forEach { db.budgetDao().update(it) }
    }

    suspend fun setShowHome(id: Long, showHome: Boolean) {
        val item = db.budgetDao().find(id) ?: return
        item.showHome = showHome
        db.budgetDao().update(item)
    }

    suspend fun setHide(id: Long, hide: Boolean) {
        val item = db.budgetDao().find(id) ?: return
        item.isHide = hide
        db.budgetDao().update(item)
    }

    suspend fun setName(id: Long, name: String) {
        val item = db.budgetDao().find(id) ?: return
        item.name = name
        db.budgetDao().update(item)
    }

    // ---------------- 列表（预算页） ----------------

    /**
     * 按周期类型分组加载预算（复刻原版 s3.c）：
     * - [dateType] = -2 全部 / -1 仅自定义 / 0 月 / 1 年 / 2 周；
     * - 周期预算按 type 分组，一次性预算（isRepeat=false）单独归入「自定义」组；
     * - 每个条目的 speeding 会被填上（命中该预算的明细合计）。
     */
    suspend fun loadGroups(
        bookId: Long,
        detailType: Int,
        dateType: Int = DATE_TYPE_ALL,
        year: Int = Calendar.getInstance().get(Calendar.YEAR),
        month: Int = Calendar.getInstance().get(Calendar.MONTH),
        monthStartDay: Int = 0,
        weekStartDay: Int = 0,
        showHideOnly: Boolean = false
    ): List<BudgetGroup> {
        val settings = Settings.get(context)
        val startDay = if (monthStartDay > 0) monthStartDay else settings.monthStartDay
        val weekDay = if (weekStartDay > 0) weekStartDay else settings.weekStartDay
        val all = db.budgetDao().list(bookId).filter { it.detailType == detailType }
        val hideFiltered = all.filter { if (showHideOnly) it.isHide else !it.isHide }
        val repeatItems = if (dateType == DATE_TYPE_CUSTOM) emptyList()
        else hideFiltered.filter { it.isRepeat && (dateType == DATE_TYPE_ALL || it.type == dateType) }

        val groups = mutableListOf<BudgetGroup>()
        repeatItems.groupBy { it.type }.forEach { (type, items) ->
            groups.add(BudgetGroup(title = groupTitle(type, detailType), dateType = type, items = items.toMutableList()))
        }
        if (dateType == DATE_TYPE_CUSTOM || dateType == DATE_TYPE_ALL) {
            val customItems = hideFiltered.filter { !it.isRepeat }
            if (customItems.isNotEmpty()) {
                groups.add(
                    BudgetGroup(
                        title = context.getString(R.string.custom),
                        dateType = DATE_TYPE_CUSTOM,
                        items = customItems.toMutableList()
                    )
                )
            }
        }
        groups.sortBy { BudgetGroup.sortWeight(it.dateType) }

        val items = groups.flatMap { it.items }
        val details = loadDetails(bookId, items, year, month, startDay, weekDay)
        items.forEach { item ->
            val range = BudgetPeriod.effectiveRange(item, year, month, startDay, weekDay)
            item.speeding = BudgetCalc.speedingOf(details, item, range.start, range.end)
            item.todaySpeeding = 0.0
        }
        return groups
    }

    // ---------------- 总览（首页预算卡接口） ----------------

    /**
     * 首页 / 预算页预算总览。
     *
     * @param bookId 账本 id
     * @param year 年份（月预算按该月对齐）
     * @param month 月份，0 起（Calendar.MONTH）
     * @param detailType 0 支出预算 / 1 收入目标 / 2 结余目标
     * @param showHomeOnly 只统计「在应用首页显示」的预算
     */
    suspend fun loadBudgetSummary(
        bookId: Long,
        year: Int,
        month: Int,
        detailType: Int = 0,
        showHomeOnly: Boolean = false,
        monthStartDay: Int = 0,
        weekStartDay: Int = 0
    ): BudgetSummary {
        val settings = Settings.get(context)
        val startDay = if (monthStartDay > 0) monthStartDay else settings.monthStartDay
        val weekDay = if (weekStartDay > 0) weekStartDay else settings.weekStartDay
        val items = db.budgetDao().list(bookId)
            .filter { it.detailType == detailType && !it.isHide && (!showHomeOnly || it.showHome) }
        val details = loadDetails(bookId, items, year, month, startDay, weekDay)
        return BudgetCalc.summarize(items, year, month, startDay, weekDay, details)
    }

    /** 命中某个预算的明细（预算详情预览用）。 */
    suspend fun matchedDetails(
        bookId: Long,
        item: BudgetItemEntity,
        year: Int,
        month: Int,
        monthStartDay: Int = 0,
        weekStartDay: Int = 0
    ): List<DetailEntity> {
        val settings = Settings.get(context)
        val startDay = if (monthStartDay > 0) monthStartDay else settings.monthStartDay
        val weekDay = if (weekStartDay > 0) weekStartDay else settings.weekStartDay
        val range = BudgetPeriod.effectiveRange(item, year, month, startDay, weekDay)
        return db.detailDao().listRange(bookId, range.start, range.end)
    }

    // ---------------- 默认预算（原版 BudgetItemEntity.c） ----------------

    /**
     * 新建默认预算：名称「本月预算」、周期=月、区间=本月、首页显示。
     *
     * 简化：原版会回读旧版 BudgetEntity.limit 作为默认额度，新工程不做旧数据迁移，默认额度为 0。
     */
    suspend fun defaultItem(bookId: Long, detailType: Int = 0): BudgetItemEntity {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val (start, next) = DateUtils.monthRange(year, month, 1)
        return BudgetItemEntity(
            bookId = bookId,
            name = "本月预算",
            icon = "iw7c_155",
            amount = 0.0,
            type = BudgetItemEntity.TYPE_MONTH,
            startDate = start,
            endDate = next,
            isRepeat = true,
            detailType = detailType,
            isDefault = false,
            showHome = true,
            order = -1
        )
    }

    // ---------------- 内部 ----------------

    /** 一次性查出所有条目覆盖区间内的明细（避免逐条查询）。 */
    private suspend fun loadDetails(
        bookId: Long,
        items: List<BudgetItemEntity>,
        year: Int,
        month: Int,
        monthStartDay: Int,
        weekStartDay: Int
    ): List<DetailEntity> {
        if (items.isEmpty()) return emptyList()
        var minStart = Long.MAX_VALUE
        var maxEnd = Long.MIN_VALUE
        items.forEach { item ->
            val range = BudgetPeriod.effectiveRange(item, year, month, monthStartDay, weekStartDay)
            if (range.start < minStart) minStart = range.start
            if (range.end > maxEnd) maxEnd = range.end
        }
        if (minStart == Long.MAX_VALUE || maxEnd == Long.MIN_VALUE) return emptyList()
        return db.detailDao().listRange(bookId, minStart, maxEnd)
    }

    private fun groupTitle(type: Int, detailType: Int): String = when (type) {
        BudgetItemEntity.TYPE_YEAR ->
            context.getString(if (detailType == 0) R.string.budget_type_year else R.string.budget_type_year2)
        BudgetItemEntity.TYPE_WEEK ->
            context.getString(if (detailType == 0) R.string.budget_type_week else R.string.budget_type_week2)
        else ->
            context.getString(if (detailType == 0) R.string.budget_type_month else R.string.budget_type_month2)
    }

    companion object {
        /** 全部周期类型。 */
        const val DATE_TYPE_ALL = -2
        /** 仅自定义（一次性）。 */
        const val DATE_TYPE_CUSTOM = -1

        fun get(context: Context): BudgetRepository =
            BudgetRepository(AppDatabase.get(context), context.applicationContext)

        /**
         * 首页预算卡数据接口：一行取到「总额/已用/剩余/进度」。
         *
         * 用法：
         *   val summary = BudgetRepository.loadHomeSummary(context, bookId, year, month)
         *   summary.total / summary.used / summary.remain / summary.progress
         */
        suspend fun loadHomeSummary(
            context: Context,
            bookId: Long,
            year: Int,
            month: Int,
            detailType: Int = 0,
            showHomeOnly: Boolean = true
        ): BudgetSummary = get(context).loadBudgetSummary(
            bookId = bookId,
            year = year,
            month = month,
            detailType = detailType,
            showHomeOnly = showHomeOnly
        )
    }
}
