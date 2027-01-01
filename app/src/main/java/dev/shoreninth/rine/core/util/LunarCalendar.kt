package dev.shoreninth.rine.core.util

import android.content.res.Resources
import dev.shoreninth.rine.R
import java.util.Calendar
import kotlin.math.floor

/**
 * 农历日期与日历标签计算（替代原 haibin calendarview 的农历静态表）。
 *
 * 农历压缩表与换算公式沿用原库实现；节气按通用公式计算（1900–2099）。
 * 日历格子的显示优先级与原「日期.getLunar()」一致：
 * 节气 > 公历节日 > 农历节日 > 农历日（初一显示月名，闰月前缀「闰」）。
 */
object LunarCalendar {

    data class LunarDate(
        val year: Int,
        val month: Int,
        val day: Int,
        val leap: Boolean
    )

    private val LUNAR_YEAR_A = intArrayOf(
        1887, 5780, 5802, 19157, 2742, 50359, 1198, 2646, 46378, 7466, 3412, 30122, 5482, 67949, 2396, 5294, 43597, 6732, 6954, 36181,
        2772, 4954, 18781, 2396, 54427, 5274, 6730, 47781, 5800, 6868, 21210, 4790, 59703, 2350, 5270, 46667, 3402, 3496, 38325, 1388,
        4782, 18735, 2350, 52374, 6804, 7498, 44457, 2906, 1388, 29294, 4700, 63789, 6442, 6804, 56138, 5802, 2772, 38235, 1210, 4698,
        22827, 5418, 63125, 3476, 5802, 43701, 2484, 5302, 27223, 2646, 70954, 7466, 3412, 54698, 5482, 2412, 38062, 5294, 2636, 32038,
        6954, 60245, 2772, 4826, 43357, 2394, 5274, 39501, 6730, 72357, 5800, 5844, 53978, 4790, 2358, 38039, 5270, 87627, 3402, 3496,
        54708, 5484, 4782, 43311, 2350, 3222, 27978, 7498, 68965, 2904, 5484, 45677, 4700, 6444, 39573, 6804, 6986, 19285, 2772, 62811,
        1210, 4698, 47403, 5418, 5780, 38570, 5546, 76469, 2420, 5302, 51799, 2646, 5414, 36501, 3412, 5546, 18869, 2412, 54446, 5276,
        6732, 48422, 6822, 2900, 28010, 4826, 92509, 2394, 5274, 55883, 6730, 6820, 47956, 5812, 2778, 18779, 2358, 62615, 5270, 5450,
        46757, 3492, 5556, 27318, 4718, 67887, 2350, 3222, 52554, 7498, 3428, 38252, 5468, 4700, 31022, 6444, 64149, 6804, 6986, 43861,
        2772, 5338, 35421, 2650, 70955, 5418, 5780, 54954, 5546, 2740, 38074, 5302, 2646, 29991, 3366, 61011, 3412, 5546, 43445, 2412,
        5294, 35406, 6732, 72998, 6820, 6996, 52586, 2778, 2396, 38045, 5274, 6698, 23333, 6820, 64338, 5812, 2746, 43355, 2358, 5270,
        39499, 5450, 79525, 3492, 5548
    )

