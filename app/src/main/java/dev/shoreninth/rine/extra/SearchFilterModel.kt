package dev.shoreninth.rine.extra

import com.google.gson.Gson
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 高级筛选条件（原版 detail/search/vm/DetailFilterModel）。
 *
 * 与原版字段一一对应：
 *   a/b 起止日期，c/d 金额区间（-1 表示不限），f 账本，g 来源，h 类别，i 账户，j 标签，
 *   k 角色，l 商家，m 报销，n 币种，o 有退款，p 有优惠，q 预算，r 不计入收支，
 *   t 收付状态，u 对账状态，v 地理位位置，w 关联，x 有图片，e 备注关键字。
 *
 * 已落地：
 * - 对账状态：按 refundAccountId == -100 判定（见 ExtraReconciliation），与原版口径一致；
 * - 地理位置 / 关联：按「有 / 无」过滤（明细只存 locationId / linkId，没有可搜索的文本）。
 */
data class DetailFilter(
    var dateStart: Long = 0L,
    var dateEnd: Long = 0L,
    var amountMin: Double = -1.0,
    var amountMax: Double = -1.0,
    var bookIds: LongArray? = null,
    var froms: IntArray? = null,
    var bx: IntArray? = null,
    /** 记账类型（原版 DetailFilterModel.f1772s，仅批量入口用，UI 不暴露） */
    var detailTypes: IntArray? = null,
    var typeIds: LongArray? = null,
    /** 只按一级分类 id 匹配（管理页「查看明细」的大类口径，原版 DetailQueryModel.f1855m） */
    var categoryIds: LongArray? = null,
    /** 只按二级分类 id 匹配（管理页「查看明细」的子类口径，原版 DetailQueryModel.f1853k） */
    var subTypeIds: LongArray? = null,
    var accountIds: LongArray? = null,
    var tagIds: LongArray? = null,
    var memberIds: LongArray? = null,
    var shopIds: LongArray? = null,
    var currencyIds: IntArray? = null,
    /** 1 计入预算 / 2 不计入预算 */
    var budgetFlags: IntArray? = null,
    /** 1 正常 / 2 应收应付 */
    var preFlags: IntArray? = null,
    /** 1 已核对 / 2 未核对（口径见 ExtraReconciliation：refundAccountId == -100） */
    var checkFlags: IntArray? = null,
    var remark: String = "",
    var address: String = "",
    var link: String = "",
    var refund: Boolean = false,
    var image: Boolean = false,
    var include: Boolean = false,
    var preferential: Boolean = false
) {

    /** 是否有任何筛选条件（对应原版「全部为默认值」判断）。 */
    val isEmpty: Boolean
        get() = dateStart <= 0L && dateEnd <= 0L &&
            amountMin < 0.0 && amountMax < 0.0 &&
            bookIds.isEmptyArray() && froms.isEmptyArray() && bx.isEmptyArray() &&
            detailTypes.isEmptyArray() && typeIds.isEmptyArray() && categoryIds.isEmptyArray() && subTypeIds.isEmptyArray() &&
            accountIds.isEmptyArray() && tagIds.isEmptyArray() &&
            memberIds.isEmptyArray() && shopIds.isEmptyArray() && currencyIds.isEmptyArray() &&
            budgetFlags.isEmptyArray() && preFlags.isEmptyArray() && checkFlags.isEmptyArray() &&
            remark.isBlank() && address.isBlank() && link.isBlank() &&
            !refund && !image && !include && !preferential

    // 基本类型数组没有标准库的 isNullOrEmpty，这里补两个成员扩展
    private fun LongArray?.isEmptyArray(): Boolean = this == null || this.isEmpty()

    private fun IntArray?.isEmptyArray(): Boolean = this == null || this.isEmpty()

    /** 重置所有条件（原版「重置」按钮）。 */
    fun reset() {
        dateStart = 0L
        dateEnd = 0L
        amountMin = -1.0
        amountMax = -1.0
        bookIds = null
        froms = null
        bx = null
        detailTypes = null
        typeIds = null
        categoryIds = null
        subTypeIds = null
        accountIds = null
        tagIds = null
        memberIds = null
        shopIds = null
        currencyIds = null
        budgetFlags = null
        preFlags = null
        checkFlags = null
        remark = ""
        address = ""
        link = ""
        refund = false
        image = false
        include = false
        preferential = false
    }

    /** 统计区间：未设日期时用调用方给的默认区间（原版通常传当前月）。 */
    fun dateRange(defaultStart: Long, defaultEnd: Long): Pair<Long, Long> {
        if (dateStart <= 0L && dateEnd <= 0L) return defaultStart to defaultEnd
        val start = if (dateStart > 0L) DateUtils.dayStart(dateStart) else defaultStart
        val endDay = if (dateEnd > 0L) DateUtils.dayStart(dateEnd) else start
        val end = endDay + DAY
        return start to if (end > start) end else start + DAY
    }

    /** 单条明细是否命中筛选条件。 */
    fun matches(detail: DetailEntity): Boolean {
        if (amountMin >= 0.0 && detail.amount < amountMin) return false
        if (amountMax >= 0.0 && detail.amount > amountMax) return false

        typeIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (ids.none { it == detail.typeId || it == detail.itemTypeId }) return false
        }
        categoryIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.typeId !in ids) return false
        }
        subTypeIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.itemTypeId !in ids) return false
        }
        accountIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (ids.none { it == detail.accountId || it == detail.account2Id }) return false
        }
        tagIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.tagIds.none { it in ids }) return false
        }
        memberIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.memberIds.none { it in ids }) return false
        }
        shopIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.shopId !in ids) return false
        }
        currencyIds?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.currency !in ids) return false
        }
        froms?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.from !in ids) return false
        }
        bx?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.bx !in ids) return false
        }
        detailTypes?.takeIf { it.isNotEmpty() }?.let { ids ->
            if (detail.detailType !in ids) return false
        }
        budgetFlags?.takeIf { it.isNotEmpty() }?.let { flags ->
            // 原版 DetailFilterModel.f1770q 对应 isReimbursement（1 计入预算 / 2 不计入预算）。
            val matched = flags.any { flag -> (flag == 1 && !detail.isReimbursement) || (flag == 2 && detail.isReimbursement) }
            if (!matched) return false
        }
        preFlags?.takeIf { it.isNotEmpty() }?.let { flags ->
            val matched = flags.any { flag -> (flag == 1 && !detail.isPre) || (flag == 2 && detail.isPre) }
            if (!matched) return false
        }
        checkFlags?.takeIf { it.isNotEmpty() }?.let { flags ->
            // 对账状态：原版复用 refundAccountId（-100 = 已核对，见 ExtraReconciliation）
            val checked = detail.refundAccountId == ExtraReconciliation.CHECKED
            val matched = flags.any { flag -> (flag == 1 && checked) || (flag == 2 && !checked) }
            if (!matched) return false
        }
        // 地理位置：明细只存 locationId，这里按「有/无定位」过滤（原版按地址文本模糊匹配）
        if (address.isNotBlank()) {
            val hasLocation = detail.locationId > 0L
            if (address.trim() == "有" && !hasLocation) return false
            if (address.trim() == "无" && hasLocation) return false
        }
        // 关联：明细有 linkId 即「已关联」（原版按关联组名模糊匹配，这里落成有/无）
        if (link.isNotBlank()) {
            val hasLink = detail.linkId > 0L
            if (link.trim() == "有" && !hasLink) return false
            if (link.trim() == "无" && hasLink) return false
        }
        if (remark.isNotBlank() && !(detail.remark ?: "").contains(remark.trim(), ignoreCase = true)) {
            return false
        }
        if (refund && detail.refundAmount <= 0.0) return false
        if (image && detail.img.isNullOrEmpty() && detail.photo.isNullOrEmpty()) return false
        if (include && !detail.isNotInclude) return false
        if (preferential && detail.preferentialAmount <= 0.0) return false
        return true
    }

    /** 过滤整批明细。 */
    fun filter(details: List<DetailEntity>): List<DetailEntity> = details.filter { matches(it) }

    companion object {
        private const val DAY = 24L * 60L * 60L * 1000L
        private val gson = Gson()

        fun fromJson(json: String?): DetailFilter? {
            if (json.isNullOrBlank()) return null
            return try {
                gson.fromJson(json, DetailFilter::class.java)
            } catch (e: Exception) {
                null
            }
        }

        fun toJson(filter: DetailFilter?): String =
            if (filter == null) "" else gson.toJson(filter)
    }
}

/** 常用筛选方案（原版 CommonFilterEntity：名称 + 条件）。 */
data class SavedFilter(
    var name: String = "",
    var filter: DetailFilter = DetailFilter()
) {

    fun toJson(): String = Gson().toJson(this)

    companion object {
        private val gson = Gson()

        fun listFromJson(json: String?): MutableList<SavedFilter> {
            if (json.isNullOrBlank()) return mutableListOf()
            val type = object : com.google.gson.reflect.TypeToken<MutableList<SavedFilter>>() {}.type
            return try {
                val parsed: MutableList<SavedFilter>? = gson.fromJson(json, type)
                parsed ?: mutableListOf()
            } catch (e: Exception) {
                mutableListOf()
            }
        }

        fun listToJson(list: List<SavedFilter>): String = gson.toJson(list)
    }
}
