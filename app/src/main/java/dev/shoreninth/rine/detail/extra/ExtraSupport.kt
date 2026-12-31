package dev.shoreninth.rine.detail.extra

import dev.shoreninth.rine.ui.inputLedgerText
import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.NumberInputPanel
import androidx.compose.ui.text.input.KeyboardType
import dev.shoreninth.rine.ui.pickLedgerDate
import dev.shoreninth.rine.ui.DatePart
import android.content.Context
import android.widget.Toast
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.CurrencyEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

/**
 * 退款 / 拆分 / 分期 / 亲情卡四个页面共用的支撑代码。
 *
 * 说明：本包只新增代码，不改动其它包与既有布局；页面外壳分别复用
 * [dev.shoreninth.rine.core.base.XxActivity] 与 [dev.shoreninth.rine.core.base.XxSettingActivity]。
 */

// ---------------- 金额 ----------------

/** 金额计算（对齐原版 q2.d.A / q2.d.g 的口径：两位小数、四舍五入）。 */
internal object ExtraRounding {

    fun round(value: Double): Double {
        if (value.isNaN() || value.isInfinite()) return 0.0
        return BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    /** 两位小数字符串，对齐原版 utils.b.a。 */
    fun plain(value: Double): String =
        BigDecimal(round(value).toString()).setScale(2, RoundingMode.HALF_UP).toString()

    /** 按指定取整方式保留两位（分期余数口径：DOWN / HALF_UP）。 */
    fun scale(value: Double, halfUp: Boolean): Double {
        if (value.isNaN() || value.isInfinite()) return 0.0
        val mode = if (halfUp) RoundingMode.HALF_UP else RoundingMode.DOWN
        return BigDecimal(value.toString()).setScale(2, mode).toDouble()
    }

    /** total / count，不做取整（调用方决定取整方式）。 */
    fun perPeriod(total: Double, count: Int): Double = if (count <= 0) 0.0 else total / count
}

// ---------------- 币种 ----------------

/**
 * 币种换算快照，复刻原版 com.cxincx.xxjz.setting.currency.c：
 * 库里 [CurrencyEntity.rate] 是「相对本位币的汇率」，净汇率 = rate / 账本本位币 rate。
 */
internal class CurrencySnapshot(
    val bookCurrency: Int,
    private val rates: Map<Int, Float>,
    private val names: Map<Int, String>,
    private val codes: Map<Int, String>,
    private val symbols: Map<Int, String>
) {

    /** 净汇率：1 单位 [currency] = netRate 单位本位币。 */
    fun netRate(currency: Int): Double {
        if (currency <= 0 || currency == bookCurrency) return 1.0
        val rate = (rates[currency] ?: return 1.0).toDouble()
        if (rate <= 0.0) return 1.0
        val base = if (bookCurrency <= 0) 1.0 else (rates[bookCurrency]?.toDouble() ?: 1.0)
        return if (base > 0.0) rate / base else rate
    }

    /** 折合账本本位币（原版 currency.c.a）。 */
    fun toBook(amount: Double, currency: Int): Double =
        if (currency == bookCurrency || currency <= 0) ExtraRounding.round(amount)
        else ExtraRounding.round(amount * netRate(currency))

    /** 币种间换算（原版 currency.c.b）。 */
    fun convert(amount: Double, from: Int, to: Int): Double {
        if (from == to) return ExtraRounding.round(amount)
        val book = toBook(amount, from)
        if (to <= 0) return book
        val rate = netRate(to)
        return if (rate <= 0.0) book else ExtraRounding.round(book / rate)
    }

    fun name(currency: Int): String = names[currency] ?: ""

    /** 币种 code（如 USD）；本位币为 0 时返回空串。 */
    fun code(currency: Int): String {
        val code = codes[currency] ?: return ""
        val symbol = symbols[currency].orEmpty()
        return if (symbol.isNotEmpty()) symbol else code
    }

    companion object {

        suspend fun load(db: AppDatabase, bookCurrency: Int): CurrencySnapshot {
            val list = db.currencyDao().all()
            return CurrencySnapshot(
                bookCurrency = bookCurrency,
                rates = list.associate { it.id.toInt() to it.rate },
                names = list.associate { it.id.toInt() to it.name },
                codes = list.associate { it.id.toInt() to it.code },
                symbols = emptyMap()
            )
        }
    }
}

// ---------------- 数据库 ----------------

/** 数据读取与余额重算。 */
internal object ExtraDb {

    /** 当前账本 id（settings 没值时退回第一个账本）。 */
    suspend fun bookId(context: Context, db: AppDatabase): Long {
        val current = Settings.get(context).currentBookId
        if (current > 0L) return current
        val book = db.accountBookDao().all().firstOrNull() ?: return 1L
        return book.id
    }

