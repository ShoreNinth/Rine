package dev.shoreninth.rine.data.repo

import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.main.entry.CommonTypeItem

/** 旧数据中的默认账本使用 0，新建的默认账本使用 1。 */
internal fun bookIdMatches(entityBookId: Long, bookId: Long): Boolean =
    entityBookId == bookId || (bookId <= 1L && entityBookId == 0L)

/** 记一笔所需的数据读取。 */
class EntryRepository(private val db: AppDatabase) {

    /** 类别 / 二级分类的图标名（原版记一笔头部图标）。 */
    suspend fun iconName(detailType: Int, typeId: Long, itemTypeId: Long): String? {
        if (itemTypeId > 0) {
            db.subCategoryDao().all().firstOrNull { it.id == itemTypeId }?.icon?.let { return it }
        }
        db.categoryDao().list(detailType).firstOrNull { it.id == typeId }?.icon?.let { return it }
        return null
    }

    suspend fun categories(detailType: Int): List<CategoryEntity> =
        db.categoryDao().list(detailType)

    suspend fun subCategories(detailType: Int): List<SubCategoryEntity> =
        db.subCategoryDao().all().filter { it.detailType == detailType && !it.isDelete }

    suspend fun accounts(): List<AccountEntity> = db.accountDao().all()

    /**
     * 常用类别：一级 + 二级组合。
     *
     * 排序对齐原版（DetailCreateFragmentViewModel.reloadTypeData）：先取手工排序过
     * （commonlyOrder != 0）的二级分类按 commonlyOrder 升序，数量不足 limit 时再用
     * commonlyOrder == 0 的按 useCount 倒序补齐；借贷（detailType == 3）只有后一段，
     * 数量为 4（由调用方传入的 limit 决定）。
     */
    fun commonTypes(
        detailType: Int,
        limit: Int,
        categories: List<CategoryEntity>,
        subs: List<SubCategoryEntity>
    ): List<CommonTypeItem> {
        val byId = categories.associateBy { it.id }
        val available = subs.filter { byId.containsKey(it.categoryId) }
        val pinned = if (detailType != 3) {
            available.filter { it.commonlyOrder != 0L }
                .sortedBy { it.commonlyOrder }
        } else {
            emptyList()
        }
        val rest = available.filter { it.commonlyOrder == 0L }
            .sortedWith(compareByDescending<SubCategoryEntity> { it.useCount }.thenBy { it.order })
        val ordered = (pinned + rest).take(limit)
        val items = ordered.map {
            val cat = byId[it.categoryId]!!
            CommonTypeItem(
                typeId = cat.id,
                itemTypeId = it.id,
                typeName = cat.name,
                itemTypeName = it.name,
                icon = it.icon
            )
        }
        if (items.isNotEmpty()) return items
        // 没有二级分类时退回一级分类
        return categories.take(limit).map {
            CommonTypeItem(it.id, 0, it.name, "", it.icon)
        }
    }

    /** 默认类别：按时段猜早餐/午餐/晚餐/夜宵，匹配不到取第一个。 */
    fun defaultType(
        detailType: Int,
        categories: List<CategoryEntity>,
        subs: List<SubCategoryEntity>
    ): Pair<CategoryEntity, SubCategoryEntity?>? {
        if (categories.isEmpty()) return null
        if (detailType == 0) {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val name = when {
                hour in 4..9 -> "早餐"
                hour in 10..14 -> "午餐"
                hour in 15..20 -> "晚餐"
                else -> "夜宵"
            }
            val sub = subs.firstOrNull { it.name == name }
            if (sub != null) {
                categories.firstOrNull { it.id == sub.categoryId }?.let { return it to sub }
            }
        }
        val first = categories.first()
        return first to subs.firstOrNull { it.categoryId == first.id }
    }

    suspend fun defaultAccount(): AccountEntity? = db.accountDao().all()
        .sortedByDescending { it.recentUseData }
        .firstOrNull { it.type != AccountEntity.TYPE_BORROW }

    /**
     * 原版 DetailCreateFragmentViewModel.loadAccount() 转账分支：
     * 取最近使用的非借贷账户（recentUseData desc），最多 [limit] 个；
     * 只有一个账户时 from/to 都用它。
     */
    suspend fun recentAccounts(limit: Int): List<AccountEntity> = db.accountDao().all()
        .filter { it.type != AccountEntity.TYPE_BORROW }
        .sortedByDescending { it.recentUseData }
        .take(limit)
}
