package dev.shoreninth.rine.auto

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 自动记账常驻通知（原版 b4.b + setting/AutoNotifySettingActivity）。
 *
 * - 原生样式：普通 Notification（标题 + 数据一/数据二，带 记一笔/模板/暂停 操作）；
 * - 经典样式：RemoteViews（res/layout/auto_notify_layout.xml，点图标暂停、点内容打开应用）。
 *
 * 无障碍服务连接后使用同一通知进入前台，设置变更和暂停操作继续更新该通知。
 */
object AutoNotifyManager {

    private const val TAG = "XxAutoNotify"
    private const val NOTIFY_ID = -2
    private const val CHANNEL_ID = "xxjz_auto_foreground"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 刷新常驻通知；设置未开启时移除通知。 */
    fun update(context: Context, paused: Boolean = false) {
        val app = context.applicationContext
        val settings = AutoSettings.get(app)
        if (!settings.enabled) {
            cancel(app)
            return
        }
        scope.launch {
            try {
                val data = buildDataText(app, settings)
                val notification = buildNotification(app, settings, paused, data)
                withContext(Dispatchers.Main) {
                    notifySafely(app, notification)
                }
            } catch (e: Exception) {
                Log.w(TAG, "构建常驻通知失败", e)
            }
        }
    }

    /** 将无障碍服务提升为前台服务，降低系统在后台清理进程的概率。 */
    fun startForeground(service: Service, paused: Boolean = false) {
        val app = service.applicationContext
        val settings = AutoSettings.get(app)
        if (!settings.enabled) {
            stopForeground(service)
            return
        }
        scope.launch {
            try {
                val data = buildDataText(app, settings)
                val notification = buildNotification(app, settings, paused, data)
                withContext(Dispatchers.Main) {
                    if (!AutoSettings.get(app).enabled) return@withContext
                    try {
                        service.startForeground(NOTIFY_ID, notification)
                    } catch (e: SecurityException) {
                        Log.w(TAG, "启动自动记账前台服务失败", e)
                    } catch (e: Exception) {
                        Log.w(TAG, "启动自动记账前台服务失败", e)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "构建常驻通知失败", e)
            }
        }
    }

    fun stopForeground(service: Service) {
        try {
            service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
            Log.w(TAG, "停止自动记账前台服务失败", e)
        }
        cancel(service)
    }

    fun cancel(context: Context) {
        try {
            NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFY_ID)
        } catch (e: Exception) {
            Log.w(TAG, "取消常驻通知失败", e)
        }
    }

    // ---- 通知数据 ----

    private suspend fun buildDataText(context: Context, settings: AutoSettings): String? {
        if (settings.notifyOnlyTitle) return null
        val pieces = mutableListOf<String>()
        AutoNotifyData.text(context, settings, settings.notifyData1)?.let { pieces.add(it) }
        AutoNotifyData.text(context, settings, settings.notifyData2)?.let { pieces.add(it) }
        return pieces.joinToString(" · ").ifEmpty { null }
    }

    // ---- 通知构建 ----

    private fun buildNotification(
        context: Context,
        settings: AutoSettings,
        paused: Boolean,
        dataText: String?
    ): Notification {
        ensureChannel(context)
        val title = context.getString(R.string.notify_channel_auto_create) +
            if (paused) "（已暂停）" else ""
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.oentap_mark)
            .setContentTitle(title)
            .setOngoing(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(launchPendingIntent(context))

        if (settings.notifyStyle == AutoSettings.NOTIFY_STYLE_CLASSIC) {
            val remote = buildRemoteViews(context, settings, title, dataText)
            builder.setCustomContentView(remote)
            builder.setCustomBigContentView(remote)
        } else {
            if (!dataText.isNullOrEmpty()) builder.setContentText(dataText)
            if (!settings.notifyHideCreate) {
                builder.addAction(
                    0,
                    context.getString(R.string.shortcut_create),
                    activityPendingIntent(context, DetailCreateActivity::class.java, 1)
                )
            }
            if (!settings.notifyHideTemplate) {
                builder.addAction(
                    0,
                    context.getString(R.string.template_title),
                    activityPendingIntent(context, DetailCreateActivity::class.java, 2)
                )
            }
            builder.addAction(
                0,
                context.getString(
                    if (paused) R.string.notify_auto_create_action_run
                    else R.string.notify_auto_create_action_pause
                ),
                pausePendingIntent(context)
            )
        }
        return builder.build()
    }

    private fun buildRemoteViews(
        context: Context,
        settings: AutoSettings,
        title: String,
        dataText: String?
    ): RemoteViews {
        val remote = RemoteViews(context.packageName, R.layout.auto_notify_layout)
        remote.setTextViewText(
            R.id.tv_title,
            if (dataText.isNullOrEmpty()) title else title + "  " + dataText
        )
        remote.setViewVisibility(R.id.img_logo, if (settings.notifyHideLogo) View.GONE else View.VISIBLE)
        remote.setViewVisibility(
            R.id.tv_template,
            if (settings.notifyHideTemplate) View.GONE else View.VISIBLE
        )
        remote.setViewVisibility(R.id.tv_create, if (settings.notifyHideCreate) View.GONE else View.VISIBLE)
        val openIntent = launchPendingIntent(context)
        val pauseIntent = pausePendingIntent(context)
        val createIntent = activityPendingIntent(context, DetailCreateActivity::class.java, 1)
        val templateIntent = activityPendingIntent(context, DetailCreateActivity::class.java, 2)
        when (settings.notifyAction) {
            0 -> {
                remote.setOnClickPendingIntent(R.id.img_logo, pauseIntent)
                remote.setOnClickPendingIntent(R.id.layout_content, openIntent)
            }
            1 -> {
                remote.setOnClickPendingIntent(R.id.img_logo, openIntent)
                remote.setOnClickPendingIntent(R.id.layout_content, pauseIntent)
            }
            else -> {
                remote.setOnClickPendingIntent(R.id.img_logo, openIntent)
                remote.setOnClickPendingIntent(R.id.layout_content, openIntent)
            }
        }
        remote.setOnClickPendingIntent(R.id.tv_create, createIntent)
        remote.setOnClickPendingIntent(R.id.tv_template, templateIntent)
        return remote
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val name = context.getString(R.string.notify_channel_auto_create)
        val channel = NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        channel.lockscreenVisibility = Notification.VISIBILITY_SECRET
        manager.createNotificationChannel(channel)
    }

    private fun launchPendingIntent(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 0, intent, pendingFlags())
    }

    private fun activityPendingIntent(
        context: Context,
        clazz: Class<*>,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, clazz)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.action = System.currentTimeMillis().toString()
        return PendingIntent.getActivity(context, requestCode, intent, pendingFlags())
    }

    private fun pausePendingIntent(context: Context): PendingIntent {
        val intent = Intent(AutoServiceReceiver.ACTION_PAUSE)
        intent.setPackage(context.packageName)
        return PendingIntent.getBroadcast(context, 0, intent, pendingFlags())
    }

    private fun pendingFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

    private fun notifySafely(context: Context, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(NOTIFY_ID, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "没有通知权限，常驻通知未显示", e)
        } catch (e: Exception) {
            Log.w(TAG, "显示常驻通知失败", e)
        }
    }
}
