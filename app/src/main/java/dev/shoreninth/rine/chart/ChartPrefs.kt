package dev.shoreninth.rine.chart

import android.content.Context

/**
 * 报表模块本地设置。
 * 原版把这些键存在 AppConfigEntity（chart_pie_item_count 等），
 * 新工程只需要报表页使用，放在独立 SharedPreferences 中，避免改 core/data 包。
 */
internal object ChartPrefs {

    private const val PREFS = "xxjz_chart"
    private const val KEY_PIE_ITEM_COUNT = "chart_pie_item_count"

    const val DEFAULT_PIE_ITEM_COUNT = 5
    // 原版设置项的可选范围是 5..10（ChartListActivity.SettingDialog 的数组），没有 3、4。
    const val MIN_PIE_ITEM_COUNT = 5
    const val MAX_PIE_ITEM_COUNT = 10

    fun pieItemCount(context: Context): Int =
        prefs(context).getInt(KEY_PIE_ITEM_COUNT, DEFAULT_PIE_ITEM_COUNT)
            .coerceIn(MIN_PIE_ITEM_COUNT, MAX_PIE_ITEM_COUNT)

    fun setPieItemCount(context: Context, count: Int) {
        prefs(context).edit()
            .putInt(KEY_PIE_ITEM_COUNT, count.coerceIn(MIN_PIE_ITEM_COUNT, MAX_PIE_ITEM_COUNT))
            .apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
