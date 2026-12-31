package dev.shoreninth.rine.budget.cycle

import android.content.Context
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 周期记账执行器（原版 a4/d 的 case 1 + CycleEntity.l + c3.m）。
 *
 * 行为：给定「当前时间」，把每个到期任务的所有未生成期次补齐为明细，
 * 明细 from = [DetailEntity.FROM_CYCLE]、cycleId = 任务 id。
 */
class CycleExecutor(private val db: AppDatabase) {

    /** 执行结果：生成了多少条明细、更新了多少个任务。 */
    data class Result(val generated: Int, val cycles: Int)

    /** 补齐所有到期任务（幂等：已生成过的期次不会重复生成）。 */
    suspend fun executeDue(now: Long = System.currentTimeMillis()): Result {
        // 「法定工作日」类型的周期要先灌入节假日/调休配置（原版 LegalWorkDayConfig，
        // 本工程读 app_config.legal_work；没有配置时退回周一至周五）
        runCatching { CycleSchedule.setLegalWorkConfig(LegalWorkDay.load(db)) }
        val due = db.cycleDao().listDue(now)
        if (due.isEmpty()) return Result(0, 0)

        val repository = LedgerRepository(db)
        val categoryNames = db.categoryDao().all().associate { it.id to it.name }
        val subCategories = db.subCategoryDao().all().associateBy { it.id }
        val tagNames = db.tagDao().all().associate { it.id to it.name }
        val touchedAccounts = mutableSetOf<Long>()
        var generated = 0
        var changedCycles = 0

        due.forEach { cycle ->
            val template = CycleDetailModel.from(cycle.data)
            if (template == null) {
                cycle.error = true
                cycle.errorMsg = "明细模板解析失败"
                db.cycleDao().update(cycle)
                return@forEach
            }
            var changed = false
            var guard = 0
            while (CycleSchedule.canExecute(cycle, now) && guard < CycleEntity.MAX_GENERATE_PER_RUN) {
                guard++
                val detail = buildDetail(cycle, template, categoryNames, subCategories, tagNames)
                repository.save(detail)
                touchedAccounts.add(detail.accountId)
                cycle.addCount++
                CycleSchedule.advance(cycle)
                generated++
                changed = true
            }
            if (changed) {
                cycle.error = false
                cycle.errorMsg = null
                db.cycleDao().update(cycle)
                changedCycles++
            }
        }

        touchedAccounts.forEach { accountId ->
            if (accountId > 0L) repository.recomputeAccountBalance(accountId)
        }
        return Result(generated, changedCycles)
    }

    /**
     * 提前执行一期（原版「提前执行」）：不改变到期判断，直接按当前时间生成下一期。
     * @return true 表示已生成
     */
    suspend fun executeOnce(cycleId: Long, now: Long = System.currentTimeMillis()): Boolean {
        val cycle = db.cycleDao().find(cycleId) ?: return false
        if (cycle.isPause) return false
        if (CycleSchedule.isFinished(cycle)) return false
        val template = CycleDetailModel.from(cycle.data) ?: return false
        val categoryNames = db.categoryDao().all().associate { it.id to it.name }
        val subCategories = db.subCategoryDao().all().associateBy { it.id }
        val tagNames = db.tagDao().all().associate { it.id to it.name }
        val detail = buildDetail(cycle, template, categoryNames, subCategories, tagNames)
        LedgerRepository(db).save(detail)
        cycle.addCount++
        CycleSchedule.advance(cycle)
        db.cycleDao().update(cycle)
        if (detail.accountId > 0L) LedgerRepository(db).recomputeAccountBalance(detail.accountId)
        return true
    }

    /** 组装一条周期明细。 */
    private fun buildDetail(
        cycle: CycleEntity,
        template: CycleDetailModel,
        categoryNames: Map<Long, String>,
        subCategories: Map<Long, dev.shoreninth.rine.data.entity.SubCategoryEntity>,
        tagNames: Map<Long, String>
    ): DetailEntity {
        val detail = template.toDetail()
        detail.bookId = if (cycle.bookId > 0L) cycle.bookId else detail.bookId
        detail.time = CycleSchedule.occurrenceTime(cycle, template.time)
        detail.from = DetailEntity.FROM_CYCLE
        detail.cycleId = cycle.id
        detail.installment = if (CycleSchedule.isInstallment(cycle)) cycle.addCount + 1 else 0
        detail.isPre = false
        detail.isDelete = false
        detail.lastUpdateTime = System.currentTimeMillis()
        if (cycle.notIncludeSum) detail.isNotInclude = true
        if (detail.accountId <= 0L) detail.accountId = cycle.accountId
        if (detail.currencyAmount == 0.0 && detail.amount != 0.0) detail.currencyAmount = detail.amount
        if (detail.accountAmount == 0.0) detail.accountAmount = detail.currencyAmount

        val sub = subCategories[detail.itemTypeId]
        if (sub != null) {
            detail.itemTypeName = sub.name
            if (sub.categoryId > 0L) {
                detail.typeId = sub.categoryId
                detail.typeName = categoryNames[sub.categoryId]
            }
        }
        if (detail.typeName.isNullOrEmpty()) {
            detail.typeName = categoryNames[detail.typeId]
        }
        val tags = detail.tagIds.mapNotNull { tagNames[it] }
        detail.tagName = if (tags.isEmpty()) null else tags.joinToString(",")
        return detail
    }
}

/**
 * 周期记账的对外入口（供 App / StartupActivity 调用）。
 *
 * 使用建议：
 * - App.onCreate 或 StartupActivity 初始化完成后调用一次 [executeAsync]（启动时执行）；
 * - 监听 ACTION_DATE_CHANGED / ACTION_TIME_CHANGED 的 Receiver 里也调用 [executeAsync]（日期变化时执行）。
 *
 * 实现为 IO 线程的一次性协程，失败静默（不影响启动）。
 */
object CycleScheduler {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** 后台补齐到期周期明细。 */
    @JvmStatic
    fun executeAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                CycleExecutor(AppDatabase.get(appContext)).executeDue()
            } catch (e: Exception) {
                // 执行失败不影响主流程，下次启动会重试
            }
        }
    }

    /** 当前时间是否应该触发一次执行（启动 + 跨天各一次即可，供调用方去重）。 */
    @JvmStatic
    fun todayKey(now: Long = System.currentTimeMillis()): String {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = now
        return String.format(
            java.util.Locale.getDefault(), "%04d-%02d-%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }
}
