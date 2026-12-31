package dev.shoreninth.rine.extra

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity

/**
 * 常用备注（原版 ObjectBox 表 CommonRemarkEntity）。
 *
 * 新工程没有单独的常用备注表，按 Lead 的约定序列化成 JSON 存在 AppConfigEntity：
 *   key = "common_remark"，value = [{"remark":"早餐","order":1700000000000}, ...]
 */
data class CommonRemark(
    var remark: String = "",
    /** 排序值，越小越靠前（原版 CommonRemarkEntity.order）。 */
    var order: Long = 0L
)

object CommonRemarkStore {

    /** AppConfigEntity 里的键名。 */
    const val KEY = "common_remark"

    private val gson = Gson()
    private val listType = object : TypeToken<List<CommonRemark>>() {}.type

    /** 读取全部常用备注（按 order 升序）。 */
    suspend fun load(context: Context): MutableList<CommonRemark> {
        val json = try {
            AppDatabase.get(context).appConfigDao().get(KEY)
        } catch (e: Exception) {
            null
        }
        if (json.isNullOrBlank()) return mutableListOf()
        val parsed: List<CommonRemark>? = try {
            gson.fromJson(json, listType)
        } catch (e: Exception) {
            null
        }
        return (parsed ?: emptyList()).sortedBy { it.order }.toMutableList()
    }

    /** 覆盖保存。 */
    suspend fun save(context: Context, list: List<CommonRemark>) {
        val json = gson.toJson(list)
        AppDatabase.get(context).appConfigDao().put(AppConfigEntity(key = KEY, value = json))
    }

    /** 新增一条（order 取当前时间，排到最后）。 */
    suspend fun add(context: Context, remark: String): Boolean {
        val text = remark.trim()
        if (text.isEmpty()) return false
        val list = load(context)
        if (list.any { it.remark == text }) return false
        list.add(CommonRemark(remark = text, order = System.currentTimeMillis()))
        save(context, list)
        return true
    }

    /** 修改第 [index] 条。 */
    suspend fun update(context: Context, index: Int, remark: String): Boolean {
        val text = remark.trim()
        if (text.isEmpty()) return false
        val list = load(context)
        val item = list.getOrNull(index) ?: return false
        if (list.any { it.remark == text && it !== item }) return false
        item.remark = text
        save(context, list)
        return true
    }

    /** 删除第 [index] 条。 */
    suspend fun delete(context: Context, index: Int) {
        val list = load(context)
        if (index !in list.indices) return
        list.removeAt(index)
        save(context, list)
    }

    /** 拖动排序后整体保存（[list] 已是目标顺序）。 */
    suspend fun saveOrder(context: Context, list: List<CommonRemark>) {
        save(context, list)
    }
}
