package dev.shoreninth.rine.misc

import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CurrencyEntity
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * 币种模块共用逻辑（CurrencyManageActivity / CurrencyEditActivity）。
 *
 * 汇率口径与原版一致（com.cxincx.xxjz.setting.currency.c / CurrencyEntity.f）：
 * - 数据库里的 [CurrencyEntity.rate] 是「相对本位币」的汇率；
 * - 界面展示的净汇率 = rate / 账本本位币的 rate（本位币为人民币 id=0 时就是 rate 本身）。
 */
internal object CurrencySupport {

    /** 内置币种表是否已灌入（原版币种表来自接口，新工程内置一份静态表）。 */
    private const val FLAG_SEEDED = "misc_currency_seeded"

    /** 汇率显示：最多 4 位小数、去掉末尾 0（原版 DecimalFormat("#############.####")）。 */
    fun formatRate(rate: Float): String =
        DecimalFormat("#############.####", DecimalFormatSymbols(Locale.US)).format(rate.toDouble())

    /** 账本本位币的汇率（本位币 id=0 时固定 1）。 */
    suspend fun baseRateOf(db: AppDatabase, bookCurrency: Int): Float {
        if (bookCurrency == 0) return 1f
        val rate = db.currencyDao().find(bookCurrency.toLong())?.rate ?: 0f
        return if (rate > 0f) rate else 1f
    }

    /** 数据库汇率 → 界面净汇率。 */
    fun netRate(entity: CurrencyEntity, bookCurrency: Int, baseRate: Float): Float =
        if (bookCurrency == 0 || baseRate <= 0f) entity.rate else entity.rate / baseRate

    /** 界面净汇率 → 数据库汇率。 */
    fun storedRate(netRate: Float, bookCurrency: Int, baseRate: Float): Float =
        if (bookCurrency == 0 || baseRate <= 0f) netRate else netRate * baseRate

    /**
     * 首次进入币种管理时灌入内置币种表。
     *
     * 原版由接口 CurrencyModel 下发（setting/currency/c.m），本地只有人民币静态常量；
     * 新工程无法访问该接口，按 docs/spec/data-model.md §8 的结论内置一份静态表。
     * 只在币种表为空且从未灌过时执行，避免覆盖用户数据/导入数据。
     * 汇率表为静态内置（原版走服务端下发 + 会员体系），属已声明的产品取舍，不接外部汇率接口。
     */
    suspend fun ensureSeed(db: AppDatabase, settings: Settings) {
        if (settings.flag(FLAG_SEEDED)) return
        val dao = db.currencyDao()
        if (dao.all().isNotEmpty()) {
            settings.setFlag(FLAG_SEEDED)
            return
        }
        SEED.forEach { seed ->
            dao.insert(
                CurrencyEntity(
                    id = seed.id,
                    name = seed.name,
                    code = seed.code,
                    rate = seed.rate,
                    order = seed.id,
                    // 原版 CurrencyEntity(long id) 构造器：use = id <= 5
                    use = seed.id <= 5,
                    auto = true,
                    custom = false,
                    isDelete = false
                )
            )
        }
        settings.setFlag(FLAG_SEEDED)
    }

    private data class Seed(val id: Long, val name: String, val code: String, val rate: Float)

    /** 常见币种静态表（汇率仅为初值，用户可在编辑页修改）。 */
    private val SEED = listOf(
        Seed(1, "美元", "USD", 7.10f),
        Seed(2, "欧元", "EUR", 7.70f),
        Seed(3, "港币", "HKD", 0.91f),
        Seed(4, "日元", "JPY", 0.047f),
        Seed(5, "英镑", "GBP", 9.00f),
        Seed(6, "韩元", "KRW", 0.0052f),
        Seed(7, "新台币", "TWD", 0.22f),
        Seed(8, "澳元", "AUD", 4.70f),
        Seed(9, "加拿大元", "CAD", 5.10f),
        Seed(10, "新加坡元", "SGD", 5.25f),
        Seed(11, "泰铢", "THB", 0.20f),
        Seed(12, "瑞士法郎", "CHF", 8.00f)
    )
}
