package dev.shoreninth.rine.bx

import android.content.Context
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import java.util.LinkedHashMap

/**
 * 报销 / 预收预支的数据读写（对应原版 c3.q.j / c3.q.k / BxConfirmViewModel / PreIncomeConfirmViewModel）。
 *
 * 数据都落在 detail 表，用 [DetailEntity.bx] 标记报销状态、[DetailEntity.isPre] 标记预收预支：
 * - 待报销：detailType=0（支出）且 bx=1；
 * - 已报销：detailType=0 且 bx=2；
 * - 报销款：detailType=1（收入）、itemTypeName=报销款、bx=2，与原支出明细同 linkId；
 * - 预收预支：isPre=true（未结清），结清后 isPre=false 转为普通明细。
 *
 * 多币种折算按原版 DetailEntity.C / B（currency.c.a/b/g）：
 * - 明细 amount 恒为本位币金额，currencyAmount 为明细币种金额；
 * - bxCurrencyAmount 记明细币种累计、bxAmount 记本位币累计；
 * - 差额明细与报销款按报销款币种（reportCurrency）记账，账户金额按账户币种折算。
 *
 * 报销差额明细的分类来源已对齐原版 BxConfirmViewModel.java:181-247：
 * 支出差额且本组同分类 → 沿用首条明细的分类（不打 `currencyRate = -3` 标记）；
 * 其余情况（收入差额、支出差额但分类不一致）→ 先回溯本账本同 detailType 下最近一条
 * `currencyRate = -3` 的差额明细分类，再没有才新建「人情/代付款」或「收入/报销款」，并打上标记。
 */
class BxRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val db: AppDatabase = AppDatabase.get(appContext)
    private val ledger: LedgerRepository = LedgerRepository(db)

    // ---------------- 账本 / 账户 ----------------

    /** 当前账本 id：设置里没有就取第一个账本（并写回设置）。 */
    suspend fun resolveBookId(): Long {
        val settings = Settings.get(appContext)
        val current = settings.currentBookId
        if (current > 0L && db.accountBookDao().find(current) != null) return current
        val first = db.accountBookDao().all().firstOrNull()?.id ?: 0L
        if (first > 0L) settings.currentBookId = first
        return first
    }

    suspend fun bookName(bookId: Long): String = db.accountBookDao().find(bookId)?.name.orEmpty()

    suspend fun accounts(): List<AccountEntity> = db.accountDao().all().filter { !it.isDelete }

    suspend fun accountNames(): Map<Long, String> = accounts().associate { it.id to it.name }

    /**
     * 报销确认页的默认账户：原版 BxConfirmViewModel 先取「最近一笔报销款收入（bx=2、收入）用的账户」，
     * 账户失效时才退回勾选明细的首条账户。
     */
    suspend fun lastBxIncomeAccountId(): Long? {
        val bookId = resolveBookId()
        if (bookId <= 0L) return null
        val id = db.detailDao().lastBxIncome(bookId)?.accountId ?: 0L
        return if (id > 0L && accounts().any { it.id == id }) id else null
    }

    /** 二级分类 id → 图标 key（明细行图标）。 */
    suspend fun subIcons(): Map<Long, String?> =
        db.subCategoryDao().all().associate { it.id to it.icon }

    // ---------------- 明细读取 ----------------

    /** 某账本全部未删除明细（时间倒序）。 */
    suspend fun bookDetails(bookId: Long): List<DetailEntity> =
        db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE)

    suspend fun detail(id: Long): DetailEntity? = db.detailDao().findById(id)

    suspend fun details(ids: Collection<Long>): List<DetailEntity> =
        ids.distinct().mapNotNull { db.detailDao().findById(it) }

    /** 待报销 / 已报销列表（原版 c3.q.j：detailType=0、bx=status、非删除、非预收预支）。 */
    suspend fun bxList(bookId: Long, status: Int): List<DetailEntity> =
        bookDetails(bookId).filter {
            it.detailType == DetailEntity.TYPE_SPEEDING && it.bx == status && !it.isPre
        }

    /**
     * 可勾选的支出明细（新建报销单的候选）。
     *
     * 原版待报销明细来自「记一笔」里勾选「待报销」；本工程记一笔还没有该开关，
     * 因此这里同时允许选入未报销（bx=0）的支出明细，保存时会一并置为待报销。
     */
    suspend fun bxCandidates(bookId: Long, limit: Int = 300): List<DetailEntity> =
        bookDetails(bookId)
            .filter {
                it.detailType == DetailEntity.TYPE_SPEEDING &&
                    it.bx != DetailEntity.BX_FINISH &&
                    !it.isPre
            }
            .take(limit)

    /** 未结清的预收预支列表（原版 detail/vm/l：isPre=true、detailType=0/1）。 */
    suspend fun preList(bookId: Long, detailType: Int): List<DetailEntity> =
        bookDetails(bookId).filter { it.isPre && it.detailType == detailType }

    /** 把明细按月分组（时间倒序已在查询里保证）。 */
    fun groupByMonth(list: List<DetailEntity>, amountOf: (DetailEntity) -> Double): List<BxGroup> {
        val map = LinkedHashMap<String, MutableList<DetailEntity>>()
        list.forEach { detail ->
            map.getOrPut(BxFormat.monthKey(detail.time)) { mutableListOf() }.add(detail)
        }
        return map.map { (key, items) ->
            BxGroup(key, items, BxFormat.round(items.sumOf { amountOf(it) }))
        }
    }

    /** 待报销（bx=1）/ 已报销（bx=2）分组。 */
    fun groupBx(list: List<DetailEntity>, status: Int): List<BxGroup> = groupByMonth(list) { detail ->
        if (status == DetailEntity.BX_WAIT) BxFormat.bxRemain(detail) else BxFormat.bxFinished(detail)
    }

    /** 预收预支分组。 */
    fun groupPre(list: List<DetailEntity>): List<BxGroup> = groupByMonth(list) { BxFormat.preRemain(it) }

    /** 同一关联下的全部明细（报销款 / 原账目 / 差额）。 */
    suspend fun linkedDetails(bookId: Long, linkId: Long): List<DetailEntity> =
        if (linkId <= 0L) emptyList()
        else bookDetails(bookId).filter { it.linkId == linkId }

    /** 一条报销记录对应的「报销款」收入明细。 */
    suspend fun bxIncome(bookId: Long, linkId: Long): DetailEntity? =
        linkedDetails(bookId, linkId).firstOrNull {
            it.detailType == DetailEntity.TYPE_INCOME && it.itemTypeName == ITEM_BX_INCOME
        }

    // ---------------- 报销写入 ----------------

    /**
     * 保存一次报销（原版 BxConfirmViewModel.save）。
     *
     * @param ids 勾选的待报销明细 id
     * @param amountInput 本次报销金额
     * @param accountId 转入账户
     * @param time 报销时间
     * @param finish 是否「结束报销」：true 时全部明细置为已报销并生成报销款收入；
     *               false 时只有单笔部分报销（明细保持待报销，累计 bxAmount）
     * @param remark 用户备注（为空时用自动生成的备注）
     */
    suspend fun saveBx(
        ids: List<Long>,
        amountInput: Double,
        accountId: Long,
        time: Long,
        finish: Boolean,
        remark: String?,
        reportCurrency: Int
    ): BxSaveResult {
        val list = details(ids).filter {
            it.detailType == DetailEntity.TYPE_SPEEDING &&
                it.bx != DetailEntity.BX_FINISH &&
                !it.isPre
        }
        if (list.isEmpty()) return BxSaveResult(false, "没有可报销的明细")
        val account = db.accountDao().find(accountId) ?: return BxSaveResult(false, "请选择报销账户")

        val bookId = list.first().bookId
        val bookCurrency = db.accountBookDao().find(bookId)?.currency ?: 0
        val table = ExtraCurrencyTable.of(db, bookCurrency)
        // 原版 mCurrency：勾选明细币种全部一致取该币种，否则 -1（多币种）。
        val detailCurrency = list.map { it.currency }.distinct().let {
            if (it.size <= 1) it.firstOrNull() ?: bookCurrency else -1
        }
        // 原版 BxConfirmViewModel.getAmount()：
        // 同币种按该币种金额合计，多币种回落账本本位币合计。
        val remain = if (detailCurrency == -1) {
            BxFormat.round(list.sumOf { BxFormat.bxRemain(it) })
        } else {
            BxFormat.round(list.sumOf { detail ->
                val currencyAmount =
                    if (detail.currency == bookCurrency) detail.amount else detail.currencyAmount
                val currencyRefund =
                    if (detail.currency == bookCurrency) detail.refundAmount else detail.refundCurrencyAmount
                currencyAmount - currencyRefund - detail.bxCurrencyAmount
            })
        }
        if (remain <= 0.0) return BxSaveResult(false, "所选明细没有可报销金额")
        var amount = BxFormat.round(amountInput)
        if (amount <= 0.0) return BxSaveResult(false, "请输入报销金额")
        // 多笔只能整体结束报销（原版对多选强制勾选「结束报销」）
        val finishAll = finish || list.size > 1

        val now = System.currentTimeMillis()
        val linkId = ensureLink(list)
        val first = list.first()
        fun formatAmount(value: Double, currency: Int): String {
            val text = BxFormat.plain(value)
            return if (currency < 0 || table.isBase(currency)) {
                text
            } else {
                text + " " + table.entity(currency).code
            }
        }
        // 原版 DetailEntity.C + B（currency.c.g）：按指定币种写 currencyAmount / amount(base)
        // 以及按账户币种折算的 accountAmount / accountAmount2。
        fun baseAmountOf(currencyAmount: Double, currency: Int): Double =
            if (table.isBase(currency)) currencyAmount else table.toBase(currencyAmount, currency)
        fun accountAmountFor(
            currencyAmount: Double,
            currency: Int,
            baseAmount: Double,
            accountCurrency: Int
        ): Double = when {
            currency == accountCurrency -> currencyAmount
            bookCurrency == accountCurrency -> baseAmount
            else -> table.convert(currencyAmount, currency, accountCurrency)
        }

        // 原版 getRemark(d7, mList, z4)：可报销金额与本次报销金额按 utils.b.b(值, 币种) 格式化。
        val generated = buildBxRemark(
            list,
            formatAmount(remain, if (detailCurrency == -1) bookCurrency else detailCurrency),
            formatAmount(amount, detailCurrency),
            finishAll
        )
        val finalRemark = if (remark.isNullOrBlank()) generated else remark.trim() + "\n" + generated
        // 差额后缀只挂在「报销款收入」行上（原版 :240-244）：差额明细自己的备注是「<自动备注>的报销差额」。
        var diffSuffix = ""

        // 1. 差额明细：结束报销且实际金额与可报销总额不一致时，差额记为收支
        if (finishAll) {
            val diff = BxFormat.round(amount - remain)
            if (diff != 0.0) {
                val incomeDiff = diff > 0.0
                val diffType = if (incomeDiff) DetailEntity.TYPE_INCOME else DetailEntity.TYPE_SPEEDING
                // 分类来源（原版 BxConfirmViewModel.java:181-220）：
                // - 支出差额且本组明细同分类 → 沿用首条明细的分类（z7 = true，不打 -3 标记）；
                // - 其余情况（收入差额、或支出差额但分类不一致）→ 先回溯本账本同 detailType 下
                //   最近一条 currencyRate = -3 的差额明细的分类，再没有才新建
                //   「人情/代付款」（支出）或「收入/报销款」（收入）。
                var sameType = false
                var ref: BxItemRef
                if (!incomeDiff && isSameType(list)) {
                    sameType = true
                    ref = firstItemRef(list.first())
                } else {
                    ref = lastDiffItemRef(bookId, diffType)
                        ?: if (incomeDiff) incomeItem(bookId) else expenseItem(bookId)
                }
                val value = Math.abs(diff)
                val currency = reportCurrency
                val baseAmount = baseAmountOf(value, currency)
                val diffDetail = DetailEntity(
                    bookId = bookId,
                    detailType = diffType,
                    typeId = ref.typeId,
                    itemTypeId = ref.itemTypeId,
                    accountId = accountId,
                    time = time + 1,
                    amount = baseAmount,
                    currencyAmount = value,
                    currency = currency,
                    baseCurrency = bookCurrency,
                    baseCurrencyAmount = baseAmount,
                    accountAmount = accountAmountFor(value, currency, baseAmount, account.currency),
                    accountAmount2 = baseAmount,
                    typeName = ref.typeName,
                    itemTypeName = ref.itemTypeName,
                    linkId = linkId,
                    remark = generated + "的报销差额",
                    from = DetailEntity.FROM_NORMAL,
                    lastUpdateTime = now
                )
                // 原版 :245-247：if (!z7) currencyRate = -3 —— 只有「支出差额 + 同分类沿用」
                // 分支的 z7 为 true 不打标记，其余（收入差额、非同分类）都打，
                // 供下次再算差额时回溯。
                if (!sameType) diffDetail.currencyRate = MARK_BX_DIFF
                // 原版 :241-244：「<自动备注>，存在差额支出/收入X」挂在随后生成的报销款收入明细上。
                diffSuffix = "，存在差额" + (if (incomeDiff) "收入" else "支出") + formatAmount(value, currency)
                inheritRefs(diffDetail, first)
                db.detailDao().insert(diffDetail)
            }
            amount = remain
        }

        // 2. 回写被报销明细
        list.forEach { detail ->
            detail.linkId = linkId
            if (finishAll) {
                // 原版 BxConfirmViewModel.java:164 结束报销走异步任务（a8.e），只写 bx = 2，
                // 不动 bxAmount / bxCurrencyAmount（dexdump 该 Runnable 段内两字段命中 0 次）；
                // 只有 :166-172 的「未结束 + 单笔」分支才累加，见下面的 else。
                detail.bx = DetailEntity.BX_FINISH
            } else {
                detail.bx = DetailEntity.BX_WAIT
                // 原版 :168-169：
                // bxCurrencyAmount = round(bxCurrencyAmount + d7)
                // bxAmount = round(currency.a(d7, detail.currency) + bxAmount)
                detail.bxCurrencyAmount = BxFormat.round(detail.bxCurrencyAmount + amount)
                detail.bxAmount = BxFormat.round(
                    table.toBase(amount, detail.currency) + detail.bxAmount
                )
            }
            detail.lastUpdateTime = now
            db.detailDao().update(detail)
        }

        // 3. 生成「报销款」收入明细（原版 itemTypeName=报销款、bx=2、C(d7, getCurrency())）
        val incomeRef = incomeItem(bookId)
        val incomeCurrencyAmount = BxFormat.round(amount)
        val incomeBaseAmount = baseAmountOf(incomeCurrencyAmount, reportCurrency)
        val income = DetailEntity(
            bookId = bookId,
            detailType = DetailEntity.TYPE_INCOME,
            typeId = incomeRef.typeId,
            itemTypeId = incomeRef.itemTypeId,
            accountId = accountId,
            time = time,
            amount = incomeBaseAmount,
            currencyAmount = incomeCurrencyAmount,
            currency = reportCurrency,
            baseCurrency = bookCurrency,
            baseCurrencyAmount = incomeBaseAmount,
            accountAmount = accountAmountFor(
                incomeCurrencyAmount,
                reportCurrency,
                incomeBaseAmount,
                account.currency
            ),
            accountAmount2 = incomeBaseAmount,
            typeName = incomeRef.typeName,
            itemTypeName = incomeRef.itemTypeName,
            remark = finalRemark + diffSuffix,
            bx = DetailEntity.BX_FINISH,
            linkId = linkId,
            // 原版 :283-285：单笔报销时把报销款挂到该笔的周期 id 上（分期还款的报销款归属）。
            cycleId = if (list.size == 1) list.first().cycleId else 0L,
            from = DetailEntity.FROM_NORMAL,
            lastUpdateTime = now
        )
        inheritRefs(income, first)
        val incomeId = db.detailDao().insert(income)

        // 4. 重算账户余额
        ledger.recomputeAccountBalance(accountId)
        list.map { it.accountId }.distinct().forEach { ledger.recomputeAccountBalance(it) }
        return BxSaveResult(true, null, incomeId)
    }

    /**
     * 撤销报销：把已报销的支出明细改回「待报销」。
     *
     * 对齐原版 bx_finish_tip_msg 的说明：只改状态，已生成的报销款需用户自行处理；
     * [deleteGenerated] 为 true 时（报销详情页的「撤销报销」）一并删除本次生成的非支出明细
     * （报销款收入 + 差额收入/支出）。
     */
    suspend fun undoBx(ids: List<Long>, deleteGenerated: Boolean) {
        val now = System.currentTimeMillis()
        val list = details(ids).filter {
            it.detailType == DetailEntity.TYPE_SPEEDING && it.bx == DetailEntity.BX_FINISH
        }
        if (list.isEmpty()) return
        list.forEach { detail ->
            db.detailDao().update(
                detail.copy(
                    bx = DetailEntity.BX_WAIT,
                    bxAmount = 0.0,
                    bxCurrencyAmount = 0.0,
                    lastUpdateTime = now
                )
            )
        }
        if (deleteGenerated) {
            val idsSet = list.map { it.id }.toSet()
            val linkIds = list.map { it.linkId }.filter { it > 0L }.distinct()
            if (linkIds.isNotEmpty()) {
                val bookId = list.first().bookId
                bookDetails(bookId).filter { detail ->
                    detail.id !in idsSet && detail.linkId in linkIds &&
                        (
                            detail.detailType != DetailEntity.TYPE_SPEEDING ||
                                detail.remark?.contains("报销差额") == true
                            )
                }.forEach { db.detailDao().softDelete(it.id, now) }
            }
        }
        list.map { it.accountId }.distinct().forEach { ledger.recomputeAccountBalance(it) }
    }

    /** 批量修改报销状态（取消待报销 bx=0 / 恢复待报销 bx=1）。 */
    suspend fun updateBxStatus(ids: List<Long>, status: Int) {
        val now = System.currentTimeMillis()
        details(ids).forEach { detail ->
            db.detailDao().update(
                detail.copy(
                    bx = status,
                    bxAmount = 0.0,
                    bxCurrencyAmount = 0.0,
                    lastUpdateTime = now
                )
            )
        }
    }

    /** 逻辑删除明细并重算账户余额。 */
    suspend fun deleteDetail(id: Long) {
        val detail = db.detailDao().findById(id) ?: return
        db.detailDao().softDelete(id, System.currentTimeMillis())
        if (detail.accountId > 0L) ledger.recomputeAccountBalance(detail.accountId)
        if (detail.account2Id > 0L) ledger.recomputeAccountBalance(detail.account2Id)
    }

    // ---------------- 预收预支 ----------------

    /** 新建 / 编辑一条预收预支（isPre=true）。 */
    suspend fun savePre(
        detailType: Int,
        amount: Double,
        accountId: Long,
        time: Long,
        remark: String?,
        existingId: Long = 0L
    ): Boolean {
        val value = BxFormat.round(amount)
        if (value <= 0.0 || accountId <= 0L) return false
        val existing = if (existingId > 0L) detail(existingId) else null
        val bookId = existing?.bookId ?: resolveBookId()
        val ref = if (detailType == DetailEntity.TYPE_INCOME) preIncomeItem(bookId) else expenseItem(bookId)
        val now = System.currentTimeMillis()
        val remarkText = remark?.trim()?.takeIf { it.isNotEmpty() }
        if (existing != null) {
            db.detailDao().update(
                existing.copy(
                    detailType = detailType,
                    typeId = ref.typeId,
                    itemTypeId = ref.itemTypeId,
                    typeName = ref.typeName,
                    itemTypeName = ref.itemTypeName,
                    amount = value,
                    currencyAmount = value,
                    accountAmount = value,
                    accountId = accountId,
                    time = time,
                    remark = remarkText,
                    isPre = true,
                    lastUpdateTime = now
                )
            )
        } else {
            db.detailDao().insert(
                DetailEntity(
                    bookId = bookId,
                    detailType = detailType,
                    typeId = ref.typeId,
                    itemTypeId = ref.itemTypeId,
                    accountId = accountId,
                    time = time,
                    amount = value,
                    currencyAmount = value,
                    accountAmount = value,
                    typeName = ref.typeName,
                    itemTypeName = ref.itemTypeName,
                    remark = remarkText,
                    isPre = true,
                    from = DetailEntity.FROM_NORMAL,
                    lastUpdateTime = now
                )
            )
        }
        return true
    }

    /**
     * 结清预收预支（原版 detail/vm/m）。
     *
     * - 多笔 + [merge]：合并成一笔普通收入/支出明细，原预收预支明细删除（本工程用逻辑删除）；
     * - 单笔金额小于应付/应收：剩余部分保留为新的预收预支明细；
     * - 其它：逐笔结清（isPre=false、改账户与时间、备注追加说明）。
     */
    suspend fun settlePre(
        ids: List<Long>,
        amountInput: Double,
        accountId: Long,
        time: Long,
        merge: Boolean
    ): PreSaveResult {
        // 原版 PreIncomeConfirmViewModel.setArguments 按 time 升序查询；合并备注/首笔字段都依赖此顺序。
        val list = details(ids).filter { it.isPre && !it.isDelete }.sortedBy { it.time }
        if (list.isEmpty()) return PreSaveResult(false, "没有可结算的明细")
        if (accountId <= 0L) return PreSaveResult(false, "请选择账户")
        val now = System.currentTimeMillis()
        val first = list.first()
        val speeding = first.detailType == DetailEntity.TYPE_SPEEDING
        val bookId = first.bookId
        val bookCurrency = db.accountBookDao().find(bookId)?.currency ?: 0
        val table = ExtraCurrencyTable.of(db, bookCurrency)
        val total = BxFormat.round(list.sumOf { BxFormat.preAmount(it) })
        var amount = BxFormat.round(amountInput)
        if (amount <= 0.0) amount = total
        val accountCurrency = accountCurrencyOf(accountId, bookCurrency)

        fun formatAmount(value: Double, currency: Int): String {
            val text = BxFormat.plain(value)
            return if (currency < 0 || table.isBase(currency)) {
                text
            } else {
                text + " " + table.entity(currency).code
            }
        }
        fun detailAmount(detail: DetailEntity): Double =
            if (detail.currency == bookCurrency) detail.amount else detail.currencyAmount
        fun baseAmount(currencyAmount: Double, currency: Int): Double =
            if (table.isBase(currency)) currencyAmount else table.toBase(currencyAmount, currency)
        fun accountAmountFor(
            currencyAmount: Double,
            currency: Int,
            baseAmount: Double,
            currencyOfAccount: Int
        ): Double = when {
            currency == currencyOfAccount -> currencyAmount
            bookCurrency == currencyOfAccount -> baseAmount
            else -> table.convert(currencyAmount, currency, currencyOfAccount)
        }
        // 原版 DetailEntity.C + B：写 currencyAmount / amount(本位币) / 账户币种金额。
        fun rebuilt(
            detail: DetailEntity,
            currencyAmount: Double,
            currencyOfAccount: Int,
            currencyOfAccount2: Int
        ): DetailEntity {
            val value = BxFormat.round(currencyAmount)
            val base = baseAmount(value, detail.currency)
            return detail.copy(
                amount = base,
                currencyAmount = value,
                baseCurrency = bookCurrency,
                baseCurrencyAmount = base,
                accountAmount = accountAmountFor(value, detail.currency, base, currencyOfAccount),
                accountAmount2 = accountAmountFor(value, detail.currency, base, currencyOfAccount2)
            )
        }

        // 多笔合并成一笔（原版 detail/vm/m.java:97-140）
        if (merge && list.size > 1) {
            // 原版用 LinkedHashSet 按时间升序收集全部非空备注并去重；再拼「合并结算N笔应付款/应收款」标题。
            val remarks = LinkedHashSet<String>()
            list.forEach { detail ->
                val remark = detail.remark
                if (!remark.isNullOrEmpty()) remarks.add(remark)
            }
            val remarkBody = remarks.joinToString("\n")
            val prefix = "合并结算${list.size}笔" + (if (speeding) "应付款" else "应收款")
            val mergedRemark = if (remarkBody.isEmpty()) prefix else prefix + "\n" + remarkBody
            // 原版 :114-126：合并后保留全部明细的图片（LinkedHashSet 去重）
            val photos = LinkedHashSet<String>()
            list.forEach { photos.addAll(dev.shoreninth.rine.misc.DetailPhotoStore.read(it.img)) }
            val merged = rebuilt(
                first,
                amount,
                accountCurrency,
                accountCurrencyOf(first.account2Id, bookCurrency)
            ).copy(
                id = 0L,
                isPre = false,
                preferentialAmount = 0.0,
                accountId = accountId,
                time = time,
                img = dev.shoreninth.rine.misc.DetailPhotoStore.encode(photos.toList()),
                remark = mergedRemark,
                lastUpdateTime = now
            )
            db.detailDao().insert(merged)
            list.forEach { db.detailDao().softDelete(it.id, now) }
            ledger.recomputeAccountBalance(accountId)
            return PreSaveResult(true)
        }

        // 单笔部分结清（原版 detail/vm/m.java:44-94）：
        // 用户输入金额与原币种金额相差 >=0.01 时：若小于原金额，先克隆一笔剩余仍为未结清（保留原备注/原账户/原时间）；
        // 原明细按输入金额改写，并清空 memberAmount；备注追加「{日期}的应付款/应收款 + 原金额，已付款/已收款X，剩余应付/应收Y」。
        var str2: String? = null
        var firstAdjusted: DetailEntity? = null
        if (list.size == 1) {
            val h = detailAmount(first)
            val differs = BxFormat.round(kotlin.math.abs(amount - h)) >= 0.01
            if (differs) {
                if (amount < h) {
                    val rest = BxFormat.round(h - amount)
                    val remainder = rebuilt(
                        first,
                        rest,
                        accountCurrencyOf(first.accountId, bookCurrency),
                        accountCurrencyOf(first.account2Id, bookCurrency)
                    ).copy(
                        id = 0L,
                        preferentialAmount = 0.0,
                        lastUpdateTime = now
                    )
                    db.detailDao().insert(remainder)
                    str2 = formatAmount(h, first.currency) + "，" +
                        (if (speeding) "已付款" else "已收款") + formatAmount(amount, first.currency) +
                        "，剩余" + (if (speeding) "应付" else "应收") + formatAmount(rest, first.currency)
                }
                firstAdjusted = first.copy(
                    currencyAmount = BxFormat.round(amount),
                    memberAmount = null
                )
            }
        }

        // 逐笔结清（原版 :73-94）：
        // 每笔 isPre=false、改到结算账户与所选时间(递增)、按原币种金额重算折算与账户金额，
        // 备注按原版拼「\n\n + 原记账日期 + 的应付款/应收款」+（单笔差额说明）。
        list.forEachIndexed { index, original ->
            val detail = if (index == 0 && firstAdjusted != null) firstAdjusted!! else original
            val note = buildString {
                append(BxFormat.dateText(original.time))
                append(if (speeding) "的应付款" else "的应收款")
                if (str2 != null) append(str2)
            }
            val rebuilt = rebuilt(
                detail,
                detail.currencyAmount,
                accountCurrency,
                accountCurrencyOf(detail.account2Id, bookCurrency)
            )
            val updated = rebuilt.copy(
                isPre = false,
                accountId = accountId,
                time = time + index,
                remark = if (detail.remark == null) note else detail.remark + "\n\n" + note,
                lastUpdateTime = now
            )
            db.detailDao().update(updated)
        }
        ledger.recomputeAccountBalance(accountId)
        return PreSaveResult(true)
    }

    /** 账户币种；账户不存在/未选时原版 DetailEntity.d() 回落账本本位币。 */
    private suspend fun accountCurrencyOf(accountId: Long, bookCurrency: Int): Int =
        if (accountId > 0L) db.accountDao().find(accountId)?.currency ?: bookCurrency else bookCurrency

    // ---------------- 分类 ----------------

    /** 本组明细是否同一二级分类（原版 BxConfirmViewModel.isSameType，size==1 恒 true）。 */
    fun isSameType(list: List<DetailEntity>): Boolean {
        if (list.size <= 1) return true
        val id = list.first().itemTypeId
        return list.all { it.itemTypeId == id }
    }

    /** 直接用某条明细分录的分类（原版 itemTypeEntity = mList.get(0).itemType）。 */
    private fun firstItemRef(detail: DetailEntity): BxItemRef = BxItemRef(
        typeId = detail.typeId,
        itemTypeId = detail.itemTypeId,
        typeName = detail.typeName.orEmpty(),
        itemTypeName = detail.itemTypeName.orEmpty()
    )

    /** 回溯本账本最近一条差额明细（currencyRate=-3）用过的一级/二级分类（原版 :197-215）。 */
    private suspend fun lastDiffItemRef(bookId: Long, detailType: Int): BxItemRef? {
        val row = db.detailDao().lastBxDiff(bookId, detailType) ?: return null
        if (row.itemTypeId <= 0L) return null
        return BxItemRef(
            typeId = row.typeId,
            itemTypeId = row.itemTypeId,
            typeName = row.typeName.orEmpty(),
            itemTypeName = row.itemTypeName.orEmpty()
        )
    }

    /** 收入 / 报销款。 */
    suspend fun incomeItem(bookId: Long): BxItemRef =
        ensureItem(bookId, DetailEntity.TYPE_INCOME, "收入", "Income", ITEM_BX_INCOME, "Income")

    /** 收入 / 应收款（预收）。 */
    suspend fun preIncomeItem(bookId: Long): BxItemRef =
        ensureItem(bookId, DetailEntity.TYPE_INCOME, "收入", "Income", "应收款", "Income")

    /** 支出 / 代付款（预支、报销差额支出）。 */
    suspend fun expenseItem(bookId: Long): BxItemRef {
        val allSubs = db.subCategoryDao().all()
        val existing = allSubs.firstOrNull { it.name == "代付款" && it.detailType == DetailEntity.TYPE_SPEEDING }
        if (existing != null) {
            val category = db.categoryDao().find(existing.categoryId)
            if (category != null) {
                return BxItemRef(category.id, existing.id, category.name, existing.name)
            }
        }
        return ensureItem(bookId, DetailEntity.TYPE_SPEEDING, "人情", "Money", "代付款", "Money")
    }

    /** 找到（或创建）一级分类 + 二级分类。 */
    private suspend fun ensureItem(
        bookId: Long,
        detailType: Int,
        categoryName: String,
        categoryIcon: String,
        itemName: String,
        itemIcon: String
    ): BxItemRef {
        var category = db.categoryDao().list(detailType).firstOrNull { it.name == categoryName }
        if (category == null) {
            val id = db.categoryDao().insert(
                CategoryEntity(
                    bookId = bookId,
                    detailType = detailType,
                    name = categoryName,
                    icon = categoryIcon
                )
            )
            category = db.categoryDao().find(id)
        }
        if (category == null) return BxItemRef(0L, 0L, categoryName, itemName)
        var sub = db.subCategoryDao().listByCategory(category.id).firstOrNull { it.name == itemName }
        if (sub == null) {
            val id = db.subCategoryDao().insert(
                SubCategoryEntity(
                    categoryId = category.id,
                    bookId = bookId,
                    detailType = detailType,
                    name = itemName,
                    icon = itemIcon
                )
            )
            sub = db.subCategoryDao().find(id)
        }
        return BxItemRef(category.id, sub?.id ?: 0L, category.name, sub?.name ?: itemName)
    }

    // ---------------- 内部工具 ----------------

    /** 取本组明细已有的关联，没有就新建「报销关联」。 */
    private suspend fun ensureLink(list: List<DetailEntity>): Long {
        val existing = list.map { it.linkId }.firstOrNull { it > 0L && db.detailLinkDao().find(it) != null }
        if (existing != null) return existing
        return db.detailLinkDao().insert(DetailLinkEntity(name = LINK_BX_NAME))
    }

    /** 自动备注（原版 BxConfirmViewModel.getRemark）。 */
    private fun buildBxRemark(
        list: List<DetailEntity>,
        remainText: String,
        amountText: String,
        finish: Boolean
    ): String {
        val days = LinkedHashMap<String, MutableList<String>>()
        list.forEach { detail ->
            val day = BxFormat.dayTitle(detail.time)
            val names = days.getOrPut(day) { mutableListOf() }
            val name = detail.itemTypeName?.takeIf { it.isNotEmpty() } ?: detail.typeName.orEmpty()
            if (name.isNotEmpty() && !names.contains(name)) names.add(name)
        }
        val builder = StringBuilder()
        var nameCount = 0
        for ((day, names) in days) {
            builder.append(day).append("的")
            for (name in names) {
                if (nameCount >= 10) {
                    builder.append("等，")
                    break
                }
                builder.append(name).append("，")
                nameCount++
            }
            if (nameCount >= 10) break
        }
        builder.append("可报销").append(remainText).append("，")
        builder.append(if (finish) "实际报销" else "分批报销").append(amountText)
        return builder.toString()
    }

    private fun appendRemark(origin: String?, extra: String): String =
        if (origin.isNullOrBlank()) extra else origin + "\n\n" + extra

    /**
     * 差额明细 / 报销款明细继承源明细的成员、标签与商家（原版 BxConfirmViewModel.java:262-297）。
     *
     * 原版 :279-287 复制标签时会排除「交易渠道」分组（自动记账打的渠道标签不带到报销明细）。
     */
    private suspend fun inheritRefs(target: DetailEntity, source: DetailEntity) {
        target.memberIds = source.memberIds
        target.memberAmount = source.memberAmount
        target.memberSumAmount = source.memberSumAmount
        target.shopId = source.shopId
        target.shopName = source.shopName
        val allTags = db.tagDao().all()
        val channelGroups = db.tagGroupDao().all()
            .filter { it.name == CHANNEL_TAG_GROUP }
            .map { it.id }
            .toSet()
        val kept = if (channelGroups.isEmpty()) {
            source.tagIds
        } else {
            val channelTags = allTags.filter { it.groupId in channelGroups }.map { it.id }.toSet()
            source.tagIds.filterNot { it in channelTags }
        }
        target.tagIds = kept
        target.tagName = if (kept.isEmpty()) {
            null
        } else {
            kept.mapNotNull { id -> allTags.firstOrNull { it.id == id }?.name }.joinToString(",")
        }
    }

    companion object {
        /** 自动记账的渠道标签分组名（原版报销明细复制标签时排除）。 */
        private const val CHANNEL_TAG_GROUP = "交易渠道"
        /** 报销款二级分类名（原版固定文案）。 */
        const val ITEM_BX_INCOME = "报销款"

        /** 报销差额明细的分类回溯标记（原版 BxConfirmViewModel.java:245 currencyRate = -3.0f）。 */
        const val MARK_BX_DIFF = -3f

        /** 报销关联名（原版 DetailLinkEntity.name = 报销关联）。 */
        const val LINK_BX_NAME = "报销关联"
    }
}
