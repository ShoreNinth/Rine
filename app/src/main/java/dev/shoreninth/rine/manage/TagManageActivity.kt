package dev.shoreninth.rine.manage

import dev.shoreninth.rine.ui.showLedgerMessage
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.data.entity.TagGroupEntity
import dev.shoreninth.rine.databinding.DetailTagListItemBinding
import dev.shoreninth.rine.databinding.DetailTypeManageListAddItem2Binding
import dev.shoreninth.rine.databinding.DetailTypeManageTypeListItemBinding
import kotlinx.coroutines.launch

/**
 * 标签管理（原版 setting.tag.TagManageActivity）：
 * 左侧标签分组 + 右侧标签，点击切换/编辑、长按拖动排序、末尾「新增」项进入编辑页。
 *
 * 与原版对齐的部分：
 * * 搜索由 ManageActivity 提供。
 * * 标签操作弹窗 type_manage_item_action（批量操作 / 编辑 / 删除），分组操作弹窗 type_manage_group_action；
 * * 批量模式（detail_type_batch_edit_layout）：全选、计数、跨账本复制、分组、删除，返回键退出。
 */
class TagManageActivity : ManageActivity() {

    private lateinit var groupAdapter: GroupAdapter
    private lateinit var childAdapter: ChildAdapter
    private lateinit var batchBar: ManageBatchBar

    private var bookId = 0L
    private var selectedIndex = 0
    /** 新建分组后回到本页要选中最后一项（原版用 setInitTypeId 精确选中新分组）。 */
    private var selectLastAfterReload = false

    /** 转移模式（原版 BaseManageActivity.mMoveMode）。 */
    private var transferMode = ManageTransfer.MODE_NONE
    private var transferSource: TagEntity? = null

    private val selection = ManageSelection()
    private val groups = mutableListOf<TagGroupEntity>()
    private val tags = mutableListOf<TagEntity>()

