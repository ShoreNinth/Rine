package dev.shoreninth.rine.detail.extra

import android.content.Intent
import android.os.Bundle
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.repo.LedgerRepository

/**
 * 一条退款记录（对齐原版 detail/vm/DetailRefundModel，字段一一对应）：
 *
 * | 本类 | 原版 | 含义 |
 * | --- | --- | --- |
 * | [amount] | b | 退款金额（明细币种） |
 * | [currency] | f | 明细币种 id |
 * | [time] | c | 退款时间 |
 * | [accountId] | d | 退款转入（支出）/转出（收入）账户 |
 * | [remark] | e | 备注 |
 * | [accountAmount] | i | 折合账户币种金额 |
 * | [baseAmount] | j | 折合账本本位币金额 |
 * | [diff] | h | 差额（>0 时额外生成一条反向「退款差额」明细） |
 * | [accountName] | g | 账户名（列表展示用，不入库） |
 *
 * 注意：原版字段 a（本条记录对应的可退上限）是派生值，这里改为
 * [DetailEntity.refundCurrencyAmount] 与明细金额现算，不再单独保存。
 */
data class RefundRecord(
    var amount: Double = 0.0,
    var currency: Int = 0,
    var time: Long = System.currentTimeMillis(),
    var accountId: Long = 0L,
    var remark: String? = null,
    var accountAmount: Double = 0.0,
    var baseAmount: Double = 0.0,
    var diff: Double = 0.0,
    var accountName: String? = null
)

/**
 * 退款流程参数（对齐原版 detail/search/vm/RefundParams）。
 * 用于「记为退款」等外部入口预填：金额、时间、备注、账户。
 */
data class RefundParams(
    /** 退款时间 */
    val time: Long = 0L,
    /** 默认退款金额（明细币种） */
    val amount: Double = 0.0,
    /** 默认备注 */
    val remark: String? = null,
    /** 预选退款账户 */
    val accountId: Long = 0L,
    /** 所属账本 id（原版 RefundParams.f1777a：退款搜索只查该账本；0 表示当前账本） */
    val bookId: Long = 0L
)

/** [RefundParams] 的 Intent 存取（退款页 / 退款记录页 / 退款搜索共用同一个键）。 */
internal object RefundParamsCodec {

    const val EXTRA = "auto_refund_params"

    private const val KEY_TIME = "time"
    private const val KEY_AMOUNT = "amount"
    private const val KEY_REMARK = "remark"
    private const val KEY_ACCOUNT = "account"
    private const val KEY_BOOK = "book"

    fun write(intent: Intent, params: RefundParams?) {
        if (params == null) return
        val bundle = Bundle()
        bundle.putLong(KEY_TIME, params.time)
        bundle.putDouble(KEY_AMOUNT, params.amount)
        bundle.putString(KEY_REMARK, params.remark)
        bundle.putLong(KEY_ACCOUNT, params.accountId)
        bundle.putLong(KEY_BOOK, params.bookId)
        intent.putExtra(EXTRA, bundle)
    }

    fun read(intent: Intent): RefundParams? {
        val bundle = intent.getBundleExtra(EXTRA) ?: return null
        return RefundParams(
            time = bundle.getLong(KEY_TIME, 0L),
            amount = bundle.getDouble(KEY_AMOUNT, 0.0),
            remark = bundle.getString(KEY_REMARK),
            accountId = bundle.getLong(KEY_ACCOUNT, 0L),
            bookId = bundle.getLong(KEY_BOOK, 0L)
        )
    }
}

/** 退款记录的 JSON 存取（[DetailEntity.refundList] 字段）。 */
internal object RefundCodec {

    private val gson = Gson()
    private val listType = object : TypeToken<List<RefundRecord>>() {}.type

    fun listToJson(list: List<RefundRecord>): String? = if (list.isEmpty()) null else gson.toJson(list)

    fun listFromJson(json: String?): List<RefundRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val value: List<RefundRecord>? = gson.fromJson(json, listType)
            value ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun recordToJson(record: RefundRecord): String = gson.toJson(record)

