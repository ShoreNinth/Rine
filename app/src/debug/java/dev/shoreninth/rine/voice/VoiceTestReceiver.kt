package dev.shoreninth.rine.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.launch

/**
 * 仅 debug 构建：把一句「假装的语音识别结果」直接喂进真实链路。
 *
 * 模拟器没有麦克风输入，无法真说一句话，所以用广播把识别文本注入，
 * 后面走的完全是 [VoiceParser] + [VoiceMatcher] + DetailCreateActivity 的预选代码。
 *
 * adb 用法：
 * `adb shell am broadcast -a dev.shoreninth.rine.action.TEST_VOICE -n dev.shoreninth.rine/.voice.VoiceTestReceiver --es text "晚餐支出20,招商银行"`
 */
class VoiceTestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val result = VoiceParser.parse(text)
        Log.i(TAG, "voice text=[$text] parsed=$result")
        if (result == null) return
        val pending = goAsync()
        CoroutineScopeHolder.scope.launch {
            try {
                val db = AppDatabase.get(context)
                val categories = db.categoryDao().list(0) + db.categoryDao().list(1)
                val subs = db.subCategoryDao().all().filter { it.detailType == result.detailType }
                val accounts = db.accountDao().all()
                val books = db.accountBookDao().all()
                val match = VoiceMatcher.match(text, categories, subs, accounts, books)
                Log.i(TAG, "match type=${match.typeName}(${match.typeId}) item=${match.itemTypeName}(${match.itemTypeId}) account=${match.accountName}(${match.accountId})")
                val target = Intent(context, DetailCreateActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(DetailCreateActivity.EXTRA_VOICE_AMOUNT, result.amount)
                    putExtra(DetailCreateActivity.EXTRA_VOICE_TYPE, result.detailType)
                    putExtra(DetailCreateActivity.EXTRA_VOICE_REMARK, result.remark)
                    putExtra(DetailCreateActivity.EXTRA_VOICE_TIME, VoiceParser.resolveTime(result.dayOffset))
                    if (!match.isEmpty) {
                        putExtra(DetailCreateActivity.EXTRA_VOICE_TYPE_ID, match.typeId)
                        putExtra(DetailCreateActivity.EXTRA_VOICE_ITEM_TYPE_ID, match.itemTypeId)
                        putExtra(DetailCreateActivity.EXTRA_VOICE_ACCOUNT_ID, match.accountId)
                        putExtra(DetailCreateActivity.EXTRA_VOICE_BOOK_ID, match.bookId)
                    }
                }
                context.startActivity(target)
                Log.i(TAG, "started DetailCreateActivity amount=${result.amount} detailType=${result.detailType}")
            } catch (e: Exception) {
                Log.w(TAG, "voice test failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "XxVoiceTest"
        const val EXTRA_TEXT = "text"
    }
}

/** 接收器里没有 lifecycle，用进程级协程作用域。 */
internal object CoroutineScopeHolder {
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)
}
