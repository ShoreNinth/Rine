package dev.shoreninth.rine.extra

import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.ConfigEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import org.json.JSONObject
import java.util.Calendar

/** 账户行：账户 + 由明细汇总出来的余额（余额是派生值，见 [AccountRepository.balanceOf]）。 */
data class ExtraAccountRow(
    val account: AccountEntity,
    val balance: Double
)

/** 账户读写（账户扩展页共用；底层复用 [AccountRepository]，这里只补排序 / 隐藏 / 分组相关）。 */
class ExtraAccountStore(private val db: AppDatabase) {

    private val repository = AccountRepository(db)

    // ---------------- 读取 ----------------

    /** 全部未删除账户（按 order）。 */
    suspend fun accounts(): List<AccountEntity> = repository.accounts()

    /** 全部账本的明细。 */
    suspend fun details(): List<DetailEntity> = repository.allDetails()

    suspend fun account(id: Long): AccountEntity? = db.accountDao().find(id)

    /** 账户 + 余额；余额与缓存不一致时顺手写回账户表。 */
    suspend fun rows(accounts: List<AccountEntity>, details: List<DetailEntity>): List<ExtraAccountRow> =
        accounts.map { account ->
            val balance = AccountRepository.balanceOf(account.id, details)
            if (account.balance != balance) repository.updateBalance(account.id, balance)
            ExtraAccountRow(account, balance)
        }

    suspend fun rows(): List<ExtraAccountRow> = rows(accounts(), details())

    /** 当前账本 id（本工程单账本，取第一个未删除账本；没有账本时返回 0）。 */
    suspend fun bookId(): Long = db.accountBookDao().all().firstOrNull()?.id ?: 0L

    /** 账本本位币 id。 */
    suspend fun bookCurrency(): Int {
        val bookId = bookId()
        if (bookId <= 0L) return 0
        return db.accountBookDao().find(bookId)?.currency ?: 0
    }

    // ---------------- 排序方式（ConfigEntity.accountSort） ----------------

    suspend fun sortMode(): Int = db.configDao().get()?.accountSort ?: 0

    suspend fun saveSortMode(mode: Int) {
        val config = db.configDao().get() ?: ConfigEntity()
        config.accountSort = mode
        db.configDao().save(config)
    }

    /** 按「排序方式」重排账户（0 自定义 = 保持传入顺序）。 */
    fun sortRows(rows: List<ExtraAccountRow>, mode: Int): List<ExtraAccountRow> = when (mode) {
        1 -> rows.sortedByDescending { it.balance }
        2 -> rows.sortedBy { it.balance }
        else -> rows
    }

    // ---------------- 写入 ----------------

    /** 批量写入顺序（order = index）。 */
    suspend fun saveOrder(accounts: List<AccountEntity>) {
        accounts.forEachIndexed { index, account ->
            if (account.order != index.toLong()) {
                repository.update(account.copy(order = index.toLong()))
            }
        }
    }

    suspend fun update(account: AccountEntity) = repository.update(account)

    suspend fun setHide(account: AccountEntity, hide: Boolean) =
        repository.update(account.copy(isHide = hide))
}

/**
 * 对账标记。
 *
 * 原版没有给 DetailEntity 加字段，而是复用 `refundAccountId`：
 * 已核对 = -100，未核对 = 0（account/vm/f.java + DetailEntity.v()）。
 * 这里沿用同一口径，避免改动 data/entity 与既有导出逻辑（导出里 -100 会映射成空账户名）。
 */
object ExtraReconciliation {

    const val CHECKED = -100L

    fun isChecked(detail: DetailEntity): Boolean = detail.refundAccountId == CHECKED

    suspend fun setChecked(db: AppDatabase, detail: DetailEntity, checked: Boolean) {
        val value = if (checked) CHECKED else 0L
        if (detail.refundAccountId == value) return
        detail.refundAccountId = value
        db.detailDao().update(detail)
    }

