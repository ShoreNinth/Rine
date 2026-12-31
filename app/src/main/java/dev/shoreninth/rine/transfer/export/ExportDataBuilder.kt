package dev.shoreninth.rine.transfer.export

import dev.shoreninth.rine.budget.BudgetCalc
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 把 Room 里的明细整理成原版的 6 张导出表。
 *
 * 对齐 `setting/export/vm/ExportViewModel`：
 * 支出(0) / 收入(1) / 转账(2) / 借贷(3) / 应付款(支出且 isPre) / 应收款(收入且 isPre)，
 * 每张表按 time 升序、id 升序。
 */
class ExportDataBuilder(private val db: AppDatabase) {

    /** 图片列模式：1 = 嵌入 Excel（追加「图片」列）。 */
    fun embedImage(imageMode: Int): Boolean = imageMode == IMAGE_EMBED

    /**
     * @param bookIds 要导出的账本 id；空表示全部
     * @param start 起始时间（含），[all] 为 true 时忽略
     * @param end 结束时间（不含），[all] 为 true 时忽略
     */
    suspend fun build(
        bookIds: List<Long>,
        start: Long,
        end: Long,
        all: Boolean,
        config: ExportConfig,
        imageMode: Int,
        hideTime: Boolean = false,
        /** 当前账本本位币（原版 utils.b.c -> setting.currency.c.i 走 x9.d.s().a().currency）。 */
        baseCurrencyId: Int = 0
    ): List<ExportSheet> {
        val books = db.accountBookDao().all()
        val bookMap: Map<Long, AccountBookEntity> = books.associateBy { it.id }
        val targetBookIds = if (bookIds.isEmpty()) books.map { it.id } else bookIds
        val accounts = db.accountDao().all().associate { it.id to it.name }
        val currencyRows = db.currencyDao().all()
        val currencies = currencyRows.associate { it.id.toInt() to it.name }
        val currencyCodes = currencyRows.associate { it.id.toInt() to it.code }
        val members = db.memberDao().all().associate { it.id to it.name }
        val tags = db.tagDao().all().associate { it.id to it.name }

        val details = ArrayList<DetailEntity>()
        targetBookIds.forEach { bookId ->
            val range = if (all) {
                db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE)
            } else {
                db.detailDao().listRange(bookId, start, end)
            }
            details.addAll(range.filter { !it.isDelete && it.detailType != DetailEntity.TYPE_SYSTEM })
        }
        details.sortWith(compareBy({ it.time }, { it.id }))

        val speeding = details.filter { it.detailType == DetailEntity.TYPE_SPEEDING && !it.isPre }
        val income = details.filter { it.detailType == DetailEntity.TYPE_INCOME && !it.isPre }
        val transfer = details.filter { it.detailType == DetailEntity.TYPE_TRANSFER && !it.isPre }
        val borrow = details.filter { it.detailType == DetailEntity.TYPE_BORROW && !it.isPre }
        val preSpeeding = details.filter { it.detailType == DetailEntity.TYPE_SPEEDING && it.isPre }
        val preIncome = details.filter { it.detailType == DetailEntity.TYPE_INCOME && it.isPre }

        // 原版 DetailLinkEntity.c()（`entity/DetailLinkEntity.java:75-77`）要求关联组内
        // 未删除明细 >= 2 条才显示「id_名称」；这里按全部明细计数，不只统计本次导出区间。
        val linkIds = details.map { it.linkId }.filter { it > 0L }.distinct()
        val linkCounts = linkIds.associateWith { db.detailDao().countByLink(it) }
        val links = db.detailLinkDao().all().associateBy { it.id }

        // 原版退款账户列（ExportViewModel.java:835-849、`:974-988`）：按主明细 id 查
        // 退款子明细（detailType=4, from=5, cycleId=主明细 id, isDelete=false, isPre=false，
        // 按 time/id 升序），拼 `账户名:金额(时间);`。
        val refundChildren: Map<Long, List<DetailEntity>> = if (config.refund) {
            val map = LinkedHashMap<Long, List<DetailEntity>>()
            details.filter { it.refundAmount > 0.0 }.forEach { detail ->
                map[detail.id] = db.detailDao().listRefundChildren(detail.id)
            }
            map
        } else {
            emptyMap()
        }

