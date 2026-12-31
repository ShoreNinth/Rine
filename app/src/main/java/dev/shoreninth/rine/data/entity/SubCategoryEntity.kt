package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 二级分类（原版 ItemTypeEntity）。 */
@Entity(
    tableName = "sub_category",
    indices = [Index("bookId"), Index("categoryId"), Index("detailType"), Index("isDelete")]
)
data class SubCategoryEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    /** 所属一级分类 id */
    var categoryId: Long = 0,
    var bookId: Long = 0,
    var detailType: Int = 0,
    var name: String = "",
    var icon: String? = null,
    var tint: Int = 0,
    var order: Long = 0,
    /** 常用排序 */
    var commonlyOrder: Long = 0,
    var useCount: Long = 0,
    var isDelete: Boolean = false
)
