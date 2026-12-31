package dev.shoreninth.rine.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage
import android.util.Log
import dev.shoreninth.rine.auto.AutoPipeline
import dev.shoreninth.rine.auto.data.AutoSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 短信广播接收（原版 setting/auto/service/SmsBroadcastReceiver）。
 *
 * 流程与原版一致：开关「短信识别」→ 读 PDU → 拼正文 → 去掉换行 →
 * 命中「短信过滤」关键字就丢弃 → 写入短信记录 → 解析银行账单 → 弹「自动记账」确认面板
 * （[SmsAuto.submit] → [dev.shoreninth.rine.auto.AutoConfirmHost]，关掉确认面板时直接入账或进草稿箱）。
 *
 * 通知（原版 `setting/auto/service/SmsDialogReceiver`）：
 * - 不弹面板（草稿/直接入账）时由 [SmsNotifier] 发「识别到一条新短信」通知，点通知进短信列表；
 * - 面板已弹出（[AutoConfirmHost]）或保存成功后撤销通知。
 *
 * Manifest 需要注册（原文见交付说明）：
 * ```
 * <receiver android:name="dev.shoreninth.rine.sms.SmsBroadcastReceiver"
 *     android:exported="true" android:permission="android.permission.BROADCAST_SMS">
 *     <intent-filter android:priority="1000">
 *         <action android:name="android.provider.Telephony.SMS_RECEIVED" />
 *     </intent-filter>
 * </receiver>
 * ```
 */
class SmsBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val app = context.applicationContext
        val settings = AutoSettings.get(app)
        if (!settings.smsEnabled) return

        val messages = readMessages(intent)
        if (messages.isEmpty()) return
        val content = buildContent(messages) ?: return
        val time = messages.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
        val address = messages.firstOrNull()?.originatingAddress

        // 广播里不能阻塞主线程，用 goAsync 保活到 IO 协程结束
        val pending = goAsync()
        scope.launch {
            try {
                // 命中过滤名单（关键字 / 号码）时 add 返回 null，直接丢弃
                val record = SmsStore.add(
                    app,
                    content,
                    time,
                    applyFilter = true,
                    address = address
                ) ?: return@launch
                val model = SmsStore.parse(record) ?: return@launch
                when (SmsAuto.submit(app, model)) {
                    SmsAuto.RESULT_SAVED -> {
                        AutoPipeline.toast(app, "已自动记账")
                        runCatching { SmsNotifier.cancel(app) }
                    }
                    // 面板已经弹出（或已发确认通知），不再 toast 打扰
                    SmsAuto.RESULT_PANEL -> Unit
                    SmsAuto.RESULT_DRAFT -> {
                        AutoPipeline.toast(app, "识别到一条账单短信，已存入草稿箱")
                        runCatching { SmsNotifier.notify(app, record) }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "短信识别失败", e)
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    private fun readMessages(intent: Intent): List<SmsMessage> = try {
        Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull() ?: emptyList()
    } catch (e: Exception) {
        Log.w(TAG, "读取短信 PDU 失败", e)
        emptyList()
    }

    /** 多段短信拼成一条，去掉换行（原版同样 replace("\r"/"\n")）。 */
    private fun buildContent(messages: List<SmsMessage>): String? {
        val builder = StringBuilder()
        messages.forEach { message ->
            val text = message.displayMessageBody ?: message.messageBody
            if (!text.isNullOrEmpty()) builder.append(text)
        }
        if (builder.isEmpty()) return null
        return builder.toString().replace("\r", "").replace("\n", "").trim().ifEmpty { null }
    }

    companion object {

        private const val TAG = "XxSms"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