        val context = RowContext(
            config = config,
            bookMap = bookMap,
            accounts = accounts,
            currencies = currencies,
            members = members,
            tags = tags,
            links = links,
            linkCounts = linkCounts,
            refundChildren = refundChildren,
            currencyCodes = currencyCodes,
            baseCurrencyId = baseCurrencyId,
            embedImage = embedImage(imageMode),
            hideTime = hideTime
        )
        return listOf(
            buildSheet("支出", ExportColumns.speeding(config, context.embedImage), speeding, context),
            buildSheet("收入", ExportColumns.income(config, context.embedImage), income, context),
            buildSheet("转账", ExportColumns.transfer(config, context.embedImage), transfer, context),
            buildSheet("借贷", ExportColumns.borrow(config, context.embedImage), borrow, context),
            buildSheet("应付款", ExportColumns.speeding(config, context.embedImage), preSpeeding, context),
            buildSheet("应收款", ExportColumns.income(config, context.embedImage), preIncome, context)
        )
    }

    private fun buildSheet(
        name: String,
        columns: List<Pair<String, String>>,
        details: List<DetailEntity>,
        context: RowContext
    ): ExportSheet {
        val rows = ArrayList<List<ExportCell>>(details.size)
        details.forEach { detail ->
            val cells = ArrayList<ExportCell>(columns.size)
            columns.forEach { (key, _) -> cells.add(cellOf(key, detail, context)) }
            rows.add(cells)
        }
        return ExportSheet(
            name = name,
            titles = columns.map { it.second },
            rows = rows,
            details = details
        )
    }

    private fun cellOf(key: String, detail: DetailEntity, context: RowContext): ExportCell {
        return when (key) {
            ExportColumns.BOOK -> ExportCell.of(context.bookMap[detail.bookId]?.name ?: "")
            ExportColumns.DATE -> ExportCell.of(context.dateFormat.format(Date(detail.time)))
            ExportColumns.TYPE -> ExportCell.of(detail.typeName ?: "")
            ExportColumns.ITEM_TYPE -> ExportCell.of(detail.itemTypeName ?: "")
            // 原版 DetailEntity.h()（`entity/DetailEntity.java:445-447`）：明细币种 == 账本币种时
            // 用 amount，否则用 currencyAmount。
            ExportColumns.AMOUNT -> ExportCell.ofNumber(bookAmount(detail, context))
            ExportColumns.ACCOUNT -> ExportCell.of(context.accounts[detail.accountId] ?: "")
            "account2" -> ExportCell.of(context.accounts[detail.account2Id] ?: "")
            "debtTarget" -> ExportCell.of(context.accounts[borrowFirstId(detail)] ?: "")
            ExportColumns.DEBT_ACCOUNT -> ExportCell.of(context.accounts[borrowSecondId(detail)] ?: "")
            // 原版 ExportViewModel.java:950-952：优惠写文本两位小数（utils.b.a），不是数字单元格。
            ExportColumns.PREFERENTIAL ->
                if (detail.preferentialAmount > 0.0) {
                    ExportCell.of(money2(detail.preferentialAmount))
                } else {
                    ExportCell("")
                }
            // 原版 DetailEntity.m()（`entity/DetailEntity.java:470-472`）与 h() 同一口径。
            ExportColumns.REFUND ->
                if (detail.refundAmount > 0.0) ExportCell.ofNumber(bookRefundAmount(detail, context)) else ExportCell("")
            ExportColumns.REFUND_ACCOUNT -> ExportCell.of(refundAccountText(detail, context))
            ExportColumns.CURRENCY -> ExportCell.of(context.currencyName(detail.currency))
            ExportColumns.SHOP -> ExportCell.of(detail.shopName ?: "")
            ExportColumns.MEMBER -> ExportCell.of(memberText(detail, context))
            ExportColumns.BX -> ExportCell.of(bxText(detail, context))
            ExportColumns.INCLUDE -> ExportCell.of(if (detail.isNotInclude) "不计入收支" else "")
            ExportColumns.BUDGET -> ExportCell.of(if (detail.isReimbursement) "不计入预算" else "")
            ExportColumns.TAG -> ExportCell.of(tagText(detail, context))
            // 原版 o1.a.u()（`o1/a.java:387-392`）：只截断到 1000 字，保留换行。
            ExportColumns.REMARK -> ExportCell.of(detail.remark?.take(1000) ?: "")
            ExportColumns.PICTURE -> ExportCell.of(pictureText(detail))
            ExportColumns.LINK -> ExportCell.of(context.linkText(detail))
            ExportColumns.IMAGE -> ExportCell.of("")
            else -> ExportCell("")
        }
    }

    /**
     * 原版 `ExportViewModel.java:606-617`：借贷表第一列恒为「借贷对象」、第二列为「账户」，
     * 但两者在实体里的列位随方向翻转（借入/收款 account→account2，其余 account2→account）。
     */
    private fun borrowFirstId(detail: DetailEntity): Long {
        val itemName = detail.itemTypeName ?: ""
        return if (itemName == "借入" || itemName == "收款") detail.accountId else detail.account2Id
    }

    private fun borrowSecondId(detail: DetailEntity): Long {
        val itemName = detail.itemTypeName ?: ""
        return if (itemName == "借入" || itemName == "收款") detail.account2Id else detail.accountId
    }

    /**
     * 原版 MemberEntity.h()（`entity/MemberEntity.java:34-46`）：
     * `名：金额`，多个用「，」连接；金额由 f1.b.t(detail,false) 分摊（无自定义时按 h()-m() 均分）。
     */
    private fun memberText(detail: DetailEntity, context: RowContext): String {
        val ids = detail.memberIds.distinct()
        if (ids.isEmpty()) return ""
        val custom = BudgetCalc.memberAmountsOf(detail.memberAmount)
        val shares: Map<Long, Double> = if (custom.isNotEmpty()) {
            ids.associateWith { id -> custom[id] ?: 0.0 }
        } else {
            val base: Double = bookAmount(detail, context) - bookRefundAmount(detail, context)
            val average: Double = money2(base / ids.size).toDouble()
            val allocated = LinkedHashMap<Long, Double>()
            for ((index, id) in ids.withIndex()) {
                val share: Double =
                    if (index == 0) {
                        money2(base - average * (ids.size - 1).toDouble()).toDouble()
                    } else {
                        average
                    }
                allocated[id] = share
            }
            allocated
        }
        return ids.mapNotNull { id ->
            val name = context.members[id]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            name + "：" + money2(shares[id] ?: 0.0)
        }.joinToString("，")
    }

    private fun tagText(detail: DetailEntity, context: RowContext): String {
        detail.tagName?.takeIf { it.isNotEmpty() }?.let { return it }
        // 原版 TagEntity.i()（`entity/TagEntity.java:72-82`）用全角逗号连接。
        return detail.tagIds.mapNotNull { context.tags[it] }.joinToString("，")
    }

    /** 原版 DetailPhotoModel.a()（`detail/vm/DetailPhotoModel.java:19-31`）：完整路径、全角逗号连接。 */
    private fun pictureText(detail: DetailEntity): String =
        ExportColumns.imagePaths(detail).joinToString("，")

    /** 原版 h()：明细币种 == 账本币种时取 amount（本位币），否则取 currencyAmount（原币）。 */
    private fun bookAmount(detail: DetailEntity, context: RowContext): Double =
        if ((context.bookMap[detail.bookId]?.currency ?: 0) == detail.currency) {
            detail.amount
        } else {
            detail.currencyAmount
        }

    /** 原版 m()：退款金额与 h() 同一口径。 */
    private fun bookRefundAmount(detail: DetailEntity, context: RowContext): Double =
        if ((context.bookMap[detail.bookId]?.currency ?: 0) == detail.currency) {
            detail.refundAmount
        } else {
            detail.refundCurrencyAmount
        }

    /** 原版 utils.b.a()（`utils/b.java:34-36`）：BigDecimal 两位小数、HALF_UP。 */
    private fun money2(value: Double): String =
        BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP).toPlainString()

    /**
     * 原版退款账户列（ExportViewModel.java:835-849、`:974-988`）：
     * 退款金额 > 0 时由退款子明细拼 `账户名:金额(时间);`（金额两位小数、时间按 getTime 格式）。
     */
    private fun refundAccountText(detail: DetailEntity, context: RowContext): String {
        if (detail.refundAmount <= 0.0) return ""
        val sb = StringBuilder()
        context.refundChildren[detail.id].orEmpty().forEach { child ->
            sb.append(context.accounts[child.accountId] ?: "")
                .append(":")
                .append(money2(child.amount))
                .append("(")
                .append(context.dateFormat.format(Date(child.time)))
                .append(");")
        }
        return sb.toString()
    }

    /** 原版 utils.b.c(int, String)：非本位币时追加 ` <code>`。 */
    private fun withCurrencyCode(currencyId: Int, text: String, context: RowContext): String {
        if (currencyId < 0) return text
        val resolvedId = if (currencyId == 0 || !context.currencyCodes.containsKey(currencyId)) 0 else currencyId
        val code = if (resolvedId == 0) "CNY" else context.currencyCodes[resolvedId] ?: "CNY"
        return if (context.baseCurrencyId == resolvedId) text else text + " " + code
    }

    /**
     * 原版报销列（ExportViewModel.java:858-864 收入、`:1017-1042` 支出）：
     * 收入 bx=2 → 「报销款」；支出 bx=1 且已报销金额>0 → 「待报<币种金额>」（剩余可报金额，
     * 下限 0，两位小数 + 非本位币 code），bx=1 否则「待报销」，bx=2「已报销」，其余「非报销」。
     */
    private fun bxText(detail: DetailEntity, context: RowContext): String {
        if (detail.detailType == DetailEntity.TYPE_INCOME) {
            return if (detail.bx == DetailEntity.BX_FINISH) "报销款" else ""
        }
        return when (detail.bx) {
            DetailEntity.BX_WAIT -> {
                if (detail.bxCurrencyAmount > 0.0) {
                    val rest = (detail.currencyAmount - detail.bxCurrencyAmount) -
                        detail.refundCurrencyAmount
                    val amount = money2(maxOf(0.0, rest))
                    "待报" + withCurrencyCode(detail.currency, amount, context)
                } else {
                    "待报销"
                }
            }
            DetailEntity.BX_FINISH -> "已报销"
            else -> "非报销"
        }
    }

    private class RowContext(
        val config: ExportConfig,
        val bookMap: Map<Long, AccountBookEntity>,
        val accounts: Map<Long, String>,
        val currencies: Map<Int, String>,
        val members: Map<Long, String>,
        val tags: Map<Long, String>,
        val links: Map<Long, DetailLinkEntity>,
        val linkCounts: Map<Long, Long>,
        val refundChildren: Map<Long, List<DetailEntity>>,
        val currencyCodes: Map<Int, String>,
        val baseCurrencyId: Int,
        val embedImage: Boolean,
        val hideTime: Boolean
    ) {
        // 原版 ExportViewModel.getTime（`:438-440`）：hide_time 关闭时用 yyyy-MM-dd HH:mm:ss
        // （o1.h.y），开启时只导出日期 yyyy-MM-dd（o1.h.v）。
        val dateFormat: SimpleDateFormat =
            SimpleDateFormat(if (hideTime) DATE_PATTERN_NO_TIME else DATE_PATTERN, Locale.getDefault())

        fun currencyName(id: Int): String =
            currencies[id] ?: CURRENCY_FALLBACK

        /** 原版 DetailEntity.k()（`entity/DetailEntity.java:449-455`）：`关联id_名称`。 */
        fun linkText(detail: DetailEntity): String {
            if (detail.linkId <= 0L) return ""
            val link = links[detail.linkId] ?: return ""
            if ((linkCounts[detail.linkId] ?: 0L) < 2L) return ""
            return link.id.toString() + "_" + (link.name ?: "")
        }
    }

    companion object {
        /** 账单图片：0=不导出 1=嵌入Excel 2=导出至Zip（与 arrays.xml 的 export_image 对齐）。 */
        const val IMAGE_NONE = 0
        const val IMAGE_EMBED = 1
        const val IMAGE_ZIP = 2

        private const val CURRENCY_FALLBACK = "人民币"

        /** 导出时间格式（原版 `o1.h.y`：yyyy-MM-dd HH:mm:ss）。 */
        const val DATE_PATTERN = "yyyy-MM-dd HH:mm:ss"

        /** 隐藏时间时只导出日期（原版 `o1.h.v`：yyyy-MM-dd）。 */
        const val DATE_PATTERN_NO_TIME = "yyyy-MM-dd"
    }
}
