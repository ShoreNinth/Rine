package dev.shoreninth.rine.detail.extra

import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import kotlin.math.abs

/**
 * 手续费 / 补贴 / 利息拆行（复刻原版 c3.i + c3.m.j）：
 *
 * 原版 DetailEntity 没有手续费/利息字段，记账时这两项只是临时输入；
 * 保存时主行只落「本金」，手续费/补贴/利息各自拆成一条独立明细，
 * 并用 currencyRate 当标记位（-1 手续费/补贴、-2 利息）挂在同一个关联组里。
 */
internal object FeeSplitter {

    /** 手续费 / 补贴标记（原版 q.L 用它反查上次用的分类）。 */
    const val MARK_FEE = -1f

    /** 利息标记（原版 q.g）。 */
    const val MARK_INTEREST = -2f

    private const val LINK_TRANSFER = "转账关联"
    private const val LINK_BORROW = "借贷关联"

    /** 原版 Utils.DOUBLE_EPSILON 口径。 */
    private const val EPS = 0.005

    /** 原版只要利息 >= 0.01 才拆行。 */
    private const val INTEREST_MIN = 0.01

    /** 拆分用的分类（一级名 / 一级图标 / 二级名）。 */
    private class Item(
        val typeId: Long,
        val itemTypeId: Long,
        val typeName: String,
        val itemTypeName: String
    )

    /**
     * 主行保存的金额（原版 c3.i.run 对 h() 的调整）：
     * 手续费>0 且「输入的是转出」→ 减去手续费；补贴（手续费<0）且「输入的是到账」→ 加上负数；
     * 利息（借贷还款/收款）→ 减去利息，主行即本金。
     */
    fun principal(amount: Double, fee: Double, outInclude: Boolean, interest: Double): Double {
        var value = amount
        if (fee > EPS && !outInclude) {
            value -= fee
        } else if (fee < -EPS && outInclude) {
            value += fee
        }
        if (interest >= INTEREST_MIN) value -= interest
        return ExtraRounding.round(value).coerceAtLeast(0.0)
    }

    /** [principal] 的逆运算：编辑旧明细时把主行本金还原成键盘上当初输入的金额。 */
    fun inputAmount(principal: Double, fee: Double, outInclude: Boolean, interest: Double): Double {
        var value = principal
        if (fee > EPS && !outInclude) {
            value += fee
        } else if (fee < -EPS && outInclude) {
            value -= fee
        }
        if (interest >= INTEREST_MIN) value += interest
        return ExtraRounding.round(value)
    }

    /**
     * 按拆分结果同步调整主行四套金额（本位币 / 明细币种 / 两个账户币种）。
     * 返回 [amount, currencyAmount, accountAmount, accountAmount2]。
     */
    suspend fun adjustAmounts(
        db: AppDatabase,
        bookId: Long,
        amount: Double,
        currency: Int,
        currencyAmount: Double,
        accountAmount: Double,
        accountAmount2: Double,
        accountId: Long,
        account2Id: Long,
        fee: Double,
        outInclude: Boolean,
        interest: Double
    ): DoubleArray {
        val raw = doubleArrayOf(amount, currencyAmount, accountAmount, accountAmount2)
        if (abs(fee) <= EPS && interest < INTEREST_MIN) return raw
        val principal = principal(amount, fee, outInclude, interest)
        if (principal >= amount) return raw
        val bookCurrency = ExtraDb.bookCurrency(db, bookId)
        val rates = CurrencySnapshot.load(db, bookCurrency)
        val delta = ExtraRounding.round(amount - principal)
        val detailCurrency = if (currency > 0) currency else bookCurrency
        val detailAmount = if (currency > 0 && currencyAmount > 0.0) currencyAmount else amount
        val detailTarget =
            if (currency > 0) ExtraRounding.round(detailAmount - rates.convert(delta, bookCurrency, detailCurrency))
            else principal
        val accountCurrency = db.accountDao().find(accountId)?.currency ?: bookCurrency
        val accountTarget = ExtraRounding.round(rates.convert(principal, bookCurrency, accountCurrency))
        val account2Target = if (account2Id > 0L) {
            val currency2 = db.accountDao().find(account2Id)?.currency ?: bookCurrency
            ExtraRounding.round(rates.convert(principal, bookCurrency, currency2))
        } else {
            accountAmount2
        }
        return doubleArrayOf(principal, detailTarget, accountTarget, account2Target)
    }

