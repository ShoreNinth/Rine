package dev.shoreninth.rine.auto.parser

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

/**
 * 页面节点文本工具，对应原版 k0.a 的 q/w/s/t/x/D 与 q2.d 的金额工具。
 *
 * 原版区分得很细，移植时必须保持一致：
 * - [has]        = k0.a.w：列表里有节点的**整串**等于目标
 * - [contains]   = k0.a.q：列表里有节点**包含**目标
 * - [endsWith]   = k0.a.s
 * - [startsWith] = k0.a.t
 */
object PageText {

    /** 原版 k0.a.w */
    fun has(texts: List<String>?, value: String): Boolean =
        texts != null && texts.any { it == value }

    fun notHas(texts: List<String>?, value: String): Boolean = !has(texts, value)

    fun hasAny(texts: List<String>?, vararg values: String): Boolean =
        values.any { has(texts, it) }

    fun hasAll(texts: List<String>?, vararg values: String): Boolean =
        values.all { has(texts, it) }

    /** 原版 k0.a.q */
    fun contains(texts: List<String>?, value: String): Boolean =
        texts != null && texts.any { it.contains(value) }

    fun notContains(texts: List<String>?, value: String): Boolean = !contains(texts, value)

    fun containsAny(texts: List<String>?, vararg values: String): Boolean =
        values.any { contains(texts, it) }

    fun containsAll(texts: List<String>?, vararg values: String): Boolean =
        values.all { contains(texts, it) }

    /** 原版 k0.a.s */
    fun endsWith(texts: List<String>?, value: String): Boolean =
        texts != null && texts.any { it.endsWith(value) }

    /** 原版 k0.a.t */
    fun startsWith(texts: List<String>?, value: String): Boolean =
        texts != null && texts.any { it.startsWith(value) }

    /** 列表里第一个**等于**目标的节点下标，没有返回 -1。 */
    fun indexOf(texts: List<String>?, value: String): Int {
        if (texts == null) return -1
        for (i in texts.indices) if (texts[i] == value) return i
        return -1
    }

    /** 原版 k0.a.x：列表里第一个**包含**目标的节点下标，没有返回 -1。 */
    fun indexContains(texts: List<String>?, value: String): Int {
        if (texts == null) return -1
        for (i in texts.indices) if (texts[i].contains(value)) return i
        return -1
    }

    /** 精确匹配目标后返回下一个节点（自动记账页面普遍是「标签 → 值」结构）。 */
    fun valueAfter(texts: List<String>, label: String): String? {
        val index = indexOf(texts, label)
        if (index < 0 || index + 1 >= texts.size) return null
        return texts[index + 1]
    }

    /** 去掉金额文本里的符号（原版各处手写 replace 的合集）。 */
    fun money(text: String): String = text
        .replace("￥", "")
        .replace("¥", "")
        .replace("元", "")
        .replace(",", "")
        .replace(" ", "")

    /**
     * 从任意文本里抽金额字符串（原版 q2.d.i）。
     *
     * 先找「数字.数字」，找不到再逐字符收集第一个数字块（只允许一个小数点）。
     */
    fun digits(text: String?): String? {
        if (text.isNullOrEmpty()) return null
        val cleaned = text.replace(",", "")
        val matcher = DECIMAL.matcher(cleaned)
        if (matcher.find()) return matcher.group()
        val builder = StringBuilder()
        var hasDot = false
        for (ch in cleaned) {
            if (ch in '0'..'9') {
                builder.append(ch)
            } else if (ch == '.') {
                if (builder.isNotEmpty()) {
                    if (hasDot) break
                    builder.append(ch)
                    hasDot = true
                }
            } else if (builder.isNotEmpty()) {
                break
            }
        }
        var result = builder.toString()
        if (result.endsWith(".")) result = result.substring(0, result.length - 1)
        return result.ifEmpty { null }
    }

    /** 原版 q2.d.B：两位小数。 */
    fun parseAmount(text: String?): Double {
        val raw = digits(text) ?: return 0.0
        return try {
            BigDecimal(raw).setScale(2, RoundingMode.HALF_UP).toDouble()
        } catch (e: Exception) {
            0.0
        }
    }

    /** 原版 q2.d.C：直接 Double.parseDouble，失败为 0。 */
    fun parseDouble(text: String?): Double {
        if (text.isNullOrEmpty()) return 0.0
        return text.toDoubleOrNull() ?: 0.0
    }

    /** 原版 q2.d.A：两位小数四舍五入。 */
    fun round2(value: Double): Double = try {
        BigDecimal(value).setScale(2, RoundingMode.HALF_UP).toDouble()
    } catch (e: Exception) {
        0.0
    }

    /**
     * 整串是否可当金额（原版 a4.e.t）。
     *
     * 原版第二条正则是 `^(-?[1-9]\d*)|0$`，供选项没有分组锚定，实际会放过
     * 以数字开头或以 0 结尾的任意串；这里按「能解析成数字且在限额内」实现，避免误判。
     */
    fun isAmount(text: String?): Boolean {
        if (text.isNullOrEmpty()) return false
        val value = text.toDoubleOrNull() ?: return false
        return Math.abs(value) <= ParserModel.MAX_AMOUNT
    }

    /** 文本归一化：去首尾空白与零宽字符（页面文本常带 ZWSP）。 */
    fun clean(text: String?): String =
        text?.replace(ZWSP, "")?.trim().orEmpty()

