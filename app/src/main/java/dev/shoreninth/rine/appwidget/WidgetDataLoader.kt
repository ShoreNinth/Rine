package dev.shoreninth.rine.appwidget

import android.content.Context
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import java.util.Calendar

/** 小组件三栏显示值。 */
data class WidgetValues(val left: String, val center: String, val right: String) {
    companion object {
        /** 数据还没算出来时的占位（原版先把三栏写成 "..."）。 */
        val PLACEHOLDER = WidgetValues("...", "...", "...")
    }
}

/** 一次刷新需要的全部数据。 */
data class WidgetSnapshot(
    val values: WidgetValues,
    val bookName: String,
    val bookIcon: String?
)

/**
 * 小组件数据计算。
 *
 * 对应原版 `c3.q.o(type, bookId)` 的 24 种统计口径，金额格式化走 [AmountUtils.compact]
 * （与原版 `utils.b.g` 一致），隐身走 [Settings.hideAmount]。
 *
 * 统计口径（与原版 c3.q 对齐）：
 * 1. 预算取默认（isDefault）预算项，按预算项的类别/账户/商家/标签/角色筛选，并使用记账月边界；
 * 2. 净资产/总资产/总负债按「计入净资产 + 适用当前账本」的账户汇总，信用卡余额抵负债、
 *    借贷账户按余额正负分列，可选把待报销计入资产（原版 c3/n.java）。
 */
object WidgetDataLoader {

    private const val HIDE_TEXT = "****"
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    /** 计算三栏数值 + 账本名/封面（用于 MIUI 小部件标题与封面）。 */
    suspend fun load(context: Context, config: WidgetConfig): WidgetSnapshot {
        val calculator = Calculator(context.applicationContext, config)
        calculator.prepare()
        return WidgetSnapshot(
            values = WidgetValues(
                left = calculator.text(config.a1),
                center = calculator.text(config.a2),
                right = calculator.text(config.a3)
            ),
            bookName = calculator.bookName(),
            bookIcon = calculator.bookIcon()
        )
    }

    /** 只算三栏数值（数据设置页的预览用）。 */
    suspend fun values(context: Context, config: WidgetConfig): WidgetValues = load(context, config).values

