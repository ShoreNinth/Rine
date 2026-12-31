package dev.shoreninth.rine.auto

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import dev.shoreninth.rine.auto.AutoAccessibilityService
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.data.AutoSourceMeta
import dev.shoreninth.rine.auto.parser.NotificationParser
import dev.shoreninth.rine.auto.parser.WechatNotificationParser

/**
 * 通知监听（NotificationListenerService）：从支付宝/银行/云闪付的支付通知里识别账单。
 *
 * 原版没有独立的通知监听服务（走的是无障碍 + 短信广播）；本工程按任务要求补上通知链路：
 * - 只处理首屏文本（标题 + 正文/大文本），做与短信相同的金额/商户抽取；
 * - 系统重复投递时按通知标识和内容去重；
 * - 识别结果与无障碍共用 AutoPipeline，所以「直接入账/待确认」开关对两条链路同时生效。
 *
 * 需要在 Manifest 注册：
 * permission=android.permission.BIND_NOTIFICATION_LISTENER_SERVICE
 * intent-filter action=android.service.notification.NotificationListenerService
 */
class AutoNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        val settings = AutoSettings.get(this)
        if (!settings.enabled || AutoAccessibilityService.paused) return
        val config = settings.sourceConfig()
        if (!config.acceptsNotification(pkg)) return
        val wechat = config.isWechat(pkg)
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (lines != null && lines.size > 1) return
        val content = bigText?.takeIf { it.isNotBlank() } ?: text?.takeIf { it.isNotBlank() } ?: lines?.singleOrNull()?.toString()
        if (content.isNullOrEmpty() && title.isNullOrEmpty()) return

        val channel = AutoSourceMeta.appName(this, pkg).ifEmpty { pkg }
        val model = try {
            if (wechat) WechatNotificationParser.parse(title, content)
            else NotificationParser.parse(channel, title, content, sbn.postTime)
        } catch (e: Exception) {
            Log.w(TAG, "通知解析失败", e)
            null
        } ?: return
        if (!model.isValid()) return
        if (!accept(sbn.key, title, content)) return
        AutoPipeline.submit(this, model, pkg)
    }

    /** 10 分钟内同样的通知只处理一次。 */
    private fun accept(notificationKey: String, title: String?, content: String?): Boolean {
        val key = notificationKey + "|" + title + "|" + content
        val now = System.currentTimeMillis()
        synchronized(seen) {
            if (seen.size > 64) {
                val iterator = seen.entries.iterator()
                while (iterator.hasNext()) {
                    if (now - iterator.next().value > DEDUPE_MS) iterator.remove()
                }
            }
            val last = seen[key]
            if (last != null && now - last < DEDUPE_MS) return false
            seen[key] = now
        }
        return true
    }

    companion object {
        private const val TAG = "XxAutoNotifyListener"
        private const val DEDUPE_MS = 600_000L
        private val seen = HashMap<String, Long>()
    }
}
