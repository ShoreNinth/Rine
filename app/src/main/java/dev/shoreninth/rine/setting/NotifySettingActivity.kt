package dev.shoreninth.rine.setting

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.BasicComponent
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.SmallTitle
import java.util.Calendar

/**
 * 通知与提醒（原版 com.cxincx.xxjz.setting.SettingNotifyActivity，布局 setting_notify_activity.xml）。
 *
 * 原版 initView：
 * - 「自动记账常驻通知设置」入口；
 * - 每日记账提醒 / 信用账户还款提醒 / 借贷收还款提醒 三个开关，
 *   副标题都是「提醒时间 %s」，点整行弹出 setting_notify_create_time 的小时列表（带「取消」）；
 * - 修改提醒时间后重新排期（原版 CreateWorker.putRequest()）。
 *
 * 提醒排期为 WorkManager 一次性任务：到点判断当天是否有明细，没有才发通知并排下一天。
 */
class NotifySettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }

    private var createOn by mutableStateOf(false)
    private var createHour by mutableStateOf(20)
    private var creditOn by mutableStateOf(false)
    private var creditHour by mutableStateOf(6)
    private var borrowOn by mutableStateOf(false)
    private var borrowHour by mutableStateOf(6)

    override fun onStart() {
        super.onStart()
        createOn = settings.notifyCreate
        createHour = settings.notifyCreateTime.coerceIn(0, 23)
        creditOn = settings.notifyCredit
        creditHour = settings.notifyCreditTime.coerceIn(0, 23)
        borrowOn = settings.notifyBorrow
        borrowHour = settings.notifyBorrowTime.coerceIn(0, 23)
        // 进入页面时按当前配置补齐排期（重装/系统清理掉任务后仍能恢复）
        NotifyReminder.sync(this)
    }

    @Composable
    override fun Content() {
        Page(getString(R.string.setting_notify_activity)) {
            item {
                SmallTitle("通知")
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    ArrowPreference(
                        title = getString(R.string.auto_notify_label),
                        onClick = {
                            startActivity(
                                Intent(this@NotifySettingActivity,
                                    dev.shoreninth.rine.auto.AutoNotifySettingActivity::class.java)
                            )
                        }
                    )
                }
            }
            item {
                SmallTitle("提醒")
                LedgerCard(Modifier.padding(horizontal = 12.dp)) {
                    // 每日记账提醒（原版 main/budget/g case 1：拨开即用已存时间生效并排期）
                    ReminderRow(
                        title = getString(R.string.setting_notify_create),
                        checked = createOn,
                        hour = createHour,
                        onToggle = { checked -> onNotifyCreateToggle(checked) },
                        onPickTime = { pickHour { hour ->
                            createHour = hour
                            settings.notifyCreateTime = hour
                            NotifyReminder.sync(this@NotifySettingActivity)
                        } }
                    )
                    // 信用账户还款提醒
                    ReminderRow(
                        title = getString(R.string.setting_notify_credit),
                        checked = creditOn,
                        hour = creditHour,
                        onToggle = { checked ->
                            creditOn = checked
                            settings.notifyCredit = checked
                            DueNotify.syncCredit(this@NotifySettingActivity)
                        },
                        onPickTime = { pickHour { hour ->
                            creditHour = hour
                            settings.notifyCreditTime = hour
                            DueNotify.syncCredit(this@NotifySettingActivity)
                        } }
                    )
                    // 借贷收还款提醒
                    ReminderRow(
                        title = getString(R.string.setting_notify_borrow),
                        checked = borrowOn,
                        hour = borrowHour,
                        onToggle = { checked ->
                            borrowOn = checked
                            settings.notifyBorrow = checked
                            DueNotify.syncBorrow(this@NotifySettingActivity)
                        },
                        onPickTime = { pickHour { hour ->
                            borrowHour = hour
                            settings.notifyBorrowTime = hour
                            DueNotify.syncBorrow(this@NotifySettingActivity)
                        } }
                    )
                }
            }
        }
    }

    /** 开关行：点开关 = 启用/停用，点整行 = 改提醒时间（原版断开开关触摸转发的交互）。 */
    @Composable
    private fun ReminderRow(
        title: String,
        checked: Boolean,
        hour: Int,
        onToggle: (Boolean) -> Unit,
        onPickTime: () -> Unit
    ) {
        BasicComponent(
            title = title,
            summary = getString(R.string.setting_notify_create_sub_title, SettingOptions.hourLabel(hour)),
            onClick = onPickTime,
            role = Role.Button,
            endActions = {
                Switch(checked = checked, onCheckedChange = onToggle,
                    modifier = Modifier.padding(start = 8.dp))
            }
        )
    }

    private fun onNotifyCreateToggle(checked: Boolean) {
        if (!checked) {
            createOn = false
            settings.notifyCreate = false
            NotifyReminder.sync(this)
            return
        }
        val hour = settings.notifyCreateTime.coerceIn(0, 23)
        createOn = true
        createHour = hour
        settings.notifyCreate = true
        NotifyReminder.sync(this)
        // 原版 e1 case 0：拨开即启用已保存时间，并弹「判断规则」说明
        SettingNav.message(
            this,
            getString(R.string.tip),
            getString(R.string.setting_notify_create_tip, SettingOptions.hourLabel(hour))
        )
        requestNotificationPermission()
    }

    /** 原版 d.m(setting_notify_create_time_title, setting_notify_create_time, true)。 */
    private fun pickHour(onCancel: (() -> Unit)? = null, onPick: (Int) -> Unit) {
        val items = resources.getStringArray(R.array.setting_notify_create_time)
        SettingNav.listRes(
            this,
            R.string.setting_notify_create_time_title,
            items,
            cancelable = true,
            onCancel = onCancel
        ) { which ->
            onPick(which)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
        }
    }

    private companion object {
        const val REQ_NOTIFY = 1002
    }
}

