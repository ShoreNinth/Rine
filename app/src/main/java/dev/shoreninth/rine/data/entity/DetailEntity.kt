package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 账目（原版 DetailEntity）。
 * 金额单位：元；时间单位：毫秒时间戳。
 */
@Entity(
    tableName = "detail",
    indices = [
        Index("bookId"),
        Index("time"),
        Index("typeId"),
        Index("itemTypeId"),
        Index("accountId"),
        Index("isDelete")
    ]
)
data class DetailEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,

    var bookId: Long = 0,

    /** 0=支出 1=收入 2=转账 3=借入 4=系统 */
    var detailType: Int = TYPE_SPEEDING,

    /** 一级分类 id */
    var typeId: Long = 0,
    /** 二级分类 id */
    var itemTypeId: Long = 0,
    /** 付款/转出账户 id */
    var accountId: Long = 0,
    /** 收款/转入账户 id（转账） */
    var account2Id: Long = 0,

    /** 记账时间 */
    var time: Long = 0,

    /** 金额（元） */
    var amount: Double = 0.0,

    /** 币种 id；0 表示基础币种 */
    var currency: Int = 0,
    var currencyAmount: Double = 0.0,
    var currencyRate: Float = 0f,
    var baseCurrency: Int = 0,
    var baseCurrencyAmount: Double = 0.0,

    /** 账户金额（含优惠/手续费后的实际账户变动） */
    var accountAmount: Double = 0.0,
    var accountAmount2: Double = 0.0,
    var balanceAmount: Double = 0.0,

    /** 冗余的分类型名（原版存了 typeName/itemTypeName 便于列表显示） */
    var typeName: String? = null,
    var itemTypeName: String? = null,

    var remark: String? = null,
    /** 图片（多图为 JSON 数组，路径/URL） */
    var img: String? = null,
    var photo: String? = null,

    /** 标签 id 列表 */
    var tagIds: List<Long> = emptyList(),
    var tagName: String? = null,

    /** 成员 id 列表 + 成员分摊数据（JSON） */
    var memberIds: List<Long> = emptyList(),
    var memberAmount: String? = null,
    var memberSumAmount: Double = -1.0,

    var shopId: Long = 0,
    var shopName: String? = null,
    /** 账单关联 id（原版 DetailLinkEntity） */
    var linkId: Long = 0,
    var locationId: Long = 0,

    /** 来源：0=普通 1=语音 2=自动记账 3=周期 4=导入 5=退款 6=模板 7=账户余额变更 8=快捷记账 */
    var from: Int = FROM_NORMAL,

    var isDelete: Boolean = false,
    var isReimbursement: Boolean = false,
    /** 报销状态：0=无 1=待报销 2=已报销 */
    var bx: Int = BX_NONE,
    var bxAmount: Double = 0.0,
    var bxCurrencyAmount: Double = 0.0,

    var refundAmount: Double = 0.0,
    var refundCurrencyAmount: Double = 0.0,
    var refundAccountId: Long = 0,
    /** 退款明细（JSON） */
    var refundList: String? = null,

    /** 优惠金额 */
    var preferentialAmount: Double = 0.0,
    /** 分期数 */
    var installment: Int = 0,
    var cycleId: Long = 0,
    var borrowDate: Long = 0,

    /** 预收/预支 */
    var isPre: Boolean = false,
    /** 不计入收支统计 */
    var isNotInclude: Boolean = false,
    var sameImport: Boolean = false,

    var lastUpdateTime: Long = 0
) {
    companion object {
        const val TYPE_SPEEDING = 0
        const val TYPE_INCOME = 1
        const val TYPE_TRANSFER = 2
        const val TYPE_BORROW = 3
        const val TYPE_SYSTEM = 4

        const val FROM_NORMAL = 0
        const val FROM_VOICE = 1
        const val FROM_AUTO = 2
        const val FROM_CYCLE = 3
        const val FROM_IMPORT = 4
        const val FROM_REFUND = 5
        const val FROM_TEMPLATE = 6
        const val FROM_ACCOUNT_CHANGE = 7
        const val FROM_SCHEME = 8

        const val BX_NONE = 0
        const val BX_WAIT = 1
        const val BX_FINISH = 2
    }
}
