package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 全局显示配置（原版 ConfigEntity，单行）。 */
@Entity(tableName = "config")
data class ConfigEntity(
    @PrimaryKey var id: Long = 1,
    var monthStart: Int = 1,
    /** 0=自定义 1=金额 2=金额倒序 */
    var accountSort: Int = 0,
    var homeOrder: String? = null,
    var chartOrder: String? = null,
    var detailAction: String? = null,
    var hideBudget: Boolean = false,
    var hideBudgetItem: Boolean = false,
    var hideQuickEntry: Boolean = false,
    var showPraise: Boolean = true,
    var bxNotInclude: Boolean = false,
    var bxNotShow: Boolean = false,
    var voiceMapData: String? = null,
    var smsFilter: String? = null,
    var headUrl: String? = null,
    var firstStart: Long = 0,
    var useDayCache: Int = 0,
    var homeRefresh: Int? = null
)

/** 键值配置（原版 AppConfigEntity）。 */
@Entity(tableName = "app_config")
data class AppConfigEntity(
    @PrimaryKey var key: String = "",
    var value: String? = null
)