    private val LUNAR_YEAR_B = intArrayOf(
        1887, 966732, 967231, 967733, 968265, 968766, 969297, 969798, 970298, 970829, 971330, 971830, 972362, 972863, 973395, 973896, 974397, 974928, 975428, 975929,
        976461, 976962, 977462, 977994, 978494, 979026, 979526, 980026, 980558, 981059, 981559, 982091, 982593, 983124, 983624, 984124, 984656, 985157, 985656, 986189,
        986690, 987191, 987722, 988222, 988753, 989254, 989754, 990286, 990788, 991288, 991819, 992319, 992851, 993352, 993851, 994383, 994885, 995385, 995917, 996418,
        996918, 997450, 997949, 998481, 998982, 999483, 1000014, 1000515, 1001016, 1001548, 1002047, 1002578, 1003080, 1003580, 1004111, 1004613, 1005113, 1005645, 1006146, 1006645,
        1007177, 1007678, 1008209, 1008710, 1009211, 1009743, 1010243, 1010743, 1011275, 1011775, 1012306, 1012807, 1013308, 1013840, 1014341, 1014841, 1015373, 1015874, 1016404, 1016905,
        1017405, 1017937, 1018438, 1018939, 1019471, 1019972, 1020471, 1021002, 1021503, 1022035, 1022535, 1023036, 1023568, 1024069, 1024568, 1025100, 1025601, 1026102, 1026633, 1027133,
        1027666, 1028167, 1028666, 1029198, 1029699, 1030199, 1030730, 1031231, 1031763, 1032264, 1032764, 1033296, 1033797, 1034297, 1034828, 1035329, 1035830, 1036362, 1036861, 1037393,
        1037894, 1038394, 1038925, 1039427, 1039927, 1040459, 1040959, 1041491, 1041992, 1042492, 1043023, 1043524, 1044024, 1044556, 1045057, 1045558, 1046090, 1046590, 1047121, 1047622,
        1048122, 1048654, 1049154, 1049655, 1050187, 1050689, 1051219, 1051720, 1052220, 1052751, 1053252, 1053752, 1054284, 1054786, 1055285, 1055817, 1056317, 1056849, 1057349, 1057850,
        1058382, 1058883, 1059383, 1059915, 1060415, 1060947, 1061447, 1061947, 1062479, 1062981, 1063480, 1064012, 1064514, 1065014, 1065545, 1066045, 1066577, 1067078, 1067578, 1068110,
        1068611, 1069112, 1069642, 1070142, 1070674, 1071175, 1071675, 1072207, 1072709, 1073209, 1073740, 1074241, 1074741, 1075273, 1075773, 1076305, 1076807, 1077308, 1077839, 1078340,
        1078840, 1079372, 1079871, 1080403, 1080904
    )

    /** 20 世纪（1900–1999）节气 C 值，顺序：小寒、大寒、立春……冬至。 */
    private val TERM_C20 = doubleArrayOf(
        6.11, 20.84, 4.6295, 19.4599, 6.3826, 21.4155, 5.59, 20.888,
        6.318, 21.86, 6.5, 22.2, 7.928, 23.65, 8.35, 23.95,
        8.44, 23.822, 9.098, 24.218, 8.218, 23.08, 7.9, 22.6
    )

    /** 21 世纪（2000–2099）节气 C 值。 */
    private val TERM_C21 = doubleArrayOf(
        5.4055, 20.12, 3.87, 18.73, 5.63, 20.646, 4.81, 20.1,
        5.52, 21.04, 5.678, 21.37, 7.108, 22.83, 7.5, 23.13,
        7.646, 23.042, 8.318, 23.438, 7.438, 22.36, 7.18, 21.94
    )

    /** 公历转农历。超出压缩表范围时返回 null。 */
    fun fromGregorian(year: Int, month: Int, day: Int): LunarDate? {
        val base = LUNAR_YEAR_B[0]
        var index = year - base
        if (index < 0 || index >= LUNAR_YEAR_B.size || index >= LUNAR_YEAR_A.size) return null
        if (LUNAR_YEAR_B[index] > ((year shl 9) or (month shl 5) or day)) index--
        if (index < 0) return null
        val code = LUNAR_YEAR_B[index]
        val days = dayNumber(year, month, day) -
            dayNumber(bits(code, 12, 9), bits(code, 4, 5), bits(code, 5, 0))
        val mask = LUNAR_YEAR_A[index]
        val leapMonth = bits(mask, 4, 13)
        val lunarYear = index + base
        var remain = days + 1
        var monthIndex = 1
        while (monthIndex <= 13) {
            val length = if (bits(mask, 1, 12 - (monthIndex - 1)) == 1) 30L else 29L
            if (remain <= length) break
            remain -= length
            monthIndex++
        }
        var lunarMonth = monthIndex
        var leap = false
        if (leapMonth != 0 && monthIndex > leapMonth) {
            lunarMonth = monthIndex - 1
            if (monthIndex == leapMonth + 1) leap = true
        }
        return LunarDate(lunarYear, lunarMonth, remain.toInt(), leap)
    }

