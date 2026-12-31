package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 自动记账：文本 → 二级分类（原版 AutoTypeMapEntity）。
 *
 * 原版是 ObjectBox 的 ToOne<ItemTypeEntity> 关系；Room 这里直接存 id，
 * 读写时由 AutoMapper 解析成实体（对应原版 a4.e.o / a4.c）。
 */
@Entity(tableName = "auto_type_map", indices = [Index("text")])
data class AutoTypeMapEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    /** 识别到的文本（原版用「商家」做键） */
    var text: String = "",
    /** 二级分类 id */
    var itemTypeId: Long = 0,
    var useTime: Long = 0
)

/**
 * 自动记账：文本 → 账户（原版 AutoAccountMapEntity）。
 *
 * 键是页面上识别到的账户文本（如「招商银行储蓄卡(8888)」「余额宝」）。
 */
@Entity(tableName = "auto_account_map", indices = [Index("text")])
data class AutoAccountMapEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var text: String = "",
    var accountId: Long = 0,
    var useTime: Long = 0
)

/**
 * 自动记账：文本 → 账本（原版 AutoBookMapEntity）。
 *
 * 注意：这里的 bookId 是「映射目标」，不是所属账本分区键（原版同样如此）。
 */
@Entity(tableName = "auto_book_map", indices = [Index("text")])
data class AutoBookMapEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var text: String = "",
    var bookId: Long = 0,
    var useTime: Long = 0
)

/**
 * 自动记账：文本 → 角色/成员（原版 AutoMemberMapEntity，原版是 ToMany<MemberEntity>，
 * 这里用 id 列表存储，由 TypeConverters 转 JSON）。
 */
@Entity(tableName = "auto_member_map", indices = [Index("text")])
data class AutoMemberMapEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var text: String = "",
    var memberIds: List<Long> = emptyList(),
    var useTime: Long = 0
)

/**
 * 自动记账：文本 → 备注（原版 AutoRemarkMapEntity）。
 *
 * 原版按 useTime 倒序保留最近 5 条（a4.c），useTime 即最后使用时间。
 */
@Entity(tableName = "auto_remark_map", indices = [Index("text"), Index("useTime")])
data class AutoRemarkMapEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var text: String = "",
    var remark: String = "",
    /** 最近使用时间（毫秒） */
    var useTime: Long = 0
)

/**
 * 自动记账：文本 → 商家（原版 AutoShopMapEntity）。
 */
@Entity(tableName = "auto_shop_map", indices = [Index("text")])
data class AutoShopMapEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var text: String = "",
    var shopId: Long = 0,
    var useTime: Long = 0
)

/**
 * 自动记账：文本 → 标签（原版 AutoTagMapEntity，原版是 ToMany<TagEntity>）。
 */
@Entity(tableName = "auto_tag_map", indices = [Index("text")])
data class AutoTagMapEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var text: String = "",
    var tagIds: List<Long> = emptyList(),
    var useTime: Long = 0
)

/**
 * 自动记账草稿（原版 AutoDraftEntity）。
 *
 * 原版 model 列是 ObjectBox converter 存的 AutoDraftModel（内含整个 ParserModel + DetailEntity），
 * 这里改为 JSON 字符串（Gson），只保存解析结果，不落整笔明细。
 */
@Entity(tableName = "auto_draft")
data class AutoDraftEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    /** 是否已处理（原版 read） */
    var read: Boolean = false,
    /** 抓取时间（毫秒） */
    var time: Long = 0,
    /** 解析结果 JSON（AutoDraftModel） */
    var model: String? = null,
    /** 来源包名 */
    var packageName: String? = null
)
