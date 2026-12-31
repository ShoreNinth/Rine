package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 商家（原版 ShopEntity）。 */
@Entity(tableName = "shop", indices = [Index("bookId"), Index("groupId"), Index("isDelete")])
data class ShopEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var bookId: Long = 0,
    var groupId: Long = 0,
    var name: String = "",
    var icon: String? = null,
    var order: Long = 0,
    var isDelete: Boolean = false
)

/** 商家分组（原版 ShopGroupEntity）。 */
@Entity(tableName = "shop_group", indices = [Index("bookId"), Index("isDelete")])
data class ShopGroupEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var bookId: Long = 0,
    var name: String = "",
    var order: Long = 0,
    var isDelete: Boolean = false
)
