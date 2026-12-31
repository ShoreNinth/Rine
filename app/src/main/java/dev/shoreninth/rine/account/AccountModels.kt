package dev.shoreninth.rine.account

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.cycle.CycleDetailModel
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.detail.extra.InstallmentCustomCodec
import dev.shoreninth.rine.detail.extra.InstallmentPlanner
import dev.shoreninth.rine.extra.ExtraCreditFee
import dev.shoreninth.rine.extra.ExtraCreditFeeStore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 账户分组的账户行（余额是派生值，见 [AccountRepository.balanceOf]）。
 */
data class AccountRow(
    val account: AccountEntity,
    val balance: Double,
    /** 信用账户本期待还（原版 `AccountEntity.sumRepayCurrency`，由 `j()` 计算；非信用账户为 0）。 */
    val sumRepay: Double = 0.0
)

/**
 * 账户分组，对应原版 com.cxincx.xxjz.account.vm.j：
 * d=type、c=name、b=展开、e=分组金额（只累加计入净资产的账户）。
 */
class AccountGroup(
    val type: Int,
    var name: String = "",
    var expanded: Boolean = true
) {
    val rows: MutableList<AccountRow> = mutableListOf()
    var sum: Double = 0.0

    val count: Int get() = rows.size
}

/** 净资产汇总，对应原版 com.cxincx.xxjz.account.vm.k：a=总资产、b=总负债、c=净资产。 */
data class AccountSummary(
    val total: Double = 0.0,
    val debt: Double = 0.0,
    val net: Double = 0.0,
    /** 待报销笔数（原版 k.b：全部账户的待报销明细条数）。 */
    val bxCount: Int = 0,
    /** 待报销金额（全部账户）。 */
    val bxAmount: Double = 0.0
)

/** 新增账户时的类型条目，对应原版 com.cxincx.xxjz.account.t0。 */
data class AccountTypeItem(
    val type: Int,
    val name: String,
    val subName: String,
    val iconRes: Int
)

/** 账户类型文案与默认值（对应原版 AccountEntity.r()）。 */
object AccountTypes {

    fun names(context: Context): List<String> =
        context.resources.getStringArray(R.array.account_type_name).toList()

    fun subNames(context: Context): List<String> =
        context.resources.getStringArray(R.array.account_type_sub_name).toList()

    /**
     * 类型名：0-7 走 arrays，>=100 是自定义类型。
     * 自定义类型存在 app_config（ExtraKeys.CUSTOM_TYPES，见 extra/ExtraAccountTypes），
     * 这里拿不到 db，故降级显示「自定义账户」；需要真实名称时用
     * `extra/ExtraAccountTypes.nameOf(context, db, type)`（它优先查自定义类型表）。
     */
    fun nameOf(context: Context, type: Int): String {
        val typeNames = names(context)
        return if (type >= 0 && type < typeNames.size) typeNames[type] else "自定义账户"
    }

    fun items(context: Context): List<AccountTypeItem> {
        val typeNames = names(context)
        val subs = subNames(context)
        return typeNames.indices.map { index ->
            AccountTypeItem(
                type = index,
                name = typeNames[index],
                subName = if (index < subs.size) subs[index] else "",
                iconRes = AccountIcons.defaultOfType(index)
            )
        }
    }

    /** 借贷类型账户（显示待收/待还）。 */
    fun isBorrow(type: Int): Boolean = type == AccountEntity.TYPE_BORROW

    /** 信用类型账户（显示额度/账单日/还款日）。 */
    fun isCredit(type: Int): Boolean = type == AccountEntity.TYPE_CREDIT
}

/** 信用账户当前账单周期的三个时间点（原版 AccountEntity.t）。 */
data class CreditCycle(
    /** 本期账单日 00:00。 */
    val billingDay: Long,
    /** 本期还款日 00:00。 */
    val repayDay: Long,
    /** 本期账单尚未开始（账单日还没到）。 */
    val notStarted: Boolean
)

/** 年费达标结果（原版 AccountEntity.l：a=已完成、b=未完成提示）。 */
data class CreditFeeInfo(
    val completed: Boolean,
    val hint: String? = null
)

