package dev.shoreninth.rine.budget.cycle

import dev.shoreninth.rine.data.entity.CycleEntity
import java.util.Calendar

/**
 * 周期任务的时间推进与到期判定（原版 CycleEntity.g / i / l / a / e）。
 *
 * 频率语义（CycleEntity.type）：
 * 0 每天 · 1 每周 · 2 每月 · 3 每季度 · 4 每年 · 5 自定义（每 num 天）·
 * 6 每周一至周五 · 7 法定工作日
 */
object CycleSchedule {

    const val DAY_MS = 24L * 60L * 60L * 1000L

    /** 是否已结束（原版 CycleEntity.i）。 */
    fun isFinished(cycle: CycleEntity): Boolean = when (cycle.endMode) {
        CycleEntity.END_NEVER -> false
        CycleEntity.END_COUNT -> cycle.addCount >= cycle.executeCount
        else -> cycle.nextCreateTime > cycle.endTime
    }

    /** 现在是否可以生成下一笔（原版 CycleEntity.g）。 */
    fun canExecute(cycle: CycleEntity, now: Long): Boolean {
        if (cycle.isPause) return false
        if (cycle.error) return false
        if (now < cycle.startTime) return false
        if (isFinished(cycle)) return false
        if (cycle.nextCreateTime < cycle.startTime) return false
        return now >= cycle.nextCreateTime
    }

    /** 任务是否「分期」类（原版 CycleEntity.f：cycleType 1/2）。 */
    fun isInstallment(cycle: CycleEntity): Boolean =
        cycle.cycleType == CycleEntity.KIND_INSTALLMENT || cycle.cycleType == CycleEntity.KIND_BILL_INSTALLMENT

    /** 频率在 cycle_type 字符串数组中的下标（原版 CycleEntity.d）。 */
    fun frequencyIndex(cycle: CycleEntity): Int = when (cycle.type) {
        CycleEntity.CUSTOM -> 7
        CycleEntity.WORK_DAY -> 5
        CycleEntity.WORK_DAY_LEGAL -> 6
        else -> cycle.type
    }

    /** 推进到下一次生成时间（原版 CycleEntity.l）。 */
    fun advance(cycle: CycleEntity) {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = cycle.nextCreateTime
        when (cycle.type) {
            CycleEntity.EVERY_DAY -> calendar.add(Calendar.DAY_OF_MONTH, 1)
            CycleEntity.EVERY_WEEK -> calendar.add(Calendar.WEEK_OF_YEAR, 1)
            CycleEntity.EVERY_MONTH -> {
                calendar.add(Calendar.MONTH, 1)
                alignDay(calendar, cycle.startTime)
            }
            CycleEntity.EVERY_QUARTER -> {
                calendar.add(Calendar.MONTH, 3)
                alignDay(calendar, cycle.startTime)
            }
            CycleEntity.EVERY_YEAR -> {
                calendar.add(Calendar.YEAR, 1)
                alignDay(calendar, cycle.startTime)
            }
            CycleEntity.WORK_DAY -> {
                do {
                    calendar.add(Calendar.DAY_OF_MONTH, 1)
                } while (isWeekend(calendar))
            }
            CycleEntity.WORK_DAY_LEGAL -> {
                do {
                    calendar.add(Calendar.DAY_OF_MONTH, 1)
                } while (!isLegalWorkDay(calendar))
            }
            else -> calendar.add(Calendar.DAY_OF_MONTH, cycle.num.coerceAtLeast(1))
        }
        cycle.nextCreateTime = calendar.timeInMillis
    }

