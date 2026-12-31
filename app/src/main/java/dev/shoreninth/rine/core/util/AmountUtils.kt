package dev.shoreninth.rine.core.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat

/**
 * 金额格式化工具。
 * 逻辑与界面显示一致地复刻自原版：普通两位小数、千分位、亿/万缩写。
 */
object AmountUtils {

    /** 两位小数（无千分位），四舍五入。 */
    fun plain(amount: Double): String =
        BigDecimal(amount.toString()).setScale(2, RoundingMode.HALF_UP).toString()

    /** 两位小数（无千分位），超过 1e8 显示「亿」，超过 1e6 显示「万」。 */
    fun compact(amount: Double): String {
        val abs = Math.abs(amount)
        return when {
            abs >= 1.0E8 -> BigDecimal(amount / 1.0E8).setScale(2, RoundingMode.HALF_UP).toString() + "亿"
            abs < 1000000.0 -> BigDecimal(amount).setScale(2, RoundingMode.HALF_UP).toString()
            else -> BigDecimal(amount / 10000.0).setScale(2, RoundingMode.HALF_UP).toString() + "万"
        }
    }

    /** 千分位两位小数。 */
    fun grouped(amount: Double): String {
        val value = BigDecimal(amount.toString()).setScale(2, RoundingMode.HALF_UP).toDouble()
        return DecimalFormat("###,##0.00").format(value)
    }

    /** 千分位 + 亿/万缩写。 */
    fun compactGrouped(amount: Double): String {
        val abs = Math.abs(amount)
        return when {
            abs >= 1.0E8 -> BigDecimal(amount / 1.0E8).setScale(2, RoundingMode.HALF_UP).toString() + "亿"
            abs < 1000000.0 -> grouped(amount)
            else -> BigDecimal(amount / 10000.0).setScale(2, RoundingMode.HALF_UP).toString() + "万"
        }
    }

    /**
     * 明细行金额显示，对应原版 `item_show_micrometer`：
     * 开启 → 千分位（`utils.b.g`），关闭 → 无分隔符（`utils.b.d`）；两者都保留亿/万缩写。
     *
     * 注意：账户页/统计卡/报表在原版里恒用千分位，不要把这个开关的结果传过去。
     */
    fun display(amount: Double, micrometer: Boolean): String =
        if (micrometer) compactGrouped(amount) else compact(amount)

    /** 账目表情/输入显示用：最多两位小数，去掉多余 0。 */
    fun trim(amount: Double): String = DecimalFormat("#############.##").format(amount)

    /** 带货币符号（后缀 code）。 */
    fun withCurrency(text: String, currencyCode: String?): String =
        if (currencyCode.isNullOrEmpty()) text else "$text $currencyCode"

    /** 文件大小。 */
    fun fileSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1048576 -> String.format(java.util.Locale.getDefault(), "%.0f KB", bytes / 1024.0)
        bytes < 1073741824L -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / 1048576.0)
        else -> String.format(java.util.Locale.getDefault(), "%.1f GB", bytes / 1073741824.0)
    }
}
