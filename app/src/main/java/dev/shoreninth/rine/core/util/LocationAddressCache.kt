package dev.shoreninth.rine.core.util

import android.content.Context
import dev.shoreninth.rine.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 位置 id → 「地址」文本的进程内缓存。
 *
 * 明细行渲染器需要把「记账位置」拼进第二行（原版 `entity/LocationEntity.java:9-16`：
 * `location_show_detail` 打开时优先 addressDetail，否则优先 address）。
 * 渲染器是纯视图层拿不到数据库，而各明细列表页（明细/搜索/日历/图表下钻/回收站）
 * 都复用同一个 [dev.shoreninth.rine.detail.DetailRowRenderer]，逐页注入重复且易漏，
 * 所以这里做一份缓存：App 启动刷新一次，记账保存/位置变更后由调用方 `refresh`。
 */
object LocationAddressCache {

    @Volatile
    private var addresses: Map<Long, String> = emptyMap()

    @Volatile
    private var showDetail: Boolean = false

    fun get(): Map<Long, String> = addresses

    /** 后台刷新（不需要挂起等待）。 */
    fun refreshAsync(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                refresh(app)
            } catch (ignored: Exception) {
                // 读失败保持旧缓存
            }
        }
    }

    /** 同步刷新：地址口径开关与位置表一起重读。 */
    suspend fun refresh(context: Context) {
        try {
            val db = AppDatabase.get(context)
            // 与记账页同源：开关只存在 app_config 的 location_show_detail（原版 x9.d.d / c3/e.java:192）。
            val detail = try {
                db.appConfigDao().get("location_show_detail")?.toBoolean() ?: false
            } catch (e: Exception) {
                showDetail
            }
            showDetail = detail
            addresses = db.locationDao().all().associate { location ->
                val text = if (detail) {
                    location.addressDetail?.takeIf { it.isNotEmpty() } ?: location.address.orEmpty()
                } else {
                    location.address?.takeIf { it.isNotEmpty() } ?: location.addressDetail.orEmpty()
                }
                location.id to text
            }
        } catch (ignored: Exception) {
            // 读失败保持旧缓存
        }
    }
}