/** 本期待还口径（原版 `AccountEntity.j()` 的结果）。 */
data class CreditOutstanding(
    /** 本期应还金额（>=0）。 */
    val amount: Double,
    /** 账单周期起始（用于「账单分期」「退款」的区间判断）。 */
    val from: Long
)

/** 信用账户的账单日/还款日/可用额度辅助（对应原版 AccountEntity.g()/i()/j()/s()）。 */
object AccountCredit {

    /** 可用额度 = 共享额度（maxLimit）+ 余额（余额为负表示欠款）。 */
    fun available(account: AccountEntity, balance: Double): Double {
        val quota = if (account.maxLimit > 0.0) account.maxLimit else account.limit
        return AccountRepository.round(quota + balance)
    }

    /** 账单/还款日显示：每月 N 号（原版直接显示 entity 字段，不做 28 截断）。 */
    fun monthDayText(context: Context, day: Int): String =
        context.getString(R.string.account_create_credit_date, day)

    /** 把卡号每 4 位分组。 */
    fun formatCardNum(cardNum: String?): String {
        if (cardNum.isNullOrEmpty()) return ""
        val builder = StringBuilder()
        cardNum.forEachIndexed { index, char ->
            if (index != 0 && index % 4 == 0) builder.append(' ')
            builder.append(char)
        }
        return builder.toString()
    }

