package dev.shoreninth.rine.detail.extra

import android.content.Context
import com.google.gson.Gson
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.budget.cycle.CycleSchedule
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.DetailLinkEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * 分期的每期计划（原版 setting/cycle/vm/InstallmentModel）。
 *
 * [principal] / [fee] 是按「总金额 / 手续费 + 余数计入方式」算出的每期金额（明细币种），
 * [customPrincipal] / [customFee] = -1 表示用户没有自定义（原版 InstallmentModel.e == null）。
 */
data class InstallmentItem(
    var index: Int = 0,
    var time: Long = 0L,
    var principal: Double = 0.0,
    var fee: Double = 0.0,
    var currency: Int = 0,
    var customPrincipal: Double = -1.0,
    var customFee: Double = -1.0
) {
    /** 实际本金（自定义优先）。 */
    val amount: Double get() = if (customPrincipal >= 0.0) customPrincipal else principal

    /** 实际手续费（自定义优先）。 */
    val handlingFee: Double get() = if (customFee >= 0.0) customFee else fee

    val total: Double get() = ExtraRounding.round(amount + handlingFee)

    val hasCustom: Boolean get() = customPrincipal >= 0.0 || customFee >= 0.0
}

/** 每期计划的 JSON 存取（分期创建页 → 分期详情预览页）。 */
internal object InstallmentItemCodec {

    private val gson = Gson()
    private val listType = object : com.google.gson.reflect.TypeToken<List<InstallmentItem>>() {}.type

    fun toJson(list: List<InstallmentItem>): String = gson.toJson(list)

    fun fromJson(json: String?): List<InstallmentItem> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val value: List<InstallmentItem>? = gson.fromJson(json, listType)
            value ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
}

/** 某期的自定义金额（对应原版 CycleEntity.CustomItem）。 */
data class InstallmentCustom(
    var index: Int = 0,
    var amount: Double = 0.0,
    var fee: Double = 0.0
)

/** CycleEntity.customList 的 JSON 内容（原版 CycleEntity.CustomData）。 */
internal data class InstallmentCustomData(var list: List<InstallmentCustom> = emptyList())

/** 分期自定义金额的 JSON 存取（[CycleEntity.customList]）。 */
internal object InstallmentCustomCodec {

    private val gson = Gson()

    fun toJson(list: List<InstallmentCustom>): String? =
        if (list.isEmpty()) null else gson.toJson(InstallmentCustomData(list))

    fun fromJson(json: String?): List<InstallmentCustom> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            gson.fromJson(json, InstallmentCustomData::class.java)?.list ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun toEntities(items: List<InstallmentItem>): List<InstallmentCustom> = items
        .filter { it.hasCustom }
        .map {
            InstallmentCustom(
                index = it.index,
                amount = it.amount,
                fee = it.handlingFee
            )
        }
}

/**
 * 每期金额计算（原版 InstallmentDetailViewModel.genInstallmentDetail 的等价实现）。
 *
 * 规则：
 * - 每期本金 = round(总额 / 期数)，余数按 [CycleEntity.recentType] 计入首期或末期；
 * - recentType 0/1 用「向下取整」，2/3 用「四舍五入」；
 * - 手续费 handleFeeType=0（按月均摊）按同样方式分摊，=1（首期全额）全放首期；
 * - 每期日期 = 首笔入账日 + N 个月，日号对齐首笔入账日（超月天数取月末）。
 */
object InstallmentPlanner {

    const val MAX_COUNT = 360