    fun recordFromJson(json: String?): RefundRecord? {
        if (json.isNullOrBlank()) return null
        return try {
            gson.fromJson(json, RefundRecord::class.java)
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * 退款数据的读写（复刻原版 c3.m.j 中「主明细 + 退款子明细」的落库部分）。
 *
 * 落库形态：
 * - 主明细：写 [DetailEntity.refundAmount]（本位币）/ [DetailEntity.refundCurrencyAmount]（明细币种）/
 *   [DetailEntity.refundList]（JSON）/ [DetailEntity.refundAccountId]；
 * - 退款子明细：detailType=4（系统）、from=5（退款）、cycleId=主明细 id，每笔退款一条；
 *   支出退款的子明细金额为正（账户余额增加），收入退款为负；
 * - 差额（[RefundRecord.diff] > 0）：额外一条反向流水的子明细，currencyRate = -4 作为标记。
 */
internal object RefundStore {

    /** 记账「锁定退款账户」的两个键（原版 AppConfigEntity 键名）。 */
    private const val KEY_ACCOUNT_SPEEDING = "refund_account_speeding"
    private const val KEY_ACCOUNT_INCOME = "refund_account_income"

    /** 差额明细的标记值（原版 currencyRate = -4）。 */
    private const val MARK_DIFF = -4f

    /** 读取某条明细的退款记录：优先 refundList JSON，缺失时用已生成的退款子明细反推。 */
    suspend fun records(db: AppDatabase, detail: DetailEntity): List<RefundRecord> {
        val parsed = RefundCodec.listFromJson(detail.refundList)
        if (parsed.isNotEmpty()) {
            val accounts = db.accountDao().all().associate { it.id to it.name }
            parsed.forEach { it.accountName = accounts[it.accountId] }
            return parsed
        }
        val children = children(db, detail.id, detail.bookId)
        if (children.isEmpty()) return emptyList()
        val bookCurrency = ExtraDb.bookCurrency(db, detail.bookId)
        val accounts = db.accountDao().all().associate { it.id to it.name }
        return children.map { child ->
            RefundRecord(
                amount = Math.abs(ExtraDetail.baseAmount(child, bookCurrency)),
                currency = child.currency,
                time = child.time,
                accountId = child.accountId,
                remark = child.remark,
                accountAmount = Math.abs(child.accountAmount),
                baseAmount = Math.abs(child.amount),
                accountName = accounts[child.accountId]
            )
        }
    }

    /** 退款子明细（detailType=4 / from=5 / cycleId=主明细 id，排除差额标记记录）。 */
    suspend fun children(db: AppDatabase, detailId: Long, bookId: Long): List<DetailEntity> {
        if (detailId <= 0L || bookId <= 0L) return emptyList()
        return db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE)
            .filter { it.matchesRefundChild(detailId) && it.currencyRate != MARK_DIFF }
            .sortedBy { it.time }
    }

    private fun DetailEntity.matchesRefundChild(detailId: Long): Boolean =
        !isDelete &&
            detailType == DetailEntity.TYPE_SYSTEM &&
            from == DetailEntity.FROM_REFUND &&
            cycleId == detailId

    /**
     * 写入退款记录：更新主明细 + 重建退款子明细。
     * @return 需要重算余额的账户 id 列表
     */
    suspend fun apply(
        db: AppDatabase,
        main: DetailEntity,
        records: List<RefundRecord>,
        rates: CurrencySnapshot
    ): List<Long> {
        val touched = LinkedHashSet<Long>()
        val currencyAmount = ExtraRounding.round(records.sumOf { it.amount })
        val baseAmount = ExtraRounding.round(records.sumOf { it.baseAmount })

        main.refundCurrencyAmount = currencyAmount
        main.refundAmount = if (records.isEmpty()) 0.0 else baseAmount
        main.refundList = RefundCodec.listToJson(records)
        main.refundAccountId = records.lastOrNull()?.accountId ?: 0L
        main.lastUpdateTime = System.currentTimeMillis()
        if (main.id > 0L) db.detailDao().update(main)

        // 删除旧的退款子明细（物理删除，与原版一致）
        val oldChildren = allChildren(db, main.id, main.bookId)
        oldChildren.forEach {
            touched.add(it.accountId)
            db.detailDao().deleteForever(it.id)
        }

        if (main.id <= 0L || records.isEmpty()) {
            return touched.toList()
        }
        val linkId = if (records.any { it.diff > 0.0 }) ensureLink(db, main, LINK_REFUND) else 0L
        records.forEach { record ->
            val child = buildChild(db, main, record, rates)
            child.id = db.detailDao().insert(child)
            touched.add(child.accountId)
            if (record.diff > 0.0) {
                val diffDetail = buildDiffChild(db, main, record, linkId, rates)
                diffDetail.id = db.detailDao().insert(diffDetail)
                touched.add(diffDetail.accountId)
            }
        }
        return touched.toList()
    }

    /** 全部退款子明细（含差额标记记录）。 */
    private suspend fun allChildren(db: AppDatabase, detailId: Long, bookId: Long): List<DetailEntity> {
        if (detailId <= 0L || bookId <= 0L) return emptyList()
        return db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE)
            .filter { it.matchesRefundChild(detailId) }
    }

    /** 组装一条退款子明细。 */
    private suspend fun buildChild(
        db: AppDatabase,
        main: DetailEntity,
        record: RefundRecord,
        rates: CurrencySnapshot
    ): DetailEntity {
        val speeding = main.detailType == DetailEntity.TYPE_SPEEDING
        val child = DetailEntity()
        child.bookId = main.bookId
        child.detailType = DetailEntity.TYPE_SYSTEM
        child.from = DetailEntity.FROM_REFUND
        child.cycleId = main.id
        child.accountId = record.accountId
        child.time = record.time
        child.typeId = main.typeId
        child.itemTypeId = main.itemTypeId
        child.typeName = main.typeName
        child.itemTypeName = REFUND_ITEM_NAME
        child.remark = childRemark(main, record)
        child.currency = record.currency
        child.currencyAmount = if (speeding) ExtraRounding.round(record.amount) else ExtraRounding.round(-record.amount)
        child.amount = rates.toBook(child.currencyAmount, child.currency)
        child.baseCurrency = rates.bookCurrency
        child.baseCurrencyAmount = child.amount
        val accountCurrency = db.accountDao().find(record.accountId)?.currency ?: rates.bookCurrency
        val accountAmount = if (record.accountAmount != 0.0) {
            record.accountAmount
        } else {
            rates.convert(record.amount, record.currency, accountCurrency)
        }
        child.accountAmount = if (speeding) ExtraRounding.round(accountAmount) else ExtraRounding.round(-accountAmount)
        // 原版：账户币种即本位币时，把 amount 也写成账户金额
        if (accountCurrency == rates.bookCurrency) child.amount = child.accountAmount
        child.accountAmount2 = child.amount
        child.lastUpdateTime = System.currentTimeMillis()
        return child
    }

    /** 组装一条「退款差额」子明细（反向流水）。 */
    private suspend fun buildDiffChild(
        db: AppDatabase,
        main: DetailEntity,
        record: RefundRecord,
        linkId: Long,
        rates: CurrencySnapshot
    ): DetailEntity {
        val child = DetailEntity()
        child.bookId = main.bookId
        child.detailType = if (main.detailType == DetailEntity.TYPE_INCOME) {
            DetailEntity.TYPE_SPEEDING
        } else {
            DetailEntity.TYPE_INCOME
        }
        child.from = DetailEntity.FROM_REFUND
        child.cycleId = main.id
        child.accountId = record.accountId
        child.time = record.time
        child.linkId = linkId
        child.typeId = main.typeId
        child.itemTypeId = main.itemTypeId
        child.typeName = main.typeName
        child.itemTypeName = DIFF_ITEM_NAME
        child.remark = diffRemark(main, record)
        child.currency = record.currency
        child.currencyAmount = ExtraRounding.round(record.diff)
        child.amount = rates.toBook(child.currencyAmount, child.currency)
        child.baseCurrency = rates.bookCurrency
        child.baseCurrencyAmount = child.amount
        val accountCurrency = db.accountDao().find(record.accountId)?.currency ?: rates.bookCurrency
        child.accountAmount = ExtraRounding.round(
            rates.convert(record.diff, record.currency, accountCurrency)
        )
        child.accountAmount2 = 0.0
        child.tagIds = main.tagIds
        child.tagName = main.tagName
        child.shopId = main.shopId
        child.shopName = main.shopName
        child.currencyRate = MARK_DIFF
        child.lastUpdateTime = System.currentTimeMillis()
        return child
    }

    private fun childRemark(main: DetailEntity, record: RefundRecord): String {
        val remark = record.remark?.trim().orEmpty()
        if (remark.isEmpty() || remark.endsWith("-退款")) {
            return ExtraUi.dateText(main.time) + main.itemTypeName.orEmpty() + "-退款"
        }
        return remark
    }

    private fun diffRemark(main: DetailEntity, record: RefundRecord): String {
        val remark = record.remark?.trim().orEmpty()
        val title = main.itemTypeName ?: ""
        return if (remark.isEmpty() || remark.endsWith("-退款")) {
            ExtraUi.dateText(main.time) + title + "的退款差额"
        } else {
            remark + "的退款差额"
        }
    }

    /** 物化一个关联组（原版 DetailLinkEntity，名称「退款关联」）。 */
    private suspend fun ensureLink(db: AppDatabase, main: DetailEntity, name: String): Long {
        val existing = if (main.linkId > 0L) db.detailLinkDao().find(main.linkId) else null
        if (existing != null) return existing.id
        val id = db.detailLinkDao().insert(DetailLinkEntity(name = name))
        main.linkId = id
        if (main.id > 0L) db.detailDao().update(main)
        return id
    }

    // ---------------- 「锁定退款账户」记忆 ----------------

    /** 读取记住的退款账户（0 表示没有）。 */
    suspend fun rememberedAccountId(db: AppDatabase, income: Boolean): Long {
        val key = if (income) KEY_ACCOUNT_INCOME else KEY_ACCOUNT_SPEEDING
        val value = db.appConfigDao().get(key) ?: return 0L
        return value.toLongOrNull() ?: 0L
    }

    /** 记住 / 清除退款账户。 */
    suspend fun rememberAccount(db: AppDatabase, income: Boolean, accountId: Long) {
        val key = if (income) KEY_ACCOUNT_INCOME else KEY_ACCOUNT_SPEEDING
        db.appConfigDao().put(
            dev.shoreninth.rine.data.entity.AppConfigEntity(
                key = key,
                value = if (accountId > 0L) accountId.toString() else "0"
            )
        )
    }

    /** 计算一条退款记录的折合金额（本位币 / 账户币种）。 */
    fun fillConverted(
        record: RefundRecord,
        rates: CurrencySnapshot,
        accountCurrency: Int
    ): RefundRecord {
        record.baseAmount = rates.toBook(record.amount, record.currency)
        record.accountAmount = if (accountCurrency == record.currency) {
            ExtraRounding.round(record.amount)
        } else {
            rates.convert(record.amount, record.currency, accountCurrency)
        }
        return record
    }

    /** 触发一次余额重算。 */
    suspend fun recompute(db: AppDatabase, accountIds: Collection<Long>) {
        ExtraDb.recompute(db, accountIds)
    }

    /** 保存一笔明细（新增或更新）。 */
    suspend fun saveDetail(db: AppDatabase, detail: DetailEntity): Long =
        if (detail.id == 0L) db.detailDao().insert(detail) else {
            db.detailDao().update(detail)
            detail.id
        }

    const val REFUND_ITEM_NAME = "退款"
    const val DIFF_ITEM_NAME = "退款差额"
    const val LINK_REFUND = "退款关联"
}