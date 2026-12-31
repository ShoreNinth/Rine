package dev.shoreninth.rine.extra

import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 币种（原版 CurrencyEntity）在界面上的投影。
 *
 * [rate] 是数据库里存的汇率；界面/折算口径见 [ExtraCurrencyTable.netRate]
 * （原版 CurrencyEntity.f()：本位币是 0 时就是 rate，否则 rate / 本位币的 rate）。
 */
data class ExtraCurrency(
    val id: Int,
    val name: String,
    val code: String,
    val rate: Float
)

/**
 * 币种换算器，复刻原版 com.cxincx.xxjz.setting.currency.c：
 * - [toBase] = a(amount, currency)：外币 → 本位币
 * - [convert] = b(amount, from, to)：任意两币种之间
 * - [fromBase] = c(amount, currency)：本位币 → 外币
 */
class ExtraCurrencyTable(
    currencies: List<ExtraCurrency>,
    /** 账本本位币 id（AccountBookEntity.currency，0 = 人民币）。 */
    val baseCurrencyId: Int
) {

    private val all: List<ExtraCurrency> = (listOf(RMB) + currencies).distinctBy { it.id }
    private val byId: Map<Int, ExtraCurrency> = all.associateBy { it.id }

    /** 本位币汇率（原版 c.d(base).rate，本位币是 0 时固定 1）。 */
    private val baseRate: Float = if (baseCurrencyId == 0) 1f else {
        val rate = byId[baseCurrencyId]?.rate ?: 0f
        if (rate > 0f) rate else 1f
    }

    fun all(): List<ExtraCurrency> = all

    fun entity(id: Int): ExtraCurrency = byId[id] ?: RMB

    /** 是否本位币（原版 c.i）。 */
    fun isBase(id: Int): Boolean = baseCurrencyId == id

    /** 净汇率（原版 CurrencyEntity.f()）。 */
    fun netRate(id: Int): Float {
        if (isBase(id)) return 1f
        val rate = entity(id).rate
        if (baseCurrencyId == 0) return if (rate > 0f) rate else 1f
        val value = rate / baseRate
        return if (value > 0f) value else 1f
    }

    /** 本位币金额（原版 c.a）。 */
    fun toBase(amount: Double, currencyId: Int): Double =
        if (isBase(currencyId)) amount else round(amount * netRate(currencyId))

    /** 两币种换算（原版 c.b）。 */
    fun convert(amount: Double, from: Int, to: Int): Double =
        if (from == to) amount else round(toBase(amount, from) / netRate(to))

    /** 本位币 → 指定币种（原版 c.c）。 */
    fun fromBase(amount: Double, currencyId: Int): Double =
        if (isBase(currencyId)) amount else round(amount / netRate(currencyId))

    /** 展示名：本位币前缀不影响，直接给币种名。 */
    fun nameOf(id: Int): String = entity(id).name

    /** 代号（浮点后缀）：本位币返回空串，外币返回 " USD"（原版 updateView 的 str）。 */
    fun codeSuffix(id: Int): String = if (isBase(id)) "" else " " + entity(id).code

    /**
     * 明细在指定币种下的金额（原版 c.h）：
     * 明细币种 → currencyAmount；本位币 → baseCurrencyAmount；
     * 账户币种 → accountAmount / accountAmount2；否则从本位币换算。
     */
    fun detailAmount(
        currencyId: Int,
        detail: DetailEntity,
        accountCurrency: Int,
        account2Currency: Int
    ): Double {
        if (detail.currency == currencyId) return detail.currencyAmount
        if (detail.baseCurrency == currencyId) return detail.baseCurrencyAmount
        if (accountCurrency == currencyId) return detail.accountAmount
        if (account2Currency == currencyId) return detail.accountAmount2
        return fromBase(detail.amount, currencyId)
    }

    companion object {

        /** 人民币常量（原版 CurrencyEntity.RMB）。 */
        val RMB = ExtraCurrency(id = 0, name = "人民币", code = "CNY", rate = 1f)

        fun round(value: Double): Double =
            BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP).toDouble()

        /** 指定本位币构造换算表（改本位币 / 切账本重算历史明细时用，原版 c.i 以当前账本 currency 判定）。 */
        suspend fun of(db: AppDatabase, baseCurrencyId: Int): ExtraCurrencyTable =
            ExtraCurrencyTable(
                db.currencyDao().all().map { entity ->
                    ExtraCurrency(entity.id.toInt(), entity.name, entity.code, entity.rate)
                },
                baseCurrencyId
            )

        /** 从数据库读取币种表 + 账本本位币。 */
        suspend fun load(db: AppDatabase, settings: Settings): ExtraCurrencyTable {
            val bookId = settings.currentBookId.takeIf { it > 0L }
                ?: db.accountBookDao().all().firstOrNull()?.id
                ?: 0L
            if (bookId > 0L) db.accountBookDao().find(bookId)?.let {
                return of(db, it.currency)
            }
            return of(db, 0)
        }

        /** 可用币种列表（原版 c.l 的 items：use = true 的币种 + 本位币 + 人民币）。 */
        fun selectable(table: ExtraCurrencyTable, used: List<ExtraCurrency>): List<ExtraCurrency> {
            val result = LinkedHashMap<Int, ExtraCurrency>()
            result[table.baseCurrencyId] = table.entity(table.baseCurrencyId)
            used.forEach { result[it.id] = it }
            result[RMB.id] = RMB
            return result.values.toList()
        }
    }
}

/** 账户币种取法：账户 id → 币种 id（默认 0）。 */
fun AccountEntity.currencyId(): Int = this.currency