    private val DECIMAL = Pattern.compile("[0-9]+[.][0-9]+")

    private const val ZWSP = "\u200b"
}


/**
 * 灵活的日期解析（原版 o1.h.l + cycle.m.l 的组合逻辑）。
 *
 * 支持：yyyy年MM月dd日 HH:mm(:ss)、MM月dd日 HH:mm、yyyy/MM/dd、MM/dd/yyyy、
 * MM/dd HH:mm、HH:mm(:ss)、yyyyMMddHHmm、yyyyMMdd（- 与 . 分隔符等价于 /）。
 *
 * 规则与原版一致：
 * - 没写年份 → 用当前年份；
 * - 解析出来只有日期（时分秒全 0）→ 用 [reference] 的时分秒；
 * - 结果比当前时间晚 1 天以上 → 减一年（跨年场景）。
 */
object AutoDateParser {

    fun parse(text: String?, reference: Long = System.currentTimeMillis()): Long {
        if (text.isNullOrBlank()) return 0L
        // 统一分隔符：日期里的 - 和 . 都按 / 处理，减少格式串
        val raw = text.replace(" ", "")
            .replace("号", "日")
            .replace(",", "")
            .replace(".", "/")
            .replace("-", "/")
        if (raw.isEmpty()) return 0L

        val result = tryPatterns(raw) ?: return 0L
        if (result <= 0L) return 0L

        val calendar = Calendar.getInstance()
        calendar.timeInMillis = result
        if (calendar.get(Calendar.HOUR_OF_DAY) == 0 &&
            calendar.get(Calendar.MINUTE) == 0 &&
            calendar.get(Calendar.SECOND) == 0
        ) {
            val ref = Calendar.getInstance()
            ref.timeInMillis = if (reference > 0L) reference else System.currentTimeMillis()
            calendar.set(Calendar.HOUR_OF_DAY, ref.get(Calendar.HOUR_OF_DAY))
            calendar.set(Calendar.MINUTE, ref.get(Calendar.MINUTE))
            calendar.set(Calendar.SECOND, ref.get(Calendar.SECOND))
        }
        if (calendar.timeInMillis > System.currentTimeMillis() + 86400000L) {
            calendar.add(Calendar.YEAR, -1)
        }
        return calendar.timeInMillis
    }

    private fun tryPatterns(raw: String): Long? {
        val year = Calendar.getInstance().get(Calendar.YEAR)
        val candidates = mutableListOf<Pair<String, String>>()

        when {
            raw.contains("年") -> {
                candidates.add(raw to "yyyy年MM月dd日HH:mm:ss")
                candidates.add(raw to "yyyy年MM月dd日HH:mm")
                candidates.add(raw to "yyyy年MM月dd日HH点mm分ss秒")
                candidates.add(raw to "yyyy年MM月dd日HH点mm分")
                candidates.add(raw to "yyyy年MM月dd日")
                if (!raw.startsWith("20") && raw.indexOf("年") == 2) {
                    candidates.add("20" + raw to "yyyy年MM月dd日HH:mm")
                }
            }
            raw.contains("/") -> {
                val parts = raw.split("/")
                if (parts.size >= 3) {
                    if (parts[0].length == 2 && parts[2].startsWith("20")) {
                        candidates.add(raw to "dd/MM/yyyyHH:mm:ss")
                        candidates.add(raw to "dd/MM/yyyyHH:mm")
                        candidates.add(raw to "dd/MM/yyyy")
                        candidates.add(raw to "MM/dd/yyyyHH:mm:ss")
                        candidates.add(raw to "MM/dd/yyyyHH:mm")
                        candidates.add(raw to "MM/dd/yyyy")
                    } else {
                        candidates.add(raw to "yyyy/MM/ddHH:mm:ss")
                        candidates.add(raw to "yyyy/MM/ddHH:mm")
                        candidates.add(raw to "yyyy/MM/dd")
                        candidates.add(raw to "yyyy/MM/ddHH")
                    }
                } else if (parts.size == 2) {
                    val prefixed = year.toString() + "/" + raw
                    candidates.add(prefixed to "yyyy/MM/ddHH:mm:ss")
                    candidates.add(prefixed to "yyyy/MM/ddHH:mm")
                    candidates.add(prefixed to "yyyy/MM/dd")
                }
            }
            raw.contains(":") -> {
                val prefix = year.toString() + "/" + currentMonthDay()
                candidates.add(prefix + raw to "yyyy/MM/ddHH:mm:ss")
                candidates.add(prefix + raw to "yyyy/MM/ddHH:mm")
            }
            raw.length == 8 && raw.all { it.isDigit() } -> {
                if (raw.startsWith("20")) {
                    candidates.add(raw to "yyyyMMdd")
                } else {
                    candidates.add(year.toString() + raw to "yyyyMMddHHmm")
                }
            }
            raw.length == 12 && raw.all { it.isDigit() } -> {
                candidates.add(raw to "yyyyMMddHHmm")
            }
        }

        for ((value, pattern) in candidates) {
            val parsed = parseWith(value, pattern)
            if (parsed > 0L) return parsed
        }
        return null
    }

    private fun currentMonthDay(): String {
        val calendar = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%02d/%02d",
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    private fun parseWith(value: String, pattern: String): Long {
        return try {
            val format = SimpleDateFormat(pattern, Locale.getDefault())
            format.isLenient = false
            val date: Date = format.parse(value) ?: return 0L
            date.time
        } catch (e: Exception) {
            0L
        }
    }
}
