package dev.shoreninth.rine.setting

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountCredit
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import kotlinx.coroutines.runBlocking
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * 到期类提醒：信用卡还款提醒（原版 `b3.a`）与借贷收还款提醒（原版 `q3.a`）。
 *
 * 原版两者都用 WorkManager 的 OneTimeWorkRequest + setInitialDelay，没有用 AlarmManager，
 * 所以这里同样不引入精确闹钟；Doze 下会有延迟，属原版行为。
 *
 * 通知 id 与原版一致：信用卡 = id % 2147477647 + 5000，借贷 = id + 1000000，
 * 保证同一实体反复调度时覆盖而不是堆叠。
 */
object DueNotify {

    private const val TAG_LOG = "DueNotify"

    const val TAG_CREDIT = "credit"
    const val TAG_BORROW = "borrow"

    private const val CHANNEL_CREDIT = "notify_credit"
    private const val CHANNEL_BORROW = "notify_borrow"

    /** 提醒时机：当天 / 提前 3 天 / 提前 7 天。 */
    const val KIND_TODAY = 1
    const val KIND_3 = 2
    const val KIND_7 = 3

    private const val KEY_ID = "id"
    private const val KEY_KIND = "kind"
    private const val DAY = 24L * 60L * 60L * 1000L

    // ---------------- 信用卡还款提醒 ----------------

    /** 全量重排（开关/时间/账户变更后调用）。 */
    fun syncCredit(context: Context) {
        val app = context.applicationContext
        try {
            WorkManager.getInstance(app).cancelAllWorkByTag(TAG_CREDIT)
        } catch (e: Exception) {
        }
        val settings = Settings.get(app)
        if (!settings.notifyCredit) return
        val accounts = runCatching {
            runBlocking { AppDatabase.get(app).accountDao().all() }
        }.getOrNull() ?: return
        accounts.filter { !it.isDelete && it.notifyType != 0 && AccountTypes.isCredit(it.type) }
            .forEach { account ->
                // 原版 b3.a.c：直接用 accountEntity.g().f1331b（当前账单周期还款日；
                // 支持固定还款日/账单日后 N 天两种 repayDayType，不按 repayDate 当日期号猜）。
                val repayAt = AccountCredit.cycle(account).repayDay
                val kinds = when (account.notifyType.coerceIn(1, 3)) {
                    KIND_TODAY -> listOf(KIND_TODAY)
                    KIND_3 -> listOf(KIND_3, KIND_TODAY)
                    else -> listOf(KIND_7, KIND_TODAY)
                }
                kinds.forEach { kind ->
                    val offsetDays = when (kind) {
                        KIND_3 -> 3
                        KIND_7 -> 7
                        else -> 0
                    }
                    scheduleCredit(app, account.id, kind, repayAt - offsetDays * DAY, settings.notifyCreditTime)
                }
            }
    }

    /** 单个账户的重排（账户保存后调用）。 */
    fun scheduleCreditFor(context: Context, accountId: Long) {
        val app = context.applicationContext
        try {
            WorkManager.getInstance(app).cancelAllWorkByTag(TAG_CREDIT + "_" + accountId)
        } catch (e: Exception) {
        }
        val settings = Settings.get(app)
        if (!settings.notifyCredit) return
        val account = runCatching {
            runBlocking { AppDatabase.get(app).accountDao().find(accountId) }
        }.getOrNull() ?: return
        if (account.isDelete || account.notifyType == 0 || !AccountTypes.isCredit(account.type)) return
        val repayAt = AccountCredit.cycle(account).repayDay
        val kinds = when (account.notifyType.coerceIn(1, 3)) {
            KIND_TODAY -> listOf(KIND_TODAY)
            KIND_3 -> listOf(KIND_3, KIND_TODAY)
            else -> listOf(KIND_7, KIND_TODAY)
        }
        kinds.forEach { kind ->
            val offsetDays = when (kind) {
                KIND_3 -> 3
                KIND_7 -> 7
                else -> 0
            }
            scheduleCredit(app, account.id, kind, repayAt - offsetDays * DAY, settings.notifyCreditTime)
        }
    }