    fun generate(
        cycle: CycleEntity,
        template: CycleDetailModel?,
        customs: List<InstallmentCustom> = emptyList()
    ): List<InstallmentItem> {
        val count = cycle.executeCount.coerceIn(1, MAX_COUNT)
        val total = template?.currencyAmount ?: 0.0
        val currency = template?.currency ?: 0
        val halfUp = cycle.recentType == CycleEntity.RECENT_TYPE_FIRST_UP ||
            cycle.recentType == CycleEntity.RECENT_TYPE_END_UP
        val per = ExtraRounding.scale(ExtraRounding.perPeriod(total, count), halfUp)
        val rest = ExtraRounding.round(total - per * count)
        var first = per
        var last = per
        if (rest != 0.0) {
            val withRest = ExtraRounding.round(rest + per)
            if (isFirstRecent(cycle.recentType)) {
                first = withRest
                last = per
            } else {
                first = per
                last = withRest
            }
        }

        var feePer = 0.0
        var feeFirst = 0.0
        var feeLast = 0.0
        if (cycle.handleFee > 0.0) {
            if (cycle.handleFeeType == CycleEntity.HANDLE_FEE_TYPE_AVG) {
                feePer = ExtraRounding.scale(ExtraRounding.perPeriod(cycle.handleFee, count), halfUp)
                val feeRest = ExtraRounding.round(cycle.handleFee - feePer * count)
                if (feeRest != 0.0) {
                    val withRest = ExtraRounding.round(feeRest + feePer)
                    if (isFirstRecent(cycle.recentType)) {
                        feeFirst = withRest
                        feeLast = feePer
                    } else {
                        feeFirst = feePer
                        feeLast = withRest
                    }
                } else {
                    feeFirst = feePer
                    feeLast = feePer
                }
            } else {
                feePer = 0.0
                feeFirst = ExtraRounding.round(cycle.handleFee)
                feeLast = 0.0
            }
        }

        val customMap = customs.associateBy { it.index }
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = if (cycle.startTime > 0L) cycle.startTime else System.currentTimeMillis()
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        val result = ArrayList<InstallmentItem>(count)
        for (index in 0 until count) {
            val time = calendar.timeInMillis
            calendar.add(Calendar.MONTH, 1)
            calendar.set(
                Calendar.DAY_OF_MONTH,
                minOf(day, calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
            )
            val principal = when {
                index == 0 -> first
                index == count - 1 -> last
                else -> per
            }
            val fee = when {
                index == 0 -> feeFirst
                index == count - 1 -> feeLast
                else -> feePer
            }
            val custom = customMap[index]
            result.add(
                InstallmentItem(
                    index = index,
                    time = time,
                    principal = ExtraRounding.round(principal),
                    fee = ExtraRounding.round(fee),
                    currency = currency,
                    customPrincipal = custom?.amount ?: -1.0,
                    customFee = custom?.fee ?: -1.0
                )
            )
        }
        return result
    }

    private fun isFirstRecent(recentType: Int): Boolean =
        recentType == CycleEntity.RECENT_TYPE_FIRST || recentType == CycleEntity.RECENT_TYPE_FIRST_UP

    /** 未入账部分的合计（本金 / 手续费），用于「提前结清」。 */
    fun unpaid(items: List<InstallmentItem>, addCount: Int): Pair<Double, Double> {
        var principal = 0.0
        var fee = 0.0
        items.forEachIndexed { index, item ->
            if (index >= addCount) {
                principal += item.amount
                fee += item.handlingFee
            }
        }
        return ExtraRounding.round(principal) to ExtraRounding.round(fee)
    }
}

/**
 * 分期 / 亲情卡的执行器（原版 a4/d case 1）。
 *
 * 与 budget.cycle.CycleExecutor 的差别：分期按「每期金额」生成（本金 + 手续费两条明细），
 * 账单分期金额取负、亲情卡按「重置目标 - 当前余额」生成系统明细。
 *
 * 幂等：生成前会检查该期次是否已经存在（from=3 + cycleId + installment），
 * 所以即使 CycleExecutor 同时运行也不会重复生成。
 */
class CycleExtraRunner(private val db: AppDatabase) {

