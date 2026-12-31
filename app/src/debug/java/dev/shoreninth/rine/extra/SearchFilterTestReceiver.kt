package dev.shoreninth.rine.extra

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.shoreninth.rine.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 仅 debug 构建：用广播验证「高级筛选」的条件是否真的生效。
 *
 * 用法：
 *   adb shell am broadcast -a dev.shoreninth.rine.action.TEST_FILTER -p dev.shoreninth.rine --ei check 1
 *     check=1 只看已核对、2 只看未核对、0 不限
 *   adb shell am broadcast -a dev.shoreninth.rine.action.TEST_FILTER -p dev.shoreninth.rine --es address 有 --es link 无
 *
 * 输出命中条数与命中明细的 remark，直接对照库里的数据判断过滤是否正确。
 */
class SearchFilterTestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = AppDatabase.get(app)
                val check = intent.getIntExtra(EXTRA_CHECK, 0)
                val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
                val link = intent.getStringExtra(EXTRA_LINK).orEmpty()
                val filter = DetailFilter().apply {
                    if (check > 0) checkFlags = intArrayOf(check)
                    if (address.isNotBlank()) this.address = address
                    if (link.isNotBlank()) this.link = link
                }
                val all = db.detailDao().listRange(1L, 0L, System.currentTimeMillis() + 86_400_000L)
                val hit = filter.filter(all)
                Log.i(TAG, "条件 check=$check address=$address link=$link 总明细=${all.size} 命中=${hit.size}")
                hit.forEach { Log.i(TAG, "HIT remark=${it.remark} refundAccountId=${it.refundAccountId} locationId=${it.locationId} linkId=${it.linkId}") }
            } catch (e: Exception) {
                Log.w(TAG, "筛选测试失败", e)
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    companion object {
        private const val TAG = "XxFilterTest"
        const val ACTION = "dev.shoreninth.rine.action.TEST_FILTER"
        private const val EXTRA_CHECK = "check"
        private const val EXTRA_ADDRESS = "address"
        private const val EXTRA_LINK = "link"
    }
}
