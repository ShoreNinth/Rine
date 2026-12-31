package dev.shoreninth.rine.transfer.import

import dev.shoreninth.rine.data.entity.DetailEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 账单解析：把 [RawTable] 转成 [ParsedRow]。
 *
 * 支持四种（对应原版导入页的选项）：
 * 1. 小星记账导出的 xls（6 张表）/ 本工程导出的 csv（`# 表名` 分段）
 * 2. 微信支付账单 csv
 * 3. 支付宝账单 csv
 * 4. 通用模板 csv / 其他记账产品 csv（按表头关键字自动映射）
 */
object BillParser {

    private val TIME_PATTERNS = listOf(
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy/MM/dd HH:mm:ss",
        "yyyy/MM/dd HH:mm",
        "yyyy-MM-dd",
        "yyyy/MM/dd",
        "yyyy年MM月dd日 HH:mm:ss",
        "yyyy年MM月dd日 HH:mm",
        "yyyy年MM月dd日",
        "yyyyMMddHHmmss",
        "yyyyMMdd"
    )

    private val SKIP_WORDS = listOf("合计", "总计", "小计", "汇总", "总支出", "总收入")

    /** 可手动调整的字段（显示名 -> [FieldMap] 字段 key），用于「字段映射」弹窗。 */
    val MAPPABLE_FIELDS: List<Pair<String, String>> = listOf(
        "时间" to "time",
        "收支类型" to "type",
        "金额" to "amount",
        "一级分类" to "category",
        "二级分类" to "item",
        "账户" to "account",
        "转入账户" to "account2",
        "备注 / 商品" to "remark",
        "商家 / 交易对方" to "shop",
        "标签" to "tag",
        "角色 / 成员" to "member",
        "优惠" to "preferential",
        "币种" to "currency"
    )

    /**
     * @param mapping 用户手动指定的字段映射（为空时按表头关键字自动识别）
     */
    fun parse(
        source: ImportSource,
        fileName: String,
        tables: List<RawTable>,
        mapping: FieldMap? = null
    ): ParseResult {
        val sections = ArrayList<RawTable>()
        tables.forEach { table -> sections.addAll(splitSections(table)) }
        val rows = ArrayList<ParsedRow>()
        var skipped = 0
        val warning = StringBuilder()
        sections.forEach { section ->
            val parsed = when (source) {
                ImportSource.WECHAT -> parseWechat(section, rows.size, mapping)
                ImportSource.ALIPAY -> parseAlipay(section, rows.size, mapping)
                ImportSource.XXJZ -> parseXxjz(section, rows.size, mapping)
                else -> parseGeneric(section, rows.size, mapping, source)
            }
            rows.addAll(parsed.first)
            skipped += parsed.second
        }
        if (rows.isEmpty() && warning.isEmpty()) {
            warning.append("未识别到账单明细，请确认账单来源与所选类型一致")
        }
        val sorted = rows.sortedWith(compareBy({ it.time }, { it.lineNo }))
        return ParseResult(
            source = source,
            fileName = fileName,
            rows = sorted,
            categoryNames = sorted.map { if (it.itemName.isNotEmpty()) it.itemName else it.categoryName }
                .filter { it.isNotEmpty() }.distinct(),
            skipped = skipped,
            warning = warning.toString().ifEmpty { null }
        )
    }

    /** 取文件里第一张能识别到表头的表，返回表头列名（字段映射弹窗用）。 */
    fun findHeader(tables: List<RawTable>): List<String>? {
        tables.forEach { table ->
            val index = table.headerRowIndex(
                listOf("日期", "时间", "金额", "类型", "收/支", "分类", "类别", "账户", "备注", "商家")
            )
            if (index >= 0) return table.rows[index]
        }
        return null
    }

    /** 按表头自动识别字段映射（供字段映射弹窗展示当前状态）。 */
    fun detectFieldMap(header: List<String>): FieldMap = FieldMap.detect(header)

    /** 本工程 CSV 用 `# 支出` 分段；其它文件整张表一段。 */
    private fun splitSections(table: RawTable): List<RawTable> {
        val hasSection = table.rows.any { it.size == 1 && it[0].startsWith("#") }
        if (!hasSection) return listOf(table)
        val result = ArrayList<RawTable>()
        var currentName = table.name
        var buffer = ArrayList<List<String>>()
        fun flush() {
            if (buffer.isNotEmpty()) {
                result.add(RawTable(currentName, ArrayList(buffer)))
                buffer = ArrayList()
            }
        }
        table.rows.forEach { row ->
            if (row.size == 1 && row[0].startsWith("#")) {
                flush()
                currentName = row[0].removePrefix("#").trim()
            } else {
                buffer.add(row)
            }
        }
        flush()
        return result
    }

