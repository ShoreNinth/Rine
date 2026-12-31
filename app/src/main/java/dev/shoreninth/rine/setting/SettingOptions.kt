package dev.shoreninth.rine.setting

import android.content.Context
import dev.shoreninth.rine.R

/** 设置页用到的固定选项表（口径、底栏样式、首页模块顺序、字体档位等）。 */
object SettingOptions {

    /**
     * 首页封面卡三栏口径（下拉框顺序，取自原版 ConfigEntity.TYPE 的 LinkedHashMap 插入顺序）。
     * 与 [HOME_COLUMN_KEYS] 一一对应：界面显示用这里的名字，配置里存的是原版口径 key。
     */
    val HOME_COLUMNS = arrayOf(
        "今日支出", "今日收入", "今日结余",
        "本周支出", "本周收入", "本周结余",
        "本月支出", "本月收入", "本月结余",
        "本年支出", "本年收入", "本年结余",
        "今日预算", "剩余预算", "剩余日预算",
        "日均支出", "日均收入", "日均结余",
        "净资产", "总资产", "总负债",
        "总支出", "总收入", "总结余"
    )

    /** 下拉框顺序对应的原版 ConfigEntity 口径 key（ConfigEntity.j 的逆映射）。 */
    val HOME_COLUMN_KEYS = intArrayOf(
        0, 1, 2,
        16, 17, 18,
        3, 4, 5,
        6, 7, 8,
        23, 9, 10,
        11, 12, 19,
        13, 14, 15,
        20, 21, 22
    )

    /** 三栏默认口径：本月结余 / 本月收入 / 本月支出（原版 DataConfig 默认值）。 */
    const val HOME_COLUMN_DEFAULT_1 = 5
    const val HOME_COLUMN_DEFAULT_2 = 4
    const val HOME_COLUMN_DEFAULT_3 = 3

    /** 口径 key -> 下拉框下标。 */
    fun homeColumnIndex(key: Int): Int {
        val index = HOME_COLUMN_KEYS.indexOf(key)
        return if (index >= 0) index else HOME_COLUMN_KEYS.indexOf(HOME_COLUMN_DEFAULT_1)
    }

    /** 下拉框下标 -> 口径 key。 */
    fun homeColumnKey(index: Int): Int =
        HOME_COLUMN_KEYS.getOrElse(index.coerceIn(0, HOME_COLUMN_KEYS.size - 1)) { HOME_COLUMN_DEFAULT_1 }

    /** 口径 key -> 显示名。 */
    fun homeColumnName(key: Int): String = HOME_COLUMNS[homeColumnIndex(key)]

    /**
     * 首页内容区模块 type（对应 arrays.setting_home_order 的下标）。
     * 原版 entity/HomeOrderConfig：首页固定 4 个模块 0 明细、2 预算、3 快捷入口、8 日历；
     * 4~7 是图表页的 chartOrder，不属于首页。
     */
    val HOME_ORDER_TYPES = intArrayOf(8, 0, 2, 3)

    /** 原版 HomeOrderConfig.getHomeDefault()：[(8,0),(0,1),(2,2),(3,3)]，即日历 → 明细 → 预算 → 快捷入口。 */
    val HOME_ORDER_DEFAULT = mutableListOf(8, 0, 2, 3)

    /** 字体大小滑块（9 ~ 13，即 0.9f ~ 1.3f）。 */
    fun fontScaleSlider(scale: Float): Int = Math.round(scale * 10f).coerceIn(9, 13)

    fun fontScaleValue(sliderValue: Int): Float = sliderValue.coerceIn(9, 13) / 10f

    /** 档位名（原版 SettingFontScaleActivity.getScaleName）。 */
    fun fontScaleName(scale: Float): String = when (fontScaleSlider(scale)) {
        9 -> "小号"
        11 -> "大号"
        12 -> "超大"
        13 -> "特大"
        else -> "标准"
    }

    /**
     * 解析首页模块顺序。
     * 原版 HomeOrderConfig.isHomeValid：列表非空、size == 4 且包含 type 8（日历卡），
     * 否则整份重置为默认顺序（getHomeDefault）。
     */
    fun parseHomeOrder(raw: String): MutableList<Int> {
        val result = ArrayList<Int>()
        for (part in raw.split(",")) {
            val value = part.trim().toIntOrNull() ?: continue
            if (HOME_ORDER_TYPES.contains(value) && !result.contains(value)) result.add(value)
        }
        if (result.size != HOME_ORDER_TYPES.size || !result.contains(8)) {
            return HOME_ORDER_DEFAULT.toMutableList()
        }
        return result
    }

    fun joinHomeOrder(order: List<Int>): String = order.joinToString(",")

    /** 首页模块名称（type -> 名称，取自 arrays.setting_home_order）。 */
    fun homeOrderName(context: Context, type: Int): String {
        val names = context.resources.getStringArray(R.array.setting_home_order)
        return if (type >= 0 && type < names.size) names[type] else ""
    }

    /** 一周起始日：arrays.week_arr 下标 0=周一 … 6=周日 -> Settings.weekStartDay（1=周一 … 7=周日）。 */
    fun weekStartDayFromIndex(index: Int): Int = index.coerceIn(0, 6) + 1

    fun weekStartIndex(value: Int): Int = (value - 1).coerceIn(0, 6)

    /** 小时文案：20 -> "20:00"。 */
    fun hourLabel(hour: Int): String = String.format(java.util.Locale.US, "%d:00", hour.coerceIn(0, 23))
}
