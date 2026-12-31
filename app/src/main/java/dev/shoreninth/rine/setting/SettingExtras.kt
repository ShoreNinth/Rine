package dev.shoreninth.rine.setting

import android.content.Context

/**
 * 设置模块里原版用独立实体（ObjectBox）保存、但本工程还没建表的小配置。
 *
 * 目前只有「再记重置项」（原版 DetailRestartConfig，7 个布尔值）。
 * 单独用一份 SharedPreferences，避免动 core/Settings 与数据层。
 */
object SettingExtras {

    private const val PREFS = "xxjz_setting_extras"
    private const val KEY_RESTART = "restart_config"

    /** 再记重置项个数（arrays.restart_config 的长度）。 */
    const val RESTART_COUNT = 7

    /** 默认值与原版 DetailRestartConfig 默认值一致：金额/备注/图片/日期都清空。 */
    private val RESTART_DEFAULT = booleanArrayOf(true, true, true, true, false, false, false)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 读取 7 个重置开关。 */
    fun restartConfig(context: Context): BooleanArray {
        val raw = prefs(context).getString(KEY_RESTART, null) ?: return RESTART_DEFAULT.copyOf()
        val parts = raw.split(",")
        val result = RESTART_DEFAULT.copyOf()
        for (index in 0 until RESTART_COUNT) {
            val value = parts.getOrNull(index)?.trim()?.toBooleanStrictOrNull() ?: continue
            result[index] = value
        }
        return result
    }

    /** 保存单个重置开关（索引对应 arrays.restart_config）。 */
    fun setRestartConfig(context: Context, index: Int, value: Boolean) {
        if (index !in 0 until RESTART_COUNT) return
        val current = restartConfig(context)
        current[index] = value
        prefs(context).edit()
            .putString(KEY_RESTART, current.joinToString(",") { it.toString() })
            .apply()
    }
}
