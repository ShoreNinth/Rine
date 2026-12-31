package dev.shoreninth.rine.transfer.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.shoreninth.rine.transfer.TransferPrefs
import java.util.concurrent.TimeUnit

/**
 * 自动备份 Worker（WorkManager 单次任务 + 自我重排）。
 *
 * 原版 setting/backup/worker/BackupService.java:19-59 是「触发时按设置项 backup_hour
 * 与 last_backup_time 比较，没到期就跳过」——真正的间隔完全由设置项决定。
 * 这里照同一口径实现：一次性任务，延迟 =「下次该备份的时刻 - 现在」，跑完再排下一次。
 * 这样设置里选 12 小时就是 12 小时一次，不会出现「固定 6 小时周期 + 设置 12 小时」
 * 导致间隔被拉长到 12~18 小时的情况。
 *
 * 调度入口见 [BackupScheduler.setup]（启动页 / 备份页开关变化时调用）。
 */
class BackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            BackupScheduler.runAutoBackup(applicationContext)
            BackupScheduler.scheduleNext(applicationContext)
            Result.success()
        } catch (t: Throwable) {
            // 失败也要排下一次，否则自动备份会永久停摆
            BackupScheduler.scheduleNext(applicationContext)
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "xxjz_transfer_auto_backup"
    }
}

/** 自动备份的调度与触发入口。 */
object BackupScheduler {

    /**
     * 下一次自动备份该执行的时刻（毫秒）；两个自动备份都没开时返回 null。
     *
     * 上次备份时间为 0（从没备份过）视为「现在就到期」，与原版 last_backup_time <= 0 直接备份一致。
     */
    fun nextDueTime(context: Context): Long? {
        val prefs = TransferPrefs.get(context)
        val interval = prefs.backupHour.toLong() * 3600L * 1000L
        val now = System.currentTimeMillis()
        val localDue = if (prefs.autoBackupLocal) {
            val last = prefs.lastBackupTime
            if (last <= 0L) now else last + interval
        } else null
        val webDue = if (prefs.autoBackupWeb && WebDavBackupStore.isConfigured(context)) {
            val last = prefs.lastBackupTimeWeb
            if (last <= 0L) now else last + interval
        } else null
        return listOfNotNull(localDue, webDue).minOrNull()
    }

    /** 注册（或按新设置重排）自动备份任务。启动页与备份页设置变化时调用，幂等。 */
    fun setup(context: Context) {
        scheduleNext(context)
    }

    /** 按「下次到期时间」排一次任务；已到期（含从没备份过）时延迟 0 立即执行。 */
    fun scheduleNext(context: Context) {
        val app = context.applicationContext
        val due = nextDueTime(app)
        if (due == null) {
            cancel(app)
            return
        }
        val delay = (due - System.currentTimeMillis()).coerceAtLeast(0L)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        try {
            WorkManager.getInstance(app).enqueueUniqueWork(
                BackupWorker.WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        } catch (t: Throwable) {
            // WorkManager 未初始化等异常不影响页面
        }
    }

    fun cancel(context: Context) {
        try {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(BackupWorker.WORK_NAME)
        } catch (t: Throwable) {
            // 忽略
        }
    }

    /**
     * 执行一次自动备份。
     *
     * @param force true = 首页下拉「立即自动备份」（原版 BackupService.b(context,true)）：
     *              不看间隔，把已开启的本地/云盘两路都备份一次。
     */
    suspend fun runAutoBackup(context: Context, force: Boolean = false): Boolean {
        val prefs = TransferPrefs.get(context)
        var done = false
        if (prefs.autoBackupLocal && (force || LocalBackupStore.shouldAutoBackup(context))) {
            if (LocalBackupStore.autoBackup(context) != null) done = true
        }
        if (prefs.autoBackupWeb && (force || WebDavBackupStore.shouldAutoBackup(context))) {
            try {
                WebDavBackupStore.backup(context)
                done = true
            } catch (t: Throwable) {
                // 云盘失败不影响本地备份
            }
        }
        // 两个开关都没开时不做任何事（与「跳过」语义一致）
        if (!prefs.autoBackupLocal && !prefs.autoBackupWeb) return false
        return done
    }
}
