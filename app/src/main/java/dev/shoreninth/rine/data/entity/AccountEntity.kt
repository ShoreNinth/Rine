package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 账户（原版 AccountEntity）。 */
@Entity(tableName = "account", indices = [Index("type"), Index("isDelete"), Index("order")])
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,

    var name: String = "",
    /** 0=现金 1=储蓄卡 2=信用 3=网络 4=投资 5=储值 6=虚拟 7=借入 */
    var type: Int = TYPE_CASH,
    var icon: String? = null,
    var iconRes: Int = 0,
    var cardNum: String? = null,
    var remark: String? = null,
    var otherInfo: String? = null,

    /** 余额（初始余额 + 收支） */
    var balance: Double = 0.0,
    var balanceCurrency: Double = 0.0,
    /** 币种 id */
    var currency: Int = 0,

    /** 信用：额度 */
    var limit: Double = 10000.0,
    var maxLimit: Double = 0.0,
    /** 信用：账单日 */
    var billingDate: Int = 1,
    /** 信用：还款日 */
    var repayDate: Int = 10,
    /** 还款日类型：0=固定日期 1=顺延天数 */
    var repayDayType: Int = REPAY_DAY_TYPE_FIX,
    var repayMark: Long = 0,
    var showCreditFeeMark: Boolean = false,
    /** 分期金额 */
    var installment: Double = 0.0,

    var expireDate: Long = 0,
    var expireShowOnly: Boolean = false,

    var order: Long = 0,
    var isDelete: Boolean = false,
    var deleteState: Int = DELETE_STATE_NORMAL,
    var isHide: Boolean = false,
    var hideType: Int = HIDE_TYPE_NORMAL,
    var isInclude: Boolean = true,
    var isNotRanking: Boolean = false,
    var isRecordNetAssets: Boolean = true,
    /** 余额提醒：0=不提醒 1=当前 2=当前+3天 3=当前+7天 */
    var notifyType: Int = NOTIFY_CURRENT_AND_3,

    /** 所属账本（原版多账本，用 JSON 列表） */
    var books: List<Long> = emptyList(),
    @Deprecated("兼容原版单账本字段")
    var bookId: Long = 0,
    var shareId: Long = 0,
    var canDelete: Boolean = true,
    var recentUseData: Long = 0
) {
    companion object {
        const val TYPE_CASH = 0
        const val TYPE_DEBIT = 1
        const val TYPE_CREDIT = 2
        const val TYPE_NET = 3
        const val TYPE_INVEST = 4
        const val TYPE_STORED = 5
        const val TYPE_VIRTUAL = 6
        const val TYPE_BORROW = 7

        const val DELETE_STATE_NORMAL = 0
        const val DELETE_STATE_DELETE = 1
        const val DELETE_STATE_DELETE_NO_SHOW = 2

        const val HIDE_TYPE_NORMAL = 0
        const val HIDE_TYPE_BALANCE_EQUAL_ZERO = 1

        const val NOTIFY_NONE = 0
        const val NOTIFY_CURRENT = 1
        const val NOTIFY_CURRENT_AND_3 = 2
        const val NOTIFY_CURRENT_AND_7 = 3

        const val REPAY_DAY_TYPE_FIX = 0
        const val REPAY_DAY_TYPE_DELAY = 1
    }
}