    /** 当前账本下所有标签（搜索与「整组选择」用，跨分组）。 */
    private val allTags = mutableListOf<TagEntity>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L).takeIf { it > 0 } ?: manageBookId(this)
        pageTitle = getString(R.string.setting_tag)
        binding.tvEditTip.setText(R.string.setting_tag_manage_tip)
        binding.tvEditTip.autoVisibility("show_tag_manage_tip")
        setupLists()
        batchBar = ManageBatchBar(
            layout = binding.layoutEdit,
            onSelectAll = { checked -> selectAll(checked) },
            onCopy = { copySelectedToBook() },
            onDelete = { confirmBatchDelete() },
            onGroup = { showBatchGroupDialog() }
        )
    }

    override fun exitMode() {
        if (transferMode != ManageTransfer.MODE_NONE) exitTransfer() else exitBatch()
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { reload() }
    }

    private fun setupLists() {
        groupAdapter = GroupAdapter()
        childAdapter = ChildAdapter()
        binding.rvGroup.layoutManager = LinearLayoutManager(this)
        binding.rvGroup.adapter = groupAdapter
        binding.rvGroup.visibility = View.VISIBLE
        binding.rvItem.layoutManager = LinearLayoutManager(this)
        binding.rvItem.adapter = childAdapter
        ManageDrag.attach(binding.rvGroup, canDrag = { canDrag() && it < groups.size }) { from, to ->
            if (from == selectedIndex) {
                selectedIndex = to
            } else if (to == selectedIndex) {
                selectedIndex = from
            }
            groups.add(to, groups.removeAt(from))
            persistGroupOrder()
        }
        ManageDrag.attach(binding.rvItem, canDrag = { canDrag() && it < tags.size }) { from, to ->
            tags.add(to, tags.removeAt(from))
            persistTagOrder()
        }
    }

    /** 批量模式或搜索态下禁用拖动排序。 */
    private fun canDrag(): Boolean = !batchMode && keyword.isBlank()

    // ===== 数据 =====

    private suspend fun reload() {
        val db = AppDatabase.get(this)
        groups.clear()
        groups.addAll(db.tagGroupDao().all().forBook(bookId) { it.bookId })
        if (groups.isEmpty()) {
            selectedIndex = 0
        } else if (selectLastAfterReload) {
            selectedIndex = groups.size - 1
            selectLastAfterReload = false
        } else if (selectedIndex !in groups.indices) {
            selectedIndex = 0
        }
        allTags.clear()
        allTags.addAll(db.tagDao().all().filter { it.bookId == bookId || it.bookId == 0L })
        applyFilter()
    }

    /** 按当前搜索词/选中分组重算右侧列表。 */
    override fun applyFilter() {
        tags.clear()
        if (keyword.isBlank()) {
            val groupId = groups.getOrNull(selectedIndex)?.id
            if (groupId != null) tags.addAll(allTags.filter { it.groupId == groupId })
        } else {
            tags.addAll(allTags.filter { it.name.contains(keyword, ignoreCase = true) })
        }
        binding.rvGroup.visibility = if (keyword.isBlank()) View.VISIBLE else View.GONE
        groupAdapter.notifyDataSetChanged()
        childAdapter.notifyDataSetChanged()
        if (::batchBar.isInitialized) batchBar.update(selection.size)
    }

    private fun persistGroupOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@TagManageActivity).tagGroupDao()
            groups.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    private fun persistTagOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@TagManageActivity).tagDao()
            tags.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    // ===== 交互 =====

    private fun onGroupClick(position: Int) {
        val group = groups.getOrNull(position) ?: return
        if (batchMode) {
            // 原版 BaseManageActivity.isNotBatchClickGroup：批量模式下点其它分组并不拦截，
            // 而是照常切组（已勾选条目跨组保留）；只有再次点当前分组才做整组勾选/取消。
            if (position != selectedIndex) {
                selectedIndex = position
                groupAdapter.notifyDataSetChanged()
                applyFilter()
                return
            }
            toggleGroupSelection(group)
            return
        }
        if (position != selectedIndex) {
            selectedIndex = position
            groupAdapter.notifyDataSetChanged()
            applyFilter()
            return
        }
        if (transferMode != ManageTransfer.MODE_NONE) {
            toast(this, getString(R.string.detail_type_manage_move_detail_tip))
            return
        }
        choose(this, group.name, actionItems(R.array.type_manage_group_action, 0, 1, 2)) { which ->
            when (which) {
                0 -> showGroupDetail(group)
                1 -> startActivity(TagGroupEditActivity.createForEdit(this, group.id, bookId))
                2 -> deleteGroup(group)
            }
        }
    }

    private fun onChildClick(position: Int) {
        val tag = tags.getOrNull(position) ?: return
        if (batchMode) {
            selection.toggle(tag.id)
            refreshSelection()
            return
        }
        if (transferMode != ManageTransfer.MODE_NONE) {
            performTransfer(tag)
            return
        }
        choose(this, tag.name, actionItems(R.array.type_manage_item_action, 0, 1, 2, 3, 4)) { which ->
            when (which) {
                0 -> enterBatch(tag.id)
                1 -> showTagDetail(tag)
                2 -> startTransfer(tag)
                3 -> startActivity(TagEditActivity.getIntentForEdit(this, tag.id, bookId))
                4 -> deleteTag(tag)
            }
        }
    }

    private fun addGroup() {
        if (batchMode) {
            toast(this, getString(R.string.detail_type_manage_batch_group))
            return
        }
        selectLastAfterReload = true
        startActivity(TagGroupEditActivity.createNew(this, bookId))
    }

    private fun addTag() {
        if (batchMode) {
            toast(this, getString(R.string.detail_type_manage_batch_group))
            return
        }
        val groupId = groups.getOrNull(selectedIndex)?.id ?: 0L
        startActivity(TagEditActivity.getIntentForCreate(this, bookId, groupId))
    }

    private fun deleteTag(tag: TagEntity) {
        // 原版 showCommonDeleteChildDialog：删除 + 「转移明细」两个出口
        showLedgerMessage(getText(R.string.action_delete),
            getString(R.string.detail_select_type_delete_child_msg, tag.name, getString(R.string.detail_tag)),
            getText(R.string.action_delete),
            other = getText(R.string.detail_type_manage_move_detail), onOther = { startTransfer(tag, deleteSource = true) }) {
            lifecycleScope.launch {
                AppDatabase.get(this@TagManageActivity).tagDao().softDelete(tag.id)
                reload()
            }
        }
    }

    // ===== 查看明细 / 转移明细 =====

    private fun showTagDetail(tag: TagEntity) {
        dev.shoreninth.rine.detail.DetailListActivity.startFiltered(
            this,
            from = -1,
            title = tag.name,
            emptyTipRes = R.string.chart_detail_empty_tip_tag,
            allTime = true,
            filter = dev.shoreninth.rine.extra.DetailFilter(tagIds = longArrayOf(tag.id))
        )
    }

    private fun showGroupDetail(group: TagGroupEntity) {
        val ids = allTags.filter { it.groupId == group.id }.map { it.id }.toLongArray()
        dev.shoreninth.rine.detail.DetailListActivity.startFiltered(
            this,
            from = -1,
            title = group.name,
            emptyTipRes = R.string.chart_detail_empty_tip_group,
            allTime = true,
            filter = dev.shoreninth.rine.extra.DetailFilter(tagIds = ids)
        )
    }

    private fun startTransfer(tag: TagEntity, deleteSource: Boolean = false) {
        transferSource = tag
        transferMode = if (deleteSource) ManageTransfer.MODE_MOVE_DELETE else ManageTransfer.MODE_MOVE
        transferTip = ManageTransfer.moveTip(this, tag.name)
    }

    private fun performTransfer(target: TagEntity) {
        val source = transferSource
        if (source == null || source.id == target.id) {
            toast(this, getString(R.string.detail_type_manage_move_detail_error))
            return
        }
        ManageTransfer.showDialog(
            this,
            source.name,
            target.name,
            initialDeleteSource = transferMode == ManageTransfer.MODE_MOVE_DELETE
        ) { deleteSource ->
            lifecycleScope.launch {
                val db = AppDatabase.get(this@TagManageActivity)
                ManageTransfer.moveTag(db, bookId, source, target, deleteSource)
                toast(this@TagManageActivity, getString(R.string.detail_type_manage_move_detail_success))
                exitTransfer()
                reload()
            }
        }
    }

    private fun exitTransfer() {
        transferSource = null
        transferMode = ManageTransfer.MODE_NONE
        transferTip = null
    }

    private fun deleteGroup(group: TagGroupEntity) {
        // 原版 showCommonDeleteGroupDialog：删除 + 「查看明细」两个出口
        showLedgerMessage(getText(R.string.action_delete),
            getString(R.string.detail_tag_group_delete, group.name),
            getText(R.string.action_delete),
            other = getText(R.string.detail_type_manage_show_detail), onOther = { showGroupDetail(group) }) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@TagManageActivity)
                db.tagDao().all().filter { it.groupId == group.id }.forEach { db.tagDao().softDelete(it.id) }
                db.tagGroupDao().update(group.copy(isDelete = true))
                selectedIndex = 0
                reload()
            }
        }
    }

    // ===== 批量模式 =====

    private fun enterBatch(firstSelectedId: Long?) {
        batchMode = true
        selection.clear()
        firstSelectedId?.let { selection.toggle(it) }
        batchBar.show()
        refreshSelection()
    }

    private fun exitBatch() {
        batchMode = false
        selection.clear()
        batchBar.hide()
        refreshSelection()
    }

    private fun refreshSelection() {
        groupAdapter.notifyDataSetChanged()
        childAdapter.notifyDataSetChanged()
        if (::batchBar.isInitialized) batchBar.update(selection.size)
    }

    private fun selectAll(checked: Boolean) {
        selection.clear()
        if (checked) selection.addAll(tags.map { it.id })
        refreshSelection()
    }

    private fun toggleGroupSelection(group: TagGroupEntity) {
        val children = allTags.filter { it.groupId == group.id }.map { it.id }
        if (children.isEmpty()) {
            toast(this, getString(R.string.detail_type_manage_batch_group))
            return
        }
        if (children.all { selection.contains(it) }) {
            selection.removeAll(children)
        } else {
            selection.addAll(children)
        }
        refreshSelection()
    }

    private fun groupSelectState(group: TagGroupEntity): Int {
        val children = allTags.filter { it.groupId == group.id }.map { it.id }
        if (children.isEmpty()) return GROUP_SELECT_NONE
        val count = children.count { selection.contains(it) }
        return when {
            count == 0 -> GROUP_SELECT_NONE
            count == children.size -> GROUP_SELECT_ALL
            else -> GROUP_SELECT_PART
        }
    }

    private fun confirmBatchDelete() {
        val ids = selection.snapshot()
        if (ids.isEmpty()) return
        confirm(
            this,
            getString(R.string.action_delete),
            getString(R.string.detail_select_delete_all, ids.size),
            getString(R.string.action_delete)
        ) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@TagManageActivity)
                ids.forEach { db.tagDao().softDelete(it) }
                toast(this@TagManageActivity, getString(R.string.delete_success))
                selection.clear()
                reload()
                batchBar.update(0)
            }
        }
    }

    private fun copySelectedToBook() {
        val ids = selection.snapshot()
        if (ids.isEmpty()) return
        val selected = allTags.filter { ids.contains(it.id) }
        if (selected.isEmpty()) return
        lifecycleScope.launch {
            val db = AppDatabase.get(this@TagManageActivity)
            val books = db.accountBookDao().all()
            chooseTargetBook(this@TagManageActivity, books, bookId) { book ->
                lifecycleScope.launch {
                    copyTagsToBook(db, selected, book.id)
                    toast(this@TagManageActivity, getString(R.string.copy_success))
                    selection.clear()
                    reload()
                    batchBar.update(0)
                }
            }
        }
    }

    /** 批量把选中的标签归到指定分组（原版 TagManageActivity.showBatchGroupDialog）。 */
    private fun showBatchGroupDialog() {
        if (groups.isEmpty()) return
        choose(
            this,
            getString(R.string.detail_tag_group_select),
            groups.map { it.name as CharSequence }.toTypedArray()
        ) { which ->
            val group = groups.getOrNull(which) ?: return@choose
            val ids = selection.snapshot()
            if (ids.isEmpty()) return@choose
            lifecycleScope.launch {
                val dao = AppDatabase.get(this@TagManageActivity).tagDao()
                ids.forEach { id -> dao.find(id)?.let { dao.update(it.copy(groupId = group.id)) } }
                toast(this@TagManageActivity, getString(R.string.detail_tag_group_success))
                selection.clear()
                reload()
                batchBar.update(0)
            }
        }
    }

    // ===== 适配器 =====

    private class GroupHolder(val binding: DetailTypeManageTypeListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class AddHolder(val binding: DetailTypeManageListAddItem2Binding) :
        RecyclerView.ViewHolder(binding.root)

    private class TagHolder(val binding: DetailTagListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private inner class GroupAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = groups.size + 1

        override fun getItemViewType(position: Int): Int =
            if (position == groups.size) TYPE_ADD else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_ADD) {
                val add = DetailTypeManageListAddItem2Binding.inflate(inflater, parent, false)
                add.tvName.setText(R.string.detail_tag_group)
                AddHolder(add)
            } else {
                GroupHolder(DetailTypeManageTypeListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is GroupHolder) {
                val group = groups.getOrNull(position) ?: return
                val context = holder.binding.root.context
                val selected = position == selectedIndex
                holder.binding.tvName.text = group.name
                holder.binding.tvName.setTextColor(
                    if (selected) WidgetUtils.colorPrimary(context)
                    else WidgetUtils.colorOnSurfaceVariant(context)
                )
                if (batchMode) {
                    val state = groupSelectState(group)
                    holder.binding.ckb.visibility = View.VISIBLE
                    holder.binding.ckb.isChecked = state != GROUP_SELECT_NONE
                    holder.binding.ckb.alpha = if (state == GROUP_SELECT_PART) 0.5f else 1f
                    holder.binding.imgIcon.visibility = View.INVISIBLE
                } else {
                    holder.binding.ckb.visibility = View.GONE
                    holder.binding.imgIcon.visibility = if (selected) View.VISIBLE else View.INVISIBLE
                }
                holder.binding.root.isSelected = selected
                holder.binding.root.setOnClickListener {
                    val index = holder.bindingAdapterPosition
                    if (index != RecyclerView.NO_POSITION) onGroupClick(index)
                }
            } else if (holder is AddHolder) {
                holder.binding.root.setOnClickListener { addGroup() }
            }
        }
    }

    private inner class ChildAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = tags.size + 1

        override fun getItemViewType(position: Int): Int =
            if (position == tags.size) TYPE_ADD else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_ADD) {
                val add = DetailTypeManageListAddItem2Binding.inflate(inflater, parent, false)
                add.tvName.setText(R.string.detail_tag_add)
                AddHolder(add)
            } else {
                TagHolder(DetailTagListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is TagHolder) {
                val tag = tags.getOrNull(position) ?: return
                bindTagRow(holder.binding, tag, if (batchMode) selection else null)
                holder.binding.root.setOnClickListener {
                    val index = holder.bindingAdapterPosition
                    if (index != RecyclerView.NO_POSITION) onChildClick(index)
                }
            } else if (holder is AddHolder) {
                holder.binding.root.setOnClickListener { addTag() }
            }
        }
    }

    companion object {
        private const val TYPE_ITEM = 0
        private const val TYPE_ADD = 1

        private const val GROUP_SELECT_NONE = 0
        private const val GROUP_SELECT_ALL = 1
        private const val GROUP_SELECT_PART = 2

        internal const val EXTRA_BOOK_ID = "book_id"

        fun create(context: Context, bookId: Long = 0L): Intent =
            Intent(context, TagManageActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId)
    }
}