    /** 账本本位币 id。 */
    suspend fun bookCurrency(db: AppDatabase, bookId: Long): Int {
        val book = if (bookId > 0L) db.accountBookDao().find(bookId) else null
        return book?.currency ?: 0
    }

    /** 账本内全部有效明细。 */
    suspend fun details(db: AppDatabase, bookId: Long): List<DetailEntity> =
        if (bookId <= 0L) emptyList() else db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE)

    /** 补齐冗余的分类名（typeName / itemTypeName / tagName）。 */
    suspend fun fillNames(db: AppDatabase, detail: DetailEntity) {
        val sub = if (detail.itemTypeId > 0L) db.subCategoryDao().find(detail.itemTypeId) else null
        if (sub != null) {
            detail.itemTypeName = sub.name
            if (sub.categoryId > 0L) detail.typeId = sub.categoryId
        }
        if (detail.typeId > 0L) {
            detail.typeName = db.categoryDao().find(detail.typeId)?.name
        }
        if (detail.tagIds.isNotEmpty()) {
            val names = db.tagDao().all().associate { it.id to it.name }
            val text = detail.tagIds.mapNotNull { names[it] }.filter { it.isNotEmpty() }
            detail.tagName = if (text.isEmpty()) null else text.joinToString(",")
        }
    }

    /** 重算账户余额（明细变更后必须调用）。 */
    suspend fun recompute(db: AppDatabase, accountIds: Collection<Long>) {
        val repository = LedgerRepository(db)
        accountIds.filter { it > 0L }.distinct().forEach { repository.recomputeAccountBalance(it) }
    }

    suspend fun accounts(db: AppDatabase): List<AccountEntity> = db.accountDao().all()

    suspend fun categories(db: AppDatabase): List<CategoryEntity> = db.categoryDao().all()

    suspend fun subCategories(db: AppDatabase): List<SubCategoryEntity> = db.subCategoryDao().all()

    /** 账号余额（派生值，取库里缓存）。 */
    suspend fun balance(db: AppDatabase, accountId: Long): Double =
        db.accountDao().find(accountId)?.balance ?: 0.0
}

// ---------------- 明细口径 ----------------

/** 明细金额口径（复刻原版 DetailEntity.h / m）。 */
internal object ExtraDetail {

    /** 「本币」金额：明细币种等于账本本位币时取 amount，否则 currencyAmount。 */
    fun baseAmount(detail: DetailEntity, bookCurrency: Int): Double =
        if (detail.currency == bookCurrency) detail.amount else detail.currencyAmount

    /** 「本币」已退款金额。 */
    fun baseRefund(detail: DetailEntity, bookCurrency: Int): Double =
        if (detail.currency == bookCurrency) detail.refundAmount else detail.refundCurrencyAmount

    /** 剩余可退（本币口径）。 */
    fun remaining(detail: DetailEntity, bookCurrency: Int): Double =
        ExtraRounding.round(baseAmount(detail, bookCurrency) - baseRefund(detail, bookCurrency))

    /** 明细币种下的明细金额。 */
    fun currencyAmount(detail: DetailEntity): Double =
        if (detail.currencyAmount != 0.0) detail.currencyAmount else detail.amount

    /** 明细标题：二级分类名 → 一级分类名。 */
    fun title(context: Context, detail: DetailEntity): String =
        detail.itemTypeName?.takeIf { it.isNotEmpty() }
            ?: detail.typeName?.takeIf { it.isNotEmpty() }
            ?: context.getString(R.string.new_detail_no_type)

    /** 复制一笔明细（原版 DetailEntity.clone）。 */
    fun clone(source: DetailEntity): DetailEntity {
        val target = DetailEntity()
        target.bookId = source.bookId
        target.detailType = source.detailType
        target.typeId = source.typeId
        target.itemTypeId = source.itemTypeId
        target.accountId = source.accountId
        target.account2Id = source.account2Id
        target.time = source.time
        target.amount = source.amount
        target.currency = source.currency
        target.currencyAmount = source.currencyAmount
        target.currencyRate = source.currencyRate
        target.baseCurrency = source.baseCurrency
        target.baseCurrencyAmount = source.baseCurrencyAmount
        target.accountAmount = source.accountAmount
        target.accountAmount2 = source.accountAmount2
        target.balanceAmount = source.balanceAmount
        target.typeName = source.typeName
        target.itemTypeName = source.itemTypeName
        target.remark = source.remark
        target.img = source.img
        target.photo = source.photo
        target.tagIds = source.tagIds
        target.tagName = source.tagName
        target.memberIds = source.memberIds
        target.memberAmount = source.memberAmount
        target.memberSumAmount = source.memberSumAmount
        target.shopId = source.shopId
        target.shopName = source.shopName
        target.linkId = source.linkId
        target.locationId = source.locationId
        target.from = source.from
        target.isReimbursement = source.isReimbursement
        target.bx = source.bx
        target.bxAmount = source.bxAmount
        target.bxCurrencyAmount = source.bxCurrencyAmount
        target.preferentialAmount = source.preferentialAmount
        target.installment = source.installment
        target.cycleId = source.cycleId
        target.borrowDate = source.borrowDate
        target.isPre = source.isPre
        target.isNotInclude = source.isNotInclude
        target.sameImport = source.sameImport
        target.lastUpdateTime = System.currentTimeMillis()
        return target
    }

