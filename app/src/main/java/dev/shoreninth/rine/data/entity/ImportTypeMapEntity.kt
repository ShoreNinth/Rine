package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 导入账单：交易描述 → 二级分类（原版 `ImportTypeMapEntity`，见 orig entity/ImportTypeMapEntity.java）。
 *
 * 原版字段：`text`（交易描述，即 itemTypeName）、`bookId`、`detailType`、`itemType`（ToOne 关系）。
 * 这里把关系换成两列 id + 名称冗余（名称只用于调试与备份可读性）。
 *
 * 写入时机：导入预览页改分类时勾选「记住此规则」（原版 ImportTypeDialog.save 的 ckb）。
 * 读取时机：解析/导入时按「同账本 + 同收支类型 + 同交易描述」命中就直接用该分类，
 * 不再落到「导入支出/导入收入」根分类（原版 s4/a.java:242-252）。
 */
@Entity(
    tableName = "import_type_map",
    indices = [Index(value = ["text", "bookId", "detailType"], unique = true)]
)
data class ImportTypeMapEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    /** 交易描述（原版 ImportTypeMapEntity.text，对应明细的 itemTypeName 来源文本）。 */
    var text: String = "",
    var bookId: Long = 0,
    var detailType: Int = 0,
    /** 命中后使用的二级分类 id。 */
    var itemTypeId: Long = 0,
    /** 命中后使用的一级分类 id（冗余，方便一次取出）。 */
    var typeId: Long = 0,
    /** 一级分类名（冗余）。 */
    var typeName: String? = null,
    /** 二级分类名（冗余，展示/排错用）。 */
    var itemTypeName: String? = null,
    var updateTime: Long = 0
)