    /** 把日期对齐到「首笔入账日」的日号（原版 CycleEntity.a）。 */
    fun alignDay(calendar: Calendar, startTime: Long) {
        val start = Calendar.getInstance()
        start.timeInMillis = startTime
        calendar.set(
            Calendar.DAY_OF_MONTH,
            minOf(start.get(Calendar.DAY_OF_MONTH), calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
        )
    }

    /**
     * 本次生成明细的入账时间（原版 a4/d 的时间计算）：
     * - 普通任务：取下次生成时间的日期 + 模板时分（秒/毫秒归零）；
     * - 分期任务首期：连秒/毫秒一起取模板值；其余期：当天 0 点。
     */
    fun occurrenceTime(cycle: CycleEntity, templateTime: Long): Long {
        val base = Calendar.getInstance()
        base.timeInMillis = cycle.nextCreateTime
        val tpl = Calendar.getInstance()
        tpl.timeInMillis = if (templateTime > 0L) templateTime else System.currentTimeMillis()

        if (!isInstallment(cycle)) {
            base.set(Calendar.HOUR_OF_DAY, tpl.get(Calendar.HOUR_OF_DAY))
            base.set(Calendar.MINUTE, tpl.get(Calendar.MINUTE))
            base.set(Calendar.SECOND, 0)
            base.set(Calendar.MILLISECOND, 0)
        } else if (cycle.addCount > 0) {
            base.set(Calendar.HOUR_OF_DAY, 0)
            base.set(Calendar.MINUTE, 0)
            base.set(Calendar.SECOND, 0)
            base.set(Calendar.MILLISECOND, 0)
        } else {
            base.set(Calendar.HOUR_OF_DAY, tpl.get(Calendar.HOUR_OF_DAY))
            base.set(Calendar.MINUTE, tpl.get(Calendar.MINUTE))
            base.set(Calendar.SECOND, tpl.get(Calendar.SECOND))
            base.set(Calendar.MILLISECOND, tpl.get(Calendar.MILLISECOND))
        }
        return base.timeInMillis
    }

    /**
     * 保存时的下次生成时间归一化（原版 CycleEntity.e）：
     * - 新建：nextCreateTime = startTime，若首笔落在周末/法定节假日则顺延；
     * - 编辑：nextCreateTime = startTime 后快速推进到当前时间之后（不补生成）。
     */
    fun normalizeOnSave(cycle: CycleEntity, editMode: Boolean, now: Long) {
        cycle.nextCreateTime = cycle.startTime
        if (!editMode) {
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = cycle.startTime
            when (cycle.type) {
                CycleEntity.WORK_DAY -> if (isWeekend(calendar)) advance(cycle)
                CycleEntity.WORK_DAY_LEGAL -> if (!isLegalWorkDay(calendar)) advance(cycle)
                else -> Unit
            }
            return
        }
        var guard = 0
        while (dueIgnoringPause(cycle, now) && guard < CycleEntity.MAX_GENERATE_PER_RUN) {
            advance(cycle)
            guard++
        }
    }

    /** 到期判定但不看 isPause（原版 CycleEntity.g 不看暂停状态，暂停在执行器里拦截）。 */
    private fun dueIgnoringPause(cycle: CycleEntity, now: Long): Boolean {
        if (cycle.error) return false
        if (now < cycle.startTime) return false
        if (isFinished(cycle)) return false
        if (cycle.nextCreateTime < cycle.startTime) return false
        return now >= cycle.nextCreateTime
    }

    fun isWeekend(calendar: Calendar): Boolean {
        val day = calendar.get(Calendar.DAY_OF_WEEK)
        return day == Calendar.SATURDAY || day == Calendar.SUNDAY
    }

    /** 缓存的法定工作日配置（没有配置时为空，等同「周一至周五」）。 */
    @Volatile
    private var legalWorkConfig: dev.shoreninth.rine.budget.cycle.LegalWorkDay.Config =
        dev.shoreninth.rine.budget.cycle.LegalWorkDay.Config()

    /** 由调度器/编辑页灌入 app_config.legal_work 的内容。 */
    fun setLegalWorkConfig(config: dev.shoreninth.rine.budget.cycle.LegalWorkDay.Config) {
        legalWorkConfig = config
    }

    /**
     * 法定工作日判定（原版 LegalWorkDayConfig.a(Calendar)）。
     *
     * 有 `legal_work` 配置时按「假期 / 调休上班」两个列表判定；
     * 没有配置时退回「周一至周五算工作日」，与原版无配置时的行为一致。
     */
    fun isLegalWorkDay(calendar: Calendar): Boolean =
        dev.shoreninth.rine.budget.cycle.LegalWorkDay.isLegalWorkDay(calendar, legalWorkConfig)

    /** 两个时间相差的天数（按自然日，今天=0）。 */
    fun dayDiff(from: Long, to: Long): Int {
        val a = dev.shoreninth.rine.core.util.DateUtils.dayStart(from)
        val b = dev.shoreninth.rine.core.util.DateUtils.dayStart(to)
        return ((b - a) / DAY_MS).toInt()
    }
}
