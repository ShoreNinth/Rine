package dev.shoreninth.rine.voice

import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity

/**
 * 语音内容里命中的分类/账户（原版 VoiceResultModel.java:12-24 的 c/d/e 字段）。
 *
 * 原版 ASR 返回的结构化结果自带分类/账户；本工程只拿到整句文本，所以用关键词匹配补齐：
 * 把「分类名 / 二级分类名 / 账户名」直接在句子里找，取最长命中（避免「餐饮」和「餐饮外卖」里
 * 短的那个先命中）。
 */
data class VoiceMatch(
    val typeId: Long = 0,
    val itemTypeId: Long = 0,
    val typeName: String = "",
    val itemTypeName: String = "",
    val accountId: Long = 0,
    val accountName: String = "",
    val bookId: Long = 0,
    val bookName: String = ""
) {
    /** 是否命中了任何可用于预选的字段。 */
    val isEmpty: Boolean
        get() = itemTypeId == 0L && typeId == 0L && accountId == 0L && bookId == 0L
}

object VoiceMatcher {

    /** 只有一个字的名称（如账户「A」）不参与匹配，否则几乎每句话都会命中。 */
    private const val MIN_NAME_LENGTH = 2

    fun match(
        raw: String?,
        categories: List<CategoryEntity>,
        subCategories: List<SubCategoryEntity>,
        accounts: List<AccountEntity>,
        books: List<AccountBookEntity> = emptyList()
    ): VoiceMatch {
        val text = raw?.replace(" ", "")?.replace("　", "")?.trim().orEmpty()
        if (text.isEmpty()) return VoiceMatch()

        // 账本（原版 VoiceResultModel.f1491f）：说了账本名就用那本账记
        val book = books
            .filter { !it.isDelete && it.name.length >= MIN_NAME_LENGTH && text.contains(it.name) }
            .maxByOrNull { it.name.length }
        val bookId = book?.id ?: 0L
        val bookName = book?.name.orEmpty()

        // 二级分类优先（原版 VoiceResultModel 里分类就是二级分类）
        val sub = subCategories
            .filter { it.name.length >= MIN_NAME_LENGTH && text.contains(it.name) }
            .maxByOrNull { it.name.length }
        if (sub != null) {
            val parent = categories.firstOrNull { it.id == sub.categoryId }
            val account = matchAccount(text, accounts)
            return VoiceMatch(
                typeId = parent?.id ?: 0L,
                itemTypeId = sub.id,
                typeName = parent?.name.orEmpty(),
                itemTypeName = sub.name,
                accountId = account?.id ?: 0L,
                accountName = account?.name.orEmpty(),
                bookId = bookId,
                bookName = bookName
            )
        }

        val category = categories
            .filter { it.name.length >= MIN_NAME_LENGTH && text.contains(it.name) }
            .maxByOrNull { it.name.length }
        val account = matchAccount(text, accounts)
        return VoiceMatch(
            typeId = category?.id ?: 0L,
            typeName = category?.name.orEmpty(),
            accountId = account?.id ?: 0L,
            accountName = account?.name.orEmpty(),
            bookId = bookId,
            bookName = bookName
        )
    }

    private fun matchAccount(text: String, accounts: List<AccountEntity>): AccountEntity? {
        val live = accounts.filter { !it.isDelete && !it.isHide }
        return live
            .filter { it.name.length >= MIN_NAME_LENGTH && text.contains(it.name) }
            .maxByOrNull { it.name.length }
    }
}
