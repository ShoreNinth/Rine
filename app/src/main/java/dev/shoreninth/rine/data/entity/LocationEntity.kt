package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 记账位置（原版 LocationEntity）。 */
@Entity(tableName = "location")
data class LocationEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var address: String? = null,
    var addressDetail: String? = null,
    var latitude: Double = 0.0,
    var longitude: Double = 0.0
)

/** 账单关联（原版 DetailLinkEntity，如分期/退款关联）。 */
@Entity(tableName = "detail_link")
data class DetailLinkEntity(
    @PrimaryKey(autoGenerate = true) var id: Long = 0,
    var name: String? = null
)
