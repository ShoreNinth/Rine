package dev.shoreninth.rine.manage

import dev.shoreninth.rine.widget.BookSelectSheet
import android.content.Context
import android.view.Menu
import android.view.View
import android.view.animation.AnimationUtils
import androidx.appcompat.widget.SearchView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity
import dev.shoreninth.rine.databinding.DetailTypeBatchEditLayoutBinding

/**
 * 管理页的「搜索 + 批量操作」共用实现。
 *
 * 对应原版：
 * * 搜索菜单 BaseManageActivity.onCreateOptionsMenu（菜单资源 activity_menu_base_manage）；
 * * 批量模式 BaseManageViewModel.mSelectSet / selectAll / selectNone / copyAll / deleteAll；
 * * 批量底栏 BaseManageActivity.initBatchEditLayout + detail_type_batch_edit_layout。
 */

/** 批量模式的选择集合（按实体 id 记录，列表重载后仍然有效）。 */
internal class ManageSelection {

    private val ids = LinkedHashSet<Long>()

    val size: Int get() = ids.size

    val isEmpty: Boolean get() = ids.isEmpty()

    fun contains(id: Long): Boolean = ids.contains(id)

    /** 反选（原版 BaseManageViewModel.selectItem）。 */
    fun toggle(id: Long) {
        if (!ids.remove(id)) ids.add(id)
    }

    fun addAll(values: Collection<Long>) {
        ids.addAll(values)
    }

    /** 取消选中一组（原版 BaseManageViewModel.selectGroup 的 removeAll 分支）。 */
    fun removeAll(values: Collection<Long>) {
        ids.removeAll(values)
    }

    fun clear() {
        ids.clear()
    }

    fun snapshot(): List<Long> = ids.toList()
}

/**
 * 批量操作底栏：全选 / 已选数量 / 跨账本复制 / 分组 / 删除。
 * [onGroup] 为 null 时隐藏「分组」按钮（原版 initBatchEditLayout 不传监听器时的表现）。
 */
internal class ManageBatchBar(
    private val layout: DetailTypeBatchEditLayoutBinding,
    private val onSelectAll: (Boolean) -> Unit,
    private val onCopy: () -> Unit,
    private val onDelete: () -> Unit,
    onGroup: (() -> Unit)? = null
) {

    init {
        layout.tvGroup.visibility = if (onGroup == null) View.GONE else View.VISIBLE
        onGroup?.let { groupClick -> layout.tvGroup.setOnClickListener { groupClick() } }
        layout.tvCopy.setOnClickListener { onCopy() }
        layout.tvDelete.setOnClickListener { onDelete() }
        layout.ckbAll.setOnCheckedChangeListener { _, checked -> onSelectAll(checked) }
        update(0)
    }

    fun show(animate: Boolean = true) {
        layout.root.visibility = View.VISIBLE
        if (animate) {
            layout.root.startAnimation(
                AnimationUtils.loadAnimation(layout.root.context, R.anim.slide_in_from_bottom)
            )
        }
    }

    fun hide(animate: Boolean = true) {
        layout.ckbAll.isChecked = false
        layout.root.visibility = View.GONE
        if (animate) {
            layout.root.startAnimation(
                AnimationUtils.loadAnimation(layout.root.context, R.anim.slide_out_to_bottom)
            )
        }
        update(0)
    }

    /** 刷新数量与按钮可用态（原版观察 selectSet 的回调）。 */
    fun update(count: Int) {
        val enabled = count > 0
        layout.tvDelete.isEnabled = enabled
        layout.tvCopy.isEnabled = enabled
        layout.tvGroup.isEnabled = enabled
        layout.tvCount.text = count.toString()
    }
}

