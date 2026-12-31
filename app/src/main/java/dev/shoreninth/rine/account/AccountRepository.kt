package dev.shoreninth.rine.account

import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

/**
 * 账户数据读写。
 *
 * 余额是派生值：由该账户的全部明细汇总得到（收入加、支出减、转账/借贷按转出与转入、
 * 系统明细按余额变更金额），对应原版 AccountEntity.f(...)。
 *
 * 注意：没有复用 LedgerRepository.recomputeAccountBalance，因为它只查 bookId=0 的明细，
 * 非 0 账本下会算成 0（已回报 Lead）。
 */
class AccountRepository(private val db: AppDatabase) {

    // ---------------- 读取 ----------------

    /** 全部未删除账户，按 order（0 用 id 兜底）排序。 */
    suspend fun accounts(): List<AccountEntity> =
        db.accountDao().all()
            .filter { !it.isDelete }
            .sortedWith(compareBy({ sortKey(it) }, { it.id }))

    suspend fun account(id: Long): AccountEntity? = db.accountDao().find(id)

    /** 账本 id（本工程单账本，取第一个未删除账本）。 */
    suspend fun book(id: Long): dev.shoreninth.rine.data.entity.AccountBookEntity? =
        db.accountBookDao().find(id)

    suspend fun books(): List<dev.shoreninth.rine.data.entity.AccountBookEntity> = db.accountBookDao().all()

    suspend fun bookId(): Long = db.accountBookDao().all().firstOrNull()?.id ?: 0L

    /** 全部账本的明细（Room DAO 只能按账本查，账本数量很少，逐本汇总）。 */
    suspend fun allDetails(): List<DetailEntity> {
        val bookIds = db.accountBookDao().all().map { it.id }.toMutableSet()
        bookIds.add(0L)
        val result = ArrayList<DetailEntity>()
        bookIds.forEach { id ->
            result.addAll(db.detailDao().listRange(id, 0L, Long.MAX_VALUE))
        }
        return result
    }

    /** 某账户的明细（转出/转入都算），按时间倒序。 */
    suspend fun detailsOf(accountId: Long, all: List<DetailEntity>? = null): List<DetailEntity> =
        (all ?: allDetails())
            .filter { !it.isDelete && (it.accountId == accountId || it.account2Id == accountId) }
            .sortedWith(compareByDescending<DetailEntity> { it.time }.thenByDescending { it.id })

    /** 某账户本月收入 / 支出（只统计支出与收入）。 */
    fun monthSums(accountId: Long, details: List<DetailEntity>): Pair<Double, Double> {
        val now = Calendar.getInstance()
        val (start, end) = DateUtils.monthRange(now.get(Calendar.YEAR), now.get(Calendar.MONTH), 1)
        var income = 0.0
        var expense = 0.0
        details.forEach { detail ->
            if (detail.isDelete || detail.isPre) return@forEach
            if (detail.time < start || detail.time >= end) return@forEach
            val amount = amountOf(detail)
            when (detail.detailType) {
                DetailEntity.TYPE_INCOME -> if (detail.accountId == accountId) income += amount
                DetailEntity.TYPE_SPEEDING -> if (detail.accountId == accountId) expense += amount
                else -> Unit
            }
        }
        return round(income) to round(expense)
    }

    // ---------------- 写入 ----------------

    suspend fun insert(account: AccountEntity): Long = db.accountDao().insert(account)

    suspend fun update(account: AccountEntity) = db.accountDao().update(account)

    /** 软删除（原版 deleteState=1）。 */
    suspend fun delete(account: AccountEntity) {
        db.accountDao().softDelete(account.id, AccountEntity.DELETE_STATE_DELETE)
    }

    /** 把算出来的余额写回账户表（余额是派生值，这里只做缓存/展示）。 */
    suspend fun updateBalance(accountId: Long, balance: Double) {
        val account = db.accountDao().find(accountId) ?: return
        val value = round(balance)
        if (account.balance == value && account.balanceCurrency == value) return
        db.accountDao().update(account.copy(balance = value, balanceCurrency = value))
    }

    /** 把算出来的共享额度写回账户表（对应原版 AccountEntity.i() 的结果缓存）。 */
    suspend fun updateMaxLimit(accountId: Long, maxLimit: Double) {
        val account = db.accountDao().find(accountId) ?: return
        val value = round(maxLimit)
        if (account.maxLimit == value) return
        db.accountDao().update(account.copy(maxLimit = value))
    }

    /** 重算并写回某账户余额。 */
    suspend fun recomputeBalance(accountId: Long, all: List<DetailEntity>? = null): Double {
        val balance = balanceOf(accountId, all ?: allDetails())
        updateBalance(accountId, balance)
        return balance
    }

