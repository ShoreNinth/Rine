package dev.shoreninth.rine.setting

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.SettingNotifyActivityBinding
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
class NotifySettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingNotifyActivityBinding
    private val settings by lazy { Settings.get(this) }

    /** 程序化改开关状态时跳过监听（原版 setChecked 也会回调监听，这里显式屏蔽）。 */
    private var syncingCreate = false

    override fun initContentView() {
        binding = SettingNotifyActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_notify_activity)

        binding.layoutNotify.setOnClickListener {
            startActivity(
                Intent(this, dev.shoreninth.rine.auto.AutoNotifySettingActivity::class.java)
            )
        }

        // 进入页面时按当前配置补齐排期（重装/系统清理掉任务后仍能恢复）
        NotifyReminder.sync(this)

        // 开关自身的触摸转发会再触发整行点击（弹出时间选择），这里断开，保持「点开关=启用、点行=改时间」
        binding.layoutNotifyCreate.getSwitch().setOnTouchListener(null)
        binding.switchNotifyCredit.getSwitch().setOnTouchListener(null)
        binding.switchNotifyBorrow.getSwitch().setOnTouchListener(null)

        // 每日记账提醒（原版 main/budget/g case 1：拨开即用已存时间生效并排期）
        binding.layoutNotifyCreate.setCheckedWithoutAnim(settings.notifyCreate)
        binding.layoutNotifyCreate.setOnCheckedChangeListener { _, checked ->
            if (syncingCreate) return@setOnCheckedChangeListener
            if (!checked) {
                settings.notifyCreate = false
                NotifyReminder.sync(this)
                return@setOnCheckedChangeListener
            }
            val hour = settings.notifyCreateTime.coerceIn(0, 23)
            settings.notifyCreate = true
            setNotifyCreateChecked(true)
            updateSubTitle(binding.layoutNotifyCreate, hour)
            NotifyReminder.sync(this)
            // 原版 e1 case 0：拨开即启用已保存时间，并弹「判断规则」说明
            SettingNav.message(
                this,
                getString(R.string.tip),
                getString(R.string.setting_notify_create_tip, SettingOptions.hourLabel(hour))
            )
            requestNotificationPermission()
        }
        updateSubTitle(binding.layoutNotifyCreate, settings.notifyCreateTime)
        binding.layoutNotifyCreate.setOnClickListener { pickHour { hour ->
            settings.notifyCreateTime = hour
            updateSubTitle(binding.layoutNotifyCreate, hour)
            NotifyReminder.sync(this)
        } }

        // 信用账户还款提醒
        binding.switchNotifyCredit.setCheckedWithoutAnim(settings.notifyCredit)
        binding.switchNotifyCredit.setOnCheckedChangeListener { _, checked ->
            settings.notifyCredit = checked
            DueNotify.syncCredit(this)
        }
        updateSubTitle(binding.switchNotifyCredit, settings.notifyCreditTime)
        binding.switchNotifyCredit.setOnClickListener { pickHour { hour ->
            settings.notifyCreditTime = hour
            updateSubTitle(binding.switchNotifyCredit, hour)
            DueNotify.syncCredit(this)
        } }

        // 借贷收还款提醒
        binding.switchNotifyBorrow.setCheckedWithoutAnim(settings.notifyBorrow)
        binding.switchNotifyBorrow.setOnCheckedChangeListener { _, checked ->
            settings.notifyBorrow = checked
            DueNotify.syncBorrow(this)
        }
        updateSubTitle(binding.switchNotifyBorrow, settings.notifyBorrowTime)
        binding.switchNotifyBorrow.setOnClickListener { pickHour { hour ->
            settings.notifyBorrowTime = hour
            updateSubTitle(binding.switchNotifyBorrow, hour)
            DueNotify.syncBorrow(this)
        } }
    }

    private fun updateSubTitle(view: dev.shoreninth.rine.widget.CommonSettingSwitch, hour: Int) {
        view.setSubTitle(getString(R.string.setting_notify_create_sub_title, SettingOptions.hourLabel(hour)))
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

    /** 程序化勾选/取消「每日记账提醒」，不重复触发监听。 */
    private fun setNotifyCreateChecked(checked: Boolean) {
        syncingCreate = true
        binding.layoutNotifyCreate.setCheckedWithoutAnim(checked)
        syncingCreate = false
        if (!checked) {
            settings.notifyCreate = false
            NotifyReminder.sync(this)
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
            .setSmallIcon(R.drawable.oentap_notify)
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