/**
 * 提醒排期（原版 setting.push.worker.CreateWorker 的最小实现）。
 *
 * 每日记账提醒：到点检查当天是否有明细，没有才发通知；随后排下一天。
 */
object NotifyReminder {

    private const val CHANNEL_ID = "notify_create"
    private const val UNIQUE_WORK = "xxjz_notify_create"

    /** 开关或时间变化后调用：开启则重排，关闭则取消。 */
    fun sync(context: Context) {
        val settings = Settings.get(context)
        if (!settings.notifyCreate) {
            cancel(context)
            return
        }
        schedule(context, settings.notifyCreateTime)
    }

    fun schedule(context: Context, hour: Int) {
        try {
            val delay = delayToNextHour(hour)
            val request = androidx.work.OneTimeWorkRequestBuilder<NotifyCreateWorker>()
                .setInitialDelay(delay, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build()
            androidx.work.WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_WORK,
                    androidx.work.ExistingWorkPolicy.REPLACE,
                    request
                )
        } catch (e: Exception) {
            // WorkManager 未初始化时忽略（不影响开关本身）
        }
    }

    fun cancel(context: Context) {
        try {
            androidx.work.WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK)
        } catch (e: Exception) {
            // 同上
        }
    }

    private fun delayToNextHour(hour: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now.timeInMillis) target.add(Calendar.DAY_OF_YEAR, 1)
        return target.timeInMillis - now.timeInMillis
    }

    /** 当天没有明细才提醒（原版文案：今天还没有记账，别忘记咯！）。 */
    fun showIfNeeded(context: Context) {
        val settings = Settings.get(context)
        if (!settings.notifyCreate) return

        val db = AppDatabase.get(context)
        val bookId = settings.currentBookId.takeIf { it > 0L }
            ?: runCatching { kotlinx.coroutines.runBlocking { db.accountBookDao().all().firstOrNull()?.id } }.getOrNull()
            ?: return
        val (start, end) = todayRange()
        val count = kotlinx.coroutines.runBlocking { db.detailDao().countRange(bookId, start, end) }
        if (count > 0L) return

        show(context)
    }

    private fun todayRange(): Pair<Long, Long> {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = calendar.timeInMillis
        calendar.add(Calendar.DAY_OF_YEAR, 1)
        return start to calendar.timeInMillis
    }

    private fun show(context: Context) {
        createChannel(context)
        val intent = Intent().setClassName(
            context.packageName,
            "dev.shoreninth.rine.main.entry.DetailCreateActivity"
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = android.app.PendingIntent.getActivity(
            context,
            0,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.rine_notify)
            .setContentTitle(context.getString(R.string.setting_notify_create_title))
            .setContentText(context.getString(R.string.setting_notify_create_content))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            // 没有通知权限时静默失败（原版同样依赖系统权限）
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = android.app.NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.setting_notify_create_title),
            android.app.NotificationManager.IMPORTANCE_DEFAULT
        )
        channel.description = context.getString(R.string.setting_notify_create_content)
        manager.createNotificationChannel(channel)
    }

    private const val NOTIFICATION_ID = 1001
}

/** 每日记账提醒的 WorkManager 任务：到点检查当天明细，必要时通知并排下一天。 */
class NotifyCreateWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        return try {
            NotifyReminder.showIfNeeded(applicationContext)
            NotifyReminder.sync(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.failure()
        }
    }
}
