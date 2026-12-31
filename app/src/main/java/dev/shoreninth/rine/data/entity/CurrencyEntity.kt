package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 币种（原版 CurrencyEntity）。 */
@Entity(tableName = "currency")
data class CurrencyEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var name: String = "",
    var code: String = "",
    var rate: Float = 1f,
    var order: Long = 0,
    var use: Boolean = false,
    var auto: Boolean = true,
    var custom: Boolean = false,
    var isDelete: Boolean = false
)
