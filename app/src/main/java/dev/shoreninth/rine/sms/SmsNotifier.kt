package dev.shoreninth.rine.sms

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.AutoConfirmHost

/**
 * 短信账单的通知（原版 `setting/auto/service/SmsDialogReceiver` 的入口：点通知进短信列表）。
 *
 * 原版行为：识别到账单短信后发一条通知，点开进 [SmsActivity]（列表）或直接打开该条短信的解析结果。
 * 本工程补上这条链路：确认面板被关掉（[dev.shoreninth.rine.auto.data.AutoSettings.confirmPanel] = false）
 * 且没有自动入账时，用通知告诉用户「识别到一条账单短信」，点通知进短信列表。
 *
 * 通知渠道在 O+ 需要显式创建；重复通知用固定 id，后一条覆盖前一条（与原版「只保留最新一条」一致）。
 */
object SmsNotifier {

    private const val CHANNEL_ID = "sms_bill"
    private const val CHANNEL_NAME = "短信账单"
    private const val NOTIFICATION_ID = 4101

    /** 发一条「识别到账单短信」通知；权限被拒或渠道不可用时不抛异常。 */
    fun notify(context: Context, record: SmsRecord) {
        val app = context.applicationContext
        ensureChannel(app)
        // 点通知：优先打开该条短信的确认面板（原版 SmsDialogReceiver 的 parse(…, 2) 分支）；
        // 拿不到对应短信时退回到短信列表。
        val intent = Intent(app, SmsActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(SmsActivity.EXTRA_SMS_ID, record.id)
        }
        val pending = PendingIntent.getActivity(
            app,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val amountText = if (record.amount > 0.0) {
            dev.shoreninth.rine.core.util.AmountUtils.grouped(record.amount)
        } else {
            ""
        }
        val title = if (amountText.isEmpty()) {
            app.getString(R.string.sms_notify_title)
        } else {
            app.getString(R.string.sms_notify_title_amount, amountText)
        }
        val channel = record.channel.orEmpty()
        val summary = if (channel.isEmpty()) record.content else channel + " · " + record.content
        val builder = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sms)
            .setContentTitle(title)
            .setContentText(summary.take(80))
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
        try {
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, builder.build())
        } catch (e: SecurityException) {
            // 用户没给通知权限：静默失败，短信记录本身仍在列表里
        }
    }

    /** 取消通知（用户处理完该条短信后调用）。 */
    fun cancel(context: Context) {
        try {
            NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFICATION_ID)
        } catch (e: Exception) {
            // 忽略
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.sms_notify_channel)
            }
        )
    }
}
