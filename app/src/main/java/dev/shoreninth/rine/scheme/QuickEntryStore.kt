package dev.shoreninth.rine.scheme

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 「首页显示」的快捷入口列表（原版 main/entry/HomeQuickEntryConfig + AppConfigEntity key = home_quick_entry）。
 *
 * 只存入口 id 的数组，id 含义见 [QuickEntryDefs]；默认值与原版一致：
 * 周期记账(4)、报销管理(7)、应收款(6)、应付款(5)。
 */
object QuickEntryStore {

    private const val KEY_HOME_QUICK_ENTRY = "home_quick_entry"

    private val DEFAULT_IDS = listOf(4, 7, 6, 5)

    private val gson = Gson()

    private val mutex = Mutex()

    private val listType = object : TypeToken<List<Int>>() {}.type

    /** 首页显示中的入口 id（无配置时返回默认值）。 */
    suspend fun homeIds(context: Context): List<Int> = mutex.withLock {
        val raw = AppDatabase.get(context).appConfigDao().get(KEY_HOME_QUICK_ENTRY)
        val list = try {
            if (raw.isNullOrEmpty()) null else gson.fromJson<List<Int>?>(raw, listType)
        } catch (e: Exception) {
            null
        }
        if (list.isNullOrEmpty()) DEFAULT_IDS else list.filter { it != -1 && it != 8 }
    }

    /** 保存首页显示列表（空列表回落到默认值，避免首页完全没有入口）。 */
    suspend fun save(context: Context, ids: List<Int>) {
        mutex.withLock {
            val value = if (ids.isEmpty()) DEFAULT_IDS else ids
            AppDatabase.get(context).appConfigDao().put(
                AppConfigEntity(key = KEY_HOME_QUICK_ENTRY, value = gson.toJson(value, listType))
            )
        }
    }
}
