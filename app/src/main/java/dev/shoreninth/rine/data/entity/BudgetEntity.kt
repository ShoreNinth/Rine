package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 预算（原版 BudgetItemEntity）。 */
@Entity(tableName = "budget_item", indices = [Index("bookId")])
data class BudgetItemEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var bookId: Long = 0,
    var name: String = "",
    var icon: String? = null,
    var amount: Double = 0.0,
    var speeding: Double = 0.0,
    var todaySpeeding: Double = 0.0,
    /** 0=月 1=年 2=周 */
    var type: Int = TYPE_MONTH,
    var startDate: Long = 0,
    var endDate: Long = 0,
    var isRepeat: Boolean = true,
    var isCarryOver: Boolean = false,
    var carryOverAmount: Double = 0.0,
    var transferAmount: Double = 0.0,
    var transferValidTime: Long = 0,
    var nextCarryOverTime: Long = 0,
    var order: Long = 0,
    var detailType: Int = 0,
    var isDefault: Boolean = false,
    var isHide: Boolean = false,
    var showHome: Boolean = false,
    var accounts: List<Long> = emptyList(),
    var itemTypes: List<Long> = emptyList(),
    var tags: List<Long> = emptyList(),
    var shops: List<Long> = emptyList(),
    var members: List<Long> = emptyList()
) {
    companion object {
        const val TYPE_MONTH = 0
        const val TYPE_YEAR = 1
        const val TYPE_WEEK = 2

        /** 首页最多显示的预算/目标数量（原版 BudgetItemEntity.MAX_SHOW_HOME_COUNT）。 */
        const val MAX_SHOW_HOME_COUNT = 18
    }
}
