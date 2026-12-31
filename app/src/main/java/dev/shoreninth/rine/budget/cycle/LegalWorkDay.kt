package dev.shoreninth.rine.budget.cycle

import dev.shoreninth.rine.data.AppDatabase
import org.json.JSONObject
import java.util.Calendar

/**
 * 法定节假日与调休上班日（原版 `setting/cycle/vm/LegalWorkDayConfig`）。
 *
 * 原版从服务端下发 / 本地缓存读取：`com.cxincx.xxjz.utils.a.b(LegalWorkDayConfig.class, d3.b.c("legal_work"))`，
 * JSON 形如 `{"holiday":["2026-01-01","2026-02-17"],"work":["2026-02-14"]}`
 * （假期列表 + 调休上班列表，日期都是 `yyyy-MM-dd`）。
 *
 * 本工程没有那条下发链路，改成读 `app_config.legal_work`：
 * - 有数据时按原版规则判定（周末且不在 work 列表 → 非工作日；工作日且不在 holiday 列表 → 工作日）；
 * - 没有数据时退回「周一至周五算工作日」，与原版在无配置时的行为一致。
 *
 * 日历页用 [tags] 给日期画「休 / 班」角标，周期记账用 [isLegalWorkDay] 决定跳过哪些日子。
 */
object LegalWorkDay {

    const val CONFIG_KEY = "legal_work"

    /** 解析结果：假期日期集合 + 调休上班日期集合（都是 yyyy-MM-dd）。 */
    data class Config(
        val holiday: Set<String> = emptySet(),
        val work: Set<String> = emptySet()
    ) {
        val isEmpty: Boolean get() = holiday.isEmpty() && work.isEmpty()
    }

    private val FORMAT = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

    fun keyOf(time: Long): String = FORMAT.format(java.util.Date(time))

    /** 读配置；没有配置或解析失败返回空配置。 */
    suspend fun load(db: AppDatabase): Config {
        val raw = try {
            db.appConfigDao().get(CONFIG_KEY)
        } catch (e: Exception) {
            null
        }
        if (raw.isNullOrBlank()) return Config()
        return try {
            val json = JSONObject(raw)
            Config(
                holiday = parseDates(json.optJSONArray("holiday")),
                work = parseDates(json.optJSONArray("work"))
            )
        } catch (e: Exception) {
            Config()
        }
    }

    private fun parseDates(array: org.json.JSONArray?): Set<String> {
        if (array == null) return emptySet()
        val result = HashSet<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.optString(i).trim()
            if (value.isNotEmpty()) result.add(value)
        }
        return result
    }

    /**
     * 某天是否是「法定工作日」（原版 LegalWorkDayConfig.a(Calendar)）：
     * 周末默认不算，但出现在 work 列表里的算；周中默认算，但出现在 holiday 列表里的不算。
     */
    fun isLegalWorkDay(calendar: Calendar, config: Config = Config()): Boolean {
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val key = keyOf(calendar.timeInMillis)
        val weekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
        return if (weekend) {
            config.work.contains(key)
        } else {
            !config.holiday.contains(key)
        }
    }

    /**
     * 日历格的角标：`"休"` = 法定节假日，`"班"` = 调休上班，空 = 普通日子。
     * 只在配置里明确列出的日子才画角标（与原版一致：没数据就什么都不画）。
     */
    fun tags(time: Long, config: Config): String {
        val key = keyOf(time)
        return when {
            config.holiday.contains(key) -> "休"
            config.work.contains(key) -> "班"
            else -> ""
        }
    }
}
