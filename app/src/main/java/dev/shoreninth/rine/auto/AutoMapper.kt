package dev.shoreninth.rine.auto

import dev.shoreninth.rine.auto.data.AutoDao
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.parser.PageText
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.repo.bookIdMatches
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.AutoAccountMapEntity
import dev.shoreninth.rine.data.entity.AutoBookMapEntity
import dev.shoreninth.rine.data.entity.AutoMemberMapEntity
import dev.shoreninth.rine.data.entity.AutoRemarkMapEntity
import dev.shoreninth.rine.data.entity.AutoShopMapEntity
import dev.shoreninth.rine.data.entity.AutoTagMapEntity
import dev.shoreninth.rine.data.entity.AutoTypeMapEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity
import java.util.Calendar

/**
 * 解析结果 → 真实明细的映射（原版 a4.e 的 e/o/p/q/r/s + d4.b 的账本/备注/成员处理）。
 *
 * 规则要点（与原版一一对应）：
 * - 账户：映射表 → 同名账户 → 归一化同名 → 名称包含 → 设置里的默认账户；
 * - 类别：映射表 → 商户关键词匹配小类 → 账本默认类别 → 该类型第一个小类；
 * - 账本：设置「当前账本 / 同商户记忆 / 指定账本」；
 * - 角色/商家/标签：按设置选择「同商户记忆上次所选」或「账本默认」；
 * - 备注：商户或商品说明 / 空 / 同商户记忆上次所填。
 *
 * 保存成功后由 [saveMappings] 回写映射表（原版 a4.c），实现「同商户记忆」。
 */