/** 管理页右上角搜索菜单（原版 BaseManageActivity.onCreateOptionsMenu）。 */
internal fun Menu.setupManageSearch(onQueryTextChange: (String) -> Unit) {
    val item = findItem(R.id.action_search) ?: return
    val searchView = item.actionView as? SearchView ?: return
    val context = searchView.context
    searchView.queryHint = context.getString(R.string.action_search)
    searchView.maxWidth = context.resources.displayMetrics.widthPixels -
        context.resources.getDimensionPixelOffset(R.dimen.content_margin)
    searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
        override fun onQueryTextSubmit(query: String?): Boolean = false

        override fun onQueryTextChange(newText: String?): Boolean {
            onQueryTextChange(newText.orEmpty().trim())
            return true
        }
    })
}

/** 按原版 string-array 的下标顺序取出操作项。 */
internal fun Context.actionItems(arrayRes: Int, vararg indices: Int): Array<CharSequence> {
    val values = resources.getStringArray(arrayRes)
    return indices.toList().mapNotNull { index -> values.getOrNull(index)?.let { it as CharSequence } }.toTypedArray()
}

/** 跨账本复制时选择目标账本（原版 BookSelectDialog）。 */
internal fun chooseTargetBook(
    context: Context,
    books: List<AccountBookEntity>,
    currentBookId: Long,
    onSelected: (AccountBookEntity) -> Unit
) {
    val targets = books.filter { it.id != currentBookId }
    BookSelectSheet.show(context, targets, currentBookId) { it?.let(onSelected) }
}

private fun <T> List<T>.nextOrder(orderOf: (T) -> Long): Long = (maxOfOrNull(orderOf) ?: -1L) + 1L

/** 复制选中的二级分类到目标账本（原版 TypeManageViewModel.copyToOtherBook）。 */
internal suspend fun copySubCategoriesToBook(
    db: AppDatabase,
    subs: List<SubCategoryEntity>,
    targetBookId: Long
) {
    val categoryDao = db.categoryDao()
    val subDao = db.subCategoryDao()
    val targetCategories = categoryDao.all().filter { it.bookId == targetBookId }.toMutableList()
    val targetSubs = subDao.all().filter { it.bookId == targetBookId }.toMutableList()
    subs.forEach { sub ->
        val source = categoryDao.find(sub.categoryId)
        val category = source?.let { src ->
            targetCategories.firstOrNull { it.detailType == src.detailType && it.name == src.name }
                ?: CategoryEntity(
                    bookId = targetBookId,
                    detailType = src.detailType,
                    name = src.name,
                    icon = src.icon,
                    tint = src.tint,
                    order = targetCategories.nextOrder { it.order }
                ).also {
                    it.id = categoryDao.insert(it)
                    targetCategories.add(it)
                }
        }
        val copied = targetSubs.firstOrNull { it.detailType == sub.detailType && it.name == sub.name }
        val entity = if (copied != null) {
            copied.copy(
                categoryId = category?.id ?: copied.categoryId,
                icon = sub.icon,
                tint = sub.tint
            )
        } else {
            SubCategoryEntity(
                categoryId = category?.id ?: 0L,
                bookId = targetBookId,
                detailType = sub.detailType,
                name = sub.name,
                icon = sub.icon,
                tint = sub.tint,
                order = targetSubs.nextOrder { it.order }
            )
        }
        if (entity.id == 0L) {
            entity.id = subDao.insert(entity)
            targetSubs.add(entity)
        } else {
            subDao.update(entity)
            val index = targetSubs.indexOfFirst { it.id == entity.id }
            if (index >= 0) targetSubs[index] = entity
        }
    }
}

