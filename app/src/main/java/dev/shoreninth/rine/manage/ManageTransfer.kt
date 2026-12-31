package dev.shoreninth.rine.manage

import dev.shoreninth.rine.ui.confirmWithOption
import android.content.Context
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity

/**
 * 管理页「转移明细」（原版 setting.base.BaseManageActivity.moveChildItemDetail +
 * a4.d 的 case2/3/4/6 落库分支）。
 *
 * 交互：确认弹窗 = 标题「将【源】的明细转移至【目标】」+ 单选「转移成功后删除【源】」，
 * 确认后进「转移模式」，点目标项完成转移（原版 setMoveMode：actionbar 副标题「将【源】转移至」）。
 * 落库：商家直接改 shopId/shopName；标签/成员替换 id 数组并重算冗余名；二级分类换成目标子分类及其父类。
 */
internal object ManageTransfer {

    /** 原版 BaseManageActivity.mMoveMode。 */
    const val MODE_NONE = 0
    const val MODE_MOVE = 1
    const val MODE_MOVE_DELETE = 2

    /** 转移确认弹窗（原版 moveChildItemDetail 的 DialogInterface.OnMultiChoiceClickListener 形态）。 */
    fun showDialog(
        context: Context,
        sourceName: String,
        targetName: String,
        initialDeleteSource: Boolean = false,
        onConfirm: (deleteSource: Boolean) -> Unit
    ) {
        context.confirmWithOption("转移明细", context.getString(R.string.detail_type_manage_move_detail_del, sourceName),
            checked = initialDeleteSource, message = context.getString(R.string.detail_type_manage_move_detail_msg, sourceName, targetName),
            onConfirm = onConfirm)
    }

    /** 转移模式提示（原版 setMoveMode 的 actionbar 副标题 detail_type_manage_move_detail_tip2）。 */
    fun moveTip(context: Context, sourceName: String): String =
        context.getString(R.string.detail_type_manage_move_detail_tip2, sourceName)

    suspend fun moveShop(
        db: AppDatabase,
        bookId: Long,
        from: ShopEntity,
        to: ShopEntity,
        deleteSource: Boolean
    ) {
        db.detailDao().updateShopTarget(bookId, from.id, to.id, to.name)
        if (deleteSource) db.shopDao().softDelete(from.id)
    }

    suspend fun moveTag(
        db: AppDatabase,
        bookId: Long,
        from: TagEntity,
        to: TagEntity,
        deleteSource: Boolean
    ) {
        val names = db.tagDao().all().filter { !it.isDelete }.associate { it.id to it.name }
        val changed = db.detailDao().listAlive(bookId)
            .filter { it.tagIds.contains(from.id) }
            .map { detail ->
                val ids = detail.tagIds.map { if (it == from.id) to.id else it }.distinct()
                detail.copy(
                    tagIds = ids,
                    tagName = ids.mapNotNull { names[it] }.joinToString(",").ifEmpty { null }
                )
            }
        if (changed.isNotEmpty()) db.detailDao().updateAll(changed)
        if (deleteSource) db.tagDao().softDelete(from.id)
    }

    suspend fun moveMember(
        db: AppDatabase,
        bookId: Long,
        from: MemberEntity,
        to: MemberEntity,
        deleteSource: Boolean
    ) {
        val pattern = Regex("(\"memberId\"\\s*:\\s*)" + from.id + "(?![0-9])")
        val changed = db.detailDao().listAlive(bookId)
            .filter { it.memberIds.contains(from.id) }
            .map { detail ->
                val hadTarget = detail.memberIds.contains(to.id)
                val ids = detail.memberIds.map { if (it == from.id) to.id else it }.distinct()
                // 目标已在列表里：分摊金额无法二分，原版直接置空（a4.d case6）
                val amount = when {
                    hadTarget -> null
                    detail.memberAmount == null -> null
                    else -> detail.memberAmount!!.replace(pattern, "\$1" + to.id)
                }
                detail.copy(memberIds = ids, memberAmount = amount)
            }
        if (changed.isNotEmpty()) db.detailDao().updateAll(changed)
        if (deleteSource) db.memberDao().softDelete(from.id)
    }

    suspend fun moveSubType(
        db: AppDatabase,
        bookId: Long,
        from: SubCategoryEntity,
        to: SubCategoryEntity,
        toParentName: String,
        deleteSource: Boolean
    ) {
        val changed = db.detailDao().listAlive(bookId)
            .filter { it.itemTypeId == from.id }
            .map { detail ->
                detail.copy(
                    typeId = to.categoryId,
                    typeName = toParentName,
                    itemTypeId = to.id,
                    itemTypeName = to.name
                )
            }
        if (changed.isNotEmpty()) db.detailDao().updateAll(changed)
        if (deleteSource) db.subCategoryDao().softDelete(from.id)
    }
}