    /** 补齐所有到期的分期 / 亲情卡任务，返回生成的明细条数。 */
    suspend fun executeDue(now: Long = System.currentTimeMillis()): Int {
        val due = db.cycleDao().listDue(now).filter { isExtraKind(it) }
        if (due.isEmpty()) return 0
        var generated = 0
        val touched = LinkedHashSet<Long>()
        due.forEach { cycle ->
            val template = CycleDetailModel.from(cycle.data)
            if (template == null) {
                cycle.error = true
                cycle.errorMsg = "明细模板解析失败"
                db.cycleDao().update(cycle)
                return@forEach
            }
            val rates = CurrencySnapshot.load(db, ExtraDb.bookCurrency(db, cycle.bookId))
            val customs = InstallmentCustomCodec.fromJson(cycle.customList)
            var guard = 0
            while (CycleSchedule.canExecute(cycle, now) && guard < CycleEntity.MAX_GENERATE_PER_RUN) {
                guard++
                if (existsGenerated(cycle)) {
                    cycle.addCount++
                    CycleSchedule.advance(cycle)
                    db.cycleDao().update(cycle)
                    continue
                }
                val accounts = when (cycle.cycleType) {
                    CycleEntity.KIND_FAMILY -> generateFamily(cycle, template, rates)
                    else -> generateInstallment(cycle, template, customs, rates)
                }
                if (accounts == null) {
                    cycle.error = true
                    cycle.errorMsg = "分期数据错误，请重新设置"
                    db.cycleDao().update(cycle)
                    break
                }
                touched.addAll(accounts)
                cycle.addCount++
                CycleSchedule.advance(cycle)
                cycle.error = false
                cycle.errorMsg = null
                db.cycleDao().update(cycle)
                generated++
            }
        }
        ExtraDb.recompute(db, touched)
        return generated
    }

    /** 该期次是否已经生成过（避免与 budget.cycle.CycleExecutor 重复）。 */
    private suspend fun existsGenerated(cycle: CycleEntity): Boolean {
        if (cycle.bookId <= 0L) return false
        val list = db.detailDao().listRange(cycle.bookId, 0L, Long.MAX_VALUE)
        return list.any { detail ->
            if (detail.isDelete || detail.from != DetailEntity.FROM_CYCLE || detail.cycleId != cycle.id) {
                return@any false
            }
            if (cycle.cycleType == CycleEntity.KIND_FAMILY) {
                detail.time == cycle.nextCreateTime
            } else {
                detail.installment == cycle.addCount + 1
            }
        }
    }

    /** 生成一期分期明细（本金 + 手续费），返回受影响的账户 id。 */
    private suspend fun generateInstallment(
        cycle: CycleEntity,
        template: CycleDetailModel,
        customs: List<InstallmentCustom>,
        rates: CurrencySnapshot
    ): List<Long>? {
        val items = InstallmentPlanner.generate(cycle, template, customs)
        val index = cycle.addCount
        if (index >= items.size) return null
        val item = items[index]
        val accounts = ArrayList<Long>(2)
        val bill = cycle.cycleType == CycleEntity.KIND_BILL_INSTALLMENT
        val label = if (bill) "账单分期" else "消费分期"
        val installment = index + 1
        val principal = item.amount
        var principalDetail: DetailEntity? = null
        if (principal > 0.0) {
            val detail = template.toDetail()
            detail.bookId = if (cycle.bookId > 0L) cycle.bookId else detail.bookId
            detail.from = DetailEntity.FROM_CYCLE
            detail.cycleId = cycle.id
            detail.installment = installment
            detail.time = CycleSchedule.occurrenceTime(cycle, template.time)
            detail.isDelete = false
            detail.isPre = false
            detail.isNotInclude = cycle.notIncludeSum
            detail.preferentialAmount = if (index == 0) template.preferentialAmount else 0.0
            if (detail.accountId <= 0L) detail.accountId = cycle.accountId
            ExtraDetail.setCurrencyAmount(
                detail, if (bill) -principal else principal, template.currency, rates
            )
            val accountCurrency = db.accountDao().find(detail.accountId)?.currency ?: rates.bookCurrency
            ExtraDetail.applyAccountAmount(detail, accountCurrency, rates)
            detail.remark = installmentRemark(
                installPrefix(label, installment, cycle.executeCount, bill), detail.remark
            )
            ExtraDb.fillNames(db, detail)
            detail.id = db.detailDao().insert(detail)
            accounts.add(detail.accountId)
            principalDetail = detail
        }
        val fee = item.handlingFee
        val principalEntity = principalDetail
        if (fee > 0.0 && principalEntity != null) {
            createFeeDetail(
                principalEntity,
                cycle,
                fee,
                installPrefix(label, installment, cycle.executeCount, bill) + " 手续费入账",
                rates,
                link = !bill
            )
            accounts.add(principalEntity.accountId)
        }
        return accounts
    }

