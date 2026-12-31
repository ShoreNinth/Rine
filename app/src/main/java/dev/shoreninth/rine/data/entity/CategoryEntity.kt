package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 一级分类（原版 TypeEntity）。 */
@Entity(tableName = "category", indices = [Index("bookId"), Index("detailType"), Index("isDelete")])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var bookId: Long = 0,
    /** 0=支出 1=收入 */
    var detailType: Int = 0,
    var name: String = "",
    /** 图标名（原版 ICON 枚举名 + 自定义） */
    var icon: String? = null,
    /** 图标底色 */
    var tint: Int = 0,
    var order: Long = 0,
    var isDelete: Boolean = false
) {
    companion object {
        /** 原版内置图标枚举名 */
        val ICONS = listOf(
            "Food", "Car", "Home", "Investment", "Medical", "Money", "Play",
            "Shopping", "Speeding", "Baby", "Store", "Borrow", "Income", "Transfer", "School"
        )
    }
}
