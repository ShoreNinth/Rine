package dev.shoreninth.rine.appwidget

import android.content.Context
import androidx.core.content.ContextCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings

/**
 * 小组件可选的统计口径（原版 ConfigEntity.TYPE，顺序与文案都与原版一致）。
 */
object WidgetTypes {

    const val DAY_SPEEDING = 0
    const val DAY_INCOME = 1
    const val DAY_BALANCE = 2
    const val WEEK_SPEEDING = 16
    const val WEEK_INCOME = 17
    const val WEEK_BALANCE = 18
    const val MONTH_SPEEDING = 3
    const val MONTH_INCOME = 4
    const val MONTH_BALANCE = 5
    const val YEAR_SPEEDING = 6
    const val YEAR_INCOME = 7
    const val YEAR_BALANCE = 8
    const val TODAY_BUDGET = 23
    const val BUDGET = 9
    const val BUDGET_DAY = 10
    const val SPEEDING_AVG = 11
    const val INCOME_AVG = 12
    const val BALANCE_AVG = 19
    const val NET_ASSETS = 13
    const val ASSETS = 14
    const val DEBT = 15
    const val SUM_SPEEDING = 20
    const val SUM_INCOME = 21
    const val SUM_BALANCE = 22

    /** 类型 id -> 名称；迭代顺序即数据选择弹窗的顺序。 */
    val map: LinkedHashMap<Int, String> = linkedMapOf(
        DAY_SPEEDING to "今日支出",
        DAY_INCOME to "今日收入",
        DAY_BALANCE to "今日结余",
        WEEK_SPEEDING to "本周支出",
        WEEK_INCOME to "本周收入",
        WEEK_BALANCE to "本周结余",
        MONTH_SPEEDING to "本月支出",
        MONTH_INCOME to "本月收入",
        MONTH_BALANCE to "本月结余",
        YEAR_SPEEDING to "本年支出",
        YEAR_INCOME to "本年收入",
        YEAR_BALANCE to "本年结余",
        TODAY_BUDGET to "今日预算",
        BUDGET to "剩余预算",
        BUDGET_DAY to "剩余日预算",
        SPEEDING_AVG to "日均支出",
        INCOME_AVG to "日均收入",
        BALANCE_AVG to "日均结余",
        NET_ASSETS to "净资产",
        ASSETS to "总资产",
        DEBT to "总负债",
        SUM_SPEEDING to "总支出",
        SUM_INCOME to "总收入",
        SUM_BALANCE to "总结余"
    )

    fun name(type: Int): String = map[type].orEmpty()

    fun namesArray(): Array<String> = map.values.toTypedArray()

    /** 弹窗里的第 index 项对应的类型 id（原版 ConfigEntity.j）。 */
    fun idAt(index: Int): Int = map.keys.elementAtOrNull(index) ?: -1

    /** 类型 id 在弹窗里的下标（原版按顺序查找）。 */
    fun indexOf(type: Int): Int = map.keys.indexOf(type).coerceAtLeast(0)
}

/** 组件外观（原版 ConfigEntity.DataConfig.STYLE_*）。 */
object WidgetStyles {
    const val LIGHT = 0
    const val DARK = 1
    const val AUTO = 2
}

/** 点击组件的行为（原版 ConfigEntity.DataConfig.ACTION_*）。 */
object WidgetActions {
    const val ADD = 0
    const val OPEN_APP = 1
    const val BOTH = 2
}

/**
 * 小组件数据配置（原版 ConfigEntity.DataConfig）。
 *
 * 原版把这份配置序列化后存在 ConfigEntity.voiceMapData 里；本工程用独立的
 * SharedPreferences（见 [WidgetPrefs]）保存同一份数据，读写不需要协程。
 */
