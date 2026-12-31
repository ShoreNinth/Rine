package dev.shoreninth.rine.core.util

import android.content.Context
import dev.shoreninth.rine.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 成员 id → 名称的进程内缓存。
 *
 * 明细行渲染器需要「角色」名字（原版 `item_show_member` 打开时第二行会显示角色），
 * 但渲染器是纯视图层、拿不到数据库；成员数量很少且改动不频繁，
 * 所以这里做一份缓存，App 启动时与成员增删改后刷新。
 */
object MemberNamesCache {

    @Volatile
    private var names: Map<Long, String> = emptyMap()

    fun get(): Map<Long, String> = names

    /** 后台刷新（不需要挂起等待）。 */
    fun refreshAsync(context: Context) {
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                names = AppDatabase.get(app).memberDao().all()
                    .filter { !it.isDelete }
                    .associate { it.id to it.name }
            } catch (ignored: Exception) {
                // 读失败保持旧缓存
            }
        }
    }

    /** 同步刷新（成员管理页保存后调用，保证返回列表时已是新数据）。 */
    suspend fun refresh(context: Context) {
        try {
            names = AppDatabase.get(context).memberDao().all()
                .filter { !it.isDelete }
                .associate { it.id to it.name }
        } catch (ignored: Exception) {
        }
    }
}
