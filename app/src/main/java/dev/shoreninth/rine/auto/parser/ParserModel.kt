package dev.shoreninth.rine.auto.parser

import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 页面类型（数值与原版 AutoService/自动记账页识别编号保持一致）：
 * 1 微信支付界面、2 支付宝支付界面、3 微信账单详情、4 云闪付支付界面、5 云闪付账单详情、
 * 6 支付宝账单详情、7 美团账单、8 京东账单、9 京东支付、10 拼多多账单、
 * 11 微信新版账单详情、12 微信收款详情、14 抖音账单、15 抖音支付、16 淘宝支付、
 * 17 数字人民币支付、18 数字人民币账单、99 通用兜底。
 */
object PageKind {
    const val NONE = 0
    const val WX_PAY = 1
    const val ALI_PAY = 2
    const val WX_BILL = 3
    const val UNION_PAY = 4
    const val UNION_BILL = 5
    const val ALI_BILL = 6
    const val MT_BILL = 7
    const val JD_BILL = 8
    const val JD_PAY = 9
    const val PDD_BILL = 10
    const val WX_NEW_BILL = 11
    const val WX_RECEIVE = 12
    const val DY_BILL = 14
    const val DY_PAY = 15
    const val TB_PAY = 16
    const val DCEP_PAY = 17
    const val DCEP_BILL = 18
    const val GENERIC = 99
}

/**
 * 解析出的明细（原版直接复用 ObjectBox 的 DetailEntity；
 * 新工程解析层不碰数据库，用纯数据模型，落库时再交给 AutoMapper）。
 */
data class ParsedDetail(
    /** 金额（元，正数） */
    var amount: Double = 0.0,
    /** 记账时间（毫秒），0 表示未解析到 */
    var time: Long = 0L,
    var remark: String? = null,
    /** 0 支出 1 收入 2 转账（与 DetailEntity.detailType 对齐） */
    var detailType: Int = 0,
    /** 优惠金额 */
    var preferentialAmount: Double = 0.0
)

/** 多账户付款：账户名 + 该账户支付金额（原版 a4.g）。 */
data class MultiAccountItem(
    val name: String? = null,
    val amount: Double = 0.0
)

/**
 * 解析结果（原版 setting/auto/parser/ParserModel）。
 *
 * account/account2/shop 都是「页面上的文本」，由 AutoMapper 查映射表转成真实账户/商家。
 */
class ParserModel {

    /** 渠道名（原版 AutoConfig.getAppName(pkg)，如「微信」「支付宝」）。 */
    var channel: String? = null

    /** 付款账户文本 */
    var account: String? = null

    /** 收款账户文本 */
    var account2: String? = null

    /** 商家文本（同商户记忆的键） */
    var shop: String? = null

    var error: String? = null

    var multiAccount: List<MultiAccountItem>? = null

    var handlingFee: Double = 0.0

    var outIncludeHandlingFee: Boolean = false

    var interest: Double = 0.0

    var isSamePay: Boolean = false

    /** 页面类型（[PageKind]） */
    var pageKind: Int = PageKind.NONE

    /** 页面文本快照：只用于本次去重判断，不落库（Gson 不序列化）。 */
    @Transient
    var rawText: String? = null

    var entity: ParsedDetail = ParsedDetail()

    constructor(channel: String? = null) {
        this.channel = channel
    }

    /** 已解析出有效金额且不是明显的失败页。 */
    fun isValid(): Boolean =
        error.isNullOrEmpty() && entity.amount > 0.0 && entity.amount < MAX_AMOUNT

    override fun toString(): String =
        "ParserModel{channel=${channel}, shop=${shop}, account=${account}, account2=${account2}, " +
            "detailType=${entity.detailType}, amount=${entity.amount}, shopText=${entity.remark}}"

    companion object {
        /** 单笔金额上限，超过视为识别错误（原版 isAmount 也限制在 9999999）。 */
        const val MAX_AMOUNT = 9999999.0
    }
}

/**
 * 草稿 JSON 模型（原版 setting/auto/parser/AutoDraftModel）。
 *
 * 确认面板保存当时选好的明细。旧草稿和直接识别的草稿只有解析结果，仍在确认时匹配。
 */
data class AutoDraftModel(
    var amount: Double = 0.0,
    var detailType: Int = 0,
    var time: Long = 0L,
    var remark: String? = null,
    var preferentialAmount: Double = 0.0,
    var data: ParserModel? = null,
    val selection: DetailEntity? = null
)
