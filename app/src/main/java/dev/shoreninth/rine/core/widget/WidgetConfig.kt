package dev.shoreninth.rine.core.widget

import android.content.Context

/**
 * 控件层用到的全局设置项。
 *
 * 原版这些开关放在混淆类 `x9.d` 里（由 `BaseApplication` 读取 SharedPreferences 后分发）。
 * 本工程由 App.onCreate 从 Settings 回填（useSystemFont / expenseRed / hideAmount），
 * 主题设置页修改时同步更新；控件层只需读这里，避免每次绘制都访问 SharedPreferences。
 */
object WidgetConfig {

    /** 使用系统字体（原版 x9.d.c，"设置-主题-字体"）。 */
    var useSystemFont: Boolean = false

    /** 支出显示红色、收入显示绿色（原版 x9.d.e，"设置-主题-金额颜色"）。默认 true。 */
    var expenseRed: Boolean = true

    /** 按键震动反馈（原版 x9.d.f）。默认 true。 */
    var hapticFeedback: Boolean = true

    /** 金额键盘数字布局倒序（原版 x9.d.B）。默认 false。 */
    var keyboardNumbersDescending: Boolean = false

    /** 金额键盘大尺寸模式（原版 x9.d.D）。默认 false。 */
    var keyboardLargeSize: Boolean = false

    /** 金额键盘默认展开运算符面板（原版 x9.d.C）。默认 false。 */
    var keyboardShowOperatorByDefault: Boolean = false

    /** 隐藏金额（原版 x9.d 隐藏金额开关，桌面 / 列表里用星号代替）。由 App.onCreate 从 Settings 回填。 */
    var hideAmount: Boolean = false

    /** 一次性提示条是否已被用户关闭（原版 x9.d.b(String, boolean) 的 config_key 机制）。 */
    fun isTipDismissed(context: Context, configKey: String): Boolean =
        prefs(context).getBoolean(configKey, false)

    fun setTipDismissed(context: Context, configKey: String, dismissed: Boolean = true) {
        prefs(context).edit().putBoolean(configKey, dismissed).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("xxjz_widget_config", Context.MODE_PRIVATE)
}
