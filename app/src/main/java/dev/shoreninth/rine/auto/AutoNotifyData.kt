package dev.shoreninth.rine.auto

import android.content.Context
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.appwidget.WidgetConfig
import dev.shoreninth.rine.appwidget.WidgetDataLoader
import dev.shoreninth.rine.appwidget.WidgetTypes
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import java.util.Calendar

/**
 * 常驻通知「数据一/数据二」的口径（原版 setting/AutoNotifySettingActivity.getNotifyTypeName
 * + b4.a.s + ConfigEntity.TYPE）。
 *
 * 取值约定（与原版 x9.d.f9789i / f9791j 一致）：
 * - >= 0：统计项下标（ConfigEntity.TYPE 的迭代顺序，见 [WidgetTypes.map]）；
 * - -1：不显示；
 * - -2：今日支付推荐账户（免息最长的信用账户）；
 * - <= -100：指定账户余额，账户 id = -value - 100。
 */
object AutoNotifyData {

    /** 「数据一/数据二」一级选项（原版 R.array.auto_notify_type2）。 */
    fun typeNames(context: Context): Array<String> =
        context.resources.getStringArray(R.array.auto_notify_type2)

    /** 统计项名称（原版 ConfigEntity.k()：24 项，顺序与原版一致）。 */
    fun statNames(): Array<String> = WidgetTypes.namesArray()

    /** 设置页显示的名称（原版 getNotifyTypeName）。 */
    suspend fun name(context: Context, value: Int): String {
        val db = AppDatabase.get(context)
        return when {
            value == AutoSettings.DATA_NONE -> context.getString(R.string.action_no_show)
            value == AutoSettings.DATA_ACCOUNT -> context.getString(R.string.auto_notify_type_account)
            value >= 0 -> {
                val type = WidgetTypes.idAt(value)
                if (type < 0) context.getString(R.string.action_no_show) else WidgetTypes.name(type)
            }
            else -> {
                val account = db.accountDao().find(-value - 100L)
                if (account == null || account.isDelete) {
                    context.getString(R.string.action_no_show)
                } else {
                    context.getString(R.string.auto_notify_type_account_balance, account.name)
                }
            }
        }
    }

    /** 常驻通知里显示的文字（原版 b4.a.s）。 */
    suspend fun text(context: Context, settings: AutoSettings, value: Int): String? {
        val bookId = settings.notifyBookId
        return when {
            value == AutoSettings.DATA_NONE -> null
            value == AutoSettings.DATA_ACCOUNT ->
                recommendedAccount(context, bookId)?.name ?: "无信用账户"
            value >= 0 -> {
                val type = WidgetTypes.idAt(value)
                if (type < 0) {
                    null
                } else {
                    val values = WidgetDataLoader.values(
                        context,
                        WidgetConfig(a1 = type, book = if (bookId > 0L) bookId else 0L)
                    )
                    WidgetTypes.name(type) + " " + values.left
                }
            }
            else -> {
                val db = AppDatabase.get(context)
                val account = db.accountDao().find(-value - 100L)
                if (account == null || account.isDelete) {
                    null
                } else {
                    val balance = AccountRepository.balanceOf(
                        account.id,
                        AccountRepository(db).allDetails()
                    )
                    account.name + " " + AmountUtils.grouped(balance)
                }
            }
        }
    }

    /** 原版 c3.q.K：未删除、参与排序的信用账户里免息天数最长的那个。 */
    suspend fun recommendedAccount(context: Context, bookId: Long): AccountEntity? {
        val accounts = AppDatabase.get(context).accountDao().all()
            .filter { !it.isDelete && it.type == AccountEntity.TYPE_CREDIT && !it.isNotRanking }
            .filter { belongsToBook(it, bookId) }
        return accounts.maxByOrNull { interestFreeDays(it) }
    }

    private fun belongsToBook(account: AccountEntity, bookId: Long): Boolean {
        if (bookId <= 1L) return true
        if (account.books.isNotEmpty()) return account.books.contains(bookId)
        return account.bookId == 0L || account.bookId == bookId
    }

    /** 免息天数：账单日 → 还款日（原版 AccountEntity.q() 的简化版）。 */
    private fun interestFreeDays(account: AccountEntity): Long {
        if (account.repayDayType == AccountEntity.REPAY_DAY_TYPE_DELAY) {
            return account.repayDate.coerceAtLeast(0).toLong()
        }
        val bill = account.billingDate.coerceIn(1, 28)
        val repay = account.repayDate.coerceIn(1, 28)
        val daysInMonth = Calendar.getInstance().getActualMaximum(Calendar.DAY_OF_MONTH)
        return if (repay >= bill) {
            (repay - bill).toLong()
        } else {
            (daysInMonth - bill + repay).toLong()
        }
    }
}
