package dev.shoreninth.rine.extra

import android.content.Context
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * 自定义账户类型（原版 AccountGroupEntity）。
 *
 * 原版有自己的表，id 从 100 起递增（CUSTOM_ID_START）；新工程不允许新增表结构以外的东西，
 * 所以按任务约定存进 AppConfigEntity（key = [ExtraKeys.CUSTOM_TYPES]）：
 * `[{"id":100,"name":"公积金","remark":"","order":100}]`
 *
 * type 的取值口径与原版一致：0~7 内置类型，>=100 自定义类型。
 */
data class ExtraAccountType(
    val id: Long,
    val name: String,
    val remark: String = "",
    val order: Long = 0
)

object ExtraAccountTypes {

    /** 原版 AccountGroupEntity.CUSTOM_ID_START。 */
    const val CUSTOM_ID_START = 100L

    // ---------------- 读写 ----------------

    suspend fun load(db: AppDatabase): List<ExtraAccountType> {
        val array = ExtraConfig.getArray(db, ExtraKeys.CUSTOM_TYPES)
        val list = ArrayList<ExtraAccountType>(array.length())
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val id = obj.optLong("id", 0L)
            val name = obj.optString("name", "")
            if (id <= 0L || name.isEmpty()) continue
            list.add(
                ExtraAccountType(
                    id = id,
                    name = name,
                    remark = obj.optString("remark", ""),
                    order = obj.optLong("order", id)
                )
            )
        }
        return list.sortedBy { it.order }
    }

    suspend fun save(db: AppDatabase, types: List<ExtraAccountType>) {
        val array = JSONArray()
        types.forEach { type ->
            array.put(
                JSONObject()
                    .put("id", type.id)
                    .put("name", type.name)
                    .put("remark", type.remark)
                    .put("order", type.order)
            )
        }
        ExtraConfig.put(db, ExtraKeys.CUSTOM_TYPES, array.toString())
    }

    /**
     * 新建自定义类型，返回新 id；重名（内置或已存在）返回 null。
     * id 规则同原版：max(100, 已有最大 id) + 1。
     */
    suspend fun create(
        context: Context,
        db: AppDatabase,
        name: String,
        remark: String
    ): Long? {
        if (isNameDuplicated(context, db, name, 0L)) return null
        val types = load(db)
        val maxId = types.maxOfOrNull { it.id } ?: 0L
        val id = maxOf(CUSTOM_ID_START, maxId) + 1L
        val entity = ExtraAccountType(id = id, name = name, remark = remark, order = id)
        save(db, types + entity)
        return id
    }

    /** 更新自定义类型；重名返回 false。 */
    suspend fun update(
        context: Context,
        db: AppDatabase,
        id: Long,
        name: String,
        remark: String
    ): Boolean {
        val types = load(db)
        if (types.none { it.id == id }) return false
        if (isNameDuplicated(context, db, name, id)) return false
        save(db, types.map { if (it.id == id) it.copy(name = name, remark = remark) else it })
        return true
    }

    /** 删除自定义类型（该类型下还有账户时返回 false）。 */
    suspend fun delete(db: AppDatabase, id: Long): Boolean {
        if (db.accountDao().byType(id.toInt()).isNotEmpty()) return false
        val types = load(db)
        if (types.none { it.id == id }) return false
        save(db, types.filterNot { it.id == id })
        return true
    }

    /** 名称是否重复（排除 excludeId）；内置类型名也算重复。 */
    suspend fun isNameDuplicated(
        context: Context,
        db: AppDatabase,
        name: String,
        excludeId: Long
    ): Boolean {
        if (AccountTypes.names(context).any { it == name }) return true
        return load(db).any { it.id != excludeId && it.name == name }
    }

    // ---------------- 文案 / 图标 ----------------

    /** 全部类型名：内置 0~7 + 自定义（按 order）。 */
    suspend fun names(context: Context, db: AppDatabase): LinkedHashMap<Int, String> {
        val result = LinkedHashMap<Int, String>()
        AccountTypes.names(context).forEachIndexed { index, name -> result[index] = name }
        load(db).forEach { result[it.id.toInt()] = it.name }
        return result
    }

    /** 单个类型名：内置走 arrays，自定义查 app_config，查不到回落「自定义账户类型」。 */
    suspend fun nameOf(context: Context, db: AppDatabase, type: Int): String {
        val builtin = AccountTypes.names(context)
        if (type >= 0 && type < builtin.size) return builtin[type]
        return load(db).firstOrNull { it.id == type.toLong() }?.name
            ?: context.getString(R.string.account_type_custom)
    }

    /** 是否自定义类型（>= 100）。 */
    fun isCustom(type: Int): Boolean = type.toLong() >= CUSTOM_ID_START

    /** 分组图标（原版 AccountGroupEntity.a(int)）。 */
    fun groupIcon(type: Int): Int = when (type) {
        AccountEntity.TYPE_CASH -> R.drawable.ic_account_cash
        AccountEntity.TYPE_DEBIT -> R.drawable.ic_account_card
        AccountEntity.TYPE_CREDIT -> R.drawable.ic_account_card2
        AccountEntity.TYPE_NET -> R.drawable.ic_account_net
        AccountEntity.TYPE_INVEST -> R.drawable.ic_account_card4
        AccountEntity.TYPE_STORED -> R.drawable.ic_account_card3
        AccountEntity.TYPE_VIRTUAL -> R.drawable.ic_account_cloud
        AccountEntity.TYPE_BORROW -> R.drawable.ic_account_borrow
        else -> R.drawable.ic_account_custom
    }

    // ---------------- 分组顺序（对应原版 j.f 的 order 字段） ----------------

    /** 分组顺序：逗号分隔的 type 列表（自定义类型也在这里排）。 */
    suspend fun loadGroupOrder(db: AppDatabase): List<Int> {
        val raw = ExtraConfig.get(db, ExtraKeys.GROUP_ORDER) ?: return emptyList()
        if (raw.isEmpty()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }

    suspend fun saveGroupOrder(db: AppDatabase, order: List<Int>) {
        ExtraConfig.put(db, ExtraKeys.GROUP_ORDER, order.joinToString(","))
    }

    /**
     * 把顺序列表应用到分组：先按列表顺序，未列出的排后面。
     *
     * 没有自定义顺序时按原版 account/vm/j.java:16-42 的默认值排：信用分组（type=2）order=0 排最前，
     * 其余分组 order=type+1（即现金 1 / 储蓄 3 / 净资产管理 4 …），隐藏组恒最后。
     */
    fun sortGroups(types: List<Int>, order: List<Int>): List<Int> {
        val index = order.withIndex().associate { it.value to it.index }
        fun defaultOrder(type: Int): Int = if (type == AccountEntity.TYPE_CREDIT) 0 else type + 1
        return types.sortedWith(
            compareBy({ index[it] ?: defaultOrder(it) }, { it })
        )
    }

    // ---------------- 分组展开状态（对应原版 AccountGroupEntity.close） ----------------

    /** 读取各分组是否展开；没有记录的分组按展开处理。 */
    suspend fun loadGroupExpand(db: AppDatabase): Map<Int, Boolean> {
        val raw = ExtraConfig.get(db, ExtraKeys.GROUP_EXPAND) ?: return emptyMap()
        if (raw.isEmpty()) return emptyMap()
        val result = LinkedHashMap<Int, Boolean>()
        raw.split(",").forEach { entry ->
            val parts = entry.split(":")
            if (parts.size != 2) return@forEach
            val type = parts[0].trim().toIntOrNull() ?: return@forEach
            result[type] = parts[1].trim() == "1"
        }
        return result
    }

    suspend fun saveGroupExpand(db: AppDatabase, values: Map<Int, Boolean>) {
        if (values.isEmpty()) return
        val raw = values.entries.joinToString(",") { (type, expanded) ->
            type.toString() + ":" + if (expanded) "1" else "0"
        }
        ExtraConfig.put(db, ExtraKeys.GROUP_EXPAND, raw)
    }
}
