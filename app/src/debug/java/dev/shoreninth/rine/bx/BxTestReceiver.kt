package dev.shoreninth.rine.bx

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.shoreninth.rine.data.AppDatabase

/**
 * 仅 debug：用广播直接跑真实的 saveBx / settlePre 链路，验证差额/报销款继承字段、
 * 合并结算照片、部分结清备注等口径（scheme_gaps G32/G39/G40）。
 */
class BxTestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                kotlinx.coroutines.runBlocking {
                    val repo = BxRepository(app)
                    val dao = AppDatabase.get(app).detailDao()
                    when (intent.action) {
                        ACTION_BX -> {
                            val ids = (intent.getStringExtra("ids") ?: "").split(",")
                                .mapNotNull { it.trim().toLongOrNull() }
                            val amount = intent.getDoubleExtra("amount", 0.0)
                            val finish = intent.getBooleanExtra("finish", true)
                            val account = intent.getLongExtra("account", 1L)
                            val selected = repo.details(ids)
                            val bookCur = selected.firstOrNull()?.let {
                                AppDatabase.get(app).accountBookDao().find(it.bookId)?.currency
                            } ?: 0
                            val currencies = selected.map { it.currency }.distinct()
                            val reportCurrency = if (currencies.size == 1) currencies.first() else bookCur
                            val result = repo.saveBx(
                                ids, amount, account, System.currentTimeMillis(), finish, null, reportCurrency
                            )
                            Log.d(TAG, "saveBx ids=" + ids + " amount=" + amount + " finish=" + finish +
                                " ok=" + result.success + " msg=" + result.message)
                        }
                        ACTION_PRE -> {
                            val ids = (intent.getStringExtra("ids") ?: "").split(",")
                                .mapNotNull { it.trim().toLongOrNull() }
                            val amount = intent.getDoubleExtra("amount", 0.0)
                            val merge = intent.getBooleanExtra("merge", false)
                            val account = intent.getLongExtra("account", 1L)
                            val result = repo.settlePre(ids, amount, account, System.currentTimeMillis(), merge)
                            Log.d(TAG, "settlePre ids=" + ids + " amount=" + amount + " merge=" + merge +
                                " ok=" + result.success + " msg=" + result.message)
                        }
                        else -> Unit
                    }
                    val rows = dao.listByBook(intent.getLongExtra("book", 1L))
                    rows.sortedByDescending { it.id }.take(6).forEach { d ->
                        Log.d(
                            TAG,
                            "row id=" + d.id + " type=" + d.typeName + "/" + d.itemTypeName +
                                " dt=" + d.detailType + " amount=" + d.amount + " isPre=" + d.isPre +
                                " bx=" + d.bx + " remark=" + d.remark + " img=" + d.img +
                                " tags=" + d.tagIds + " tagName=" + d.tagName +
                                " members=" + d.memberIds + " shop=" + d.shopId + "/" + d.shopName +
                                " cycleId=" + d.cycleId + " del=" + d.isDelete
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "bx test failed", e)
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        private const val TAG = "XxBxTest"
        const val ACTION_BX = "dev.shoreninth.rine.action.TEST_BX_SAVE"
        const val ACTION_PRE = "dev.shoreninth.rine.action.TEST_BX_SETTLE"
    }
}
