package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 周期记账任务（原版 CycleEntity，entityId 21）。
 *
 * 字段名与原版 1:1 对齐，注意两个容易混淆的字段（原版命名就是这样）：
 * - [cycleType]：任务「种类」（原版 cycleType）= 0 普通周期 / 1 消费分期 / 2 账单分期 / 3 亲情卡余额重置；
 * - [type]：重复「频率」（原版 type）= 0 每天 / 1 每周 / 2 每月 / 3 每季度 / 4 每年 /
 *   5 自定义（每 [num] 天）/ 6 每周一至周五 / 7 法定工作日。
 *
 * 原版瞬态字段（cycleDetailModel / detailEntity / disable）不入库：
 * 明细模板序列化后存 [data]（JSON，见 dev.shoreninth.rine.budget.cycle.CycleDetailModel）。
 */
@Entity(
    tableName = "cycle",
    indices = [Index("bookId"), Index("nextCreateTime"), Index("accountId")]
)
data class CycleEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,

    /** 所属账本 id */
    var bookId: Long = 0,
    /** 关联账户 id（原版是纯 long 列，不是 ToOne） */
    var accountId: Long = 0,

    /** 任务种类：0 普通周期 / 1 消费分期 / 2 账单分期 / 3 亲情卡余额重置（原版 cycleType） */
    var cycleType: Int = KIND_NORMAL,
    /** 重复频率：0 每天 / 1 每周 / 2 每月 / 3 每季度 / 4 每年 / 5 自定义 / 6 周一至周五 / 7 法定工作日（原版 type） */
    var type: Int = EVERY_MONTH,
    /** 自定义频率的天数（原版 num，默认 1） */
    var num: Int = 1,

    /** 首笔入账时间（毫秒） */
    var startTime: Long = 0,
    /** 结束时间（毫秒） */
    var endTime: Long = 0,
    /** 结束条件：0 永不结束 / 1 按日期 / 2 按次数 */
    var endMode: Int = END_NEVER,
    /** 结束条件为「按次数」时的总次数 */
    var executeCount: Int = 1,
    /** 已执行次数（已生成的明细条数） */
    var addCount: Int = 0,
    /** 下次生成时间（毫秒） */
    var nextCreateTime: Long = 0,

    /** 暂停（暂停期间不生成明细） */
    var isPause: Boolean = false,
    /** 执行出错标记 */
    var error: Boolean = false,
    var errorMsg: String? = null,

    /** 排序键；0 表示用 id 兜底（原版约定） */
    var order: Long = 0,

    /** 明细模板 JSON（CycleDetailModel） */
    var data: String? = null,
    /** 自定义每期金额 JSON（原版 CycleEntity.CustomData，分期用；编解码见 InstallmentCustomCodec） */
    var customList: String? = null,

    /** 手续费总额 / 利率（分期用） */
    var handleFee: Double = 0.0,
    /** 手续费收取方式：0 按期均摊 / 1 首期（分期用） */
    var handleFeeType: Int = HANDLE_FEE_TYPE_AVG,
    /** 余数计入方式：0 首期 / 1 末期 / 2 首期+1天 / 3 末期+1天（分期用） */
    var recentType: Int = RECENT_TYPE_FIRST,
    /** 未入账手续费计入总欠款（分期用） */
    var handleFeeInLimit: Boolean = false,
    /** 生成的明细不计入统计 */
    var notIncludeSum: Boolean = false
) {
    companion object {
        /** 任务种类（原版 cycleType）。 */
        const val KIND_NORMAL = 0
        const val KIND_INSTALLMENT = 1
        const val KIND_BILL_INSTALLMENT = 2
        const val KIND_FAMILY = 3

        /** 重复频率（原版 type）。 */
        const val EVERY_DAY = 0
        const val EVERY_WEEK = 1
        const val EVERY_MONTH = 2
        const val EVERY_QUARTER = 3
        const val EVERY_YEAR = 4
        const val CUSTOM = 5
        const val WORK_DAY = 6
        const val WORK_DAY_LEGAL = 7

        /** 结束条件（原版 endMode）。 */
        const val END_NEVER = 0
        const val END_DATE = 1
        const val END_COUNT = 2

        /** 手续费收取方式。 */
        const val HANDLE_FEE_TYPE_AVG = 0
        const val HANDLE_FEE_TYPE_FIRST = 1

        /** 余数计入方式。 */
        const val RECENT_TYPE_FIRST = 0
        const val RECENT_TYPE_END = 1
        const val RECENT_TYPE_FIRST_UP = 2
        const val RECENT_TYPE_END_UP = 3

        /** 单次执行的安全上限，避免历史数据导致一次性生成过多明细。 */
        const val MAX_GENERATE_PER_RUN = 1000

        /**
         * 任务是否已结束（原版 CycleEntity.i()，用于首页快捷入口的「N个任务」计数）：
         * 永不结束 → false；按次数 → 已执行次数达到总次数；按日期 → 下次生成时间已过结束时间。
         */
        fun CycleEntity.isEnded(): Boolean = when (endMode) {
            END_NEVER -> false
            END_COUNT -> addCount >= executeCount
            else -> nextCreateTime > endTime
        }

        /**
         * 新建任务的默认值（原版 CycleEntity 构造器）：
         * 首笔入账 = 今天 0 点，下次生成 = 首笔入账，结束时间 = 今天 23:59:59.999，order = 创建时间。
         */
        fun createDefault(now: Long = System.currentTimeMillis()): CycleEntity {
            val dayStart = dev.shoreninth.rine.core.util.DateUtils.dayStart(now)
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = now
            cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
            cal.set(java.util.Calendar.MINUTE, 59)
            cal.set(java.util.Calendar.SECOND, 59)
            cal.set(java.util.Calendar.MILLISECOND, 999)
            return CycleEntity(
                startTime = dayStart,
                nextCreateTime = dayStart,
                endTime = cal.timeInMillis,
                order = now
            )
        }
    }
}