class AutoMapper(
    private val context: android.content.Context,
    private val db: AppDatabase,
    private val settings: AutoSettings
) {

    private val dao: AutoDao get() = db.autoDao()

    /** 当前账本（沿用记一笔页的「当前账本」设置）。 */
    suspend fun currentBook(): AccountBookEntity {
        val books = db.accountBookDao().all()
        if (books.isEmpty()) {
            val id = db.accountBookDao().insert(AccountBookEntity(name = "日常账本"))
            return db.accountBookDao().find(id) ?: AccountBookEntity(id = id, name = "日常账本")
        }
        val currentId = Settings.get(context).currentBookId
        return books.firstOrNull { it.id == currentId } ?: books.first()
    }

    /**
     * 把解析结果组装成待入账的明细（不落库）。
     *
     * @throws IllegalStateException 数据库上下文缺失
     */
    suspend fun buildEntity(model: ParserModel): DetailEntity {
        val parsed = model.entity
        val book = resolveBook(model.shop)
        val detailType = parsed.detailType.coerceIn(0, 2)
        val (category, itemType) = resolveType(book, detailType, model.shop, parsed.time)
        val account = resolveAccount(book.id, model.account)
        val account2 = if (detailType == 2) resolveAccount(book.id, model.account2, fallback = false) else null

        var remark = parsed.remark ?: model.shop
        when (settings.remarkMode) {
            REMARK_EMPTY -> remark = null
            REMARK_MEMORY -> {
                val shop = model.shop
                if (!shop.isNullOrEmpty()) {
                    val mapped = dao.remarkMaps(shop, 1).firstOrNull()?.remark
                    if (!mapped.isNullOrEmpty()) remark = mapped
                }
            }
            else -> Unit
        }

        val amount = PageText.round2(Math.abs(parsed.amount))
        var accountAmount = amount
        if (model.handlingFee > 0.0 && model.outIncludeHandlingFee) {
            accountAmount = PageText.round2(amount + model.handlingFee)
        }

        val tagIds = resolveTags(book, model)
        val memberIds = resolveMembers(book, model.shop)
        val shop = resolveShop(book, model.shop)

        val tagNames = tagIds.mapNotNull { id -> db.tagDao().find(id)?.name }
        return DetailEntity(
            bookId = book.id,
            detailType = detailType,
            typeId = category?.id ?: 0L,
            itemTypeId = itemType?.id ?: 0L,
            typeName = category?.name,
            itemTypeName = itemType?.name,
            accountId = account?.id ?: 0L,
            account2Id = account2?.id ?: 0L,
            time = if (parsed.time > 0L) parsed.time else System.currentTimeMillis(),
            amount = amount,
            accountAmount = accountAmount,
            accountAmount2 = amount,
            preferentialAmount = PageText.round2(Math.abs(parsed.preferentialAmount)),
            remark = remark,
            shopId = shop?.id ?: 0L,
            // 原版只把「匹配到的商家」写进 shopName（c3/h.java:694 detailEntity.shopName =
            // shop.getTarget().name），未匹配时为空，商家文本只留在 remark 里；
            // 面板的商家 chip 也按 shop.getTarget() 显示（AutoWidget.java:922-928）。
            shopName = shop?.name,
            tagIds = tagIds,
            tagName = tagNames.takeIf { it.isNotEmpty() }?.joinToString(","),
            memberIds = memberIds,
            memberSumAmount = -1.0,
            from = DetailEntity.FROM_AUTO,
            lastUpdateTime = System.currentTimeMillis()
        )
    }

    /** 手选的分类不再按商家或用餐时段重新推断。失效的选择留在草稿箱。 */
    suspend fun restoreSelection(selection: DetailEntity, model: ParserModel): DetailEntity? {
        val book = db.accountBookDao().find(selection.bookId) ?: return null
        val type = selection.detailType
        val category = db.categoryDao().find(selection.typeId)?.takeIf {
            !it.isDelete && it.detailType == type && bookIdMatches(it.bookId, book.id)
        } ?: return null
        val sub = if (selection.itemTypeId == 0L) null else {
            db.subCategoryDao().find(selection.itemTypeId)?.takeIf {
                !it.isDelete && it.categoryId == category.id && it.detailType == type &&
                    bookIdMatches(it.bookId, book.id)
            } ?: return null
        }
        val account = if (selection.accountId == 0L) resolveAccount(book.id, model.account)
            else db.accountDao().find(selection.accountId)
        if (account == null || !isAccountUsable(account, book.id)) return null
        if (type == DetailEntity.TYPE_TRANSFER || type == DetailEntity.TYPE_BORROW) {
            val second = db.accountDao().find(selection.account2Id)
            if (!isAccountUsable(second, book.id) || account.id == selection.account2Id) return null
        }
        return selection.copy(
            id = 0L,
            accountId = account.id,
            typeName = category.name,
            itemTypeName = sub?.name,
            lastUpdateTime = System.currentTimeMillis()
        )
    }

    // ---- 账本 ----

    /** 原版 d4.b：0 当前账本 / -1 同商户记忆 / >0 指定账本。 */
    suspend fun resolveBook(shop: String?): AccountBookEntity {
        val books = db.accountBookDao().all()
        val current = currentBook()
        val mode = settings.bookMode
        if (mode > 0L) {
            return books.firstOrNull { it.id == mode } ?: current
        }
        if (mode == 0L) return current
        if (shop.isNullOrEmpty()) return current
        val mapped = dao.bookMap(shop) ?: return current
        return books.firstOrNull { it.id == mapped.bookId } ?: current
    }

    // ---- 账户 ----

    /** 主账户可以在文本缺失时采用默认账户；转入、退款等明确指定的账户不回退到默认账户。 */
    suspend fun resolveAccount(bookId: Long, text: String?, fallback: Boolean = true): AccountEntity? {
        if (!text.isNullOrBlank()) {
            val key = text.trim()
            val mapped = dao.accountMap(key)
            if (mapped != null) {
                val account = db.accountDao().find(mapped.accountId)
                if (isAccountUsable(account, bookId)) return account
            }
            val accounts = db.accountDao().all().filter { isAccountUsable(it, bookId) }
            accounts.firstOrNull { it.name == key }?.let { return it }
            val normalized = normalizeName(key)
            accounts.firstOrNull { normalizeName(it.name) == normalized }?.let { return it }
            accounts.filter { it.name.length >= 2 && key.contains(it.name) }
                .maxByOrNull { it.name.length }
                ?.let { return it }
            val tail = Regex("""(?:\D|^)(\d{4})(?!\d)""").find(key)?.groupValues?.get(1)
            if (tail != null) {
                accounts.filter { it.cardNum?.trim()?.takeLast(4) == tail }.singleOrNull()?.let { return it }
            }
        }
        if (!fallback) return null
        val defaultId = settings.defaultAccountId
        if (defaultId > 0L) {
            val account = db.accountDao().find(defaultId)
            if (isAccountUsable(account, bookId)) return account
        }
        return null
    }

    private fun isAccountUsable(account: AccountEntity?, bookId: Long): Boolean {
        if (account == null || account.isDelete) return false
        if (account.type == AccountEntity.TYPE_BORROW) return false
        if (account.books.isNotEmpty() && !account.books.contains(bookId)) return false
        return true
    }

    private fun normalizeName(name: String): String = name
        .replace(" ", "")
        .replace("（", "(")
        .replace("）", ")")
        .removeSuffix("的")
        .trim()

    /** 直接入账和草稿确认前的共同检查；组合账户由确认面板补全和校验。 */
    fun isReadyToSave(entity: DetailEntity, model: ParserModel): Boolean {
        if (entity.typeId <= 0L || entity.accountId <= 0L) return false
        if (model.multiAccount?.isNotEmpty() == true) return false
        if (entity.amount <= 0.0 || entity.accountAmount <= 0.0) return false
        if (entity.detailType == DetailEntity.TYPE_TRANSFER || entity.detailType == DetailEntity.TYPE_BORROW) {
            return entity.account2Id > 0L && entity.account2Id != entity.accountId
        }
        return true
    }

    // ---- 类别 ----

    /** 原版 a4.e.o + a4.e.n + a4.e.s：文本 → 小类（含账本默认类别）。 */
    suspend fun resolveType(
        book: AccountBookEntity,
        detailType: Int,
        shop: String?,
        time: Long
    ): Pair<CategoryEntity?, SubCategoryEntity?> {
        val categories = db.categoryDao().all()
            .filter { bookIdMatches(it.bookId, book.id) && it.detailType == detailType && !it.isDelete }
        val categoryById = categories.associateBy { it.id }
        val subCategories = db.subCategoryDao().all().filter {
            bookIdMatches(it.bookId, book.id) && it.detailType == detailType &&
                !it.isDelete && categoryById.containsKey(it.categoryId)
        }

        fun pairOf(sub: SubCategoryEntity?): Pair<CategoryEntity?, SubCategoryEntity?> {
            if (sub == null) return null to null
            return categoryById[sub.categoryId] to sub
        }

        // 1) 同商户记忆
        if (!shop.isNullOrBlank()) {
            val mapped = dao.typeMap(shop)
            if (mapped != null) {
                val sub = subCategories.firstOrNull { it.id == mapped.itemTypeId }
                if (sub != null) {
                    return pairOf(maybeAdjustMeal(sub, subCategories, detailType, time))
                }
            }
            val semantic = semanticTypeNames(shop).firstNotNullOfOrNull { name ->
                subCategories.firstOrNull { it.name == name }
            }
            if (semantic != null) {
                return pairOf(maybeAdjustMeal(semantic, subCategories, detailType, time))
            }
            // 2) 商户文本里包含小类名（原版 utils.e.c 的关键词匹配）
            val matched = subCategories
                .filter { it.name.length >= 2 && shop.contains(it.name) }
                .maxByOrNull { it.name.length }
            if (matched != null) return pairOf(maybeAdjustMeal(matched, subCategories, detailType, time))
        }

        // 3) 账本默认类别
        val defaultId = if (detailType == 0) book.defSpeeding else if (detailType == 1) book.defIncome else 0L
        if (defaultId > 0L) {
            val sub = subCategories.firstOrNull { it.id == defaultId }
            if (sub != null) return pairOf(maybeAdjustMeal(sub, subCategories, detailType, time))
        }
        // 4) 该类型第一个小类
        val first = subCategories.minByOrNull { it.order }
        if (first != null) return pairOf(maybeAdjustMeal(first, subCategories, detailType, time))
        // 5) 没有小类时退回一级分类
        val category = categories.minByOrNull { it.order }
        return category to null
    }

    /** 原版 a4.e.n：早/午/晚餐、夜宵按时间换类别。 */
    private fun maybeAdjustMeal(
        sub: SubCategoryEntity,
        candidates: List<SubCategoryEntity>,
        detailType: Int,
        time: Long
    ): SubCategoryEntity {
        if (detailType != 0 || !MEAL_NAMES.contains(sub.name)) return sub
        val hour = Calendar.getInstance().apply {
            if (time > 0L) timeInMillis = time
        }.get(Calendar.HOUR_OF_DAY)
        val meal = when (hour) {
            in 4..9 -> "早餐"
            in 10..14 -> "午餐"
            in 15..20 -> "晚餐"
            else -> "夜宵"
        }
        if (meal == sub.name) return sub
        return candidates.firstOrNull { it.name == meal } ?: sub
    }

    // ---- 商家 / 标签 / 角色 ----

    private suspend fun resolveShop(book: AccountBookEntity, shopText: String?): ShopEntity? {
        if (settings.shopMode != SHOP_MEMORY || shopText.isNullOrBlank()) return null
        val mapped = dao.shopMap(shopText) ?: return null
        val shop = db.shopDao().find(mapped.shopId) ?: return null
        if (shop.isDelete || shop.bookId != book.id) return null
        return shop
    }

    /** 原版 a4.e.r：交易渠道标签 + 同商户标签映射。 */
    suspend fun resolveTags(book: AccountBookEntity, model: ParserModel): List<Long> {
        val tags = mutableListOf<Long>()
        val channel = model.channel
        if (settings.channelTag && !channel.isNullOrEmpty()) {
            tags.add(ensureChannelTag(book.id, channel))
        }
        val shopName = model.shop
        if (settings.tagMode == TAG_MEMORY && !shopName.isNullOrBlank()) {
            val mapped = dao.tagMap(shopName)
            if (mapped != null) {
                mapped.tagIds.forEach { id ->
                    val tag = db.tagDao().find(id)
                    if (tag != null && !tag.isDelete && tag.bookId == book.id && !tags.contains(id)) {
                        tags.add(id)
                    }
                }
            }
        }
        return tags
    }

    /** 原版 a4.e.p：同商户角色映射，否则账本默认角色。 */
    suspend fun resolveMembers(book: AccountBookEntity, shopText: String?): List<Long> {
        val members = db.memberDao().all().filter { it.bookId == book.id && !it.isDelete }
        if (settings.memberMode == MEMBER_MEMORY && !shopText.isNullOrBlank()) {
            val mapped = dao.memberMap(shopText)
            if (mapped != null) {
                val valid = mapped.memberIds.mapNotNull { id -> members.firstOrNull { it.id == id } }
                if (valid.isNotEmpty()) return valid.map { it.id }
            }
        }
        val default = members.firstOrNull { it.isDefault } ?: members.firstOrNull()
        return listOfNotNull(default?.id)
    }

    private suspend fun ensureChannelTag(bookId: Long, channel: String): Long {
        val groups = db.tagGroupDao().all()
        val group = groups.firstOrNull { it.bookId == bookId && it.name == CHANNEL_TAG_GROUP && !it.isDelete }
            ?: run {
                val id = db.tagGroupDao().insert(TagGroupEntity(bookId = bookId, name = CHANNEL_TAG_GROUP))
                TagGroupEntity(id = id, bookId = bookId, name = CHANNEL_TAG_GROUP)
            }
        val tags = db.tagDao().all()
        val existing = tags.firstOrNull {
            it.bookId == bookId && it.groupId == group.id && it.name == channel && !it.isDelete
        }
        if (existing != null) return existing.id
        val entity = TagEntity(bookId = bookId, groupId = group.id, name = channel)
        return db.tagDao().insert(entity)
    }

    /** 「交易渠道」分组下的标签 id（回写映射表时要排除，原版 a4.c 同样排除）。 */
    suspend fun channelTagIds(bookId: Long): Set<Long> {
        val group = db.tagGroupDao().all()
            .firstOrNull { it.bookId == bookId && it.name == CHANNEL_TAG_GROUP && !it.isDelete }
            ?: return emptySet()
        return db.tagDao().all()
            .filter { it.groupId == group.id && !it.isDelete }
            .map { it.id }
            .toSet()
    }

    // ---------------- 保存后回写映射（原版 a4.c）----------------

    suspend fun saveMappings(model: ParserModel, entity: DetailEntity) {
        val now = System.currentTimeMillis()
        // 账户
        saveAccountMapping(model.account, entity.accountId)
        if (entity.detailType == 2) {
            saveAccountMapping(model.account2, entity.account2Id)
        }
        val shop = model.shop
        if (shop.isNullOrBlank()) return

        // 类别（使用默认类别时不写入，避免污染映射）
        if (entity.detailType == 0 || entity.detailType == 1) {
            val book = db.accountBookDao().find(entity.bookId)
            val defaultTypeId = when (entity.detailType) {
                0 -> book?.defSpeeding ?: 0L
                else -> book?.defIncome ?: 0L
            }
            if (entity.itemTypeId > 0L && entity.itemTypeId != defaultTypeId) {
                val old = dao.typeMap(shop)
                if (old == null || old.itemTypeId != entity.itemTypeId) {
                    dao.saveTypeMap(
                        AutoTypeMapEntity(
                            id = old?.id ?: 0L,
                            text = shop,
                            itemTypeId = entity.itemTypeId,
                            useTime = now
                        )
                    )
                }
            }
        }

        // 备注（同商户保留最近 5 条）
        val remark = entity.remark
        if (!remark.isNullOrBlank() && remark != shop) {
            val old = dao.remarkMap(shop, remark)
            dao.saveRemarkMap(
                AutoRemarkMapEntity(
                    id = old?.id ?: 0L,
                    text = shop,
                    remark = remark,
                    useTime = now
                )
            )
            trimRemarkMaps(shop)
        }

        // 账本
        val bookMap = dao.bookMap(shop)
        if (bookMap == null) {
            dao.saveBookMap(AutoBookMapEntity(text = shop, bookId = entity.bookId, useTime = now))
        } else if (bookMap.bookId != entity.bookId) {
            dao.saveBookMap(bookMap.copy(bookId = entity.bookId, useTime = now))
        }

        // 标签（排除交易渠道）
        val channelTags = channelTagIds(entity.bookId)
        val tagIds = entity.tagIds.filter { !channelTags.contains(it) }.distinct()
        val tagMap = dao.tagMap(shop)
        if (tagIds.isEmpty()) {
            if (tagMap != null) dao.deleteTagMap(shop)
        } else if (tagMap == null) {
            dao.saveTagMap(AutoTagMapEntity(text = shop, tagIds = tagIds, useTime = now))
        } else if (tagMap.tagIds != tagIds) {
            dao.saveTagMap(tagMap.copy(tagIds = tagIds, useTime = now))
        }

        // 商家
        val shopMap = dao.shopMap(shop)
        if (entity.shopId > 0L) {
            if (shopMap == null) {
                dao.saveShopMap(AutoShopMapEntity(text = shop, shopId = entity.shopId, useTime = now))
            } else if (shopMap.shopId != entity.shopId) {
                dao.saveShopMap(shopMap.copy(shopId = entity.shopId, useTime = now))
            }
        } else if (shopMap != null) {
            dao.deleteShopMap(shop)
        }

        // 角色（只有一个默认角色时不记）
        if (settings.memberMode == MEMBER_MEMORY) {
            val members = entity.memberIds
            val singleDefault = members.size == 1 &&
                (db.memberDao().find(members[0])?.isDefault == true)
            val memberMap = dao.memberMap(shop)
            if (members.isEmpty() || singleDefault) {
                if (memberMap != null) dao.deleteMemberMap(shop)
            } else if (memberMap == null) {
                dao.saveMemberMap(AutoMemberMapEntity(text = shop, memberIds = members, useTime = now))
            } else if (memberMap.memberIds != members) {
                dao.saveMemberMap(memberMap.copy(memberIds = members, useTime = now))
            }
        }
    }

    private suspend fun saveAccountMapping(text: String?, accountId: Long) {
        if (text.isNullOrBlank() || accountId <= 0L) return
        val key = text.trim()
        val old = dao.accountMap(key)
        if (old == null) {
            dao.saveAccountMap(AutoAccountMapEntity(text = key, accountId = accountId, useTime = System.currentTimeMillis()))
        } else if (old.accountId != accountId) {
            dao.saveAccountMap(old.copy(accountId = accountId, useTime = System.currentTimeMillis()))
        }
    }

    private suspend fun trimRemarkMaps(shop: String) {
        val all = dao.allRemarkMaps(shop)
        if (all.size > REMARK_MAP_LIMIT) {
            all.drop(REMARK_MAP_LIMIT).forEach { dao.deleteRemarkMap(it.id) }
        }
    }

    companion object {
        const val CHANNEL_TAG_GROUP = "交易渠道"
        const val REMARK_MAP_LIMIT = 5

        const val REMARK_KEEP = 0
        const val REMARK_EMPTY = 1
        const val REMARK_MEMORY = 2

        const val MEMBER_MEMORY = 0
        const val SHOP_MEMORY = 0
        const val TAG_MEMORY = 0

        private val MEAL_NAMES = setOf("早餐", "午餐", "晚餐", "夜宵")

        private val SEMANTIC_TYPES = listOf(
            listOf("药房", "药店", "药品") to "医疗药品",
            listOf("铁路", "12306", "火车票") to "火车",
            listOf("ETC", "高速公路", "过路费") to "过路过桥",
            listOf("中石油", "中石化", "加油") to "加油",
            listOf("地铁") to "地铁",
            listOf("公交") to "公交",
            listOf("停车") to "停车费",
            listOf("滴滴", "打车", "出租车") to "打车",
            listOf("美团外卖", "饿了么", "外卖") to "午餐",
            listOf("星巴克", "瑞幸", "咖啡") to "茶酒咖啡",
            listOf("房租", "租金", "公寓") to "住宿房租",
            listOf("电费", "水费", "燃气费", "供电局", "自来水") to "水电燃气",
            listOf("话费", "中国移动", "中国联通", "中国电信") to "话费",
            listOf("工资", "薪资", "代发") to "工资薪水",
            listOf("报销") to "报销款",
            listOf("利息", "结息") to "利息"
        )

        private fun semanticTypeNames(shop: String): List<String> = SEMANTIC_TYPES
            .filter { (keywords, _) -> keywords.any { shop.contains(it, ignoreCase = true) } }
            .sortedByDescending { (keywords, _) ->
                keywords.filter { shop.contains(it, ignoreCase = true) }.maxOf { it.length }
            }
            .map { it.second }
    }
}
