package dev.shoreninth.rine.main.entry

import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity

/** 组合账户里的一条：账户 + 该账户金额（原版 detail.selector.e / DetailEntity.multiAccounts）。 */
data class MultiAccountEntry(val accountId: Long, val amount: Double)

/**
 * 单个 Tab 私有的记账状态。
 *
 * 原版四个 Tab 各是一个 DetailCreateFragment + DetailCreateFragmentViewModel，
 * 分类、账户、报销、优惠、手续费、利息等输入互不影响；这里用 TabEntryState 对齐。
 */
class TabEntryState {
    var typeId: Long = 0
    var itemTypeId: Long = 0
    var typeName: String = ""
    var itemTypeName: String = ""

    var accountId: Long = 0
    var account2Id: Long = 0

    /** 组合账户（原版 multiAccounts）：保存时一条明细按账户拆成多行。 */
    var multiAccounts: MutableList<MultiAccountEntry> = mutableListOf()

    var memberIds: List<Long> = emptyList()
    var memberName: String = ""

    /**
     * 每个角色的自定义金额（key = memberId，value = 原币金额）。
     *
     * 对应原版 `MemberSelectDialog` 的 layout_amount：多选时每个已选角色可单独
     * 分配金额，保存时由原版 `DetailEntity.E` 序列化成 `memberAmount` JSON
     * （`{"Data":[{"memberId":x,"amount":y}]}`），仅多角色且有自定义金额时才写；
     * 单选模式无自定义金额。
     */
    var memberAmounts: Map<Long, Double> = emptyMap()

    /** 优惠金额（原版 preferentialAmount，仅支出 Tab 写库）。 */
    var preferentialAmount: Double = 0.0

    /** 手续费（原版 DetailCreateFragmentViewModel.handlingFee，临时值不落库）。 */
    var handlingFee: Double = 0.0

    /** 手续费是否含在转出金额里（原版 outIncludeHandlingFee）。 */
    var handlingFeeOutInclude: Boolean = true

    /** 利息（原版 interest，临时值不落库）。 */
    var interest: Double = 0.0

    /** 借贷的还款日期（0 = 未选，原版 borrowDate）。 */
    var borrowDate: Long = 0

    /** 折合付款/转出账户币种的金额（原版 DetailEntity.accountAmount）。 */
    var accountAmount: Double = 0.0

    /** 折合收款/转入账户币种的金额（原版 DetailEntity.accountAmount2）。 */
    var accountAmount2: Double = 0.0

    /** 报销状态：0 非报销 / 1 待报销 / 2 已报销（原版 DetailEntity.BX_*）。 */
    var bx: Int = 0

    /** 应付款/应收款（原版 DetailEntity.isPre）。 */
    var isPre: Boolean = false

    /** 不计入收支（原版 DetailEntity.isNotInclude）。 */
    var isNotInclude: Boolean = false

    /** 不计入预算（原版 isReimbursement）。 */
    var notIncludeBudget: Boolean = false

    /** 已退款金额（原版 DetailEntity.refundAmount）。 */
    var refundAmount: Double = 0.0

    /** 退款金额（明细币种，原版 DetailEntity.refundCurrencyAmount）。 */
    var refundCurrencyAmount: Double = 0.0

    /** 退款转入/转出账户（原版 DetailEntity.refundAccountId）。 */
    var refundAccountId: Long = 0

    /** 退款明细（原版 DetailEntity.refundList，本工程以 RefundRecord JSON 保存）。 */
    var refundJson: String? = null

    /** 分期期数（原版 DetailEntity.installment）：编辑分期明细时用来显示「分期第 N 期」chip。 */
    var installment: Int = 0

    fun reset() {
        typeId = 0
        itemTypeId = 0
        typeName = ""
        itemTypeName = ""
        accountId = 0
        account2Id = 0
        multiAccounts = mutableListOf()
        memberIds = emptyList()
        memberName = ""
        memberAmounts = emptyMap()
        preferentialAmount = 0.0
        handlingFee = 0.0
        handlingFeeOutInclude = true
        interest = 0.0
        borrowDate = 0
        accountAmount = 0.0
        accountAmount2 = 0.0
        bx = 0
        isPre = false
        isNotInclude = false
        notIncludeBudget = false
        refundAmount = 0.0
        refundCurrencyAmount = 0.0
        refundAccountId = 0
        refundJson = null
        installment = 0
    }

    /**
     * 「再记」时按设置项局部重置（原版 DetailCreateFragmentViewModel.restart :485-507）。
     *
     * 与 [reset] 的区别：分类/账户/组合账户/币种/借贷日期都保留，只清
     * 手续费、利息、退款、优惠，已报销（bx==2）退回未报销；角色按 clearMember 决定
     * 是清空成默认角色，还是保留角色但清掉自定义金额。
     */
    fun restart(clearMember: Boolean, defaultMemberId: Long, defaultMemberName: String) {
        preferentialAmount = 0.0
        handlingFee = 0.0
        handlingFeeOutInclude = true
        interest = 0.0
        refundAmount = 0.0
        refundCurrencyAmount = 0.0
        refundAccountId = 0
        refundJson = null
        if (bx == DetailEntity.BX_FINISH) bx = DetailEntity.BX_NONE
        if (clearMember) {
            memberIds = if (defaultMemberId > 0L) listOf(defaultMemberId) else emptyList()
            memberName = if (defaultMemberId > 0L) defaultMemberName else ""
        }
        // 原版 restart（DetailCreateFragmentViewModel :485-507）两条分支都清掉每角色金额：
        // clearMember 时随角色一起清空，否则保留角色但把自定义金额重置为 0。
        memberAmounts = emptyMap()
    }
}