    /** 账单日/还款日显示为 MM-dd（原版 o1.h.p）。 */
    fun formatMonthDayShort(time: Long): String =
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(time))

    /**
     * 相对今天的日期文案，对应原版 `o1.h.q(Calendar)`：
     * 今天 / 明天 / 后天 / N天后 / N天前。
     */
    fun relativeDay(time: Long, now: Long = System.currentTimeMillis()): String {
        val today = clearTime(Calendar.getInstance().apply { timeInMillis = now })
        val target = clearTime(Calendar.getInstance().apply { timeInMillis = time })
        val diff = ((target.timeInMillis - today.timeInMillis) / 86400000L).toInt()
        return when {
            diff == 0 -> "今天"
            diff == 1 -> "明天"
            diff == 2 -> "后天"
            diff <= 0 -> "${-diff}天前"
            else -> "${diff}天后"
        }
    }

    /** 上一个账单日 00:00，对应原版 `AccountEntity.p(Calendar)`（用于 `repayMark` 是否已还本期判断）。 */
    fun previousBillingTime(account: AccountEntity, billingDay: Long): Long {
        val cal = clearTime(Calendar.getInstance().apply { timeInMillis = billingDay })
        return lastBillingCalendar(account, cal).timeInMillis
    }

    /**
     * 支付推荐排序时间，对应原版 `AccountEntity.q()`：
     * - 当前周期已开始 → 本期还款日；
     * - 尚未开始 → 下期账单日对应的还款日。
     * 原版 q() 调 `h(now, true)`，不套用 `repayMark` 的顺延逻辑。
     */
    fun rankRepayTime(account: AccountEntity): Long {
        val cycle = cycle(account, Calendar.getInstance(), considerRepayMark = false)
        if (!cycle.notStarted) return cycle.repayDay
        val nextBilling = clearTime(Calendar.getInstance().apply {
            timeInMillis = cycle.billingDay
            add(Calendar.MONTH, 1)
        })
        return repayCalendarOf(account, nextBilling).timeInMillis
    }

    /** 两个时间戳是否落在同一自然日（原版 `m.j(date, now) == 1` 同义）。 */
    fun isSameDay(a: Long, b: Long): Boolean {
        val ca = clearTime(Calendar.getInstance().apply { timeInMillis = a })
        val cb = clearTime(Calendar.getInstance().apply { timeInMillis = b })
        return ca.timeInMillis == cb.timeInMillis
    }

    // ---------------- 原版 AccountEntity.h() 账单周期 ----------------

    private fun clearTime(calendar: Calendar): Calendar = calendar.apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun compareDay(a: Calendar, b: Calendar): Int =
        clearTime(a).timeInMillis.compareTo(clearTime(b).timeInMillis)

    /** 还款日（原版 AccountEntity.k）：0=当月 repayDate 号（<=账单日顺延一月），1=账单日 + repayDate 天。 */
    private fun repayCalendarOf(account: AccountEntity, billing: Calendar): Calendar {
        val cal = billing.clone() as Calendar
        clearTime(cal)
        if (account.repayDayType == AccountEntity.REPAY_DAY_TYPE_DELAY) {
            cal.add(Calendar.DAY_OF_MONTH, account.repayDate.coerceAtLeast(0))
        } else {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.set(
                Calendar.DAY_OF_MONTH,
                account.repayDate.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            )
            if (cal.timeInMillis <= billing.timeInMillis) {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 1)
                cal.set(
                    Calendar.DAY_OF_MONTH,
                    account.repayDate.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                )
            }
        }
        return clearTime(cal)
    }

    /** 上个月的账单日（原版 AccountEntity.p）。 */
    private fun lastBillingCalendar(account: AccountEntity, billing: Calendar): Calendar {
        val cal = billing.clone() as Calendar
        clearTime(cal)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, -1)
        cal.set(
            Calendar.DAY_OF_MONTH,
            account.billingDate.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        )
        return clearTime(cal)
    }

    /**
     * 当前账单周期，对应原版 `entity/AccountEntity.java:174-219 h(Calendar, boolean)`：
     * 账单日按 billingDate 取当月，还款日已过则顺延一月；未进入本期且 repayMark 落在
     * [账单日, 还款日] 时改用下一期。
     */
    fun cycle(
        account: AccountEntity,
        now: Calendar = Calendar.getInstance(),
        considerRepayMark: Boolean = true
    ): CreditCycle {
        val today = clearTime(now.clone() as Calendar)
        var billing = clearTime(today.clone() as Calendar)
        val billingDay = Math.min(account.billingDate, billing.getActualMaximum(Calendar.DAY_OF_MONTH))
        if (today.get(Calendar.DAY_OF_MONTH) >= billingDay) {
            billing.set(Calendar.DAY_OF_MONTH, billingDay)
        } else {
            billing.add(Calendar.MONTH, -1)
            billing.set(
                Calendar.DAY_OF_MONTH,
                Math.min(account.billingDate, billing.getActualMaximum(Calendar.DAY_OF_MONTH))
            )
        }
        var repay = repayCalendarOf(account, billing)
        if (compareDay(today, repay) > 0) {
            billing = (billing.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            repay = repayCalendarOf(account, billing)
        }
        var notStarted = if (account.isInclude) {
            compareDay(today, billing) < 0
        } else {
            compareDay(today, billing) <= 0
        }
        if (considerRepayMark && notStarted && account.repayMark > 0L) {
            val mark = Calendar.getInstance().apply { timeInMillis = account.repayMark }
            if (compareDay(mark, billing) >= 0 && compareDay(mark, repay) <= 0) {
                billing = (billing.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                repay = repayCalendarOf(account, billing)
                notStarted = false
            }
        }
        return CreditCycle(billing.timeInMillis, repay.timeInMillis, notStarted)
    }

    // ---------------- 原版 AccountEntity.i() 共享额度 ----------------

    /**
     * 共享额度（原版 `entity/AccountEntity.java:220-255 i()`）：信用卡按 shareId 找到额度组，
     * 组内额度取最大值，再加上组内其他成员的余额（含未入账分期）。
     */
    fun maxLimit(
        account: AccountEntity,
        accounts: List<AccountEntity>,
        balanceOf: (AccountEntity) -> Double
    ): Double {
        if (!AccountTypes.isCredit(account.type)) return 0.0
        var result = account.limit
        val group = if (account.shareId > 0L) {
            accounts.filter {
                !it.isDelete && (it.shareId == account.shareId || it.id == account.shareId)
            }
        } else {
            accounts.filter { !it.isDelete && it.shareId == account.id }
        }
        if (group.isNotEmpty()) {
            group.forEach { if (it.limit > result) result = it.limit }
            group.forEach {
                if (it.id != account.id) result += balanceOf(it)
            }
        }
        return AccountRepository.round(result)
    }

    // ---------------- 原版 AccountEntity.j() 本期待还 ----------------

    private fun detailAmount(detail: DetailEntity): Double =
        if (detail.accountAmount != 0.0) detail.accountAmount else detail.amount

    /**
     * 本期待还金额，对应原版 `entity/AccountEntity.java:257-325 j()`：
     * 账单周期内（含转账/借入/退款/账单分期）按余额方向折算，最后
     * `max(round(-余额 - 支出 + 退款), 0)`。
     */
    fun outstanding(
        account: AccountEntity,
        balance: Double,
        details: List<DetailEntity>,
        now: Calendar = Calendar.getInstance()
    ): CreditOutstanding {
        if (!AccountTypes.isCredit(account.type)) {
            return CreditOutstanding(0.0, 0L)
        }
        val cycle = cycle(account, now)
        val fromCal = if (cycle.notStarted) {
            Calendar.getInstance().apply { timeInMillis = cycle.billingDay }
        } else {
            lastBillingCalendar(account, Calendar.getInstance().apply { timeInMillis = cycle.billingDay })
        }
        if (!account.isInclude) fromCal.add(Calendar.DAY_OF_MONTH, 1)
        val from = fromCal.timeInMillis
        var expense = 0.0
        var refund = 0.0
        val byId = details.associateBy { it.id }
        details.forEach { detail ->
            if (detail.isDelete || detail.isPre) return@forEach
            if (detail.time < from) return@forEach
            if (detail.accountId != account.id && detail.account2Id != account.id) return@forEach
            when (detail.detailType) {
                DetailEntity.TYPE_SPEEDING -> expense += convertedAmount(account, detail)
                DetailEntity.TYPE_TRANSFER, DetailEntity.TYPE_BORROW -> {
                    if (detail.accountId == account.id) expense += convertedAmount(account, detail)
                }
                DetailEntity.TYPE_SYSTEM -> {
                    val amount = convertedAmount(account, detail)
                    when (detail.itemTypeName) {
                        "账单分期" -> if (amount >= 0.0) expense -= amount
                        "退款" -> {
                            // 原版按退款明细关联的 cycleId 反查明细：正数退款只有关联明细
                            // 属于本账户且时间落在账单周期内才计退款，否则忽略；非正数退款
                            // 视同负支出（原版 `h2 * -1`）。
                            if (amount > 0.0) {
                                val linked = byId[detail.cycleId]
                                if (linked != null &&
                                    linked.accountId == account.id && linked.time >= from
                                ) {
                                    refund += amount
                                }
                            } else {
                                expense -= amount
                            }
                        }
                        else -> Unit
                    }
                }
                else -> Unit
            }
        }
        val value = maxOf(AccountRepository.round(-balance - (expense - refund)), 0.0)
        return CreditOutstanding(AccountRepository.round(value), from)
    }

    /**
     * 明细在账户币种下的金额，严格对应原版 `setting/currency/c.h(account.currency, detail)`：
     * 明细币种 → currencyAmount；账本本位币 → baseCurrencyAmount；明细账户币种 → accountAmount；
     * 第二账户币种 → accountAmount2；其余再由本位币换算（这里用 accountAmount 兜底）。
     */
    private fun convertedAmount(account: AccountEntity, detail: DetailEntity): Double = when {
        detail.currency == account.currency -> detail.currencyAmount
        detail.baseCurrency == account.currency -> detail.baseCurrencyAmount
        detail.accountId == account.id -> detail.accountAmount
        detail.account2Id == account.id -> detail.accountAmount2
        else -> detailAmount(detail)
    }

    /**
     * 未入账分期金额，对应原版 `AccountEntity.f(...)` 里对 CycleEntity 的求和
     * （cycleType 1/2、accountId 匹配、notIncludeSum 时不计）。
     * 分期计划没有汇率字段，模板币种与账户币种不同时按原值计（原版用明细汇率换算）。
     */
    fun installmentRemaining(account: AccountEntity, cycles: List<CycleEntity>): Double {
        if (!AccountTypes.isCredit(account.type)) return 0.0
        var total = 0.0
        cycles.forEach { cycle ->
            if (cycle.accountId != account.id) return@forEach
            if (cycle.cycleType != CycleEntity.KIND_INSTALLMENT &&
                cycle.cycleType != CycleEntity.KIND_BILL_INSTALLMENT
            ) return@forEach
            if (cycle.notIncludeSum) return@forEach
            val template = CycleDetailModel.from(cycle.data)
            val items = InstallmentPlanner.generate(
                cycle,
                template,
                InstallmentCustomCodec.fromJson(cycle.customList)
            )
            val (principal, fee) = InstallmentPlanner.unpaid(items, cycle.addCount)
            total += principal + fee
        }
        return AccountRepository.round(total)
    }

    // ---------------- 原版 AccountEntity.s() 年费 ----------------

    /**
     * 年费达标判定，对应原版 `entity/AccountEntity.java:393-478 s()`。
     * 返回 null 表示该账户不显示年费块。
     */
    fun creditFeeInfo(
        context: Context,
        account: AccountEntity,
        details: List<DetailEntity>,
        fee: ExtraCreditFee?,
        now: Long = System.currentTimeMillis()
    ): CreditFeeInfo? {
        if (!AccountTypes.isCredit(account.type)) return null
        if (fee == null) return null
        if (fee.startTime > 0L && now < fee.startTime) return CreditFeeInfo(completed = true)
        val start = ExtraCreditFeeStore.currentPeriodStart(fee, now)
        val end = ExtraCreditFeeStore.periodEnd(start)
        val endOfDay = Calendar.getInstance().apply {
            timeInMillis = end
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        val date = defaultDate(end)
        val period = details.filter { detail ->
            !detail.isDelete && !detail.isPre &&
                detail.accountId == account.id &&
                detail.time in start..endOfDay &&
                detail.detailType != DetailEntity.TYPE_SYSTEM &&
                detail.detailType != DetailEntity.TYPE_INCOME &&
                (fee.type != ExtraCreditFee.TYPE_COUNT ||
                    (detail.currencyRate == 0f &&
                        (detail.from != 3 || detail.installment < 1)))
        }
        return when (fee.type) {
            ExtraCreditFee.TYPE_AMOUNT -> {
                val sum = period.sumOf { convertedAmount(account, it) }
                if (sum >= fee.value) {
                    CreditFeeInfo(completed = true)
                } else {
                    CreditFeeInfo(
                        completed = false,
                        hint = context.getString(
                            R.string.credit_fee_info_amount,
                            date,
                            AmountUtils.grouped(fee.value - sum)
                        )
                    )
                }
            }
            ExtraCreditFee.TYPE_MONTH -> {
                val months = period.mapTo(HashSet()) { monthKey(it.time) }
                if (months.size >= fee.value.toInt()) {
                    CreditFeeInfo(completed = true)
                } else {
                    CreditFeeInfo(
                        completed = false,
                        hint = context.getString(
                            R.string.credit_fee_info_month,
                            date,
                            fee.value.toInt() - months.size
                        )
                    )
                }
            }
            else -> {
                if (period.size >= fee.value.toInt()) {
                    CreditFeeInfo(completed = true)
                } else {
                    CreditFeeInfo(
                        completed = false,
                        hint = context.getString(
                            R.string.credit_fee_info_count,
                            date,
                            fee.value.toInt() - period.size
                        )
                    )
                }
            }
        }
    }

    private fun defaultDate(time: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(time))

    private fun monthKey(time: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        return cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
    }
}

/** 账户列表里一行账户的副标题（原版 AccountEntity.n() 的简化版）。 */
object AccountSubTitle {

    /** 行内金额（原版 `utils.b.f`）：千分位 + 非本位币币种代号后缀。 */
    private fun amount(context: Context, value: Double, currencyCode: String = ""): String {
        val code = currencyCode.trim().takeIf { it.isNotEmpty() }
        return AmountUtils.withCurrency(AmountUtils.grouped(value), code)
    }

    /**
     * 信用账户第二行，对应原版 `account/adapter/b.java:104-139`：
     * - 当前周期尚未开始：本期待还 > 0 显示「{相对还款日}待还 {金额}」（还款日=今天时红字加粗），否则「本期已还清」；
     * - 已开始：本期待还为 0 或本期已标记还款显示「{相对账单日}出账」，否则「逾期未还 {金额}」（红字加粗）。
     */
    fun credit(
        context: Context,
        account: AccountEntity,
        sumRepay: Double,
        currencyCode: String,
        errorColor: Int,
        hidden: Boolean = false
    ): CharSequence {
        val cycle = AccountCredit.cycle(account)
        val amountText = if (hidden) "••••" else amount(context, sumRepay, currencyCode)
        return if (cycle.notStarted) {
            if (sumRepay != 0.0) {
                val text = context.getString(
                    R.string.account_item_credit_replay2,
                    AccountCredit.relativeDay(cycle.repayDay),
                    amountText
                )
                if (AccountCredit.isSameDay(cycle.repayDay, System.currentTimeMillis())) {
                    emphasized(text, errorColor)
                } else {
                    text
                }
            } else {
                context.getString(R.string.account_item_credit_replay)
            }
        } else if (sumRepay == 0.0 ||
            account.repayMark >= AccountCredit.previousBillingTime(account, cycle.billingDay)
        ) {
            context.getString(
                R.string.account_item_credit_billing,
                AccountCredit.relativeDay(cycle.billingDay)
            )
        } else {
            emphasized(context.getString(R.string.account_item_credit_replay3, amountText), errorColor)
        }
    }

    /** 原版 `Html.fromHtml("<font color=error><b>...</b></font>")`。 */
    private fun emphasized(text: CharSequence, color: Int): CharSequence =
        SpannableStringBuilder(text).apply {
            setSpan(ForegroundColorSpan(color), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

    /** 信用账户额度行：可用 / 透支（原版 b.f 带币种后缀）。 */
    fun creditAvailable(
        context: Context,
        account: AccountEntity,
        balance: Double,
        currencyCode: String
    ): String {
        val available = AccountCredit.available(account, balance)
        return if (available >= 0.0) {
            "可用 " + amount(context, available, currencyCode)
        } else {
            "透支 " + amount(context, -available, currencyCode)
        }
    }

    /** 借贷账户第二行：待收 / 待还 / 已结清（原版 b.f 带币种后缀）。 */
    fun borrow(context: Context, balance: Double, currencyCode: String): String = when {
        balance > 0.0 ->
            context.getString(R.string.account_borrow_need_income, amount(context, balance, currencyCode))
        balance < 0.0 ->
            context.getString(R.string.account_borrow_need_speeding, amount(context, -balance, currencyCode))
        else -> context.getString(R.string.account_borrow_none)
    }

    /**
     * 到期提醒副标题（原版 entity/AccountEntity.java:342-358 `n(context, true, false)`）：
     * 已过期/今天到期用 colorError，其余用 textColorSecondary；`expireShowOnly` 时
     * 剩余天数 >= 100 不提醒。文案会把空格、逗号与「剩余」压缩成「yyyy-MM-dd到期 · N天」。
     */
    fun expire(
        context: Context,
        account: AccountEntity,
        errorColor: Int,
        secondaryColor: Int
    ): CharSequence? {
        val expireDate = account.expireDate
        if (expireDate <= 0L) return null
        val now = System.currentTimeMillis()
        val endOfExpireDay = Calendar.getInstance().apply {
            timeInMillis = expireDate
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(expireDate))
        val text: String
        val color: Int
        if (now > endOfExpireDay) {
            text = context.getString(R.string.account_create_expire_tip2, date)
            color = errorColor
        } else {
            val days = Math.round(
                (DateUtils.dayStart(expireDate) - DateUtils.dayStart(now)) / 86400000.0
            ).toInt()
            if (account.expireShowOnly && days >= 100) return null
            if (days == 0) {
                text = context.getString(R.string.account_create_expire_tip3, date)
                color = errorColor
            } else {
                text = context.getString(R.string.account_create_expire_tip, date, days)
                color = secondaryColor
            }
        }
        // 原版 AccountEntity.o(str, true)：去掉空格、逗号换间隔点、去掉「剩余」
        val compact = text.replace(" ", "").replace("，", " · ").replace("剩余", "")
        return SpannableString(compact).apply {
            setSpan(ForegroundColorSpan(color), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
