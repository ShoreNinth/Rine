package dev.shoreninth.rine.auto

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.parser.PageKind
import dev.shoreninth.rine.auto.parser.ParsedDetail
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.DefaultData
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.sms.SmsAuto
import dev.shoreninth.rine.sms.SmsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 仅 debug 构建存在的测试入口：用 adb 广播模拟「无障碍服务识别到一笔账单」，
 * 走与线上完全相同的 AutoPipeline.submit → AutoConfirmHost → 悬浮面板 / 兜底页 链路。
 *
 * 用法：
 *   adb shell am broadcast -a dev.shoreninth.rine.action.TEST_AUTO_CONFIRM -p dev.shoreninth.rine --es shop 沙县小吃 --es amount 12.34 --ei type 0
 *   adb shell am broadcast -a dev.shoreninth.rine.action.TEST_AUTO_DUMP -p dev.shoreninth.rine
 *   adb shell am broadcast -a dev.shoreninth.rine.action.TEST_SMS -p dev.shoreninth.rine --es text "【招商银行】您尾号1234的账户消费人民币12.34元，商户：星巴克"
 *
 * TEST_SMS 走的是 SmsBroadcastReceiver 的完整链路（写入短信记录 → SmsParser → SmsAuto → 确认面板），
 * 只是把「读 PDU」换成广播里的文本，便于在没有真实短信的模拟器上验证。
 */
class AutoConfirmTestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val action = intent.action ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_CONFIRM -> submit(app, intent)
                    ACTION_DUMP -> dump(app)
                    ACTION_SMS -> submitSms(app, intent)
                    else -> Unit
                }
            } catch (e: Exception) {
                Log.w(TAG, "测试广播处理失败", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun submit(context: Context, intent: Intent) {
        val db = AppDatabase.get(context)
        DefaultData.initIfNeeded(db)
        val settings = AutoSettings.get(context)
        settings.enabled = true
        settings.confirmPanel = true
        val amount = intent.getStringExtra(EXTRA_AMOUNT)?.toDoubleOrNull() ?: 12.34
        val shop = intent.getStringExtra(EXTRA_SHOP) ?: "沙县小吃"
        val channel = intent.getStringExtra(EXTRA_CHANNEL) ?: "测试渠道"
        val account = intent.getStringExtra(EXTRA_ACCOUNT) ?: "现金"
        val detailType = intent.getIntExtra(EXTRA_TYPE, DetailEntity.TYPE_SPEEDING)
        val remark = intent.getStringExtra(EXTRA_REMARK) ?: shop
        val model = ParserModel(channel).apply {
            pageKind = PageKind.GENERIC
            this.shop = shop
            this.account = account
            entity = ParsedDetail(
                amount = amount,
                time = System.currentTimeMillis(),
                remark = remark,
                detailType = detailType
            )
        }
        Log.i(TAG, "提交测试识别结果 amount=" + amount + " shop=" + shop + " type=" + detailType)
        AutoPipeline.submit(context, model, PACKAGE_TEST)
        delay(500)
    }

    /** 模拟收到一条银行短信：写入短信记录 → 解析 → SmsAuto 提交（弹确认面板）。 */
    private suspend fun submitSms(context: Context, intent: Intent) {
        val db = AppDatabase.get(context)
        DefaultData.initIfNeeded(db)
        val settings = AutoSettings.get(context)
        settings.smsEnabled = true
        // --ez draft true：走「不弹面板 + 不直接入账」的草稿路径，用来验证短信通知兜底
        val draft = intent.getBooleanExtra(EXTRA_DRAFT, false)
        settings.confirmPanel = !draft
        if (draft) settings.directSave = false
        val text = intent.getStringExtra(EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: DEFAULT_SMS
        val record = SmsStore.add(
            context,
            text,
            System.currentTimeMillis(),
            applyFilter = true,
            address = "95555"
        )
        if (record == null) {
            Log.i(TAG, "测试短信被过滤或写入失败：" + text)
            return
        }
        val model = SmsStore.parse(record)
        if (model == null || !model.isValid()) {
            Log.i(TAG, "测试短信解析失败：" + record.content)
            return
        }
        Log.i(
            TAG,
            "提交测试短信 amount=" + model.entity.amount + " channel=" + model.channel +
                " shop=" + model.shop + " type=" + model.entity.detailType
        )
        val result = SmsAuto.submit(context, model)
        Log.i(TAG, "测试短信提交结果=" + result)
        delay(500)
    }

    private suspend fun dump(context: Context) {
        val db = AppDatabase.get(context)
        val now = System.currentTimeMillis()
        val rows = mutableListOf<String>()
        db.accountBookDao().all().forEach { book ->
            db.detailDao().listRange(book.id, 0L, now + 1_000L)
                .filter { it.from == DetailEntity.FROM_AUTO }
                .forEach { detail ->
                    rows += "AUTO_DETAIL book=" + book.name + " id=" + detail.id +
                        " time=" + detail.time + " amount=" + detail.amount +
                        " detailType=" + detail.detailType + " type=" + detail.typeId +
                        "/" + detail.itemTypeId + " account=" + detail.accountId +
                        " remark=" + detail.remark
                }
        }
        Log.i(TAG, "AUTO_DETAILS count=" + rows.size)
        rows.forEach { Log.i(TAG, it) }
    }

    companion object {
        private const val TAG = "XxAutoTest"
        private const val PACKAGE_TEST = "dev.shoreninth.rine.test"
        const val ACTION_CONFIRM = "dev.shoreninth.rine.action.TEST_AUTO_CONFIRM"
        const val ACTION_DUMP = "dev.shoreninth.rine.action.TEST_AUTO_DUMP"
        const val ACTION_SMS = "dev.shoreninth.rine.action.TEST_SMS"
        private const val DEFAULT_SMS = "【招商银行】您尾号1234的账户于11月18日消费人民币12.34元，商户：星巴克"
        private const val EXTRA_AMOUNT = "amount"
        private const val EXTRA_SHOP = "shop"
        private const val EXTRA_CHANNEL = "channel"
        private const val EXTRA_ACCOUNT = "account"
        private const val EXTRA_TYPE = "type"
        private const val EXTRA_REMARK = "remark"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_DRAFT = "draft"
    }
}