    /** 单次刷新内的账目缓存 + 各类口径换算。 */
    private class Calculator(
        private val context: Context,
        private val config: WidgetConfig
    ) {

        private val db = AppDatabase.get(context)
        private val settings = Settings.get(context)

        private var book: AccountBookEntity = AccountBookEntity()
        private var details: List<DetailEntity> = emptyList()
        private var budgets: List<BudgetItemEntity> = emptyList()

        private var totalAssets = 0.0
        private var totalDebt = 0.0
        private var netAssets = 0.0

        suspend fun prepare() {
            val books = db.accountBookDao().all()
            book = resolveBook(books)
            if (book.id > 0L) {
                details = db.detailDao().listRange(book.id, 0L, Long.MAX_VALUE)
                budgets = db.budgetDao().list(book.id)
            }
            loadAccounts()
        }

        fun bookName(): String = book.name

        fun bookIcon(): String? = book.icon

        /** 金额文字：隐身 > 原版三段式（亿 / 千分位 / 万）。 */
        fun text(type: Int): String =
            if (settings.hideAmount) HIDE_TEXT else formatAmount(value(type))

        /**
         * 原版 com.cxincx.xxjz.utils.b.g(double)：
         * |v| ≥ 1e8 用「亿」，|v| < 1e6 用千分位（###,##0.00），其余用「万」。
         * 组件上 1000 元要显示 1,000.00，不能沿用记账页的 AmountUtils.compact。
         */
        private fun formatAmount(v: Double): String {
            val abs = kotlin.math.abs(v)
            return when {
                abs >= 1.0E8 -> java.math.BigDecimal(v / 1.0E8)
                    .setScale(2, java.math.RoundingMode.HALF_UP).toString() + "亿"
                abs < 1000000.0 -> java.text.DecimalFormat("###,##0.00").format(
                    java.math.BigDecimal(java.lang.Double.toString(v))
                        .setScale(2, java.math.RoundingMode.HALF_UP).toDouble()
                )
                else -> java.math.BigDecimal(v / 10000.0)
                    .setScale(2, java.math.RoundingMode.HALF_UP).toString() + "万"
            }
        }

        // ---------------- 口径换算 ----------------

        private fun value(type: Int): Double {
            val now = System.currentTimeMillis()
            return when (type) {
                WidgetTypes.DAY_SPEEDING -> sum(DetailEntity.TYPE_SPEEDING, dayStart(now), dayStart(now) + DAY_MILLIS)
                WidgetTypes.DAY_INCOME -> sum(DetailEntity.TYPE_INCOME, dayStart(now), dayStart(now) + DAY_MILLIS)
                WidgetTypes.DAY_BALANCE -> value(WidgetTypes.DAY_INCOME) - value(WidgetTypes.DAY_SPEEDING)

                WidgetTypes.WEEK_SPEEDING -> sum(DetailEntity.TYPE_SPEEDING, weekRange().first, weekRange().second)
                WidgetTypes.WEEK_INCOME -> sum(DetailEntity.TYPE_INCOME, weekRange().first, weekRange().second)
                WidgetTypes.WEEK_BALANCE -> value(WidgetTypes.WEEK_INCOME) - value(WidgetTypes.WEEK_SPEEDING)

                WidgetTypes.MONTH_SPEEDING -> sum(DetailEntity.TYPE_SPEEDING, monthRange().first, monthRange().second)
                WidgetTypes.MONTH_INCOME -> sum(DetailEntity.TYPE_INCOME, monthRange().first, monthRange().second)
                WidgetTypes.MONTH_BALANCE -> value(WidgetTypes.MONTH_INCOME) - value(WidgetTypes.MONTH_SPEEDING)

                WidgetTypes.YEAR_SPEEDING -> sum(DetailEntity.TYPE_SPEEDING, yearRange().first, yearRange().second)
                WidgetTypes.YEAR_INCOME -> sum(DetailEntity.TYPE_INCOME, yearRange().first, yearRange().second)
                WidgetTypes.YEAR_BALANCE -> value(WidgetTypes.YEAR_INCOME) - value(WidgetTypes.YEAR_SPEEDING)

                WidgetTypes.TODAY_BUDGET -> todayBudget()
                WidgetTypes.BUDGET -> budgetRemaining()
                WidgetTypes.BUDGET_DAY -> Math.max(0.0, budgetRemaining()) / daysLeftInMonth().toDouble()

                WidgetTypes.SPEEDING_AVG -> value(WidgetTypes.MONTH_SPEEDING) / daysElapsedInMonth().toDouble()
                WidgetTypes.INCOME_AVG -> value(WidgetTypes.MONTH_INCOME) / daysElapsedInMonth().toDouble()
                WidgetTypes.BALANCE_AVG -> value(WidgetTypes.MONTH_BALANCE) / daysElapsedInMonth().toDouble()

                WidgetTypes.NET_ASSETS -> netAssets
                WidgetTypes.ASSETS -> totalAssets
                WidgetTypes.DEBT -> totalDebt

                WidgetTypes.SUM_SPEEDING -> sum(DetailEntity.TYPE_SPEEDING, null, null)
                WidgetTypes.SUM_INCOME -> sum(DetailEntity.TYPE_INCOME, null, null)
                WidgetTypes.SUM_BALANCE -> value(WidgetTypes.SUM_INCOME) - value(WidgetTypes.SUM_SPEEDING)

                else -> 0.0
            }
        }

        /** 区间收支合计：金额 - 已退款金额（原版 c3.q.F / G 的统计条件）。 */
        private fun sum(detailType: Int, start: Long?, end: Long?): Double {
            var result = 0.0
            details.forEach { detail ->
                if (!statUsable(detail)) return@forEach
                if (detail.detailType != detailType) return@forEach
                if (start != null && detail.time < start) return@forEach
                if (end != null && detail.time >= end) return@forEach
                // 原版 c3.q.F：只有支出/收入（DetailEntity.y）才扣退款，转账/借贷不扣
                result += if (detailType == DetailEntity.TYPE_SPEEDING || detailType == DetailEntity.TYPE_INCOME) {
                    detail.amount - detail.refundAmount
                } else {
                    detail.amount
                }
            }
            return AccountRepository.round(result)
        }

        /** 原版 c3.q.G：排除删除/预记账/不计收支/报销明细（bx != 0）。 */
        private fun statUsable(detail: DetailEntity): Boolean =
            !detail.isDelete && !detail.isPre && !detail.isNotInclude && detail.bx == 0

        // ---------------- 预算 ----------------

        /**
         * 预算项：原版 c3.q.C(bookId) 先找 isDefault；账本没有预算项时用 BudgetItemEntity.c(bookId, true)
         * 合成一个「本月预算」（原版没有全局预算表，这里按新建账本的默认额度补一条）。
         */
        private fun budgetItem(): BudgetItemEntity? {
            budgets.firstOrNull { it.isDefault }?.let { return it }
            budgets.firstOrNull()?.let { return it }
            val range = monthRange()
            return BudgetItemEntity(
                bookId = book.id,
                name = "本月预算",
                icon = "iw7c_155",
                amount = 2000.0,
                type = BudgetItemEntity.TYPE_MONTH,
                startDate = range.first,
                endDate = range.second,
                isRepeat = true,
                detailType = 0,
                isDefault = true,
                showHome = true,
                order = -1
            )
        }

        /** 预算总额（原版 BudgetItemEntity.d()）：金额 + 结余转入 + 有效期内转入金额。 */
        private fun budgetAmount(item: BudgetItemEntity): Double {
            var amount = item.amount + item.carryOverAmount
            if (!item.isRepeat || System.currentTimeMillis() <= item.transferValidTime) {
                amount += item.transferAmount
            }
            return AccountRepository.round(amount)
        }

        /**
         * 预算周期：原版小组件恒用「记账月」边界（c3/q.java:106 取 q2.d.n()/k()），
         * 与预算项自身是周/月/年无关，所以这里不再看 item.type。
         */
        private fun budgetRange(item: BudgetItemEntity): Pair<Long, Long> = monthRange()

        private fun budgetRemaining(): Double {
            val item = budgetItem() ?: return 0.0
            val range = budgetRange(item)
            return AccountRepository.round(budgetAmount(item) - budgetSpent(item, range.first, range.second))
        }

        /**
         * 预算已用金额（原版 c3.q.h / i）：
         * 1. 按预算项的类别/账户/商家/标签/角色筛选取数；
         * 2. 不排除「不计收支」，但排除报销明细（isReimbursement = false）；
         * 3. 所有类型都扣退款金额；detailType = 2（结余预算）时按「收入 − 支出」计算。
         */
        private fun budgetSpent(item: BudgetItemEntity, start: Long, end: Long): Double {
            if (item.detailType == 2) {
                return AccountRepository.round(
                    budgetTypeSum(item, DetailEntity.TYPE_INCOME, start, end) -
                        budgetTypeSum(item, DetailEntity.TYPE_SPEEDING, start, end)
                )
            }
            return budgetTypeSum(item, item.detailType, start, end)
        }

        private fun budgetTypeSum(item: BudgetItemEntity, detailType: Int, start: Long, end: Long): Double {
            var result = 0.0
            details.forEach { detail ->
                if (detail.isDelete || detail.isPre || detail.isReimbursement) return@forEach
                if (detail.detailType != detailType) return@forEach
                if (detail.time < start || detail.time >= end) return@forEach
                if (item.itemTypes.isNotEmpty() && !item.itemTypes.contains(detail.itemTypeId)) return@forEach
                if (item.accounts.isNotEmpty() && !item.accounts.contains(detail.accountId)) return@forEach
                if (item.shops.isNotEmpty() && !item.shops.contains(detail.shopId)) return@forEach
                if (item.tags.isNotEmpty() && item.tags.none { detail.tagIds.contains(it) }) return@forEach
                if (item.members.isNotEmpty() && item.members.none { detail.memberIds.contains(it) }) return@forEach
                result += detail.amount - detail.refundAmount
            }
            return AccountRepository.round(result)
        }

        /** 今日预算 = 剩余预算摊到今天后，再扣掉今天已花的（原版 c3.q.o(23, book)）。 */
        private fun todayBudget(): Double {
            val remaining = budgetRemaining()
            val now = System.currentTimeMillis()
            val spentToday = sum(DetailEntity.TYPE_SPEEDING, dayStart(now), dayStart(now) + DAY_MILLIS)
            val left = daysLeftInMonth().toDouble()
            return Math.max(0.0, Math.max(0.0, (remaining + spentToday) / left) - spentToday)
        }

        // ---------------- 净资产 ----------------

        /**
         * 净资产 / 总资产 / 总负债（原版 c3/n.java:37-75 + c3/q.java:389-403）。
         *
         * 1. 只有「未删除 + 计入净资产」且适用当前账本的账户参与（原版 q.a 按 AccountEntity_.books 过滤，
         *    books 为空视为全部账本）；
         * 2. 信用卡：余额取反后全部计入负债（溢缴款抵负债，与原版 type==2 分支一致）；
         * 3. 借贷账户：余额 >= 0 计资产，否则计负债（原版 type==7 分支）；
         * 4. 其它账户余额全部计资产；
         * 5. 「待报销计入净资产」打开时，把待报销余额（支出 + bx=1）加到资产（原版 q.k().f490b）。
         */
        private suspend fun loadAccounts() {
            val repository = AccountRepository(db)
            val accounts = repository.accounts()
            val allDetails = repository.allDetails()
            val netAccountIds = accounts.filter { account ->
                if (!account.isRecordNetAssets) return@filter false
                if (book.id <= 0L) return@filter true
                account.books.isEmpty() || account.books.contains(book.id)
            }.map { it.id }.toSet()

            var total = 0.0
            var debt = 0.0
            accounts.forEach { account ->
                if (!netAccountIds.contains(account.id)) return@forEach
                val balance = AccountRepository.balanceOf(account.id, allDetails)
                when (account.type) {
                    AccountEntity.TYPE_CREDIT -> debt += -balance
                    AccountEntity.TYPE_BORROW ->
                        if (balance >= 0.0) total += balance else debt += -balance
                    else -> total += balance
                }
            }
            if (settings.bxInclude) {
                total += details.filter {
                    it.detailType == DetailEntity.TYPE_SPEEDING &&
                        it.bx == DetailEntity.BX_WAIT &&
                        !it.isDelete && !it.isPre &&
                        netAccountIds.contains(it.accountId)
                }.sumOf { dev.shoreninth.rine.bx.BxFormat.bxRemain(it) }
            }
            totalAssets = AccountRepository.round(total)
            totalDebt = AccountRepository.round(debt)
            netAssets = AccountRepository.round(total - debt)
        }


        // ---------------- 账本 / 日期 ----------------

        private suspend fun resolveBook(books: List<AccountBookEntity>): AccountBookEntity {
            if (config.book > 0L) {
                books.firstOrNull { it.id == config.book }?.let { return it }
            }
            val current = settings.currentBookId
            if (current > 0L) {
                books.firstOrNull { it.id == current }?.let { return it }
            }
            return books.firstOrNull() ?: AccountBookEntity()
        }

        private fun dayStart(time: Long): Long {
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = time
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            return calendar.timeInMillis
        }

        /** 记账月（月起始日可配置）。 */
        private fun monthRange(): Pair<Long, Long> {
            val calendar = Calendar.getInstance()
            return DateUtils.monthRange(
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                settings.monthStartDay
            )
        }

        /** 记账周（一周起始日 1=周一 … 7=周日）。 */
        private fun weekRange(): Pair<Long, Long> {
            val calendar = Calendar.getInstance()
            val today = dayStart(calendar.timeInMillis)
            calendar.timeInMillis = today
            val currentDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
            val firstDay = settings.weekStartDay.coerceIn(1, 7)
            val firstDayOfWeek = if (firstDay == 7) Calendar.SUNDAY else firstDay + 1
            var diff = currentDayOfWeek - firstDayOfWeek
            if (diff < 0) diff += 7
            val start = today - diff * DAY_MILLIS
            return start to start + 7 * DAY_MILLIS
        }

        private fun yearRange(): Pair<Long, Long> {
            val calendar = Calendar.getInstance()
            val year = calendar.get(Calendar.YEAR)
            calendar.clear()
            calendar.set(year, Calendar.JANUARY, 1, 0, 0, 0)
            val start = calendar.timeInMillis
            calendar.add(Calendar.YEAR, 1)
            return start to calendar.timeInMillis
        }

        /** 本月已过天数（原版 q2.d.j()，最少 1）。 */
        private fun daysElapsedInMonth(): Int {
            val calendar = Calendar.getInstance()
            val day = calendar.get(Calendar.DAY_OF_MONTH)
            val startDay = settings.monthStartDay.coerceIn(1, 28)
            val elapsed = if (startDay == 1) {
                day
            } else if (day >= startDay) {
                day - startDay + 1
            } else {
                val previous = calendar.clone() as Calendar
                previous.add(Calendar.MONTH, -1)
                previous.getActualMaximum(Calendar.DAY_OF_MONTH) - startDay + 1 + day
            }
            return elapsed.coerceAtLeast(1)
        }

        /** 本月剩余天数（含今天，原版 q2.d.q()，最少 1）。 */
        private fun daysLeftInMonth(): Int {
            val calendar = Calendar.getInstance()
            val day = calendar.get(Calendar.DAY_OF_MONTH)
            val startDay = settings.monthStartDay.coerceIn(1, 28)
            val left = if (startDay == 1) {
                calendar.getActualMaximum(Calendar.DAY_OF_MONTH) - day + 1
            } else if (day < startDay) {
                startDay - day
            } else {
                calendar.getActualMaximum(Calendar.DAY_OF_MONTH) - day + startDay
            }
            return left.coerceAtLeast(1)
        }
    }
}