    /** 读旧明细拆出去的手续费（带符号，负数为补贴）与利息：[fee, interest]。 */
    suspend fun loadExisting(db: AppDatabase, main: DetailEntity): DoubleArray {
        if (main.linkId <= 0L) return doubleArrayOf(0.0, 0.0)
        var fee = 0.0
        var interest = 0.0
        db.detailDao().listByLink(main.linkId).forEach { row ->
            if (row.id == main.id) return@forEach
            when (row.currencyRate) {
                MARK_FEE -> fee += (if (row.detailType == DetailEntity.TYPE_INCOME) -1.0 else 1.0) * abs(row.amount)
                MARK_INTEREST -> interest += abs(row.amount)
            }
        }
        return doubleArrayOf(fee, interest)
    }

    /** 编辑旧明细前先软删上次拆出去的手续费/利息行（原版 c3.m.j 保存前清理）。 */
    suspend fun clearDerived(db: AppDatabase, main: DetailEntity) {
        if (main.linkId <= 0L) return
        val now = System.currentTimeMillis()
        db.detailDao().listByLink(main.linkId).forEach { row ->
            if (row.id != main.id && (row.currencyRate == MARK_FEE || row.currencyRate == MARK_INTEREST)) {
                db.detailDao().softDelete(row.id, now)
            }
        }
    }

    /**
     * 主行落库后拆出手续费/补贴/利息行，返回这些行的账户 id（调用方需要重算余额）。
     */
    suspend fun createDerived(db: AppDatabase, main: DetailEntity, fee: Double, interest: Double): List<Long> {
        val hasFee = abs(fee) > EPS
        val hasInterest = interest >= INTEREST_MIN
        if (!hasFee && !hasInterest) return emptyList()
        val linkName = when (main.detailType) {
            DetailEntity.TYPE_TRANSFER -> LINK_TRANSFER
            DetailEntity.TYPE_BORROW -> LINK_BORROW
            else -> null
        }
        val linkId = if (linkName != null) ensureLink(db, main, linkName) else main.linkId
        val bookCurrency = ExtraDb.bookCurrency(db, main.bookId)
        val rates = CurrencySnapshot.load(db, bookCurrency)
        val accounts = mutableListOf<Long>()
        if (hasFee) {
            if (fee > 0.0) {
                // 手续费：支出，挂在转出账户（原版 q.L(0, bookId) → 居家/手续费）
                val accountId = main.accountId
                val item = item(db, main.bookId, DetailEntity.TYPE_SPEEDING, "居家", "Home", "手续费", MARK_FEE)
                accounts += insertDerived(
                    db, main, item, DetailEntity.TYPE_SPEEDING, accountId, abs(fee), MARK_FEE,
                    linkId, bookCurrency, rates
                )
                accounts += accountId
            } else {
                // 补贴：收入，挂在转入账户（原版 q.L(1, bookId) → 收入/福利补贴）
                val accountId = if (main.account2Id > 0L) main.account2Id else main.accountId
                val item = item(db, main.bookId, DetailEntity.TYPE_INCOME, "收入", "Income", "福利补贴", MARK_FEE)
                accounts += insertDerived(
                    db, main, item, DetailEntity.TYPE_INCOME, accountId, abs(fee), MARK_FEE,
                    linkId, bookCurrency, rates
                )
                accounts += accountId
            }
        }
        if (hasInterest) {
            when (main.itemTypeName) {
                "还款" -> {
                    // 还款的利息是支出，挂在转出账户（原版 q.g(0, bookId) → 投资/利息支出）
                    val accountId = main.accountId
                    val item = item(db, main.bookId, DetailEntity.TYPE_SPEEDING, "投资", "Investment", "利息支出", MARK_INTEREST)
                    accounts += insertDerived(
                        db, main, item, DetailEntity.TYPE_SPEEDING, accountId, interest, MARK_INTEREST,
                        linkId, bookCurrency, rates
                    )
                    accounts += accountId
                }
                "收款" -> {
                    // 收款的利息是收入，挂在转入账户（原版 q.g(1, bookId) → 收入/利息）
                    val accountId = if (main.account2Id > 0L) main.account2Id else main.accountId
                    val item = item(db, main.bookId, DetailEntity.TYPE_INCOME, "收入", "Income", "利息", MARK_INTEREST)
                    accounts += insertDerived(
                        db, main, item, DetailEntity.TYPE_INCOME, accountId, interest, MARK_INTEREST,
                        linkId, bookCurrency, rates
                    )
                    accounts += accountId
                }
            }
        }
        return accounts
    }