/**
 * 「记一笔」跨 Tab 共享的编辑状态。
 *
 * 金额/时间/备注/图片/分类数据源为全局共用（原版 activity 级 ViewModel），
 * 各 Tab 的分类、账户、报销、优惠、手续费、利息、退款等输入放在 [tabs] 里分开保存。
 */
class EntryState {
    /** 0=支出 1=收入 2=转账 3=借贷 */
    var mode: Int = 0
    var amountText: String = "0"
    var time: Long = System.currentTimeMillis()
    var remark: String = ""
    var images: List<String> = emptyList()

    // ---- 以下字段原版放在 Activity 级 commonModel（detail/vm/c.java:24-44），四个 Tab 共享 ----

    /** 标签（原版 commonModel.f1879e）。 */
    var tagIds: List<Long> = emptyList()
    var tagName: String = ""

    /** 商家（原版 commonModel.f1882i）。 */
    var shopId: Long = 0
    var shopName: String = ""

    /** 明细币种：-1 = 跟随账户币种，0 = 人民币，其余为币种 id（原版 commonModel.g）。 */
    var currency: Int = -1

    /** 明细币种金额（原版 commonModel.f1881h）。 */
    var currencyAmount: Double = 0.0

    /** 记账位置（原版 commonModel.f1885l）：编辑态从明细回填，可在地图/编辑/删除间切换。 */
    var location: dev.shoreninth.rine.data.entity.LocationEntity? = null

    /** 位置显示「完整/简略地址」（原版 x9.d.d 静态开关，不落库）。 */
    var locationShowDetail: Boolean = false

    var accounts: List<AccountEntity> = emptyList()

    /** 编辑已有记录（0 表示新建） */
    var editingId: Long = 0

    /**
     * 语音记账解析出来的分类/账户（原版 VoiceResultModel.c/e 字段）。
     *
     * 只在新建且来自语音时使用：`loadBaseData` 读完分类与账户后据此预选，
     * 预选完即清空，避免影响后续「再记」。
     */
    var voiceTypeId: Long = 0
    var voiceItemTypeId: Long = 0
    var voiceAccountId: Long = 0

    /** 四个 Tab 各自独立的输入状态。 */
    val tabs: Array<TabEntryState> = Array(4) { TabEntryState() }

    /** 当前 Tab 的输入状态。 */
    fun tab(): TabEntryState = tabs[mode.coerceIn(0, 3)]

    fun detailType(): Int = when (mode) {
        0 -> 0
        1 -> 1
        2 -> 2
        else -> 3
    }

    fun isTransfer(): Boolean = mode == 2 || mode == 3

    fun reset() {
        amountText = "0"
        remark = ""
        images = emptyList()
        time = System.currentTimeMillis()
        editingId = 0
        tagIds = emptyList()
        tagName = ""
        shopId = 0
        shopName = ""
        currency = -1
        currencyAmount = 0.0
        location = null
        voiceTypeId = 0
        voiceItemTypeId = 0
        voiceAccountId = 0
        tabs.forEach { it.reset() }
    }

    /**
     * 「再记」按设置里的「再记时重置项」局部重置，对齐原版
     * DetailCreateActivityViewModel.restart(DetailRestartConfig) :402-430。
     *
     * 配置下标与原版数组一致：0 金额 / 1 备注 / 2 图片 / 3 日期 / 4 标签 / 5 角色 / 6 商家。
     * - 金额：清空成 "0"（原版 f1877a/f1881h/f1883j/f1884k 全归零）；
     * - 日期：勾选则回到现在，未勾选则在原时间上 +1 天（原版 `value.c.add(14, 1)`）；
     * - 角色：勾选才清（原版 clearMember，未勾选保留角色、只清自定义金额）；
     * - 编辑态标记（editingId）、语音预选、账户、分类、位置、币种都保留。
     */
    fun restart(config: BooleanArray, defaultMemberId: Long = 0L, defaultMemberName: String = "") {
        fun flag(index: Int): Boolean = config.getOrNull(index) ?: false
        if (flag(0)) {
            amountText = "0"
            currencyAmount = 0.0
        }
        if (flag(1)) remark = ""
        if (flag(2)) images = emptyList()
        time = if (flag(3)) {
            System.currentTimeMillis()
        } else {
            val base = time
            java.util.Calendar.getInstance().apply {
                timeInMillis = base
                add(java.util.Calendar.DAY_OF_MONTH, 1)
            }.timeInMillis
        }
        if (flag(4)) {
            tagIds = emptyList()
            tagName = ""
        }
        if (flag(6)) {
            shopId = 0
            shopName = ""
        }
        editingId = 0
        voiceTypeId = 0
        voiceItemTypeId = 0
        voiceAccountId = 0
        tabs.forEach { it.restart(flag(5), defaultMemberId, defaultMemberName) }
    }
}
