package dev.shoreninth.rine.transfer.export

import com.google.gson.Gson
import dev.shoreninth.rine.data.entity.DetailEntity

/** 一个单元格：文本用于 CSV / xls 字符串列；number 非空时 xls 写成数字单元格（金额列）。 */
data class ExportCell(val text: String, val number: Double? = null) {
    companion object {
        fun of(text: String?): ExportCell = ExportCell(text ?: "")
        fun ofNumber(value: Double): ExportCell =
            ExportCell(dev.shoreninth.rine.core.util.AmountUtils.plain(value), value)
    }
}

/** 一张表（原版 6 张 Sheet：支出/收入/转账/借贷/应付款/应收款）。 */
data class ExportSheet(
    /** sheet 名，同时也是 CSV 分段名。 */
    val name: String,
    /** 表头。 */
    val titles: List<String>,
    val rows: List<List<ExportCell>>,
    /** 每行对应明细（导出图片时用；图片列总在最后一列）。 */
    val details: List<DetailEntity> = emptyList()
) {
    val isEmpty: Boolean get() = rows.isEmpty()
}

/** 一个导出产物（主文件或附加 Zip）。*/
data class ExportedFile(
    val name: String,
    /** 成功弹窗展示给用户的保存路径（公共 Documents 或降级目录）。 */
    val displayPath: String,
    /** MediaStore 或 FileProvider 的 Content Uri；为空时分享阶段按 [file] 兜底解析。 */
    val uri: android.net.Uri? = null,
    val file: java.io.File? = null,
    val mimeType: String = "application/octet-stream"
)

/** 导出结果。 */
data class ExportResult(
    val file: ExportedFile,
    /** 附加产物（图片 Zip，原版「导出至Zip文件」）。 */
    val extraFiles: List<ExportedFile> = emptyList(),
    val detailCount: Int = 0
)

/**
 * 原版导出列固定顺序（`ExportViewModel.get*Title()`）。
 * 这里把「列 key -> 表头文字」拆出来，方便 `ExportDataBuilder` 按同一份定义拼行。
 */
object ExportColumns {
    const val BOOK = "book"
    const val DATE = "date"
    const val TYPE = "type"
    const val ITEM_TYPE = "itemType"
    const val AMOUNT = "amount"
    const val ACCOUNT = "account"
    /** 借贷表的资金账户列（原版 `ExportViewModel.java:607-617` 的第二列）。 */
    const val DEBT_ACCOUNT = "debtAccount"
    const val PREFERENTIAL = "preferential"
    const val REFUND = "refund"
    const val REFUND_ACCOUNT = "refundAccount"
    const val CURRENCY = "currency"
    const val SHOP = "shop"
    const val MEMBER = "member"
    const val BX = "bx"
    const val INCLUDE = "include"
    const val BUDGET = "budget"
    const val TAG = "tag"
    const val REMARK = "remark"
    const val PICTURE = "picture"
    const val LINK = "link"
    /** 图片（仅当「图片」模式为嵌入 Excel 时追加一列）。 */
    const val IMAGE = "image"

    /** 支出 / 应付款。 */
    fun speeding(config: ExportConfig, embedImage: Boolean): List<Pair<String, String>> {
        val list = ArrayList<Pair<String, String>>()
        if (config.book) list.add(BOOK to "账本")
        if (config.date) list.add(DATE to "支出日期")
        if (config.type) list.add(TYPE to "支出大类")
        if (config.itemType) list.add(ITEM_TYPE to "支出小类")
        if (config.amount) list.add(AMOUNT to "支出金额")
        if (config.account) list.add(ACCOUNT to "支出账户")
        if (config.preferential) list.add(PREFERENTIAL to "优惠")
        if (config.refund) {
            list.add(REFUND to "退款")
            list.add(REFUND_ACCOUNT to "退款账户")
        }
        if (config.currency) list.add(CURRENCY to "币种")
        if (config.shop) list.add(SHOP to "商家")
        if (config.member) list.add(MEMBER to "角色")
        if (config.bx) list.add(BX to "报销")
        if (config.include) list.add(INCLUDE to "收支统计设置")
        if (config.budget) list.add(BUDGET to "预算统计设置")
        if (config.tag) list.add(TAG to "标签")
        if (config.remark) list.add(REMARK to "备注")
        if (config.picture) list.add(PICTURE to "图片名（可在本地或云盘的备份文件夹中查看）")
        if (config.link) list.add(LINK to "关联标记")
        if (embedImage) list.add(IMAGE to "图片")
        return list
    }