    /** 生成一期亲情卡余额重置明细（系统明细，差额 = 目标金额 - 当前余额）。 */
    private suspend fun generateFamily(
        cycle: CycleEntity,
        template: CycleDetailModel,
        rates: CurrencySnapshot
    ): List<Long>? {
        val accountId = if (template.accountId > 0L) template.accountId else cycle.accountId
        if (accountId <= 0L) return null
        val account = db.accountDao().find(accountId) ?: return null
        val repository = LedgerRepository(db)
        repository.recomputeAccountBalance(accountId)
        val current = db.accountDao().find(accountId)?.balance ?: 0.0
        val target = template.currencyAmount
        val diff = ExtraRounding.round(target - current)
        if (diff == 0.0) return emptyList()
        val detail = DetailEntity()
        detail.bookId = if (cycle.bookId > 0L) cycle.bookId else template.bookId
        detail.detailType = DetailEntity.TYPE_SYSTEM
        detail.accountId = accountId
        detail.time = cycle.nextCreateTime
        detail.remark = "余额自动重置"
        detail.currency = if (template.currency != 0) template.currency else account.currency
        detail.currencyAmount = diff
        detail.amount = rates.toBook(diff, detail.currency)
        detail.baseCurrency = rates.bookCurrency
        detail.baseCurrencyAmount = detail.amount
        detail.accountAmount = diff
        detail.accountAmount2 = diff
        detail.itemTypeName = "余额变更"
        detail.typeName = template.typeId.takeIf { it > 0L }?.let { db.categoryDao().find(it)?.name }
        detail.from = DetailEntity.FROM_CYCLE
        detail.cycleId = cycle.id
        detail.lastUpdateTime = System.currentTimeMillis()
        ExtraDb.fillNames(db, detail)
        if (detail.itemTypeId <= 0L) detail.itemTypeName = "余额变更"
        db.detailDao().insert(detail)
        return listOf(accountId)
    }

    /** 生成一条手续费明细（原版 setting/cycle/m.x）。 */
    private suspend fun createFeeDetail(
        principalDetail: DetailEntity,
        cycle: CycleEntity,
        fee: Double,
        remark: String,
        rates: CurrencySnapshot,
        link: Boolean
    ) {
        var linkId = principalDetail.linkId
        if (link && linkId <= 0L) {
            linkId = db.detailLinkDao().insert(DetailLinkEntity(name = LINK_FEE))
            principalDetail.linkId = linkId
            if (principalDetail.id > 0L) db.detailDao().update(principalDetail)
        }
        val detail = DetailEntity()
        detail.bookId = principalDetail.bookId
        detail.detailType = DetailEntity.TYPE_SPEEDING
        detail.accountId = principalDetail.accountId
        detail.time = principalDetail.time
        detail.remark = remark
        detail.from = DetailEntity.FROM_CYCLE
        detail.cycleId = cycle.id
        detail.installment = principalDetail.installment
        detail.linkId = if (link) linkId else 0L
        detail.currencyRate = MARK_FEE
        val feeSub = db.subCategoryDao().all()
            .firstOrNull { it.detailType == DetailEntity.TYPE_SPEEDING && it.name == FEE_ITEM_NAME }
        if (feeSub != null) {
            detail.typeId = feeSub.categoryId
            detail.itemTypeId = feeSub.id
            detail.typeName = db.categoryDao().find(feeSub.categoryId)?.name
            detail.itemTypeName = feeSub.name
        } else {
            detail.typeId = principalDetail.typeId
            detail.itemTypeId = principalDetail.itemTypeId
            detail.typeName = principalDetail.typeName
            detail.itemTypeName = FEE_ITEM_NAME
        }
        ExtraDetail.setCurrencyAmount(detail, fee, principalDetail.currency, rates)
        val accountCurrency = db.accountDao().find(detail.accountId)?.currency ?: rates.bookCurrency
        ExtraDetail.applyAccountAmount(detail, accountCurrency, rates)
        detail.lastUpdateTime = System.currentTimeMillis()
        db.detailDao().insert(detail)
    }

