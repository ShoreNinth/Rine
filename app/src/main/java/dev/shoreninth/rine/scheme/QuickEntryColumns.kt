package dev.shoreninth.rine.scheme

import android.content.Context

/**
 * 快捷入口宫格列数（原版 main/entry/d.java:146-153 的 `c()`）。
 *
 * 原版公式：`max(4, (屏宽px - dp(16)) / dp(68))`，首页与快捷入口页共用同一个值。
 * 我方此前首页写死 5 列、快捷入口页写死 4 列，窄屏/大屏会与图标尺寸不匹配。
 */
object QuickEntryColumns {

    private const val MARGIN_DP = 16f
    private const val ITEM_DP = 68f
    private const val MIN_COLUMNS = 4

    fun count(context: Context): Int {
        val dm = context.resources.displayMetrics
        val available = dm.widthPixels - (MARGIN_DP * dm.density)
        val item = ITEM_DP * dm.density
        if (item <= 0f) return MIN_COLUMNS
        return (available / item).toInt().coerceAtLeast(MIN_COLUMNS)
    }
}
