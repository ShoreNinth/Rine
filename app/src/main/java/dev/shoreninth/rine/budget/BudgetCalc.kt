package dev.shoreninth.rine.budget

import dev.shoreninth.rine.data.entity.BudgetItemEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/** 预算计算（复刻原版 BudgetItemEntity.d() / c3.q.i 的口径）。 */
object BudgetCalc {

    /** 结余目标 tab 的 detailType 常量（0 支出 / 1 收入 / 2 结余）。 */
    const val DETAIL_TYPE_BALANCE = 2

    /** 两位小数（HALF_UP），对齐原版 q2.d.A。 */
    fun round(value: Double): Double =
        BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP).toDouble()

    /**
     * 总额度（原版 BudgetItemEntity.d()）：
     * amount + carryOverAmount + 本期转账（isRepeat 时 transferValidTime 未过期才计入）。
     */
    fun totalOf(item: BudgetItemEntity, now: Long = System.currentTimeMillis()): Double {
        val transfer = if (!item.isRepeat || now <= item.transferValidTime) round(item.transferAmount) else 0.0
        return round(item.amount + item.carryOverAmount + transfer)
    }

    /**
     * 进度 0..100，对齐原版 kotlin/collections/z.java:464/479-501 与
     * main/budget/BudgetDetailActivity.java:153-205：
     * - 支出/收入：总额 > 0 时 used/total*100，总额 <= 0 时 100；
     * - 结余：总额 == 0 时 used > 0 ? 100 : 0；总额 > 0 时 used/total*100；
     *   总额 < 0 时 (-used)/(-total)*100。
     * 均向上取整（原版 Math.ceil）。
     */
    fun progressOf(used: Double, total: Double, detailType: Int = 0): Int {
        val progress = when {
            detailType != DETAIL_TYPE_BALANCE -> if (total > 0.0) used / total * 100.0 else 100.0
            total > 0.0 -> used / total * 100.0
            total == 0.0 -> if (used > 0.0) 100.0 else 0.0
            else -> -used / -total * 100.0
        }
        return kotlin.math.ceil(progress).toInt().coerceIn(0, 100)
    }

    /**
     * 命中预算的明细合计（原版 c3.q.i / q.h）：
     * - 排除已删除、预记账、非本预算 detailType、报销状态非 0、需报销的明细；
     * - itemTypes / accounts / shops / tags / members 作为过滤条件，非空才生效；
     * - 单项金额取 amount - refundAmount；
     * - detailType == 2（结余目标）时为「收入 - 支出」。
     */
    fun speedingOf(
        details: List<DetailEntity>,
        item: BudgetItemEntity,
        start: Long,
        end: Long
    ): Double {
        if (item.detailType == DETAIL_TYPE_BALANCE) {
            val income = sumOf(details, item, start, end, DetailEntity.TYPE_INCOME)
            val speeding = sumOf(details, item, start, end, DetailEntity.TYPE_SPEEDING)
            return round(income - speeding)
        }
        return sumOf(details, item, start, end, item.detailType)
    }

    private fun sumOf(
        details: List<DetailEntity>,
        item: BudgetItemEntity,
        start: Long,
        end: Long,
        detailType: Int
    ): Double {
        var sum = 0.0
        details.forEach { detail ->
            if (detail.isDelete || detail.isPre) return@forEach
            if (detail.detailType != detailType) return@forEach
            if (detail.bx != DetailEntity.BX_NONE || detail.isReimbursement) return@forEach
            if (detail.time < start || detail.time >= end) return@forEach
            if (item.itemTypes.isNotEmpty() && detail.itemTypeId !in item.itemTypes) return@forEach
            if (item.accounts.isNotEmpty() && detail.accountId !in item.accounts) return@forEach
            if (item.shops.isNotEmpty() && detail.shopId !in item.shops) return@forEach
            if (item.tags.isNotEmpty() && detail.tagIds.none { it in item.tags }) return@forEach
            val base = detail.amount - detail.refundAmount
            if (item.members.isNotEmpty()) {
                // 原版 c3.q.h：命中成员时按「成员分摊额」累加，而不是按占比折算整条金额
                var hit = 0.0
                var matched = false
                memberSharesOf(detail).forEach { (memberId, share) ->
                    if (memberId in item.members) {
                        hit += share
                        matched = true
                    }
                }
                if (!matched) return@forEach
                sum += hit
            } else {
                sum += base
            }
        }
        return round(sum)
    }

    /**
     * 明细的成员分摊额（本位币），对齐原版 f1.b.t(DetailEntity, true)：
     * - 有 memberAmount（{"Data":[{"memberId":..,"amount":..}]}）时按其 amount 折算；
     * - 没有时把「金额 - 已退款」平均分摊，余数归第一个成员。
     */
    fun memberSharesOf(detail: DetailEntity): Map<Long, Double> {
        // 原版 f1.b.t：members 为空时也会补上默认角色再算分摊；本工程在保存时就把默认角色写进
        // memberIds（DetailCreateActivity.saveInternal），历史数据若仍为空则无从判定归属，返回空表。
        if (detail.memberIds.isEmpty()) return emptyMap()
        val shares = LinkedHashMap<Long, Double>()
        val items = parseMemberAmount(detail.memberAmount)
        if (items.isNotEmpty()) {
            // memberAmount 里存的是明细原币金额，原版 c.a(amount, currency) 折算成本位币
            val rate = if (detail.currency != 0 && detail.currencyRate > 0f) detail.currencyRate.toDouble() else 1.0
            items.forEach { (memberId, amount) ->
                if (memberId in detail.memberIds) shares[memberId] = amount * rate
            }
            return shares
        }
        val count = detail.memberIds.size
        if (count <= 0) return shares
        val base = detail.amount - detail.refundAmount
        val average = round(base / count)
        detail.memberIds.forEachIndexed { index, memberId ->
            shares[memberId] = if (index == 0) round(base - average * (count - 1)) else average
        }
        return shares
    }

    /**
     * 把 `DetailEntity.memberAmount` 的 JSON 解析成 memberId → 原币金额
     * （原版 DetailEntity.E() 的反向操作，记一笔编辑态回填用）。
     *
     * @param onlyCustom 为 true 时只返回 custom=true 的角色（原版 MemberEntity.isCustomAmount）。
     *   JSON 里没有 custom 字段的历史数据，退回返回全部角色。
     */
    fun memberAmountsOf(json: String?, onlyCustom: Boolean = false): Map<Long, Double> {
        val items = parseMemberAmountItems(json)
        val custom = items.filter { it.third }
        val source = if (onlyCustom && custom.isNotEmpty()) custom else items
        val map = LinkedHashMap<Long, Double>()
        source.forEach { (memberId, amount, _) -> map[memberId] = amount }
        return map
    }

    /**
     * 把 memberId → 原币金额序列化成原版 memberAmount 格式
     * `{"Data":[{"memberId":123,"amount":45.6,"custom":true}]}`（原版 DetailEntity.E()
     * 会写入全部角色，并用 custom 标记哪些是用户自定义的）。
     * 空表返回 null（原版只有多角色且有人自定义金额时才写该字段）。
     *
     * @param customIds 用户自定义（isCustomAmount）的角色，默认全部
     */
    fun encodeMemberAmount(
        amounts: Map<Long, Double>,
        customIds: Set<Long> = amounts.keys
    ): String? {
        if (amounts.isEmpty()) return null
        val data = org.json.JSONArray()
        amounts.forEach { (memberId, amount) ->
            if (memberId <= 0L) return@forEach
            val item = JSONObject()
            item.put("memberId", memberId)
            item.put("amount", round(amount))
            item.put("custom", memberId in customIds)
            data.put(item)
        }
        if (data.length() == 0) return null
        val root = JSONObject()
        root.put("Data", data)
        return root.toString()
    }

    /**
     * 计算多角色分摊金额（原版 MemberManageViewModel.updateMemberAmount :219-272）：
     * 用户显式指定过的角色保持该金额，其余角色平均分剩余金额，余数给第一个未指定角色；
     * 单份 ≤ 0.009 记 0；剩余为负（自定义合计超了）时未指定角色记 0。
     *
     * @param memberIds 已选角色（按展示顺序）
     * @param explicit  用户自定义的 memberId → 明细币种金额
     * @param total     目标合计（明细币种「金额 - 退款」）
     */
    fun allocateMemberAmounts(
        memberIds: List<Long>,
        explicit: Map<Long, Double>,
        total: Double
    ): LinkedHashMap<Long, Double> {
        val ids = memberIds.distinct()
        val result = LinkedHashMap<Long, Double>()
        var customSum = 0.0
        ids.forEach { id ->
            explicit[id]?.let { value ->
                val rounded = round(value)
                result[id] = rounded
                customSum += rounded
            }
        }
        val rest = ids.filter { it !in result }
        if (rest.isNotEmpty()) {
            val remaining = round(total - customSum)
            if (remaining < 0.0 || kotlin.math.abs(remaining / rest.size) <= 0.009) {
                rest.forEach { result[it] = 0.0 }
            } else {
                val per = round(remaining / rest.size)
                rest.forEachIndexed { index, id ->
                    result[id] = if (index == 0) round(remaining - per * (rest.size - 1)) else per
                }
            }
        }
        val ordered = LinkedHashMap<Long, Double>()
        ids.forEach { id -> result[id]?.let { ordered[id] = it } }
        return ordered
    }

    private fun parseMemberAmount(json: String?): List<Pair<Long, Double>> =
        parseMemberAmountItems(json).map { (memberId, amount, _) -> memberId to amount }

    /** 解析 memberAmount JSON，保留原版 `custom` 标记（老数据没有该字段时按 false）。 */
    private fun parseMemberAmountItems(json: String?): List<Triple<Long, Double, Boolean>> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val root = JSONObject(json)
            val array = root.optJSONArray("Data") ?: root.optJSONArray("data") ?: return emptyList()
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val memberId = item.optLong("memberId", 0L)
                if (memberId <= 0L) {
                    null
                } else {
                    Triple(memberId, item.optDouble("amount", 0.0), item.optBoolean("custom", false))
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** 单个条目的展示数据（已用金额从明细算）。 */
    fun summaryOf(
        item: BudgetItemEntity,
        year: Int,
        month: Int,
        monthStartDay: Int,
        weekStartDay: Int,
        details: List<DetailEntity>,
        now: Long = System.currentTimeMillis()
    ): BudgetItemSummary {
        val range = BudgetPeriod.effectiveRange(item, year, month, monthStartDay, weekStartDay)
        return summaryWith(
            item = item,
            used = speedingOf(details, item, range.start, range.end),
            year = year,
            month = month,
            monthStartDay = monthStartDay,
            weekStartDay = weekStartDay,
            now = now
        )
    }

    /** 单个条目的展示数据（已用金额已算好，列表复用时走这条）。 */
    fun summaryWith(
        item: BudgetItemEntity,
        used: Double,
        year: Int,
        month: Int,
        monthStartDay: Int,
        weekStartDay: Int,
        now: Long = System.currentTimeMillis()
    ): BudgetItemSummary {
        val range = BudgetPeriod.effectiveRange(item, year, month, monthStartDay, weekStartDay)
        val total = totalOf(item, now)
        return BudgetItemSummary(
            total = total,
            used = used,
            remain = round(total - used),
            progress = progressOf(used, total, item.detailType),
            start = range.start,
            end = range.end,
            dateText = BudgetPeriod.titleOf(item, year, month, monthStartDay, weekStartDay)
        )
    }

    /** 汇总一批「已算好 speeding」的条目（预算列表复用，避免重复查明细）。 */
    fun summarizePrecomputed(
        items: List<BudgetItemEntity>,
        year: Int,
        month: Int,
        monthStartDay: Int,
        weekStartDay: Int,
        now: Long = System.currentTimeMillis()
    ): BudgetSummary {
        if (items.isEmpty()) return summarize(emptyList(), year, month, monthStartDay, weekStartDay, emptyList(), now)
        var total = 0.0
        var used = 0.0
        var start = Long.MAX_VALUE
        var end = Long.MIN_VALUE
        items.forEach { item ->
            val one = summaryWith(item, item.speeding, year, month, monthStartDay, weekStartDay, now)
            total += one.total
            used += one.used
            if (one.start < start) start = one.start
            if (one.end > end) end = one.end
        }
        if (start == Long.MAX_VALUE) start = 0
        if (end == Long.MIN_VALUE) end = 0
        val remainTotal = round(total - used)
        val dayRemain = BudgetPeriod.dayRemain(start, end, now)
        // 同一列表内的条目属于同一 Tab（支出/收入/结余），总进度按该类型公式计算；
        // 否则结余目标的总进度会走支出公式（total<=0 直接 100%），与原版 BudgetDetailActivity 不一致。
        val summaryType = items.first().detailType
        return BudgetSummary(
            total = round(total),
            used = round(used),
            remain = remainTotal,
            progress = progressOf(used, total, summaryType),
            start = start,
            end = end,
            periodTitle = String.format(Locale.getDefault(), "%d年%d月", year, month + 1),
            dayRemain = dayRemain,
            dayAvg = if (dayRemain > 0) round(remainTotal / dayRemain) else 0.0,
            count = items.size
        )
    }

    /** 汇总一批条目（首页预算卡 / 预算页总预算卡）。 */
    fun summarize(
        items: List<BudgetItemEntity>,
        year: Int,
        month: Int,
        monthStartDay: Int,
        weekStartDay: Int,
        details: List<DetailEntity>,
        now: Long = System.currentTimeMillis()
    ): BudgetSummary {
        if (items.isEmpty()) {
            val range = BudgetPeriod.rangeOf(BudgetItemEntity.TYPE_MONTH, year, month, monthStartDay, weekStartDay)
            return BudgetSummary(
                start = range.start,
                end = range.end,
                periodTitle = String.format(Locale.getDefault(), "%d年%d月", year, month + 1),
                dayRemain = BudgetPeriod.dayRemain(range.start, range.end, now)
            )
        }
        var total = 0.0
        var used = 0.0
        var start = Long.MAX_VALUE
        var end = Long.MIN_VALUE
        items.forEach { item ->
            val one = summaryOf(item, year, month, monthStartDay, weekStartDay, details, now)
            total += one.total
            used += one.used
            if (one.start < start) start = one.start
            if (one.end > end) end = one.end
        }
        if (start == Long.MAX_VALUE) start = 0
        if (end == Long.MIN_VALUE) end = 0
        val remainTotal = round(total - used)
        val dayRemain = BudgetPeriod.dayRemain(start, end, now)
        val summaryType = items.first().detailType
        return BudgetSummary(
            total = round(total),
            used = round(used),
            remain = remainTotal,
            progress = progressOf(used, total, summaryType),
            start = start,
            end = end,
            periodTitle = String.format(Locale.getDefault(), "%d年%d月", year, month + 1),
            dayRemain = dayRemain,
            dayAvg = if (dayRemain > 0) round(remainTotal / dayRemain) else 0.0,
            count = items.size
        )
    }
}
