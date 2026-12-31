package dev.shoreninth.rine.transfer.lch

import androidx.room.withTransaction
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.DefaultData
import dev.shoreninth.rine.data.entity.*
import dev.shoreninth.rine.extra.ExtraAccountIcons
import dev.shoreninth.rine.transfer.import.BillAccount
import dev.shoreninth.rine.transfer.import.suggestAccount

internal fun LchRow?.importedAccount(oldId: Long): AccountEntity {
    val name = this?.text("name") ?: "导入账户 $oldId"
    val type = this?.intOrNull("type")
    val account = BillAccount(name, type == AccountEntity.TYPE_BORROW).suggestAccount(type)
    val icon = this?.text("icon")?.takeIf { ExtraAccountIcons.drawableOfKey(it) != 0 }
        ?: this?.let { ExtraAccountIcons.bankKey(it.int("iconRes")) }
    return if (icon == null) account else account.copy(icon = icon)
}

/** All source ids are local to the backup. Only newly created Room ids may be referenced. */
internal class LchImporter(private val db: AppDatabase, private val source: LchPreview) {
    private val imported = "lch:" + source.fingerprint
    private val now = System.currentTimeMillis()
    private val accounts = mutableMapOf<Long, Long>()
    private val accountBooks = mutableMapOf<Long, MutableSet<Long>>()
    private val sourceIndex by lazy { source.rows.mapValues { (_, rows) -> rows.associateBy { it.id } } }

    private fun lookup(table: String, id: Long) = sourceIndex[table]?.get(id)
    suspend fun ensureNew() {
        if (db.appConfigDao().get(imported) != null) throw ImportProblem("这份备份已经导入过了。")
    }

    suspend fun save(): Long = db.withTransaction {
        ensureNew()
        val books = mutableListOf<Long>()
        val byAccount = mutableMapOf<Long, MutableList<DetailEntity>>()
        val names = db.accountBookDao().all().mapTo(mutableSetOf()) { it.name }
        for ((oldBook, rows) in source.books) {
            val old = lookup("AccountBookEntity", oldBook)
            val original = source.name(oldBook)
            var name = original
            var number = 1
            while (!names.add(name)) name = "$original · 导入 "+ number++
            val book = AccountBookEntity(name = name, icon = "home0", useCount = 1, order = now + books.size,
                currency = old?.int("currency") ?: 0, monthStart = (old?.int("monthStart") ?: 1).coerceIn(1, 28),
                detailCount = rows.size.toLong())
            book.id = db.accountBookDao().insert(book)
            books.add(book.id)
            val target = TargetBook(book.id)
            val ids = rows.map { row ->
                val detail = target.convert(row)
                if (detail.accountId != 0L) byAccount.getOrPut(detail.accountId) { mutableListOf() }.add(detail)
                if (detail.account2Id != 0L && detail.account2Id != detail.accountId) {
                    byAccount.getOrPut(detail.account2Id) { mutableListOf() }.add(detail)
                }
                db.detailDao().insert(detail)
            }
            target.seedCategories()
            db.importBatchDao().put(ImportBatchEntity(id = "$imported:$oldBook", title = "$name · .lch",
                time = now, sourceName = dev.shoreninth.rine.transfer.import.ImportSource.LCH.name,
                count = ids.size, bookId = book.id, detailIds = ids.joinToString(",")))
        }
        for (id in accounts.values) {
            val entity = requireNotNull(db.accountDao().find(id))
            entity.books = accountBooks.getValue(id).toList()
            entity.balance = AccountRepository.balanceOf(id, byAccount[id].orEmpty())
            db.accountDao().update(entity)
        }
        db.appConfigDao().put(AppConfigEntity(imported, books.joinToString(",")))
        books.first()
    }

    private suspend fun account(oldId: Long, book: Long): Long {
        if (oldId <= 0) return 0
        val id = accounts.getOrPut(oldId) {
            val old = lookup("AccountEntity", oldId)
            db.accountDao().insert(old.importedAccount(oldId).copy(
                cardNum = old?.text("cardNum"), remark = old?.text("remark"),
                currency = old?.int("currency") ?: 0, order = now + accounts.size,
                limit = old?.amount("limit") ?: 0.0, maxLimit = old?.amount("maxLimit") ?: 0.0,
                billingDate = (old?.int("billingDate") ?: 1).coerceIn(1, 31),
                repayDate = (old?.int("repayDate") ?: 10).coerceIn(1, 31),
                isHide = old?.flag("isHide") == true, notifyType = AccountEntity.NOTIFY_NONE
            ))
        }
        accountBooks.getOrPut(id) { mutableSetOf() }.add(book)
        return id
    }