    // ---------------- 任务保存 / 提前结清 ----------------

    /** 保存分期 / 亲情卡任务（写 data + customList + nextCreateTime，并落库）。 */
    suspend fun saveCycle(
        cycle: CycleEntity,
        template: CycleDetailModel,
        editMode: Boolean,
        customs: List<InstallmentCustom> = emptyList(),
        now: Long = System.currentTimeMillis()
    ): Long {
        cycle.data = template.toJson()
        cycle.customList = InstallmentCustomCodec.toJson(customs)
        if (cycle.bookId <= 0L) cycle.bookId = template.bookId
        if (template.accountId > 0L) cycle.accountId = template.accountId
        cycle.error = false
        cycle.errorMsg = null
        normalizeNextCreateTime(cycle, editMode, now)
        if (cycle.id == 0L) {
            if (cycle.order == 0L) cycle.order = now
            cycle.id = db.cycleDao().insert(cycle)
        } else {
            db.cycleDao().update(cycle)
        }
        return cycle.id
    }

    /**
     * 下次生成时间归一化（原版 CycleEntity.e）：
     * 新建分期按「已执行期数」推进；编辑态推进到当前时间之后；普通 / 亲情卡按借贷工作日顺延。
     */
    private fun normalizeNextCreateTime(cycle: CycleEntity, editMode: Boolean, now: Long) {
        cycle.nextCreateTime = cycle.startTime
        if (cycle.cycleType == CycleEntity.KIND_INSTALLMENT && !editMode) {
            var guard = 0
            while (guard < cycle.addCount && guard < CycleEntity.MAX_GENERATE_PER_RUN) {
                CycleSchedule.advance(cycle)
                guard++
            }
            return
        }
        if (!editMode) {
            val calendar = Calendar.getInstance()
            calendar.timeInMillis = cycle.startTime
            when (cycle.type) {
                CycleEntity.WORK_DAY -> if (CycleSchedule.isWeekend(calendar)) CycleSchedule.advance(cycle)
                CycleEntity.WORK_DAY_LEGAL ->
                    if (!CycleSchedule.isLegalWorkDay(calendar)) CycleSchedule.advance(cycle)
                else -> Unit
            }
            return
        }
        var guard = 0
        while (guard < CycleEntity.MAX_GENERATE_PER_RUN &&
            now >= cycle.nextCreateTime &&
            !CycleSchedule.isFinished(cycle)
        ) {
            CycleSchedule.advance(cycle)
            guard++
        }
    }