    /** 批量标记，返回标记条数。 */
    suspend fun markAll(
        db: AppDatabase,
        details: List<DetailEntity>,
        checked: Boolean
    ): Int {
        var count = 0
        details.forEach { detail ->
            if (isChecked(detail) != checked) {
                detail.refundAccountId = if (checked) CHECKED else 0L
                db.detailDao().update(detail)
                count++
            }
        }
        return count
    }
}

/** 账户余额提醒（原版 AccountBalanceNotifyEntity）。 */
data class ExtraBalanceNotify(
    /** true = 高于设定值提醒，false = 低于设定值提醒。 */
    val isGreater: Boolean = false,
    val amount: Double = 0.0
)

object ExtraBalanceNotifyStore {

    suspend fun load(db: AppDatabase, accountId: Long): ExtraBalanceNotify? {
        val json = ExtraConfig.getJson(db, ExtraKeys.balanceNotify(accountId)) ?: return null
        return ExtraBalanceNotify(
            isGreater = json.optBoolean("isGreater", false),
            amount = json.optDouble("amount", 0.0)
        )
    }

    suspend fun save(db: AppDatabase, accountId: Long, value: ExtraBalanceNotify) {
        ExtraConfig.putJson(
            db,
            ExtraKeys.balanceNotify(accountId),
            JSONObject()
                .put("isGreater", value.isGreater)
                .put("amount", value.amount)
        )
    }

    suspend fun delete(db: AppDatabase, accountId: Long) {
        ExtraConfig.put(db, ExtraKeys.balanceNotify(accountId), null)
    }
}

/** 信用卡年费规则（原版 CreditManageFeeEntity）。 */
data class ExtraCreditFee(
    /** 年费周期起始日（毫秒）。 */
    val startTime: Long = 0L,
    /** 0 = 累计交易次数，1 = 累计交易金额，2 = 累计交易月数。 */
    val type: Int = TYPE_COUNT,
    var value: Double = 6.0
) {
    companion object {
        const val TYPE_COUNT = 0
        const val TYPE_AMOUNT = 1
        const val TYPE_MONTH = 2
    }
}

object ExtraCreditFeeStore {

    suspend fun load(db: AppDatabase, accountId: Long): ExtraCreditFee? {
        val json = ExtraConfig.getJson(db, ExtraKeys.creditFee(accountId)) ?: return null
        return ExtraCreditFee(
            startTime = json.optLong("startTime", 0L),
            type = json.optInt("type", ExtraCreditFee.TYPE_COUNT),
            value = json.optDouble("value", 6.0)
        )
    }

    suspend fun save(db: AppDatabase, accountId: Long, value: ExtraCreditFee) {
        ExtraConfig.putJson(
            db,
            ExtraKeys.creditFee(accountId),
            JSONObject()
                .put("startTime", value.startTime)
                .put("type", value.type)
                .put("value", value.value)
        )
    }

    suspend fun delete(db: AppDatabase, accountId: Long) {
        ExtraConfig.put(db, ExtraKeys.creditFee(accountId), null)
    }

    /**
     * 当前免年费周期的起点（原版 CreditManageFeeEntity.a()）：
     * 从 startTime 起每年一个周期，取第一个结束时间仍晚于现在的周期起点。
     */
    fun currentPeriodStart(entity: ExtraCreditFee, now: Long = System.currentTimeMillis()): Long {
        val start = if (entity.startTime > 0L) {
            Calendar.getInstance().apply { timeInMillis = entity.startTime }
        } else {
            Calendar.getInstance()
        }
        var begin = start.timeInMillis
        var guard = 0
        while (guard++ < 200) {
            val end = periodEnd(begin)
            if (end > now) return begin
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = begin
            calendar.add(Calendar.YEAR, 1)
            begin = calendar.timeInMillis
        }
        return begin
    }

    /** 周期结束时间 = 起点 + 1 年 - 1 天（原版 add(1) 后 add(5, -1)）。 */
    fun periodEnd(startTime: Long): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = startTime
        calendar.add(Calendar.YEAR, 1)
        calendar.add(Calendar.DAY_OF_MONTH, -1)
        return calendar.timeInMillis
    }
}