    // ---------------- 小星记账 ----------------

    private fun parseXxjz(table: RawTable, offset: Int, mapping: FieldMap?): Pair<List<ParsedRow>, Int> {
        val typeBySheet = typeOfSheet(table.name)
        val headerIndex = table.headerRowIndex(
            listOf("日期", "金额", "分类", "类别", "账户", "备注")
        )
        if (headerIndex < 0) return emptyList<ParsedRow>() to table.rows.size
        val header = table.rows[headerIndex]
        val map = mapping ?: FieldMap.detect(header)
        val rows = ArrayList<ParsedRow>()
        var skipped = headerIndex + 1
        val now = System.currentTimeMillis()
        table.rows.drop(headerIndex + 1).forEachIndexed { index, cells ->
            if (isSkipRow(cells)) {
                skipped++
                return@forEachIndexed
            }
            // 原版 s4.a.o()：日期解析失败时回落当前时间，不丢行
            val time = parseTime(map.value(cells, map.time)) ?: now
            val amountRaw = parseAmount(map.value(cells, map.amount))
            // 原版 s4.a.l()：金额为负时取绝对值，0 视为无效
            if (amountRaw == null || amountRaw == 0.0) {
                skipped++
                return@forEachIndexed
            }
            val amount = kotlin.math.abs(amountRaw)
            val type = typeBySheet ?: parseType(map.value(cells, map.type)) ?: DetailEntity.TYPE_SPEEDING
            val rawItem = map.value(cells, map.item)
            var itemName = rawItem
            var categoryName = map.value(cells, map.category)
            var accountName = map.value(cells, map.account)
            var account2Name = map.value(cells, map.account2)
            if (type == DetailEntity.TYPE_BORROW) {
                // 原版 r4/a.java:316-338：借贷表按「借贷对象 / 账户」两列取账户，且随方向交换
                // （借入/收款 第一列是借贷对象，借出/还款 第二列是借贷对象），与实体的 account/account2 语义一致。
                val targetIndex = header.indexOfFirst { it == "借贷对象" }
                val fundsIndex = header.indexOfFirst { it == "账户" || it == "资金账户" }
                val target = if (targetIndex in cells.indices) cells[targetIndex].trim() else ""
                val funds = if (fundsIndex in cells.indices) cells[fundsIndex].trim() else ""
                if (target.isNotEmpty() && funds.isNotEmpty()) {
                    if (itemName == "借入" || itemName == "收款") {
                        accountName = target
                        account2Name = funds
                    } else {
                        accountName = funds
                        account2Name = target
                    }
                }
            }
            // 原版 s4.a.l()：账户为空跳过；转账/借贷账户2为空也跳过（不建默认账户）
            if (accountName.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            if ((type == DetailEntity.TYPE_TRANSFER || type == DetailEntity.TYPE_BORROW) && account2Name.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            // 原版 r4.a.java n()/e()：支出、收入必须有分类与小类；转账/借贷统一挂「转账」「借贷」根
            when (type) {
                DetailEntity.TYPE_TRANSFER -> {
                    if (itemName == "信用卡还款") itemName = "信用还款"
                    if (itemName !in listOf("账户互转", "信用还款", "理财买入", "理财赎回")) {
                        itemName = "账户互转"
                    }
                    categoryName = "转账"
                }
                DetailEntity.TYPE_BORROW -> {
                    categoryName = "借贷"
                    if (itemName.isBlank()) {
                        skipped++
                        return@forEachIndexed
                    }
                }
                else -> {
                    if (categoryName.isBlank() || itemName.isBlank()) {
                        skipped++
                        return@forEachIndexed
                    }
                }
            }
            val memberSplits = parseMemberSplits(map.value(cells, map.member), allowSpace = true)
            rows.add(
                ParsedRow(
                    time = time,
                    detailType = type,
                    amount = amount,
                    categoryName = categoryName,
                    itemName = itemName,
                    sourceText = rawItem,
                    accountName = accountName,
                    account2Name = account2Name,
                    remark = map.value(cells, map.remark),
                    tagNames = splitNames(map.value(cells, map.tag)),
                    memberNames = memberSplits.map { it.name },
                    memberSplits = memberSplits,
                    shopName = map.value(cells, map.shop),
                    preferential = parseAmount(map.value(cells, map.preferential)) ?: 0.0,
                    fee = parseAmount(map.value(cells, map.fee)) ?: 0.0,
                    refund = parseAmount(map.value(cells, map.refund)) ?: 0.0,
                    currencyName = map.value(cells, map.currency),
                    lineNo = offset + headerIndex + index + 2
                )
            )
        }
        return rows to skipped
    }

    /** 小星记账导出的 Sheet 名 -> 明细类型。 */
    private fun typeOfSheet(name: String): Int? = when {
        name.contains("应付款") -> DetailEntity.TYPE_SPEEDING
        name.contains("应收款") -> DetailEntity.TYPE_INCOME
        name.contains("支出") -> DetailEntity.TYPE_SPEEDING
        name.contains("收入") -> DetailEntity.TYPE_INCOME
        name.contains("转账") -> DetailEntity.TYPE_TRANSFER
        name.contains("借贷") || name.contains("债务") -> DetailEntity.TYPE_BORROW
        else -> null
    }

    // ---------------- 微信支付账单 ----------------

    private fun parseWechat(table: RawTable, offset: Int, mapping: FieldMap?): Pair<List<ParsedRow>, Int> {
        val headerIndex = table.headerRowIndex(listOf("交易时间", "金额", "收/支"))
        if (headerIndex < 0) return emptyList<ParsedRow>() to table.rows.size
        val header = table.rows[headerIndex]
        val map = mapping ?: FieldMap.detect(header)
        val rows = ArrayList<ParsedRow>()
        var skipped = headerIndex + 1
        val now = System.currentTimeMillis()
        table.rows.drop(headerIndex + 1).forEachIndexed { index, cells ->
            if (isSkipRow(cells)) {
                skipped++
                return@forEachIndexed
            }
            val time = parseTime(map.value(cells, map.time)) ?: now
            val amountRaw = parseAmount(map.value(cells, map.amount))
            if (amountRaw == null || amountRaw == 0.0) {
                skipped++
                return@forEachIndexed
            }
            val amount = kotlin.math.abs(amountRaw)
            // 原版 s4/a.java:222-279 + r4/c.java:163-206：「不计收支」行按交易描述归类，判定不出才跳过
            val rowType = resolveType(cells, map)
            if (rowType == null) {
                skipped++
                return@forEachIndexed
            }
            val type = rowType.type
            // 原版 r4/b.java:128-131：i10==0/1 时父类取「父类」列（没有则用「分类」列），
            // 小类取「分类」列；微信导出里对应「交易类型」与「商品」两列。
            // 不能一律写成「支出/收入」，否则几百笔全部落进「导入支出」根分类（transfer.md #3）。
            val channelCategory = map.value(cells, map.category)
            val channelItem = map.value(cells, map.item)
            // 渠道分类列 -> 内置分类关键词匹配（原版 s4/a.java 的 e() 文本匹配语义）；
            // 匹配不到才回落到渠道原值/「支出」这类占位，由引擎建「导入X」根分类。
            val guess = if (rowType.neutral) {
                null
            } else {
                ChannelClassifier.classify(
                    type,
                    channelCategory,
                    channelItem,
                    map.value(cells, map.shop),
                    map.value(cells, map.remark)
                )
            }
            val categoryName = when {
                rowType.neutral && rowType.itemName.isNotEmpty() -> groupOfType(type)
                guess != null -> guess.categoryName
                channelCategory.isNotEmpty() -> channelCategory
                else -> "微信"
            }
            // 微信「优惠」列与「成员金额」列（transfer.md #19）
            val preferential = parseAmount(map.value(cells, map.preferential)) ?: 0.0
            val memberSplits = parseMemberSplits(map.value(cells, map.member), allowSpace = false)
            val memberNames = memberSplits.map { it.name }
            var itemName = rowType.itemName.ifEmpty { guess?.itemName ?: channelItem }
            // 原版 r4/b.java:133-141：转账行按「信用还款/账户互转」归类，借贷行按
            // 借入/借出/收款/还款 归类；渠道「商品」列里那些业务词不是分类名。
            if (type == DetailEntity.TYPE_TRANSFER) {
                itemName = if (channelItem.contains("还款") || channelItem.contains("信用")) "信用还款" else "账户互转"
            } else if (type == DetailEntity.TYPE_BORROW) {
                itemName = when {
                    channelItem.contains("借入") || channelItem.contains("收款") -> "借入"
                    channelItem.contains("借出") -> "借出"
                    channelItem.contains("还款") -> "还款"
                    else -> itemName
                }
            }
            // 原版 r4/b.java:55-83：转账/借贷行要各自推导转出与转入账户（「零钱」「零钱-转出」
            // 「余额宝-转账收款」「招商银行信用卡还款」等），不能只认「转入账户」列（transfer.md #13）
            val accountCell = map.value(cells, map.account)
            val blob = cells.joinToString(" ")
            val isTransferRow = type == DetailEntity.TYPE_TRANSFER || type == DetailEntity.TYPE_BORROW
            // 转入方也可能写在「商品/交易对方」里（如「余额宝-转账收款」），账户列为空时补一次
            var derived = AccountNameResolver.derive(
                accountCell,
                blob,
                isTransferRow,
                map.value(cells, map.shop)
            )
            if (isTransferRow && derived.account2Name.isEmpty()) {
                val fromItem = AccountNameResolver.derive(channelItem, channelItem, true)
                val name = fromItem.account2Name.ifEmpty {
                    if (channelItem.isNotEmpty() && channelItem != "账户互转" && channelItem != "信用还款") {
                        AccountNameResolver.stripTail(channelItem.substringBefore('-'))
                    } else ""
                }
                if (name.isNotEmpty()) derived = derived.copy(account2Name = name)
            }
            val finalAccount = derived.accountName.ifEmpty { accountCell }
            // 原版 s4.a.l()：账户为空跳过；转账/借贷账户2为空跳过
            if (finalAccount.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            if (isTransferRow && derived.account2Name.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            rows.add(
                ParsedRow(
                    time = time,
                    detailType = type,
                    amount = amount,
                    categoryName = categoryName,
                    itemName = itemName,
                    sourceText = channelItem.ifEmpty { map.value(cells, map.shop) },
                    neutral = rowType.neutral,
                    accountName = finalAccount,
                    account2Name = derived.account2Name,
                    remark = map.value(cells, map.remark),
                    shopName = map.value(cells, map.shop),
                    memberNames = memberNames,
                    memberSplits = memberSplits,
                    preferential = preferential,
                    lineNo = offset + headerIndex + index + 2
                )
            )
        }
        return rows to skipped
    }

    // ---------------- 支付宝账单 ----------------

    private fun parseAlipay(table: RawTable, offset: Int, mapping: FieldMap?): Pair<List<ParsedRow>, Int> {
        val headerIndex = table.headerRowIndex(listOf("交易", "金额", "收/支"))
        if (headerIndex < 0) return emptyList<ParsedRow>() to table.rows.size
        val header = table.rows[headerIndex]
        val map = mapping ?: FieldMap.detect(header)
        val rows = ArrayList<ParsedRow>()
        var skipped = headerIndex + 1
        val now = System.currentTimeMillis()
        table.rows.drop(headerIndex + 1).forEachIndexed { index, cells ->
            if (isSkipRow(cells)) {
                skipped++
                return@forEachIndexed
            }
            val time = parseTime(map.value(cells, map.time)) ?: now
            val amountRaw = parseAmount(map.value(cells, map.amount))
            if (amountRaw == null || amountRaw == 0.0) {
                skipped++
                return@forEachIndexed
            }
            val amount = kotlin.math.abs(amountRaw)
            val rowType = resolveType(cells, map)
            if (rowType == null) {
                skipped++
                return@forEachIndexed
            }
            val type = rowType.type
            val fee = parseAmount(map.value(cells, map.fee)) ?: 0.0
            val refund = parseAmount(map.value(cells, map.refund)) ?: 0.0
            // 支付宝有「优惠券」列（transfer.md #19）：直接记为明细的优惠金额，
            // 否则用券后的实付与账单总额对不上。
            val preferential = parseAmount(map.value(cells, map.preferential)) ?: 0.0
            // 微信「成员金额」/支付宝「角色」列：有值就当作成员名（多个用逗号/顿号分隔；保留「：金额」）
            val memberSplits = parseMemberSplits(map.value(cells, map.member), allowSpace = false)
            // 原版 r4/c.java:210-233：支出/收入行用「交易分类」当一级、「商品说明」当二级；
            // 转账/借贷按「信用还款/账户互转」等业务词归类。
            val channelCategory = map.value(cells, map.category)
            val channelItem = map.value(cells, map.item)
            val guess = if (rowType.neutral) {
                null
            } else {
                ChannelClassifier.classify(
                    type,
                    channelCategory,
                    channelItem,
                    map.value(cells, map.shop),
                    map.value(cells, map.remark)
                )
            }
            val categoryName = when {
                guess != null -> guess.categoryName
                channelCategory.isNotEmpty() -> channelCategory
                else -> if (rowType.neutral) groupOfType(type) else "支付宝"
            }
            val itemName = rowType.itemName.ifEmpty { guess?.itemName ?: channelItem }
            // 与微信同口径：支付宝的「余额宝-转账收款」「花呗还款」也要推导转入账户（transfer.md #13）
            val accountCellRaw = map.value(cells, map.account)
            val isTransferRow2 = type == DetailEntity.TYPE_TRANSFER || type == DetailEntity.TYPE_BORROW
            val derived2 = AccountNameResolver.derive(
                accountCellRaw,
                cells.joinToString(" "),
                isTransferRow2,
                map.value(cells, map.shop)
            )
            val accountCell = derived2.accountName.ifEmpty { accountCellRaw }
            // 原版 s4.a.l()：账户为空跳过；转账/借贷账户2为空跳过
            if (accountCell.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            if (isTransferRow2 && derived2.account2Name.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            rows.add(
                ParsedRow(
                    time = time,
                    detailType = type,
                    amount = amount,
                    categoryName = categoryName,
                    itemName = itemName,
                    sourceText = channelItem.ifEmpty { map.value(cells, map.shop) },
                    neutral = rowType.neutral,
                    accountName = accountCell,
                    account2Name = derived2.account2Name,
                    remark = map.value(cells, map.remark),
                    shopName = map.value(cells, map.shop),
                    memberNames = memberSplits.map { it.name },
                    memberSplits = memberSplits,
                    preferential = preferential,
                    fee = fee,
                    refund = refund,
                    lineNo = offset + headerIndex + index + 2
                )
            )
        }
        return rows to skipped
    }

    // ---------------- 通用 / 模板 ----------------

    private fun parseGeneric(
        table: RawTable,
        offset: Int,
        mapping: FieldMap?,
        source: ImportSource
    ): Pair<List<ParsedRow>, Int> {
        val headerIndex = table.headerRowIndex(
            listOf("日期", "时间", "金额", "类型", "收/支", "分类", "类别", "账户", "备注")
        )
        if (headerIndex < 0) return emptyList<ParsedRow>() to table.rows.size
        val header = table.rows[headerIndex]
        val map = mapping ?: FieldMap.detect(header)
        val rows = ArrayList<ParsedRow>()
        var skipped = headerIndex + 1
        val now = System.currentTimeMillis()
        val custom = source == ImportSource.CUSTOM
        table.rows.drop(headerIndex + 1).forEachIndexed { index, cells ->
            if (isSkipRow(cells)) {
                skipped++
                return@forEachIndexed
            }
            // 原版 r4.a.java / r4.c.java / r4.d.java：类型无法识别（非支出/收入/转账/借贷等）的行跳过
            val typeInfo = parseGenericType(map.value(cells, map.type))
            if (typeInfo == null) {
                skipped++
                return@forEachIndexed
            }
            val type = typeInfo.first
            val isPre = typeInfo.second
            val time = parseTime(map.value(cells, map.time)) ?: now
            val amountRaw = parseAmount(map.value(cells, map.amount))
            if (amountRaw == null || amountRaw == 0.0) {
                skipped++
                return@forEachIndexed
            }
            val amount = kotlin.math.abs(amountRaw)
            val rawItem = map.value(cells, map.item)
            var itemName = rawItem
            var categoryName = map.value(cells, map.category)
            val accountName = map.value(cells, map.account)
            val account2Name = map.value(cells, map.account2)
            // 原版 s4.a.l()：账户为空跳过；转账/借贷账户2为空跳过
            if (accountName.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            if ((type == DetailEntity.TYPE_TRANSFER || type == DetailEntity.TYPE_BORROW) && account2Name.isBlank()) {
                skipped++
                return@forEachIndexed
            }
            if (custom) {
                // 原版 r4.a.java case 1（通用模板）n()：
                // 小类必填；支出/应付款大类必填；收入大类空则挂「收入」；转账/借贷根为「转账」「借贷」。
                if (itemName.isBlank()) {
                    skipped++
                    return@forEachIndexed
                }
                if (type == DetailEntity.TYPE_SPEEDING && categoryName.isBlank()) {
                    skipped++
                    return@forEachIndexed
                }
                when (type) {
                    DetailEntity.TYPE_INCOME -> if (categoryName.isBlank()) categoryName = "收入"
                    DetailEntity.TYPE_TRANSFER -> categoryName = "转账"
                    DetailEntity.TYPE_BORROW -> categoryName = "借贷"
                    else -> Unit
                }
                if (itemName == "信用卡还款") itemName = "信用还款"
            } else {
                // 原版其他产品解析器（r4.c/r4.d）的根分类口径：支出「导入」、收入「收入」、转账「转账」、借贷「借贷」
                when (type) {
                    DetailEntity.TYPE_INCOME -> if (categoryName.isBlank()) categoryName = "收入"
                    DetailEntity.TYPE_TRANSFER -> {
                        categoryName = "转账"
                        itemName = if (itemName == "信用卡还款") "信用还款" else itemName.ifBlank { "账户互转" }
                    }
                    DetailEntity.TYPE_BORROW -> {
                        if (categoryName.isBlank()) categoryName = "借贷"
                        if (itemName.isBlank()) {
                            skipped++
                            return@forEachIndexed
                        }
                    }
                    else -> {
                        if (categoryName.isBlank()) categoryName = "导入"
                        if (itemName.isBlank()) itemName = categoryName
                    }
                }
                if (itemName == "信用卡还款") itemName = "信用还款"
            }
            val reimburse = map.value(cells, map.reimburse)
            val bx = when {
                reimburse == "待报销" -> 1
                reimburse == "已报销" -> 2
                else -> 0
            }
            val images = if (map.images >= 0) {
                map.value(cells, map.images).split(Regex("\\s+"))
                    .map { it.trim() }
                    .filter { it.startsWith("http://") || it.startsWith("https://") }
                    .take(4)
            } else {
                emptyList()
            }
            val memberSplits = parseMemberSplits(map.value(cells, map.member), allowSpace = true)
            rows.add(
                ParsedRow(
                    time = time,
                    detailType = type,
                    amount = amount,
                    categoryName = categoryName,
                    itemName = itemName,
                    sourceText = rawItem.ifBlank { itemName.ifBlank { categoryName } },
                    accountName = accountName,
                    account2Name = account2Name,
                    remark = map.value(cells, map.remark),
                    tagNames = splitTagNames(map.value(cells, map.tag), allowSpace = true),
                    memberNames = memberSplits.map { it.name },
                    memberSplits = memberSplits,
                    shopName = map.value(cells, map.shop),
                    preferential = parseAmount(map.value(cells, map.preferential)) ?: 0.0,
                    fee = parseAmount(map.value(cells, map.fee)) ?: 0.0,
                    refund = parseAmount(map.value(cells, map.refund)) ?: 0.0,
                    currencyName = map.value(cells, map.currency),
                    isPre = isPre,
                    bx = bx,
                    images = images,
                    lineNo = offset + headerIndex + index + 2
                )
            )
        }
        return rows to skipped
    }

    // ---------------- 基础解析 ----------------

    private fun groupOfType(type: Int): String = when (type) {
        DetailEntity.TYPE_INCOME -> "收入"
        DetailEntity.TYPE_TRANSFER -> "转账"
        DetailEntity.TYPE_BORROW -> "借贷"
        else -> "支出"
    }

    private fun isSkipRow(cells: List<String>): Boolean {
        if (cells.all { it.isEmpty() }) return true
        val first = cells.firstOrNull { it.isNotEmpty() } ?: return true
        return SKIP_WORDS.any { first.contains(it) }
    }

    fun splitNames(text: String): List<String> =
        text.split("、", ",", "，", ";", "；", "|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /**
     * 角色/成员列（原版 s4.a.a()）：
     * - 单个角色「自己：30.00」只取冒号前名称（不记自定义金额）；
     * - 多个角色「角色A：10.00 角色B：20.00」拆成 [MemberSplit]，带冒号金额的项作为自定义分摊额；
     * 模板/其他产品用空格或中文标点分隔，微信/支付宝用标点分隔。
     */
    fun parseMemberSplits(text: String, allowSpace: Boolean = false): List<MemberSplit> {
        val raw = text.trim()
        if (raw.isEmpty()) return emptyList()
        val parts = if (allowSpace) {
            raw.split(Regex("[\\s、,，;；|]+"))
        } else {
            raw.split(Regex("[、,，;；|]+"))
        }.map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()
        if (parts.size == 1) {
            val name = parts[0].substringBefore('：').substringBefore(':').trim()
            return if (name.isEmpty()) emptyList() else listOf(MemberSplit(name, null))
        }
        return parts.map { part ->
            val idxFull = part.indexOf('：')
            val idxHalf = part.indexOf(':')
            val idx = when {
                idxFull >= 0 && idxHalf >= 0 -> minOf(idxFull, idxHalf)
                idxFull >= 0 -> idxFull
                idxHalf >= 0 -> idxHalf
                else -> -1
            }
            if (idx > 0) {
                val name = part.substring(0, idx).trim()
                val amount = parseAmount(part.substring(idx + 1))?.let { kotlin.math.abs(it) }
                MemberSplit(name, amount)
            } else {
                MemberSplit(part.trim(), null)
            }
        }.filter { it.name.isNotEmpty() }
    }

    /**
     * 角色/成员列：导出格式是「名：金额」（原版 `entity/MemberEntity.java:34-46`），
     * 再导入时只取冒号前的名称，避免把「张三：100.00」整体建成脏成员。
     */
    fun splitMemberNames(text: String): List<String> =
        parseMemberSplits(text, allowSpace = false).map { it.name }

    fun splitTagNames(text: String, allowSpace: Boolean = false): List<String> =
        if (allowSpace) {
            text.split(Regex("[\\s、,，;；|]+")).map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            splitNames(text)
        }

    /** 通用/模板收支类型（原版 m()）：应付款/应收款映射到支出/收入并标记 isPre。 */
    private fun parseGenericType(raw: String): Pair<Int, Boolean>? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        if (value.contains("不计收支") || value == "其他" || value == "中性") return null
        return when {
            value.contains("应付款") -> DetailEntity.TYPE_SPEEDING to true
            value.contains("应收款") -> DetailEntity.TYPE_INCOME to true
            value == "支出" || value == "支" || value.contains("支出") || value.contains("出账") ->
                DetailEntity.TYPE_SPEEDING to false
            value == "收入" || value == "收" || value.contains("收入") || value.contains("入账") ->
                DetailEntity.TYPE_INCOME to false
            value == "转账" || value == "还款" || value.contains("转账") -> DetailEntity.TYPE_TRANSFER to false
            value == "借贷" || value == "债务" || value.contains("借贷") -> DetailEntity.TYPE_BORROW to false
            else -> null
        }
    }

    /** 解析金额：去掉 ¥ / ￥ / 千分位 / 空格，括号表示负数。 */
    fun parseAmount(text: String): Double? {
        if (text.isBlank()) return null
        var value = text.trim()
            .replace("¥", "").replace("￥", "")
            .replace(",", "").replace(" ", "")
            .replace("元", "")
        if (value.isEmpty()) return null
        var negative = false
        if (value.startsWith("(") && value.endsWith(")")) {
            negative = true
            value = value.substring(1, value.length - 1)
        }
        if (value.startsWith("-")) {
            negative = true
            value = value.substring(1)
        }
        val number = value.toDoubleOrNull() ?: return null
        return if (negative) -number else number
    }

    /** 解析时间：支持常见文本格式与 Excel 序列号。 */
    fun parseTime(text: String): Long? {
        if (text.isBlank()) return null
        val value = text.trim()
        if (value.matches(Regex("^\\d{5}(\\.\\d+)?$"))) {
            val serial = value.toDoubleOrNull()
            if (serial != null && serial > 20000 && serial < 60000) {
                return excelSerialToMillis(serial)
            }
        }
        TIME_PATTERNS.forEach { pattern ->
            try {
                val format = SimpleDateFormat(pattern, Locale.getDefault())
                format.isLenient = false
                val date = format.parse(value)
                if (date != null) return date.time
            } catch (ignored: Exception) {
                // 换下一个格式
            }
        }
        return null
    }

    private fun excelSerialToMillis(serial: Double): Long {
        val utc = (serial - 25569.0) * 86400000.0
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        calendar.timeInMillis = utc.toLong()
        val local = Calendar.getInstance()
        local.clear()
        local.set(
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH),
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
            calendar.get(Calendar.SECOND)
        )
        return local.timeInMillis
    }

    /** 一行的收支类型 + 小类名（[neutral] 表示由「不计收支」按描述近似归类而来）。 */
    private class RowType(val type: Int, val itemName: String, val neutral: Boolean)

    /**
     * 解析一行的收支类型（原版 s4/a.java:222-279、r4/c.java:163-206）。
     *
     * 「收/支」列能直接判定时按列走；判不出且是「不计收支 / 其他 / 中性」时，再按整行的交易描述
     * 归类成退款、信用还款、账户互转等，只有确实无从判断的行才返回 null（计入 skipped）。
     */
    private fun resolveType(cells: List<String>, map: FieldMap): RowType? {
        val raw = map.value(cells, map.type)
        parseType(raw)?.let { return RowType(it, "", false) }
        if (!isNeutralType(raw)) return null
        val text = cells.joinToString(" ")
        return when {
            text.contains("退款") || text.contains("返款") || text.contains("退回") ->
                RowType(DetailEntity.TYPE_INCOME, "退款返款", true)
            text.contains("还款") -> RowType(DetailEntity.TYPE_BORROW, "信用还款", true)
            text.contains("转入") || text.contains("充值") || text.contains("收款") ->
                RowType(DetailEntity.TYPE_TRANSFER, "账户互转", true)
            text.contains("转出") || text.contains("提现") || text.contains("转账") ->
                RowType(DetailEntity.TYPE_TRANSFER, "账户互转", true)
            text.contains("借") -> RowType(DetailEntity.TYPE_BORROW, "借入", true)
            else -> null
        }
    }

    /** 「不计收支」这类中性行：原版 parseType 会返回 null 但不应直接丢弃。 */
    private fun isNeutralType(raw: String): Boolean {
        val value = raw.trim()
        return value.contains("不计收支") || value == "其他" || value == "中性"
    }

    /** 解析收支类型：收入/支出/转账/借贷；「不计收支」「其他」返回 null（跳过）。 */
    fun parseType(text: String): Int? {
        val value = text.trim()
        if (value.isEmpty()) return null
        return when {
            value.contains("不计收支") || value == "其他" || value == "中性" -> null
            value.contains("收入") || value == "收" || value.contains("入账") -> DetailEntity.TYPE_INCOME
            value.contains("支出") || value == "支" || value.contains("出账") -> DetailEntity.TYPE_SPEEDING
            value.contains("转账") || value.contains("转出") || value.contains("转入") -> DetailEntity.TYPE_TRANSFER
            value.contains("借") || value.contains("还") -> DetailEntity.TYPE_BORROW
            else -> null
        }
    }

    /**
     * 表头 -> 字段列号（-1 表示没有这一列）。
     * 关键字覆盖：小星记账导出、微信、支付宝、通用模板。
     */
    class FieldMap(
        val time: Int,
        val type: Int,
        val amount: Int,
        val category: Int,
        val item: Int,
        val account: Int,
        val account2: Int,
        val remark: Int,
        val shop: Int,
        val tag: Int,
        val member: Int,
        val preferential: Int,
        val refund: Int,
        val fee: Int,
        val currency: Int,
        /** 模板「报销」列（待报销/已报销 -> bx）。 */
        val reimburse: Int = -1,
        /** 模板「图片」列（最多 4 个 http 地址）。 */
        val images: Int = -1
    ) {
        fun value(cells: List<String>, index: Int): String {
            if (index < 0 || index >= cells.size) return ""
            return cells[index].trim()
        }

        /** 字段 key -> 当前列号（-1 表示未映射）。 */
        fun indexOf(field: String): Int = when (field) {
            "time" -> time
            "type" -> type
            "amount" -> amount
            "category" -> category
            "item" -> item
            "account" -> account
            "account2" -> account2
            "remark" -> remark
            "shop" -> shop
            "tag" -> tag
            "member" -> member
            "preferential" -> preferential
            "currency" -> currency
            "fee" -> fee
            "refund" -> refund
            "reimburse" -> reimburse
            "images" -> images
            else -> -1
        }

        /** 返回「把 [field] 指向 [index] 列」的副本（字段映射弹窗用）。 */
        fun with(field: String, index: Int): FieldMap = FieldMap(
            time = if (field == "time") index else time,
            type = if (field == "type") index else type,
            amount = if (field == "amount") index else amount,
            category = if (field == "category") index else category,
            item = if (field == "item") index else item,
            account = if (field == "account") index else account,
            account2 = if (field == "account2") index else account2,
            remark = if (field == "remark") index else remark,
            shop = if (field == "shop") index else shop,
            tag = if (field == "tag") index else tag,
            member = if (field == "member") index else member,
            preferential = if (field == "preferential") index else preferential,
            refund = if (field == "refund") index else refund,
            fee = if (field == "fee") index else fee,
            currency = if (field == "currency") index else currency,
            reimburse = if (field == "reimburse") index else reimburse,
            images = if (field == "images") index else images
        )

        companion object {
            fun detect(header: List<String>): FieldMap {
                val cells = header.map { it.trim() }
                fun find(vararg keywords: String): Int {
                    keywords.forEach { keyword ->
                        val index = cells.indexOfFirst { it.equals(keyword, true) || it.contains(keyword) }
                        if (index >= 0) return index
                    }
                    return -1
                }
                return FieldMap(
                    time = find("交易时间", "付款时间", "交易创建时间", "时间", "日期"),
                    type = find("收/支", "收支", "交易类型", "类型"),
                    amount = find("金额"),
                    category = find("支出大类", "收入大类", "大类", "一级分类", "分类"),
                    item = find("支出小类", "收入小类", "小类", "二级分类", "类别", "商品"),
                    account = find("支出账户", "收入账户", "转出账户", "收/付款方式", "支付方式", "付款方式", "账户"),
                    account2 = find("转入账户", "收款账户", "收款方", "对方账户", "账户2"),
                    remark = find("备注", "商品说明", "商品名称", "说明"),
                    shop = find("商家", "交易对方", "商户"),
                    tag = find("标签"),
                    // 微信账单的成员分摊金额列叫「成员金额」/「AA收款」，支付宝叫「角色」/「成员」
                    member = find("角色", "成员", "成员金额", "AA收款"),
                    // 支付宝有「优惠券」列，微信有「优惠」/「立减」；统一归到优惠金额（transfer.md #19）
                    preferential = find("优惠金额", "优惠券", "优惠", "立减", "红包抵扣"),
                    refund = find("成功退款", "退款"),
                    fee = find("服务费", "手续费"),
                    currency = find("币种"),
                    reimburse = find("报销"),
                    images = find("图片")
                )
            }
        }
    }
}