    /** 收入 / 应收款。 */
    fun income(config: ExportConfig, embedImage: Boolean): List<Pair<String, String>> {
        val list = ArrayList<Pair<String, String>>()
        if (config.book) list.add(BOOK to "账本")
        if (config.date) list.add(DATE to "收入日期")
        if (config.type) list.add(TYPE to "收入大类")
        if (config.itemType) list.add(ITEM_TYPE to "收入小类")
        if (config.amount) list.add(AMOUNT to "收入金额")
        if (config.currency) list.add(CURRENCY to "币种")
        if (config.account) list.add(ACCOUNT to "收入账户")
        if (config.refund) {
            list.add(REFUND to "退款")
            list.add(REFUND_ACCOUNT to "退款账户")
        }
        if (config.shop) list.add(SHOP to "商家")
        if (config.member) list.add(MEMBER to "角色")
        if (config.bx) list.add(BX to "报销")
        if (config.include) list.add(INCLUDE to "收支统计设置")
        if (config.budget) list.add(BUDGET to "预算统计设置")
        if (config.tag) list.add(TAG to "标签")
        if (config.remark) list.add(REMARK to "备注")
        if (config.picture) list.add(PICTURE to "图片名（请在本地或云盘的备份文件夹中查看）")
        if (config.link) list.add(LINK to "关联标记")
        if (embedImage) list.add(IMAGE to "图片")
        return list
    }

    /** 转账。 */
    fun transfer(config: ExportConfig, embedImage: Boolean): List<Pair<String, String>> {
        val list = ArrayList<Pair<String, String>>()
        if (config.book) list.add(BOOK to "账本")
        if (config.date) list.add(DATE to "转账日期")
        if (config.type || config.itemType) list.add(ITEM_TYPE to "转账类别")
        if (config.amount) list.add(AMOUNT to "金额")
        if (config.currency) list.add(CURRENCY to "币种")
        if (config.account) {
            list.add(ACCOUNT to "转出账户")
            list.add("account2" to "转入账户")
        }
        if (config.tag) list.add(TAG to "标签")
        if (config.remark) list.add(REMARK to "备注")
        if (config.picture) list.add(PICTURE to "图片名（请在本地或云盘的备份文件夹中查看）")
        if (config.link) list.add(LINK to "关联标记")
        if (embedImage) list.add(IMAGE to "图片")
        return list
    }

    /** 借贷。 */
    fun borrow(config: ExportConfig, embedImage: Boolean): List<Pair<String, String>> {
        val list = ArrayList<Pair<String, String>>()
        if (config.book) list.add(BOOK to "账本")
        if (config.date) list.add(DATE to "借贷日期")
        if (config.type || config.itemType) list.add(ITEM_TYPE to "借贷类别")
        if (config.amount) list.add(AMOUNT to "金额")
        if (config.currency) list.add(CURRENCY to "币种")
        if (config.account) {
            list.add("debtTarget" to "借贷对象")
            list.add(DEBT_ACCOUNT to "账户")
        }
        if (config.tag) list.add(TAG to "标签")
        if (config.remark) list.add(REMARK to "备注")
        if (config.picture) list.add(PICTURE to "图片名（请在本地或云盘的备份文件夹中查看）")
        if (config.link) list.add(LINK to "关联标记")
        if (embedImage) list.add(IMAGE to "图片")
        return list
    }

    /** 图片路径列表（原版 `DetailEntity.img` 是 JSON 数组）。 */
    fun imagePaths(detail: DetailEntity): List<String> {
        val raw = detail.img
        if (raw.isNullOrBlank()) return emptyList()
        if (!raw.trim().startsWith("[")) return listOf(raw.trim())
        return try {
            val list: List<String>? = gson.fromJson(raw, stringListType)
            if (list.isNullOrEmpty()) emptyList() else list.filter { it.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private val gson = Gson()
    private val stringListType = object : com.google.gson.reflect.TypeToken<List<String>>() {}.type
}
