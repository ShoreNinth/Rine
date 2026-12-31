package dev.shoreninth.rine.voice

import dev.shoreninth.rine.data.entity.DetailEntity
import java.util.Calendar

/** 语音记账解析结果。 */
data class VoiceResult(
    /** 金额（已解析出，> 0 才算成功）。 */
    val amount: Double,
    /** 0 = 支出，1 = 收入。 */
    val detailType: Int,
    /** 剩余文本当备注；解析不出来就是空。 */
    val remark: String?,
    /** 相对今天的天数偏移：0 今天、-1 昨天、-2 前天。 */
    val dayOffset: Int
)

/**
 * 语音记账的中文解析（原版走腾讯云 ASR + 自研解析，这里用系统识别 + 本地解析）。
 *
 * 支持：
 * - 阿拉伯数字与中文数字（"五十"、"一百二"、"两千五"、"1万2"、"1.5"）；
 * - 金额单位（元/块/块钱/千/百/万）；
 * - 收支判定（"收入""收到""工资" vs "花了""买"），默认支出；
 * - 日期（今天/昨天/前天）；
 * - 剩余文本作为备注（先去掉"记一笔""花了"这类口头语）。
 *
 * 解析不出金额时返回 null，调用方回落到普通记账页。
 */
object VoiceParser {

    private val incomeWords = listOf("收入", "收到", "赚了", "进账", "工资", "奖金", "报销到账", "分红", "利息")

    /** 解析前先摘掉的口头语：避免"记一笔"里的"一"被当成金额。 */
    private val prefixFillers = listOf(
        "帮我记一笔", "帮我记", "记一笔账", "记一笔", "记账", "记一下", "新增一笔", "来一笔"
    )

    /** 备注里要去掉的词（含收支动词与日期词）。 */
    private val remarkFillers = incomeWords + listOf(
        "花了", "花费", "消费", "支付", "付了", "买了", "买", "用了", "充了",
        "今天", "昨天", "前天", "早上", "中午", "晚上", "上午", "下午",
        "块钱", "元", "块", "钱", "了", "的", "个"
    )

    private val cnDigit = mapOf(
        '零' to 0, '〇' to 0, '一' to 1, '壹' to 1, '二' to 2, '两' to 2, '贰' to 2, '三' to 3, '叁' to 3,
        '四' to 4, '肆' to 4, '五' to 5, '伍' to 5, '六' to 6, '陆' to 6, '七' to 7, '柒' to 7,
        '八' to 8, '捌' to 8, '九' to 9, '玖' to 9
    )
    private val cnUnit = mapOf('十' to 10, '拾' to 10, '百' to 100, '佰' to 100, '千' to 1000, '仟' to 1000, '万' to 10000)

    fun parse(raw: String?): VoiceResult? {
        val text = normalize(raw) ?: return null

        val detailType = if (incomeWords.any { text.contains(it) }) DetailEntity.TYPE_INCOME
        else DetailEntity.TYPE_SPEEDING

        val dayOffset = when {
            text.contains("前天") -> -2
            text.contains("昨天") -> -1
            else -> 0
        }

        val cleaned = stripPrefixFillers(text)
        val matched = extractAmount(cleaned) ?: return null
        if (matched.first <= 0.0) return null

        return VoiceResult(
            amount = matched.first,
            detailType = detailType,
            remark = extractRemark(cleaned, matched.second),
            dayOffset = dayOffset
        )
    }

    /** 把识别结果套到「今天/昨天/前天」的时间上。 */
    fun resolveTime(dayOffset: Int, now: Long = System.currentTimeMillis()): Long {
        if (dayOffset == 0) return now
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        calendar.add(Calendar.DAY_OF_YEAR, dayOffset)
        return calendar.timeInMillis
    }

    // ---------------- 内部 ----------------

    private fun normalize(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val builder = StringBuilder(text.length)
        text.forEach { ch ->
            builder.append(
                when (ch) {
                    in '０'..'９' -> ('0' + (ch - '０'))
                    '．', '。' -> '.'
                    '，', '、', '；', '：', ' ' -> ""
                    else -> ch.toString()
                }
            )
        }
        return builder.toString()
    }

    private fun stripPrefixFillers(text: String): String {
        var result = text
        prefixFillers.forEach { result = result.replace(it, "") }
        return result
    }

    /** 返回 (金额, 命中的原文片段)。 */
    private fun extractAmount(text: String): Pair<Double, String>? {
        // 1) 阿拉伯数字，支持 "1万2"（=12000）、"3.5"、"1千5"
        Regex("(\\d+(?:\\.\\d+)?)(万|千|百)?(\\d+)?").find(text)?.let { match ->
            val base = match.groupValues[1].toDoubleOrNull() ?: return@let
            val unit = when (match.groupValues[2]) {
                "万" -> 10000.0
                "千" -> 1000.0
                "百" -> 100.0
                else -> 1.0
            }
            val tail = match.groupValues[3]
            val value = if (unit > 1.0 && tail.isNotEmpty()) {
                base * unit + tail.toDouble() * (unit / 10.0)
            } else {
                base * unit
            }
            return value to match.value
        }
        // 2) 中文数字：取最后一个有效结果（"买衣服花了三百五" 里最后一个才是金额）
        val chinese = Regex("[零〇一壹二两贰三叁四肆五伍六陆七柒八捌九玖十拾百佰千仟万]{1,12}")
        var best: Pair<Double, String>? = null
        chinese.findAll(text).forEach { match ->
            val value = cnToNumber(match.value)
            if (value > 0.0) best = value to match.value
        }
        return best
    }

    /** "五十" -> 50、"一百二" -> 120、"两千五" -> 2500、"一万二千" -> 12000。 */
    private fun cnToNumber(text: String): Double {
        var total = 0.0
        var section = 0.0
        var current = 0.0
        var lastUnit = 0.0
        text.forEach { ch ->
            val digit = cnDigit[ch]
            val unit = cnUnit[ch]
            when {
                digit != null -> current = digit.toDouble()
                unit != null -> {
                    if (unit == 10000) {
                        section = (section + current) * unit
                        total += section
                        section = 0.0
                    } else {
                        val base = if (current == 0.0) 1.0 else current
                        section += base * unit
                    }
                    current = 0.0
                    lastUnit = unit.toDouble()
                }
            }
        }
        total += section
        if (current > 0.0) {
            total += if (lastUnit > 1.0 && current < 10.0) current * (lastUnit / 10.0) else current
        }
        return total
    }

    private fun extractRemark(text: String, matched: String): String? {
        var rest = if (matched.isEmpty()) text else text.replace(matched, "")
        remarkFillers.forEach { rest = rest.replace(it, "") }
        rest = rest.trim()
        return rest.ifEmpty { null }
    }
}
