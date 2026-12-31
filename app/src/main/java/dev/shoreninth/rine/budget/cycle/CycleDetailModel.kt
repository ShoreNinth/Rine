package dev.shoreninth.rine.budget.cycle

import com.google.gson.Gson
import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 周期任务的「明细模板」（原版 CycleEntity.CycleDetailModel，序列化后存 CycleEntity.data）。
 *
 * 原版该类的字段名被混淆成 f1696a / f1697b …，本项目重新用语义化命名，
 * 只影响新库（不做原版数据迁移）。
 */
data class CycleDetailModel(
    /** 模板时间：只取「时分秒」用于入账时间，日期由任务的下次生成时间决定 */
    var time: Long = System.currentTimeMillis(),
    /** 0 支出 / 1 收入 / 2 转账 / 3 借贷 / 4 系统 */
    var detailType: Int = DetailEntity.TYPE_SPEEDING,
    var typeId: Long = 0,
    var itemTypeId: Long = 0,
    var accountId: Long = 0,
    var account2Id: Long = 0,
    var shopId: Long = 0,
    var bookId: Long = 0,
    var amount: Double = 0.0,
    var currency: Int = 0,
    var currencyAmount: Double = 0.0,
    var accountAmount: Double = 0.0,
    var accountAmount2: Double = 0.0,
    var isReimbursement: Boolean = false,
    var isNotInclude: Boolean = false,
    var bx: Int = DetailEntity.BX_NONE,
    var isPre: Boolean = false,
    var preferentialAmount: Double = 0.0,
    var img: String? = null,
    var remark: String? = null,
    var memberIds: List<Long>? = null,
    var tagIds: List<Long>? = null,
    var memberAmount: String? = null
) {

    fun toJson(): String = gson.toJson(this)

    /** 生成一笔待入账的明细（未落库；创建信息由 [dev.shoreninth.rine.budget.cycle.CycleExecutor] 补齐）。 */
    fun toDetail(): DetailEntity {
        val detail = DetailEntity()
        detail.bookId = bookId
        detail.detailType = detailType
        detail.typeId = typeId
        detail.itemTypeId = itemTypeId
        detail.accountId = accountId
        detail.account2Id = account2Id
        detail.shopId = shopId
        detail.time = time
        detail.amount = amount
        detail.currency = currency
        detail.currencyAmount = if (currencyAmount == 0.0 && amount != 0.0) amount else currencyAmount
        detail.accountAmount = if (accountAmount != 0.0) accountAmount else detail.currencyAmount
        detail.accountAmount2 = accountAmount2
        detail.isReimbursement = isReimbursement
        detail.isNotInclude = isNotInclude
        detail.bx = bx
        detail.isPre = isPre
        detail.preferentialAmount = preferentialAmount
        detail.img = img
        detail.remark = remark
        detail.memberIds = memberIds ?: emptyList()
        detail.tagIds = tagIds ?: emptyList()
        detail.memberAmount = memberAmount
        return detail
    }

    companion object {
        private val gson = Gson()

        fun from(json: String?): CycleDetailModel? {
            if (json.isNullOrBlank()) return null
            return try {
                gson.fromJson(json, CycleDetailModel::class.java)
            } catch (e: Exception) {
                null
            }
        }

        /** 由一笔明细生成模板（原版 CycleDetailModel.k(DetailEntity, double, boolean, double)）。 */
        fun fromDetail(detail: DetailEntity): CycleDetailModel = CycleDetailModel(
            time = if (detail.time > 0) detail.time else System.currentTimeMillis(),
            detailType = detail.detailType,
            typeId = detail.typeId,
            itemTypeId = detail.itemTypeId,
            accountId = detail.accountId,
            account2Id = detail.account2Id,
            shopId = detail.shopId,
            bookId = detail.bookId,
            amount = detail.amount,
            currency = detail.currency,
            currencyAmount = if (detail.currencyAmount != 0.0) detail.currencyAmount else detail.amount,
            accountAmount = detail.accountAmount,
            accountAmount2 = detail.accountAmount2,
            isReimbursement = detail.isReimbursement,
            isNotInclude = detail.isNotInclude,
            bx = detail.bx,
            isPre = detail.isPre,
            preferentialAmount = detail.preferentialAmount,
            img = detail.img,
            remark = detail.remark,
            memberIds = detail.memberIds,
            tagIds = detail.tagIds,
            memberAmount = detail.memberAmount
        )
    }
}
