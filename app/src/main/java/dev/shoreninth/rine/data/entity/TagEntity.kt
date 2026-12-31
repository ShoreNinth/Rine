package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 标签（原版 TagEntity）。 */
@Entity(tableName = "tag", indices = [Index("bookId"), Index("groupId"), Index("isDelete")])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var bookId: Long = 0,
    var groupId: Long = 0,
    var name: String = "",
    var color: Int = 0,
    var order: Long = 0,
    var isMark: Boolean = false,
    var markOrder: Long = 0,
    var isDelete: Boolean = false
)

/** 标签分组（原版 TagGroupEntity）。 */
@Entity(tableName = "tag_group", indices = [Index("bookId"), Index("isDelete")])
data class TagGroupEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var bookId: Long = 0,
    var name: String = "",
    var order: Long = 0,
    var isDelete: Boolean = false
)
