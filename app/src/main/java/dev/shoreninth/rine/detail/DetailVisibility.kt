package dev.shoreninth.rine.detail

import dev.shoreninth.rine.data.entity.DetailEntity

/**
 * 明细可见性，复刻原版 `c3/q.S(QueryBuilder)`：
 *
 * - 「隐藏系统明细」开启 → 所有系统明细（`detailType = 4`）都不进列表；
 * - 「隐藏系统明细」关闭 → 系统明细**依然**不进列表，只有 `itemTypeName = "余额变更"` 这一种会显示出来。
 *
 * 作用范围与原版一致：首页明细、明细列表、搜索结果、日历、报表明细；
 * 账户详情页与导出/备份不走这条规则（要看到全部数据）。
 */
object DetailVisibility {

    /** 原版硬编码：系统明细里唯一允许显示的一类。 */
    const val BALANCE_CHANGE = "余额变更"

    fun isVisible(detail: DetailEntity, hideSystemType: Boolean): Boolean {
        if (detail.detailType != DetailEntity.TYPE_SYSTEM) return true
        return !hideSystemType && detail.itemTypeName == BALANCE_CHANGE
    }

    fun filter(list: List<DetailEntity>, hideSystemType: Boolean): List<DetailEntity> =
        if (list.isEmpty()) list else list.filter { isVisible(it, hideSystemType) }
}