    /**
     * 写一条「余额变更」系统明细：detailType=4（系统）、from=7（账户变更），
     * 对应原版 c3.m.i(AccountEntity, newBalance)。
     *
     * 原版 c3/m.java:195-205：detailEntity.C(newBalance - account.balanceCurrency, account.currency)，
     * C() 里 currencyAmount = delta、amount = c.a(currencyAmount, currency)（外币时 amount 为本位币）。
     * 随后 A() 把 baseCurrencyAmount 固定写成本位币大小的 amount。所以这里也要分开填：
     * 明细币种金额 = 账户原币 delta，账本本位币金额 = 换算后的 amount，不能三处都填原币 delta。
     */
    suspend fun addBalanceChangeDetail(account: AccountEntity, delta: Double, bookId: Long): Long {
        val now = System.currentTimeMillis()
        val systemType = db.categoryDao().list(DetailEntity.TYPE_SYSTEM).firstOrNull { it.name == "系统" }
        val subType = systemType?.let { type ->
            db.subCategoryDao().listByCategory(type.id).firstOrNull { it.name == "余额变更" }
        }
        val baseCurrency = db.accountBookDao().find(bookId)?.currency
            ?: db.accountBookDao().all().firstOrNull()?.currency
            ?: 0
        val table = dev.shoreninth.rine.extra.ExtraCurrencyTable.of(db, baseCurrency)
        val currencyDelta = round(delta)
        val baseAmount = table.toBase(currencyDelta, account.currency)
        val detail = DetailEntity(
            bookId = bookId,
            detailType = DetailEntity.TYPE_SYSTEM,
            typeId = systemType?.id ?: 0L,
            itemTypeId = subType?.id ?: 0L,
            accountId = account.id,
            time = now,
            amount = baseAmount,
            currency = account.currency,
            currencyAmount = currencyDelta,
            accountAmount = currencyDelta,
            baseCurrency = table.baseCurrencyId,
            baseCurrencyAmount = baseAmount,
            typeName = "系统",
            itemTypeName = "余额变更",
            from = DetailEntity.FROM_ACCOUNT_CHANGE,
            lastUpdateTime = now
        )
        return db.detailDao().insert(detail)
    }

    /**
     * 勾选「将差额补记为收支」时写一条普通收入/支出明细
     * （原版 AccountDetailViewModel.handleBalanceEdit z4=true 分支：from=7、detailType 按差额
     * 正负取 1/0、金额取绝对值）。原版分类优先复用最近一条 from=7 明细的 itemType，
     * 找不到才新建「其它」；这里复用该书最近一条同类型明细的分类，再退回默认分类。
     */
    suspend fun addBalanceAdjustDetail(account: AccountEntity, delta: Double, bookId: Long): Long {
        val now = System.currentTimeMillis()
        val type = if (delta < 0) DetailEntity.TYPE_SPEEDING else DetailEntity.TYPE_INCOME
        val last = db.detailDao().listByBook(bookId)
            .filter { !it.isDelete && it.detailType == type && it.typeId > 0L }
            .maxByOrNull { it.time }
        val category = db.categoryDao().list(type).firstOrNull()
        val sub = category?.let { db.subCategoryDao().listByCategory(it.id).firstOrNull() }
        val amount = round(kotlin.math.abs(delta))
        // 外币账户：账本本位币金额按币种表折算（原版 c3.m.j 写 c.a(currencyAmount, currency)）。
        val baseCurrency = db.accountBookDao().find(bookId)?.currency
            ?: db.accountBookDao().all().firstOrNull()?.currency
            ?: 0
        val table = dev.shoreninth.rine.extra.ExtraCurrencyTable.of(db, baseCurrency)
        val baseAmount = table.toBase(amount, account.currency)
        val detail = DetailEntity(
            bookId = bookId,
            detailType = type,
            typeId = last?.typeId ?: category?.id ?: 0L,
            itemTypeId = last?.itemTypeId ?: sub?.id ?: 0L,
            accountId = account.id,
            time = now,
            amount = baseAmount,
            currency = account.currency,
            currencyAmount = amount,
            accountAmount = amount,
            baseCurrency = table.baseCurrencyId,
            baseCurrencyAmount = baseAmount,
            typeName = last?.typeName ?: category?.name,
            itemTypeName = last?.itemTypeName ?: sub?.name,
            from = DetailEntity.FROM_ACCOUNT_CHANGE,
            lastUpdateTime = now
        )
        return db.detailDao().insert(detail)
    }

    companion object {

        /** 两位小数四舍五入（对应原版 q2.d.A）。 */
        fun round(value: Double): Double =
            BigDecimal(value).setScale(2, RoundingMode.HALF_UP).toDouble()

        private fun sortKey(account: AccountEntity): Long =
            if (account.order == 0L) account.id else account.order

        private fun amountOf(detail: DetailEntity): Double =
            if (detail.accountAmount != 0.0) detail.accountAmount else detail.amount

        private fun amount2Of(detail: DetailEntity): Double =
            if (detail.accountAmount2 != 0.0) detail.accountAmount2 else detail.amount

        /**
         * 由明细汇总账户余额（对应原版 AccountEntity.f(...)）：
         * 收入 +、支出 -、转账/借贷转出 -、转入 +、系统（余额变更）+。
         */
        fun balanceOf(accountId: Long, details: List<DetailEntity>): Double {
            var balance = 0.0
            details.forEach { detail ->
                if (detail.isDelete || detail.isPre) return@forEach
                val amount = amountOf(detail)
                when (detail.detailType) {
                    DetailEntity.TYPE_INCOME -> if (detail.accountId == accountId) balance += amount
                    DetailEntity.TYPE_SPEEDING -> if (detail.accountId == accountId) balance -= amount
                    DetailEntity.TYPE_TRANSFER, DetailEntity.TYPE_BORROW -> {
                        if (detail.accountId == accountId) balance -= amount
                        if (detail.account2Id == accountId) balance += amount2Of(detail)
                    }
                    DetailEntity.TYPE_SYSTEM -> if (detail.accountId == accountId) balance += amount
                    else -> Unit
                }
            }
            return round(balance)
        }
    }
}
