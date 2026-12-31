package dev.shoreninth.rine.detail

import dev.shoreninth.rine.account.AccountCredit
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CycleEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import java.util.Calendar

/**
 * 日历页「待还」数据，对应原版 `detail/vm/DetailCalendarViewModel` 的 `mAccountMap`：
 *
 * - 只收集未删除、未隐藏的信用账户中 `AccountEntity.h(now, false).c == true`
 *   （本期账单尚未开始）的账户；
 * - 键取 `h().f1331b`（本期还款日）的 00:00；
 * - 金额取 `AccountEntity.j()` 的 `sumRepayCurrency`（[AccountCredit.outstanding]）；
 * - 展示前会刷新账户余额、共享额度（原版 `f()` / `i()`），卡片里用刷新后的账户。
 */
object DetailRepay {

    /** 某一天的待还账户、各账户待还金额与合计。 */
    data class Day(
        val accounts: List<AccountEntity>,
        val total: Double,
        val amounts: Map<Long, Double> = emptyMap()
    )

    /** 当前账本里参与「待还」判断的信用账户（原版：isDelete=false、isHide=false、type=2）。 */
    fun creditAccounts(accounts: List<AccountEntity>): List<AccountEntity> =
        accounts.filter {
            !it.isDelete && !it.isHide && it.type == AccountEntity.TYPE_CREDIT
        }

    /**
     * 还款日 → 账户列表 + 合计，按首次出现顺序。
     *
     * @param details 全部明细，用于刷新账户余额与计算本期待还（对应原版 `f()` / `j()`）
     * @param cycles 全部周期任务，用于共享额度里扣除未入账分期（对应原版 `i()`）
     */
    fun dueDayMap(
        accounts: List<AccountEntity>,
        details: List<DetailEntity> = emptyList(),
        cycles: List<CycleEntity> = emptyList(),
        today: Calendar = Calendar.getInstance()
    ): LinkedHashMap<Long, Day> {
        val result = LinkedHashMap<Long, Day>()
        creditAccounts(accounts).forEach { account ->
            val cycle = AccountCredit.cycle(account, today, considerRepayMark = true)
            // 原版 DetailCalendarViewModel: h(Calendar.getInstance(), false).c 才加入 mAccountMap
            if (!cycle.notStarted) return@forEach
            val balance = AccountRepository.balanceOf(account.id, details)
            val amount = AccountCredit.outstanding(account, balance, details, today).amount
            val prepared = account.copy(
                balance = balance,
                balanceCurrency = balance,
                installment = AccountCredit.installmentRemaining(account, cycles),
                maxLimit = AccountCredit.maxLimit(account, accounts) { member ->
                    val memberBalance = AccountRepository.balanceOf(member.id, details)
                    val memberInstallment = AccountCredit.installmentRemaining(
                        member,
                        cycles.filter { it.accountId == member.id }
                    )
                    memberBalance - memberInstallment
                }
            )
            val key = dayStart(cycle.repayDay)
            val existing = result[key]
            result[key] = if (existing == null) {
                Day(listOf(prepared), amount, mapOf(account.id to amount))
            } else {
                Day(
                    existing.accounts + prepared,
                    DetailFormat.round(existing.total + amount),
                    existing.amounts + (account.id to amount)
                )
            }
        }
        return result
    }

    /** 指定年月里所有还款日的待还合计（原版 getMonthInfo）。 */
    fun totalInMonth(days: Map<Long, Day>, year: Int, month: Int): Double {
        val cal = Calendar.getInstance()
        var total = 0.0
        days.forEach { (start, day) ->
            cal.timeInMillis = start
            if (cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == month) {
                total += day.total
            }
        }
        return DetailFormat.round(total)
    }

    /** 当天 00:00 的时间戳。 */
    fun dayStart(calendar: Calendar): Long {
        val cal = calendar.clone() as Calendar
        clearTime(cal)
        return cal.timeInMillis
    }

    /** 指定时间所在自然日的 00:00 时间戳。 */
    fun dayStart(time: Long): Long =
        dayStart(Calendar.getInstance().apply { timeInMillis = time })

    private fun clearTime(calendar: Calendar) {
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
    }
}