    /** 按「明细币种金额」写入 amount / currencyAmount（原版 DetailEntity.C）。 */
    fun setCurrencyAmount(detail: DetailEntity, amount: Double, currency: Int, rates: CurrencySnapshot) {
        val value = ExtraRounding.round(amount)
        detail.currency = currency
        detail.currencyAmount = value
        detail.amount = rates.toBook(value, currency)
        detail.baseCurrency = rates.bookCurrency
        detail.baseCurrencyAmount = detail.amount
        detail.accountAmount = 0.0
        detail.accountAmount2 = 0.0
    }

    /** 写入账户币种金额（原版 DetailEntity 的 accountAmount，按账户币种折算）。 */
    fun applyAccountAmount(detail: DetailEntity, accountCurrency: Int, rates: CurrencySnapshot) {
        val amount = if (detail.currency == accountCurrency) {
            detail.currencyAmount
        } else {
            rates.convert(detail.currencyAmount, detail.currency, accountCurrency)
        }
        detail.accountAmount = ExtraRounding.round(amount)
        detail.accountAmount2 = 0.0
    }
}

// ---------------- 通用弹窗 ----------------

/** 页面共用的小交互（账户选择 / 日期时间 / 金额输入 / 确认框）。 */
internal object ExtraUi {

    fun toast(context: Context, message: CharSequence?) {
        if (message.isNullOrEmpty()) return
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun toast(context: Context, resId: Int) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    /** 单选账户。 */
    fun pickAccount(
        context: Context,
        accounts: List<AccountEntity>,
        selectedId: Long,
        title: CharSequence,
        onPick: (AccountEntity) -> Unit
    ) {
        if (accounts.isEmpty()) {
            toast(context, R.string.account_empty_tip)
            return
        }
        val checked = accounts.indexOfFirst { it.id == selectedId }
        context.chooseOne(title, accounts.map { it.name }, checked) { onPick(accounts[it]) }
    }

    fun singleChoice(
        context: Context,
        title: CharSequence,
        items: List<CharSequence>,
        checkedIndex: Int,
        onPick: (Int) -> Unit
    ) {
        if (items.isNotEmpty()) context.chooseOne(title, items, checkedIndex, onPick)
    }

    fun inputAmount(
        context: Context,
        title: CharSequence,
        initial: Double,
        allowZero: Boolean = false,
        onPick: (Double) -> Unit
    ) {
        context.showLedgerPicker { close ->
            AmountPanel(title.toString(), initial, close, allowZero = allowZero, save = onPick)
        }
    }

    fun inputInt(context: Context, title: CharSequence, initial: Int, minimum: Int = 1, onPick: (Int) -> Unit) {
        context.showLedgerPicker { close ->
            NumberInputPanel(title.toString(), initial.toString(), close, hint = "请输入整数",
                keyboard = KeyboardType.Number, error = "请输入不小于 $minimum 的整数",
                parse = { input -> input.toIntOrNull()?.takeIf { it >= minimum } }, save = onPick)
        }
    }

    fun inputText(context: Context, title: CharSequence, initial: String?, onPick: (String) -> Unit) {
        context.inputLedgerText(title, initial, save = onPick)
    }

    fun pickDate(context: Context, initial: Long, onPick: (Long) -> Unit) =
        context.pickLedgerDate(initial, onPick = onPick)

    fun pickTime(context: Context, initial: Long, onPick: (Long) -> Unit) =
        context.pickLedgerDate(initial, DatePart.TIME, onPick)

    /** 确认框。 */
    fun confirm(
        context: Context,
        title: CharSequence,
        message: CharSequence?,
        positive: CharSequence = context.getString(R.string.action_confirm),
        onConfirm: () -> Unit
    ) {
        context.showLedgerMessage(title, message, positive, onConfirm = onConfirm)
    }

    /** 日期文案 yyyy-MM-dd。 */
    fun dateText(time: Long): String {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = time
        return String.format(
            java.util.Locale.getDefault(), "%d-%02d-%02d",
            calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    /** 时钟文案 HH:mm。 */
    fun clockText(time: Long): String {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = time
        return String.format(
            java.util.Locale.getDefault(), "%02d:%02d",
            calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE)
        )
    }

    /** 日期 + 时间文案。 */
    fun dateTimeText(time: Long): String = dateText(time) + " " + clockText(time)
}
