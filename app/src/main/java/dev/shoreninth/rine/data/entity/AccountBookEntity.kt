package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 账本（原版 AccountBookEntity）。 */
@Entity(tableName = "account_book", indices = [Index("isDelete")])
data class AccountBookEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var name: String = "",
    var icon: String? = null,
    /** 账本主题（0 默认） */
    var theme: Int = 0,
    var currency: Int = 0,
    /** 每月起始日 */
    var monthStart: Int = 1,
    var order: Long = 0,
    var useCount: Long = 0,
    var detailCount: Long = 0,
    var isDelete: Boolean = false,
    var isHide: Boolean = false,
    var disable: Boolean = false,
    /** 报表包含的账本 id 列表 */
    var chartBooks: List<Long> = emptyList(),
    /** 默认支出/收入二级分类 id */
    var defSpeeding: Long = 0,
    var defIncome: Long = 0,
    /** 数据配置（JSON，暂存原样字符串） */
    var dataConfig: String? = null
)
