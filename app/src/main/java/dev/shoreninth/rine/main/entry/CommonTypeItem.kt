package dev.shoreninth.rine.main.entry

/** 常用类别网格项（一级/二级组合）。 */
data class CommonTypeItem(
    val typeId: Long,
    val itemTypeId: Long,
    val typeName: String,
    val itemTypeName: String,
    val icon: String?
) {
    val displayName: String get() = if (itemTypeName.isEmpty()) typeName else itemTypeName
}