    private inner class TargetBook(private val book: Long) {
        private val categories = mutableMapOf<Pair<Int, String>, Long>()
        private val subCategories = mutableMapOf<Pair<Long, String>, Long>()
        private val shops = mutableMapOf<Long, Long>()
        private val tags = mutableMapOf<Long, Long>()
        private val members = mutableMapOf<Long, Long>()

        private suspend fun category(type: Int, name: String, icon: String?): Long = categories.getOrPut(type to name) {
            db.categoryDao().insert(CategoryEntity(bookId = book, detailType = type, name = name,
                icon = icon ?: DefaultData.categoryDefs(listOf(name)).firstOrNull()?.icon, order = categories.size.toLong()))
        }

        private suspend fun subCategory(type: Int, parent: Long, name: String): Long = subCategories.getOrPut(parent to name) {
            db.subCategoryDao().insert(SubCategoryEntity(bookId = book, categoryId = parent, detailType = type,
                name = name, icon = name, order = subCategories.size.toLong()))
        }

        suspend fun seedCategories() {
            val defaults = DefaultData.defsOf(0) + DefaultData.defsOf(1) + DefaultData.categoryDefs(listOf("转账", "借贷", "系统"))
            for (def in defaults) {
                val parent = category(def.detailType, def.name, def.icon)
                for ((name, _) in def.subs) subCategory(def.detailType, parent, name)
            }
        }

        suspend fun convert(row: LchRow): DetailEntity {
            val type = row.int("detailType")
            val parent = lookup("TypeEntity", row.long("typeId"))
            val typeName = row.text("typeName") ?: parent?.text("name") ?: listOf("其他支出", "收入", "转账", "借贷", "系统")[type]
            val child = lookup("ItemTypeEntity", row.long("itemTypeId"))
            val subName = row.text("itemTypeName") ?: child?.text("name") ?: typeName
            val parentId = category(type, typeName, parent?.text("icon"))
            val shop = row.long("shopId")
            val shopName = row.text("shopName") ?: lookup("ShopEntity", shop)?.text("name")
            val shopId = if (shopName == null || shop <= 0) 0L else shops.getOrPut(shop) {
                db.shopDao().insert(ShopEntity(bookId = book, name = shopName))
            }
            val tagIds = row.ids("tagIds").mapNotNull { key ->
                val tag = lookup("TagEntity", key) ?: return@mapNotNull null
                val name = tag.text("name") ?: return@mapNotNull null
                tags.getOrPut(key) { db.tagDao().insert(TagEntity(bookId = book, name = name, color = tag.int("color"))) }
            }
            val memberIds = row.ids("memberIds").mapNotNull { key ->
                val name = lookup("MemberEntity", key)?.text("name") ?: return@mapNotNull null
                members.getOrPut(key) { db.memberDao().insert(MemberEntity(bookId = book, name = name)) }
            }
            val amount = row.amount("amount")
            return DetailEntity(bookId = book, time = row.long("time"), detailType = type, amount = amount,
                typeId = parentId, typeName = typeName, itemTypeId = subCategory(type, parentId, subName),
                itemTypeName = subName, accountId = account(row.long("accountId"), book),
                account2Id = account(row.long("account2Id"), book),
                accountAmount = row.amount("accountAmount").takeUnless { it == 0.0 } ?: amount,
                accountAmount2 = row.amount("accountAmount2").takeUnless { it == 0.0 } ?: amount,
                currency = row.int("currency"), currencyAmount = row.amount("currencyAmount"),
                currencyRate = row.amount("currencyRate").toFloat(), baseCurrency = row.int("baseCurrency"),
                baseCurrencyAmount = row.amount("baseCurrencyAmount"), balanceAmount = row.amount("balanceAmount"),
                remark = row.text("remark"), tagName = row.text("tagName"), tagIds = tagIds, memberIds = memberIds,
                shopName = shopName, shopId = shopId, from = DetailEntity.FROM_IMPORT,
                isReimbursement = row.flag("isReimbursement"), bx = row.int("bx"), bxAmount = row.amount("bxAmount"),
                bxCurrencyAmount = row.amount("bxCurrencyAmount"), refundAmount = row.amount("refundAmount"),
                refundCurrencyAmount = row.amount("refundCurrencyAmount"), refundAccountId = account(row.long("refundAccountId"), book),
                preferentialAmount = row.amount("preferentialAmount"), installment = row.int("installment"),
                borrowDate = row.long("borrowDate"), isPre = row.flag("isPre"), isNotInclude = row.flag("isNotInclude"),
                lastUpdateTime = now)
        }
    }
}
