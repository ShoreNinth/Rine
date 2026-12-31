package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 成员（原版 MemberEntity）。 */
@Entity(tableName = "member", indices = [Index("bookId"), Index("isDelete")])
data class MemberEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var bookId: Long = 0,
    var name: String = "",
    var icon: String? = null,
    /** 默认分摊金额 */
    var amount: Double = 0.0,
    var isCustomAmount: Boolean = false,
    var order: Long = 0,
    var isDefault: Boolean = false,
    var isDelete: Boolean = false
)