    private fun scheduleCredit(context: Context, accountId: Long, kind: Int, dayStart: Long, hour: Int) {
        val target = atHour(dayStart, hour)
        val delay = target - System.currentTimeMillis()
        if (delay <= 0L) return
        try {
            val request = OneTimeWorkRequestBuilder<CreditNotifyWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .addTag(TAG_CREDIT)
                .addTag(TAG_CREDIT + "_" + accountId)
                .setInputData(androidx.work.workDataOf(KEY_ID to accountId, KEY_KIND to kind))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                TAG_CREDIT + "_" + accountId + "_" + kind,
                ExistingWorkPolicy.REPLACE,
                request
            )
        } catch (e: Exception) {
            android.util.Log.w(TAG_LOG, "enqueueCredit failed", e)
        }
    }

    // ---------------- 借贷收还款提醒 ----------------

    fun syncBorrow(context: Context) {
        val app = context.applicationContext
        try {
            WorkManager.getInstance(app).cancelAllWorkByTag(TAG_BORROW)
        } catch (e: Exception) {
        }
        val settings = Settings.get(app)
        if (!settings.notifyBorrow) return
        val details = borrowDetails(app) ?: return
        android.util.Log.i(TAG_LOG, "syncBorrow details=" + details.size)
        details.forEach { scheduleBorrow(app, it, settings.notifyBorrowTime) }
    }

    /** 单笔借贷明细的重排（保存后调用）。 */
    fun scheduleBorrowFor(context: Context, detailId: Long) {
        val app = context.applicationContext
        val settings = Settings.get(app)
        if (!settings.notifyBorrow) return
        val detail = runCatching {
            runBlocking { AppDatabase.get(app).detailDao().findById(detailId) }
        }.getOrNull() ?: return
        if (detail.isDelete || detail.detailType != DetailEntity.TYPE_BORROW || detail.borrowDate <= 0L) {
            try {
                WorkManager.getInstance(app).cancelUniqueWork(TAG_BORROW + "_" + detailId)
            } catch (e: Exception) {
            }
            return
        }
        scheduleBorrow(app, detail, settings.notifyBorrowTime)
    }

    private fun scheduleBorrow(context: Context, detail: DetailEntity, hour: Int) {
        val target = atHour(detail.borrowDate, hour)
        val delay = target - System.currentTimeMillis()
        android.util.Log.i(TAG_LOG, "scheduleBorrow id=" + detail.id + " delay=" + delay)
        if (delay <= 0L) return
        try {
            val request = OneTimeWorkRequestBuilder<BorrowNotifyWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .addTag(TAG_BORROW)
                .addTag(TAG_BORROW + "_" + detail.id)
                .setInputData(androidx.work.workDataOf(KEY_ID to detail.id))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                TAG_BORROW + "_" + detail.id,
                ExistingWorkPolicy.REPLACE,
                request
            )
            android.util.Log.i(TAG_LOG, "enqueueBorrow ok id=" + detail.id)
        } catch (e: Exception) {
            android.util.Log.w(TAG_LOG, "enqueueBorrow failed", e)
        }
    }

    private fun borrowDetails(context: Context): List<DetailEntity>? = runCatching {
        runBlocking {
            val db = AppDatabase.get(context)
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            db.accountBookDao().all().flatMap { db.detailDao().listRange(it.id, todayStart, Long.MAX_VALUE) }
                .filter { !it.isDelete && it.detailType == DetailEntity.TYPE_BORROW && it.borrowDate >= todayStart }
        }
    }.getOrNull()

    private fun atHour(dayStart: Long, hour: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = dayStart
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    // ---------------- 通知投递 ----------------

    fun showCredit(context: Context, account: AccountEntity, kind: Int) {
        val title = when (kind) {
            KIND_3 -> context.getString(R.string.notify_credit_title3, account.name)
            KIND_7 -> context.getString(R.string.notify_credit_title7, account.name)
            else -> context.getString(R.string.notify_credit_title, account.name)
        }
        val text = context.getString(R.string.notify_credit_content, AmountUtils.compactGrouped(account.balance))
        post(
            context = context,
            channelId = CHANNEL_CREDIT,
            channelName = context.getString(R.string.notify_channel_credit),
            id = (account.id % 2147477647L + 5000L).toInt(),
            title = title,
            text = text,
            targetClass = "dev.shoreninth.rine.account.AccountDetailActivity",
            extraId = account.id
        )
    }

    fun showBorrow(context: Context, detail: DetailEntity) {
        val isLend = detail.itemTypeName == "借入"
        val accountName = runCatching {
            runBlocking {
                AppDatabase.get(context).accountDao().find(
                    if (isLend) detail.accountId else detail.account2Id
                )?.name
            }
        }.getOrNull().orEmpty()
        val title = if (isLend) {
            context.getString(R.string.notify_borrow_out_title, accountName)
        } else {
            context.getString(R.string.notify_borrow_in_title, accountName)
        }
        val text = if (isLend) {
            context.getString(R.string.notify_borrow_out_msg, AmountUtils.compactGrouped(detail.amount))
        } else {
            context.getString(R.string.notify_borrow_in_msg, AmountUtils.compactGrouped(detail.amount))
        }
        post(
            context = context,
            channelId = CHANNEL_BORROW,
            channelName = context.getString(R.string.notify_channel_borrow),
            id = (detail.id + 1000000L).toInt(),
            title = title,
            text = text,
            targetClass = "dev.shoreninth.rine.detail.DetailListActivity",
            extraId = 0L
        )
    }

    private fun post(
        context: Context,
        channelId: String,
        channelName: String,
        id: Int,
        title: String,
        text: String,
        targetClass: String,
        extraId: Long
    ) {
        createChannel(context, channelId, channelName)
        val intent = Intent().setClassName(context.packageName, targetClass)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (extraId > 0L) intent.putExtra("id", extraId)
        val pending = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.oentap_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: Exception) {
            // 没有通知权限时静默失败（与原版一致）
        }
    }

    private fun createChannel(context: Context, channelId: String, channelName: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(channelId) != null) return
        manager.createNotificationChannel(
            android.app.NotificationChannel(channelId, channelName, android.app.NotificationManager.IMPORTANCE_DEFAULT)
        )
    }
}