data class WidgetConfig(
    /** 左栏统计口径 */
    var a1: Int = WidgetTypes.DAY_SPEEDING,
    /** 中栏统计口径 */
    var a2: Int = WidgetTypes.MONTH_SPEEDING,
    /** 右栏统计口径 */
    var a3: Int = WidgetTypes.MONTH_BALANCE,
    /** 外观：0 浅色 / 1 深色 / 2 跟随系统 */
    var style: Int = WidgetStyles.LIGHT,
    /** 点击行为：0 打开记账页 / 1 打开应用 / 2 左侧应用右侧记账 */
    var action: Int = WidgetActions.ADD,
    /** 收支数据使用红绿配色 */
    var color: Boolean = false,
    /** 背景不透明度（0~100） */
    var alpha: Int = 90,
    /** 2x2 组件高度铺满 */
    var match: Boolean = false,
    /** 指定账本 id；0 = 当前账本 */
    var book: Long = 0L
) {

    val a1Name: String get() = WidgetTypes.name(a1)
    val a2Name: String get() = WidgetTypes.name(a2)
    val a3Name: String get() = WidgetTypes.name(a3)

    /** 未开启红绿配色时的数值颜色（原版 getTextColor()）。 */
    fun textColor(context: Context): Int = ContextCompat.getColor(
        context,
        when (style) {
            WidgetStyles.LIGHT -> R.color.app_widget_text
            WidgetStyles.DARK -> R.color.white_90
            else -> R.color.app_widget_auto_text
        }
    )

    /** 某一栏数值颜色（原版 getTextColor(Context, type)）。 */
    fun textColor(context: Context, type: Int): Int {
        if (color) {
            if (type in EXPENSE_TYPES) return typeColor(context, true)
            if (type in INCOME_TYPES) return typeColor(context, false)
        }
        return textColor(context)
    }

    /** 支出/收入的红绿配色（原版 getRedColor / getGreenColor + 设置里的收支颜色）。 */
    private fun typeColor(context: Context, expense: Boolean): Int {
        val red = ContextCompat.getColor(
            context,
            when (style) {
                WidgetStyles.LIGHT -> R.color.amount_red_light
                WidgetStyles.DARK -> R.color.amount_red_night
                else -> R.color.amount_red
            }
        )
        val green = ContextCompat.getColor(
            context,
            when (style) {
                WidgetStyles.LIGHT -> R.color.amount_green_light
                WidgetStyles.DARK -> R.color.amount_green_night
                else -> R.color.amount_green
            }
        )
        val redMeansExpense = Settings.get(context).amountColorRed
        return if (expense == redMeansExpense) red else green
    }

    companion object {
        /** 支出类口径（原版 getTextColor 里的判断）。 */
        private val EXPENSE_TYPES = intArrayOf(
            WidgetTypes.DAY_SPEEDING,
            WidgetTypes.MONTH_SPEEDING,
            WidgetTypes.YEAR_SPEEDING,
            WidgetTypes.SPEEDING_AVG,
            WidgetTypes.WEEK_SPEEDING,
            WidgetTypes.SUM_SPEEDING
        )

        /** 收入类口径。 */
        private val INCOME_TYPES = intArrayOf(
            WidgetTypes.DAY_INCOME,
            WidgetTypes.MONTH_INCOME,
            WidgetTypes.YEAR_INCOME,
            WidgetTypes.INCOME_AVG,
            WidgetTypes.WEEK_INCOME,
            WidgetTypes.SUM_INCOME
        )
    }
}

/** 小组件配置的持久化（原版 ConfigEntity.s()/l()）。 */
object WidgetPrefs {

    private const val PREFS = "xxjz_app_widget"

    private const val KEY_A1 = "a1"
    private const val KEY_A2 = "a2"
    private const val KEY_A3 = "a3"
    private const val KEY_STYLE = "style"
    private const val KEY_ACTION = "action"
    private const val KEY_COLOR = "color"
    private const val KEY_ALPHA = "alpha"
    private const val KEY_MATCH = "match"
    private const val KEY_BOOK = "book"

    fun load(context: Context): WidgetConfig {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val config = WidgetConfig()
        config.a1 = sp.getInt(KEY_A1, config.a1)
        config.a2 = sp.getInt(KEY_A2, config.a2)
        config.a3 = sp.getInt(KEY_A3, config.a3)
        config.style = sp.getInt(KEY_STYLE, config.style)
        config.action = sp.getInt(KEY_ACTION, config.action)
        config.color = sp.getBoolean(KEY_COLOR, config.color)
        config.alpha = sp.getInt(KEY_ALPHA, config.alpha).coerceIn(0, 100)
        config.match = sp.getBoolean(KEY_MATCH, config.match)
        config.book = sp.getLong(KEY_BOOK, config.book)
        return config
    }

    fun save(context: Context, config: WidgetConfig) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_A1, config.a1)
            .putInt(KEY_A2, config.a2)
            .putInt(KEY_A3, config.a3)
            .putInt(KEY_STYLE, config.style)
            .putInt(KEY_ACTION, config.action)
            .putBoolean(KEY_COLOR, config.color)
            .putInt(KEY_ALPHA, config.alpha.coerceIn(0, 100))
            .putBoolean(KEY_MATCH, config.match)
            .putLong(KEY_BOOK, config.book)
            .apply()
    }
}
