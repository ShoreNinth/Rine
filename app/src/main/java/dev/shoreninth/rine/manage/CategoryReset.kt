package dev.shoreninth.rine.manage

import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.DefaultData
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity

/**
 * 分类管理「重置类别」（原版 setting/type/vm/TypeManageViewModel.java:246-280 resetType）：
 *
 * 1. 软删当前账本该维度下的全部分类与二级分类（:38-75 deleteAllType）；
 * 2. 用内置定义重新播种（原版 c3.h.D 支出 / c3.h.A 收入）；
 * 3. 按「二级分类同名」把旧分类上的明细迁移到新分类（原版 a4.d case4 的 moveDetail）。
 *
 * 与原版一致：明细本身的数据不变，只换挂靠的分类（所以提示写「不会影响已添加的明细数据」）。
 */
internal object CategoryReset {

    /** 原版 deleteAllType 的账本口径：bookId>1 只处理本账本，默认账本（<=1）不限。 */
    private fun inScope(entityBookId: Long, bookId: Long): Boolean =
        if (bookId > 1) entityBookId == bookId else entityBookId <= 1L

    suspend fun reset(db: AppDatabase, bookId: Long, detailType: Int) {
        val defs = DefaultData.defsOf(detailType)
        if (defs.isEmpty()) return
        val now = System.currentTimeMillis()

        // 1. 先记下旧分类，再整维度软删
        val oldCategories = db.categoryDao().list(detailType).filter { inScope(it.bookId, bookId) }
        val oldSubs = db.subCategoryDao().all()
            .filter { it.detailType == detailType && inScope(it.bookId, bookId) }
        oldCategories.forEach { db.categoryDao().softDelete(it.id) }
        oldSubs.forEach { db.subCategoryDao().softDelete(it.id) }

        // 2. 重新播种内置分类
        defs.forEach { def ->
            val categoryId = db.categoryDao().insert(
                CategoryEntity(
                    bookId = bookId,
                    detailType = def.detailType,
                    name = def.name,
                    icon = def.icon,
                    order = 0
                )
            )
            def.subs.forEachIndexed { index, (subName, useCount) ->
                val subId = db.subCategoryDao().insert(
                    SubCategoryEntity(
                        categoryId = categoryId,
                        bookId = bookId,
                        detailType = def.detailType,
                        name = subName,
                        // 原版：二级分类 icon 默认等于名称
                        icon = subName,
                        order = index.toLong(),
                        useCount = useCount
                    )
                )
                // 3. 同名旧二级分类上的明细迁移到新分类
                oldSubs.filter { it.name == subName }.forEach { old ->
                    db.detailDao().remapItemType(
                        bookId = bookId,
                        oldSubId = old.id,
                        typeId = categoryId,
                        itemTypeId = subId,
                        typeName = def.name,
                        itemTypeName = subName,
                        time = now
                    )
                }
            }
        }
    }
}
