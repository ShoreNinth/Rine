package dev.shoreninth.rine.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 类别 → 上次使用的账户 / 角色（原版 `ItemTypeAccountMapEntity` + `ItemTypeMemberMapEntity` 的合并版）。
 *
 * 用途：记账页「自动记忆账户」「自动记忆角色」两个开关——切换到某个二级类别时，
 * 自动带出该类别上次用过的账户与角色。写入时机是用户**手动**选了账户/角色之后。
 *
 * 原版这两张表的写入方在 jadx 反编译结果里找不到（推测在被跳过的类里），
 * 所以这里按「用户手动选择后覆盖」的语义自行定义，行为上等价。
 */
@Entity(tableName = "type_map")
data class TypeMapEntity(
    @PrimaryKey var itemTypeId: Long = 0,
    var typeId: Long = 0,
    /** 上次使用的账户 id（0 = 未记录）。 */
    var accountId: Long = 0,
    /** 上次使用的成员 id，逗号分隔（原版成员是多选）。 */
    var memberIds: String? = null
)