/** 信用卡还款提醒：到点再校验一次账户状态与开关。 */
class CreditNotifyWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = try {
        val id = inputData.getLong(DueNotifyKey.ID, 0L)
        val kind = inputData.getInt(DueNotifyKey.KIND, 1)
        val account = runBlocking { AppDatabase.get(applicationContext).accountDao().find(id) }
        if (account != null && !account.isDelete && account.notifyType != 0 &&
            Settings.get(applicationContext).notifyCredit
        ) {
            DueNotify.showCredit(applicationContext, account, kind)
        }
        Result.success()
    } catch (e: Exception) {
        Result.success()
    }
}

/** 借贷收还款提醒。 */
class BorrowNotifyWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = try {
        val id = inputData.getLong(DueNotifyKey.ID, 0L)
        val detail = runBlocking { AppDatabase.get(applicationContext).detailDao().findById(id) }
        if (detail != null && !detail.isDelete && detail.detailType == DetailEntity.TYPE_BORROW &&
            Settings.get(applicationContext).notifyBorrow
        ) {
            DueNotify.showBorrow(applicationContext, detail)
        }
        Result.success()
    } catch (e: Exception) {
        Result.success()
    }
}

/** Worker 的 inputData key（object 里是私有常量，Worker 需要单独可见）。 */
internal object DueNotifyKey {
    const val ID = "id"
    const val KIND = "kind"
}
