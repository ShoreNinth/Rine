package dev.shoreninth.rine.scheme

import android.content.Context
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CurrencyEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.TagEntity

/** 分类选择项：一级分类 + 二级分类（没有二级时 itemTypeId = 0）。 */
data class TypePick(
    val typeId: Long,
    val itemTypeId: Long,
    val typeName: String,
    val itemTypeName: String,
    val icon: String?
) {
    val title: String
        get() = if (itemTypeName.isEmpty()) typeName else typeName + " / " + itemTypeName
}

/**
 * 模板编辑页需要的数据读取（原版 DetailTemplateCreateViewModel 的 loadItemType/initAccount 等）。
 *
 * 弹窗统一用 MaterialAlertDialog（见 [dev.shoreninth.rine.budget.SimpleDialogs]），
 * 这里只负责「查什么」，不负责「怎么弹」，方便复用与单测。
 */
object SchemePickers {

    /** 某个记账类型下的全部二级分类（没有二级时退回一级分类）。 */
    suspend fun types(context: Context, detailType: Int): List<TypePick> {
        val db = AppDatabase.get(context)
        val categories = db.categoryDao().list(detailType)
        if (categories.isEmpty()) return emptyList()
        val subs = db.subCategoryDao().all()
            .filter { it.detailType == detailType && !it.isDelete }
            .groupBy { it.categoryId }
        val picks = ArrayList<TypePick>()
        categories.forEach { category ->
            val children = subs[category.id].orEmpty().sortedBy { it.order }
            if (children.isEmpty()) {
                picks.add(TypePick(category.id, 0L, category.name, "", category.icon))
            } else {
                children.forEach { sub ->
                    picks.add(
                        TypePick(
                            typeId = category.id,
                            itemTypeId = sub.id,
                            typeName = category.name,
                            itemTypeName = sub.name,
                            icon = sub.icon ?: category.icon
                        )
                    )
                }
            }
        }
        return picks
    }

    /**
     * 可选账户：按最近使用排序；借贷类型把「借入」账户排前面（原版 initAccount 同样优先借入账户）。
     */
    suspend fun accounts(context: Context, detailType: Int): List<AccountEntity> {
        val all = AppDatabase.get(context).accountDao().all()
            .filter { !it.isDelete }
            .sortedByDescending { it.recentUseData }
        if (detailType != 3) return all
        return all.filter { it.type == AccountEntity.TYPE_BORROW } +
            all.filter { it.type != AccountEntity.TYPE_BORROW }
    }

    suspend fun currencies(context: Context): List<CurrencyEntity> =
        AppDatabase.get(context).currencyDao().all()

    suspend fun tags(context: Context): List<TagEntity> =
        AppDatabase.get(context).tagDao().all().filter { !it.isDelete }

    suspend fun members(context: Context): List<MemberEntity> =
        AppDatabase.get(context).memberDao().all().filter { !it.isDelete }

    suspend fun shops(context: Context): List<ShopEntity> =
        AppDatabase.get(context).shopDao().all().filter { !it.isDelete }

    /** 币种名称（原版 setting/currency.c.d(currency).name），找不到给空串。 */
    fun currencyName(currencies: List<CurrencyEntity>, id: Int): String =
        currencies.firstOrNull { it.id == id.toLong() }?.name ?: ""

    /** 账户 id → 名称（模板列表副标题、金额行展示用）。 */
    fun accountNames(accounts: List<AccountEntity>): Map<Long, String> =
        accounts.associate { it.id to it.name }
}
