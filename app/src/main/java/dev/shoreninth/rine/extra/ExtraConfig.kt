package dev.shoreninth.rine.extra

import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本模块（账户扩展 / 账本 / 币种明细）用到的 app_config 键。
 *
 * 原版这些配置分散在 AppConfigEntity（键值表）与各自实体表里：
 * - 自定义账户类型 = AccountGroupEntity（原版 id >= 100），新工程没有这张表，落 app_config JSON；
 * - 账户余额提醒 = AccountBalanceNotifyEntity（按账户 id 一行），落 app_config JSON；
 * - 信用卡年费 = CreditManageFeeEntity（按账户 id 一行），落 app_config JSON；
 * - 其余开关沿用原版 AppConfigEntity 的 key 命名。
 */
object ExtraKeys {

    /** 自定义账户类型列表 JSON：[{id,name,remark,order}]。 */
    const val CUSTOM_TYPES = "account_custom_types"

    /** 账户类型分组顺序（逗号分隔的 type id）。 */
    const val GROUP_ORDER = "account_group_order"

    /** 分组展开状态（逗号分隔的 "type:1/0"，对应原版 AccountGroupEntity.close）。 */
    const val GROUP_EXPAND = "account_group_expand"

    /** 信用卡账户自动排序（按免息期）。 */
    const val CREDIT_SORT_AUTO = "credit_sort_auto"

    /** 信用卡账户自动排序（按可用额度）。 */
    const val CREDIT_SORT_AUTO_AMOUNT = "credit_sort_auto_amount"

    /** 资产报表：显示资产饼图。 */
    const val CHART_SHOW_ASSETS = "account_chart_show1"

    /** 资产报表：显示负债饼图。 */
    const val CHART_SHOW_DEBT = "account_chart_show2"

    /** 资产报表：饼图最多显示几项（5~10）。 */
    const val CHART_PIE_COUNT = "account_pie_item_count"

    /** 资产报表：净资产趋势按月 / 按年。 */
    const val CHART_YEAR_DATA = "chart_balance_by_year"

    /** 资产报表：资产饼按类型聚合。 */
    const val CHART_ASSETS_BY_TYPE = "chart_assets_by_type"

    /** 资产报表：负债饼按类型聚合。 */
    const val CHART_DEBT_BY_TYPE = "chart_debt_by_type"

    /** 对账页说明弹窗只提示一次。 */
    const val RECONCILIATION_TIP = "show_account_rec_tip"

    /** 余额提醒（每账户一条 JSON）。 */
    fun balanceNotify(accountId: Long): String = "account_balance_notify_$accountId"

    /** 信用卡年费（每账户一条 JSON）。 */
    fun creditFee(accountId: Long): String = "credit_fee_$accountId"
}

/** app_config 读写（suspend，走 [dev.shoreninth.rine.data.dao.AppConfigDao]）。 */
object ExtraConfig {

    suspend fun get(db: AppDatabase, key: String): String? = db.appConfigDao().get(key)

    suspend fun put(db: AppDatabase, key: String, value: String?) {
        db.appConfigDao().put(AppConfigEntity(key = key, value = value))
    }

    suspend fun getBoolean(db: AppDatabase, key: String, def: Boolean): Boolean =
        when (val raw = get(db, key)) {
            null, "" -> def
            "true", "1" -> true
            "false", "0" -> false
            else -> def
        }

    suspend fun putBoolean(db: AppDatabase, key: String, value: Boolean) =
        put(db, key, if (value) "true" else "false")

    suspend fun getInt(db: AppDatabase, key: String, def: Int): Int =
        get(db, key)?.toIntOrNull() ?: def

    suspend fun putInt(db: AppDatabase, key: String, value: Int) = put(db, key, value.toString())

    /** 读取 JSON 对象（解析失败返回 null）。 */
    suspend fun getJson(db: AppDatabase, key: String): JSONObject? {
        val raw = get(db, key) ?: return null
        return try {
            JSONObject(raw)
        } catch (ignored: Exception) {
            null
        }
    }

    suspend fun putJson(db: AppDatabase, key: String, value: JSONObject) =
        put(db, key, value.toString())

    /** 读取 JSON 数组（解析失败返回空数组）。 */
    suspend fun getArray(db: AppDatabase, key: String): JSONArray {
        val raw = get(db, key) ?: return JSONArray()
        return try {
            JSONArray(raw)
        } catch (ignored: Exception) {
            JSONArray()
        }
    }
}