    /** 主行没有关联组时新建（原版「转账关联」「借贷关联」）。 */
    private suspend fun ensureLink(db: AppDatabase, main: DetailEntity, name: String): Long {
        if (main.linkId > 0L) return main.linkId
        val id = db.detailLinkDao().insert(DetailLinkEntity(name = name))
        main.linkId = id
        db.detailDao().update(main)
        return id
    }

    private suspend fun insertDerived(
        db: AppDatabase,
        main: DetailEntity,
        item: Item,
        detailType: Int,
        accountId: Long,
        value: Double,
        mark: Float,
        linkId: Long,
        bookCurrency: Int,
        rates: CurrencySnapshot
    ): Long {
        val row = DetailEntity(
            bookId = main.bookId,
            detailType = detailType,
            typeId = item.typeId,
            itemTypeId = item.itemTypeId,
            accountId = accountId,
            account2Id = 0L,
            time = main.time,
            currency = bookCurrency,
            currencyRate = mark,
            linkId = linkId,
            typeName = item.typeName,
            itemTypeName = item.itemTypeName,
            tagIds = main.tagIds,
            tagName = main.tagName,
            memberIds = main.memberIds,
            memberAmount = main.memberAmount,
            memberSumAmount = main.memberSumAmount,
            from = main.from,
            cycleId = main.cycleId,
            installment = main.installment,
            sameImport = main.sameImport,
            lastUpdateTime = System.currentTimeMillis()
        )
        ExtraDetail.setCurrencyAmount(row, value, bookCurrency, rates)
        val accountCurrency = db.accountDao().find(accountId)?.currency ?: bookCurrency
        ExtraDetail.applyAccountAmount(row, accountCurrency, rates)
        return db.detailDao().insert(row)
    }

    /**
     * 取（没有就建）衍生行用的分类：先按 currencyRate 复用上次用过的分类（原版 q.L / q.g），
     * 再按名字找，最后按「居家/手续费」「投资/利息支出」「收入/福利补贴」「收入/利息」新建。
     */
    private suspend fun item(
        db: AppDatabase,
        bookId: Long,
        detailType: Int,
        typeName: String,
        typeIcon: String,
        itemTypeName: String,
        mark: Float
    ): Item {
        val last = db.detailDao().lastByMark(mark, detailType)
        if (last != null && last.itemTypeId > 0L && last.typeId > 0L) {
            return Item(last.typeId, last.itemTypeId, last.typeName ?: typeName, last.itemTypeName ?: itemTypeName)
        }
        val categories = db.categoryDao().list(detailType).filter { it.bookId == bookId }
        var category = categories.firstOrNull { it.name == typeName }
        val subs = db.subCategoryDao().all()
        if (category != null) {
            val sub = subs.firstOrNull {
                it.isDelete.not() && it.categoryId == category!!.id && it.name == itemTypeName
            }
            if (sub != null) {
                return Item(category.id, sub.id, category.name, sub.name)
            }
        } else {
            // 一级分类可能被用户改名过：退一步找同名二级分类
            val sub = subs.firstOrNull { it.isDelete.not() && it.detailType == detailType && it.name == itemTypeName }
            if (sub != null) {
                category = categories.firstOrNull { it.id == sub.categoryId }
                if (category != null) return Item(category.id, sub.id, category.name, sub.name)
            }
            val order = (categories.maxOfOrNull { it.order } ?: 0L) + 1L
            category = CategoryEntity(
                bookId = bookId,
                detailType = detailType,
                name = typeName,
                icon = typeIcon,
                order = order
            )
            category.id = db.categoryDao().insert(category)
        }
        val subOrder = (subs.filter { it.categoryId == category.id }.maxOfOrNull { it.order } ?: 0L) + 1L
        val sub = SubCategoryEntity(
            categoryId = category.id,
            bookId = bookId,
            detailType = detailType,
            name = itemTypeName,
            icon = category.icon,
            tint = category.tint,
            order = subOrder
        )
        val id = db.subCategoryDao().insert(sub)
        return Item(category.id, id, category.name, itemTypeName)
    }
}