/** 复制选中的标签到目标账本（原版 TagManageViewModel.copyToOtherBook）。 */
internal suspend fun copyTagsToBook(
    db: AppDatabase,
    tags: List<TagEntity>,
    targetBookId: Long
) {
    val groupDao = db.tagGroupDao()
    val tagDao = db.tagDao()
    val sourceGroups = groupDao.all()
    val targetGroups = sourceGroups.filter { it.bookId == targetBookId }.toMutableList()
    val targetTags = tagDao.all().filter { it.bookId == targetBookId }.toMutableList()
    tags.forEach { tag ->
        val groupName = sourceGroups.firstOrNull { it.id == tag.groupId }?.name.orEmpty()
        val targetGroupId = if (groupName.isEmpty()) {
            0L
        } else {
            val group = targetGroups.firstOrNull { it.name == groupName } ?: TagGroupEntity(
                bookId = targetBookId,
                name = groupName,
                order = targetGroups.nextOrder { it.order }
            ).also {
                it.id = groupDao.insert(it)
                targetGroups.add(it)
            }
            group.id
        }
        val copied = targetTags.firstOrNull { it.name == tag.name }
        val entity = if (copied != null) {
            copied.copy(groupId = targetGroupId, color = tag.color)
        } else {
            TagEntity(
                bookId = targetBookId,
                groupId = targetGroupId,
                name = tag.name,
                color = tag.color,
                order = targetTags.nextOrder { it.order }
            )
        }
        if (entity.id == 0L) {
            entity.id = tagDao.insert(entity)
            targetTags.add(entity)
        } else {
            tagDao.update(entity)
            val index = targetTags.indexOfFirst { it.id == entity.id }
            if (index >= 0) targetTags[index] = entity
        }
    }
}

/** 复制选中的商家到目标账本（原版 ShopManageViewModel.copyToOtherBook）。 */
internal suspend fun copyShopsToBook(
    db: AppDatabase,
    shops: List<ShopEntity>,
    targetBookId: Long
) {
    val groupDao = db.shopGroupDao()
    val shopDao = db.shopDao()
    val sourceGroups = groupDao.all()
    val targetGroups = sourceGroups.filter { it.bookId == targetBookId }.toMutableList()
    val targetShops = shopDao.all().filter { it.bookId == targetBookId }.toMutableList()
    shops.forEach { shop ->
        val groupName = sourceGroups.firstOrNull { it.id == shop.groupId }?.name.orEmpty()
        val targetGroupId = if (groupName.isEmpty()) {
            0L
        } else {
            val group = targetGroups.firstOrNull { it.name == groupName } ?: ShopGroupEntity(
                bookId = targetBookId,
                name = groupName,
                order = targetGroups.nextOrder { it.order }
            ).also {
                it.id = groupDao.insert(it)
                targetGroups.add(it)
            }
            group.id
        }
        val copied = targetShops.firstOrNull { it.name == shop.name }
        val entity = if (copied != null) {
            copied.copy(groupId = targetGroupId, icon = shop.icon)
        } else {
            ShopEntity(
                bookId = targetBookId,
                groupId = targetGroupId,
                name = shop.name,
                icon = shop.icon,
                order = targetShops.nextOrder { it.order }
            )
        }
        if (entity.id == 0L) {
            entity.id = shopDao.insert(entity)
            targetShops.add(entity)
        } else {
            shopDao.update(entity)
            val index = targetShops.indexOfFirst { it.id == entity.id }
            if (index >= 0) targetShops[index] = entity
        }
    }
}

/** 复制选中的角色到目标账本（原版 MemberManageViewModel.copyToOtherBook）。 */
internal suspend fun copyMembersToBook(
    db: AppDatabase,
    members: List<MemberEntity>,
    targetBookId: Long
) {
    val dao = db.memberDao()
    val targetMembers = dao.all().filter { it.bookId == targetBookId }.toMutableList()
    members.forEach { member ->
        val copied = targetMembers.firstOrNull { it.name == member.name }
        val entity = if (copied != null) {
            copied.copy(icon = member.icon, amount = member.amount, isCustomAmount = member.isCustomAmount)
        } else {
            MemberEntity(
                bookId = targetBookId,
                name = member.name,
                icon = member.icon,
                amount = member.amount,
                isCustomAmount = member.isCustomAmount,
                order = targetMembers.nextOrder { it.order }
            )
        }
        if (entity.id == 0L) {
            entity.id = dao.insert(entity)
            targetMembers.add(entity)
        } else {
            dao.update(entity)
            val index = targetMembers.indexOfFirst { it.id == entity.id }
            if (index >= 0) targetMembers[index] = entity
        }
    }
}
