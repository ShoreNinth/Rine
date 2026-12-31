package dev.shoreninth.rine.transfer.import

import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity

/** 导入来源的序号用于保存选择，新来源放在末尾。 */
enum class ImportSource(val titleRes: Int, val buttonRes: Int, val tipRes: Int) {
    WECHAT(R.string.import_wx, R.string.import_button_wx, R.string.import_bill_tip_wx),
    ALIPAY(R.string.import_alipay, R.string.import_button_alipay, R.string.import_bill_tip_alipay),
    XXJZ(R.string.import_xxjz, R.string.import_button_xxjz, R.string.import_bill_tip_xxjz),
    OTHER(R.string.import_other, R.string.import_button_other, R.string.import_bill_tip_other),
    CUSTOM(R.string.import_custom2, R.string.import_button_custom, R.string.import_bill_tip_custom),
    LCH(R.string.import_lch, R.string.import_button_lch, R.string.import_bill_tip_lch);

    companion object {
        fun of(index: Int): ImportSource = entries.getOrElse(index) { WECHAT }
    }
}

/** 一张原始表（CSV 为单表；xls/xlsx 为多 Sheet）。 */
data class RawTable(val name: String, val rows: List<List<String>>) {
    val isEmpty: Boolean get() = rows.isEmpty()

    /** 表头行下标（第一个被识别为表头的行）。 */
    fun headerRowIndex(keywords: List<String>): Int {
        rows.forEachIndexed { index, cells ->
            val hit = cells.count { cell -> keywords.any { cell.contains(it) } }
            if (hit >= 2) return index
        }
        return -1
    }
}

/** 角色分拆项（原版 s4.a.a()：支持「角色A：10.00 角色B：20.00」自定义金额）。 */
data class MemberSplit(
    val name: String,
    /** 冒号后的自定义金额；未写金额时为 null。 */
    val amount: Double? = null
)

/** 解析出来的一条待导入明细。 */
data class ParsedRow(
    /** 记账时间（毫秒）。 */
    val time: Long,
    /** 0=支出 1=收入 2=转账 3=借贷。 */
    val detailType: Int,
    val amount: Double,
    val categoryName: String = "",
    val itemName: String = "",
    /**
     * 渠道账单里的原始分类文本（微信「商品」/支付宝「商品说明」等）。
     *
     * 原版 ImportTypeMapEntity 以「明细的 itemTypeName」作为规则键，而那个值就是这段渠道原文
     * （orig setting/export/widget/ImportTypeDialog.java:48 用 `detailEntity.itemTypeName` 查表）。
     * 这里单独存一份，避免「记住规则」被我们派生出来的通用分类名（如「饮料」）覆盖成过粗的键。
     */
    val sourceText: String = "",
    val accountName: String = "",
    val account2Name: String = "",
    val remark: String = "",
    val tagNames: List<String> = emptyList(),
    val memberNames: List<String> = emptyList(),
    /** 角色分摊明细（角色列带冒号金额时保留自定义金额，见原版 s4.a.a()）。 */
    val memberSplits: List<MemberSplit> = emptyList(),
    val shopName: String = "",
    val preferential: Double = 0.0,
    val fee: Double = 0.0,
    val refund: Double = 0.0,
    val currencyName: String = "",
    /**
     * 预览阶段判定「库内已有同一笔」：原版 a4/s4 的 sameImport 标记。
     *
     * 注意：命中重复**不再丢弃该行**，只在预览里显示「该账单已添加」，导入时照常落库
     * （原版 s4/a.java:339-342 同样只打标记仍 add 进列表）。
     */
    val duplicate: Boolean = false,
    /** 「不计收支」等中性行按交易描述近似归类的标记（原版 r4/c.java:163-206）。 */
    val neutral: Boolean = false,
    /** 应收应付（模板「应付款 / 应收款」行，原版 r4.a.java k case 1 的 isPre）。 */
    val isPre: Boolean = false,
    /** 报销状态：0=非报销 1=待报销 2=已报销（原版模板「报销」列）。 */
    val bx: Int = 0,
    /** 账单图片地址（原版模板「图片」列，最多 4 个 http/https 地址）。 */
    val images: List<String> = emptyList(),
    /** 原文件行号（1 起，便于提示「第 N 行解析失败」）。 */
    val lineNo: Int = 0
) {
    private val borrowIn get() = detailType == DetailEntity.TYPE_BORROW && (itemName == "借入" || itemName == "收款")

    val account get() = BillAccount(accountName.trim(), borrowIn)
    val secondAccount: BillAccount? get() {
        if (detailType != DetailEntity.TYPE_TRANSFER && detailType != DetailEntity.TYPE_BORROW) return null
        if (account2Name.isBlank()) return null
        return BillAccount(account2Name.trim(), detailType == DetailEntity.TYPE_BORROW && !borrowIn)
    }
}

/** 同名的借贷对象与资金账户应分别关联和结算。 */
data class BillAccount(val name: String, val borrowTarget: Boolean) {
    fun accepts(account: AccountEntity, bookId: Long): Boolean {
        if (account.isDelete || (account.type == AccountEntity.TYPE_BORROW) != borrowTarget) return false
        return account.books.isEmpty() || bookId in account.books
    }
}

/**
 * 导入「疑似重复」键：同一天（00:00）+ 金额（2 位）+ 收支类型。
 *
 * 预览页打标记与落库时写 sameImport 共用同一口径（原版 s4/a.java:339-342 的 sameImport）。
 */
internal fun importDupKey(time: Long, amount: Double, detailType: Int): String {
    val day = dev.shoreninth.rine.core.util.DateUtils.dayStart(time)
    val money = (Math.round(amount * 100.0) / 100.0).toString()
    return day.toString() + "|" + money + "|" + detailType
}

/** 一次解析的结果。 */
data class ParseResult(
    val source: ImportSource,
    val fileName: String,
    val rows: List<ParsedRow>,
    /** 识别到的分类名（去重）。 */
    val categoryNames: List<String> = emptyList(),
    /** 跳过的行数（表头、合计、无法识别等）。 */
    val skipped: Int = 0,
    /** 解析警告（非致命）。 */
    val warning: String? = null
) {
    val isEmpty: Boolean get() = rows.isEmpty()
    val autoCreateAccounts: Boolean get() = fileName.endsWith(".xls", ignoreCase = true)
    val accounts: Set<BillAccount> get() = buildSet {
        for (row in rows) {
            if (row.accountName.isNotBlank()) add(row.account)
            row.secondAccount?.let { add(it) }
        }
    }
}

/** 目标账本 / 导入选项（从导入页带到预览页）。 */
data class ImportOptions(
    val bookId: Long,
    val bookName: String,
    val onlySpeedingIncome: Boolean,
    val checkDuplicate: Boolean,
    /** 只包含已关联的账户，XLS 缺少的账户在确认导入后按原名创建。 */
    val accountMap: Map<BillAccount, Long> = emptyMap(),
    val newAccountTypes: Map<BillAccount, Int> = emptyMap()
)

/** 导入结果。 */
data class ImportResult(
    val success: Int,
    val duplicate: Int,
    val failed: Int,
    val batchId: String,
    /** 失败行说明（原版导入完成弹窗里的「查看失败数据」）。 */
    val failedLines: List<String> = emptyList()
)

/** 导入批次（原版 ImportBillEntity；这里存 SharedPreferences JSON）。 */
data class ImportBatch(
    val id: String,
    val title: String,
    val sourceName: String,
    val time: Long,
    val count: Int,
    val bookId: Long,
    val detailIds: List<Long> = emptyList()
)