    /** 提前结清（原版 InstallmentDetailViewModel.repay）：把未入账本金 / 手续费一次性入账。 */
    suspend fun repay(cycleId: Long, now: Long = System.currentTimeMillis()): Boolean {
        val cycle = db.cycleDao().find(cycleId) ?: return false
        val template = CycleDetailModel.from(cycle.data) ?: return false
        val items = InstallmentPlanner.generate(
            cycle, template, InstallmentCustomCodec.fromJson(cycle.customList)
        )
        val (principal, fee) = InstallmentPlanner.unpaid(items, cycle.addCount)
        val rates = CurrencySnapshot.load(db, ExtraDb.bookCurrency(db, cycle.bookId))
        val bill = cycle.cycleType == CycleEntity.KIND_BILL_INSTALLMENT
        val label = if (bill) "账单分期" else "消费分期"
        val touched = ArrayList<Long>(2)
        if (principal > 0.0) {
            val detail = template.toDetail()
            detail.bookId = if (cycle.bookId > 0L) cycle.bookId else detail.bookId
            detail.from = DetailEntity.FROM_CYCLE
            detail.cycleId = cycle.id
            detail.installment = cycle.addCount + 1
            detail.time = now
            detail.preferentialAmount = 0.0
            detail.isDelete = false
            if (detail.accountId <= 0L) detail.accountId = cycle.accountId
            ExtraDetail.setCurrencyAmount(detail, if (bill) -principal else principal, template.currency, rates)
            val accountCurrency = db.accountDao().find(detail.accountId)?.currency ?: rates.bookCurrency
            ExtraDetail.applyAccountAmount(detail, accountCurrency, rates)
            val prefix = "[分期提前结清] " + label + "本金入账"
            detail.remark = installmentRemark(prefix, detail.remark)
            ExtraDb.fillNames(db, detail)
            db.detailDao().insert(detail)
            touched.add(detail.accountId)
            if (fee > 0.0) {
                createFeeDetail(
                    detail, cycle, fee, "[分期提前结清] " + label + "手续费入账", rates, link = !bill
                )
            }
        } else if (fee > 0.0) {
            val shell = template.toDetail()
            shell.bookId = if (cycle.bookId > 0L) cycle.bookId else shell.bookId
            shell.accountId = if (shell.accountId > 0L) shell.accountId else cycle.accountId
            shell.time = now
            createFeeDetail(
                shell, cycle, fee, "[分期提前结清] " + label + "手续费入账", rates, link = false
            )
            touched.add(shell.accountId)
        }
        cycle.addCount = cycle.executeCount
        db.cycleDao().update(cycle)
        ExtraDb.recompute(db, touched)
        return true
    }

    /** 删除任务时同步删除它生成的明细（原版「同步删除已生成的明细」）。 */
    suspend fun deleteGenerated(cycleId: Long, bookId: Long) {
        if (cycleId <= 0L || bookId <= 0L) return
        val now = System.currentTimeMillis()
        val touched = LinkedHashSet<Long>()
        db.detailDao().listRange(bookId, 0L, Long.MAX_VALUE).forEach { detail ->
            if (!detail.isDelete && detail.cycleId == cycleId) {
                db.detailDao().softDelete(detail.id, now)
                touched.add(detail.accountId)
            }
        }
        ExtraDb.recompute(db, touched)
    }

    /** 删除任务（可选同步删除已生成明细）。 */
    suspend fun deleteCycle(cycle: CycleEntity, deleteDetails: Boolean) {
        if (deleteDetails) deleteGenerated(cycle.id, cycle.bookId)
        db.cycleDao().delete(cycle.id)
    }

    private fun isExtraKind(cycle: CycleEntity): Boolean =
        cycle.cycleType == CycleEntity.KIND_INSTALLMENT ||
            cycle.cycleType == CycleEntity.KIND_BILL_INSTALLMENT ||
            cycle.cycleType == CycleEntity.KIND_FAMILY

    private fun installPrefix(label: String, installment: Int, total: Int, bill: Boolean): String =
        "[分期" + installment + "/" + total + "] " + label + "本金入账"

    private fun installmentRemark(prefix: String, remark: String?): String =
        if (remark.isNullOrBlank()) prefix else prefix + " " + remark

    companion object {
        /** 手续费明细标记（原版 currencyRate = -1）。 */
        const val MARK_FEE = -1f

        const val FEE_ITEM_NAME = "手续费"
        const val LINK_FEE = "关联明细"
    }
}

/**
 * 后台补齐到期分期 / 亲情卡的入口。
 *
 * 建议在 App 启动与跨天时调用（与 budget.cycle.CycleScheduler.executeAsync 并列调用即可，
 * 本执行器自带幂等判断，不会重复生成）。
 */
object CycleExtraScheduler {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @JvmStatic
    fun executeAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                CycleExtraRunner(AppDatabase.get(appContext)).executeDue()
            } catch (e: Exception) {
                // 执行失败不影响主流程，下次启动会重试
            }
        }
    }
}