    /** 当天对应的节气序号（0 = 小寒 … 23 = 冬至），不是节气日返回 -1。 */
    fun solarTermIndex(year: Int, month: Int, day: Int): Int {
        if (year !in 1900..2099 || month !in 1..12) return -1
        val y = year % 100
        val table = if (year >= 2000) TERM_C21 else TERM_C20
        val leapAdjust = if (month <= 2) Math.floorDiv(y - 1, 4) else y / 4
        val start = (month - 1) * 2
        for (term in start..start + 1) {
            val termDay = floor(y * 0.2422 + table[term]).toInt() - leapAdjust
            if (termDay == day) return term
        }
        return -1
    }

    /** 日历格子里显示的农历/节气/节日标签。 */
    fun label(res: Resources, year: Int, month: Int, day: Int): String {
        val term = solarTermIndex(year, month, day)
        if (term >= 0) {
            val names = res.getStringArray(R.array.solar_term)
            names.getOrNull((term + 19) % 24)?.let { return it }
        }
        val solarFestival = matchFixedDate(res.getStringArray(R.array.solar_festival), month, day)
        if (solarFestival != null) return solarFestival
        val lunar = fromGregorian(year, month, day) ?: return day.toString()
        traditionLabel(res, year, month, day, lunar)?.let { return it }
        if (lunar.day == 1) {
            val monthName = res.getStringArray(R.array.lunar_first_of_month)
                .getOrNull(lunar.month - 1).orEmpty()
            return if (lunar.leap) "闰$monthName" else monthName
        }
        return res.getStringArray(R.array.lunar_str).getOrNull(lunar.day - 1).orEmpty()
    }

    private fun traditionLabel(res: Resources, year: Int, month: Int, day: Int, lunar: LunarDate): String? {
        // 除夕：次日即农历正月初一
        if (lunar.month == 12) {
            val next = Calendar.getInstance().apply {
                clear(); set(year, month - 1, day); add(Calendar.DAY_OF_MONTH, 1)
            }
            val nextLunar = fromGregorian(
                next.get(Calendar.YEAR), next.get(Calendar.MONTH) + 1, next.get(Calendar.DAY_OF_MONTH)
            )
            if (nextLunar != null && nextLunar.month == 1 && nextLunar.day == 1 && !nextLunar.leap) {
                return res.getStringArray(R.array.tradition_festival).firstOrNull()
            }
        }
        val items = res.getStringArray(R.array.tradition_festival)
        for (item in items) {
            if (item.length <= 4) continue
            val prefix = item.substring(0, 4)
            if (prefix.all { it.isDigit() } && prefix == mmdd(lunar.month, lunar.day)) {
                return item.substring(4)
            }
        }
        return null
    }

    private fun matchFixedDate(items: Array<String>, month: Int, day: Int): String? {
        val key = mmdd(month, day)
        for (item in items) {
            if (item.length > 4 && item.startsWith(key)) return item.substring(4)
        }
        return null
    }

    private fun mmdd(month: Int, day: Int): String =
        (if (month < 10) "0$month" else month.toString()) + (if (day < 10) "0$day" else day.toString())

    private fun bits(value: Int, count: Int, shift: Int): Int =
        (value and (((1 shl count) - 1) shl shift)) shr shift

    private fun dayNumber(year: Int, month: Int, day: Int): Long {
        val m = (month + 9) % 12
        val y = year - (m / 10)
        return ((day - 1) + (((m * 306) + 5) / 10) + (y / 400) + (((y / 4) + (y * 365)) - (y / 100))).toLong()
    }
}
