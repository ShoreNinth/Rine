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
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import dev.shoreninth.rine.databinding.DetailShopListItemBinding
import dev.shoreninth.rine.databinding.DetailTypeManageListAddItem2Binding
import dev.shoreninth.rine.databinding.DetailTypeManageTypeListItemBinding
import kotlinx.coroutines.launch

/**
 * 商家管理（原版 setting.shop.ShopManageActivity）：
 * 左侧商家分组 + 右侧商家，点击切换/编辑、长按拖动排序、末尾「新增商家」项。
 *
 * 与原版对齐的部分：
 * * 搜索由 ManageActivity 提供。
 * * 商家操作弹窗 type_manage_item_action（批量操作 / 编辑 / 删除），分组操作弹窗 type_manage_group_action；
 * * 批量模式（detail_type_batch_edit_layout）：全选、计数、跨账本复制、分组、删除，返回键退出。
 */
class ShopManageActivity : ManageActivity() {

    private lateinit var groupAdapter: GroupAdapter
    private lateinit var childAdapter: ChildAdapter
    private lateinit var batchBar: ManageBatchBar

    private var bookId = 0L
    private var selectedIndex = 0
    /** 新建分组后回到本页要选中最后一项（原版用 setInitTypeId 精确选中新分组）。 */
    private var selectLastAfterReload = false

    /** 转移模式（原版 BaseManageActivity.mMoveMode）：0=无、1=转移、2=转移成功后删除源。 */
    private var transferMode = ManageTransfer.MODE_NONE
    private var transferSource: ShopEntity? = null

    private val selection = ManageSelection()
    private val groups = mutableListOf<ShopGroupEntity>()
    private val shops = mutableListOf<ShopEntity>()

    /** 当前账本下所有商家（搜索与「整组选择」用，跨分组）。 */
    private val allShops = mutableListOf<ShopEntity>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L).takeIf { it > 0 } ?: manageBookId(this)
        pageTitle = getString(R.string.setting_shop)
        binding.tvEditTip.setText(R.string.setting_shop_manage_tip)
        binding.tvEditTip.autoVisibility("show_shop_manage_tip")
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
        ManageDrag.attach(binding.rvItem, canDrag = { canDrag() && it < shops.size }) { from, to ->
            shops.add(to, shops.removeAt(from))
            persistShopOrder()
        }
    }

    /** 批量模式或搜索态下禁用拖动排序。 */
    private fun canDrag(): Boolean = !batchMode && keyword.isBlank()

    // ===== 数据 =====

    private suspend fun reload() {
        val db = AppDatabase.get(this)
        groups.clear()
        groups.addAll(db.shopGroupDao().all().forBook(bookId) { it.bookId })
        if (groups.isEmpty()) {
            selectedIndex = 0
        } else if (selectLastAfterReload) {
            selectedIndex = groups.size - 1
            selectLastAfterReload = false
        } else if (selectedIndex !in groups.indices) {
            selectedIndex = 0
        }
        allShops.clear()
        allShops.addAll(db.shopDao().all().filter { it.bookId == bookId || it.bookId == 0L })
        applyFilter()
    }

    /** 按当前搜索词/选中分组重算右侧列表。 */
    override fun applyFilter() {
        shops.clear()
        if (keyword.isBlank()) {
            val groupId = groups.getOrNull(selectedIndex)?.id
            if (groupId != null) shops.addAll(allShops.filter { it.groupId == groupId })
        } else {
            shops.addAll(allShops.filter { it.name.contains(keyword, ignoreCase = true) })
        }
        binding.rvGroup.visibility = if (keyword.isBlank()) View.VISIBLE else View.GONE
        groupAdapter.notifyDataSetChanged()
        childAdapter.notifyDataSetChanged()
        if (::batchBar.isInitialized) batchBar.update(selection.size)
    }

    private fun persistGroupOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@ShopManageActivity).shopGroupDao()
            groups.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    private fun persistShopOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@ShopManageActivity).shopDao()
            shops.forEachIndexed { index, entity ->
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
                1 -> startActivity(ShopGroupEditActivity.createForEdit(this, group.id, bookId))
                2 -> deleteGroup(group)
            }
        }
    }

    private fun onChildClick(position: Int) {
        val shop = shops.getOrNull(position) ?: return
        if (batchMode) {
            selection.toggle(shop.id)
            refreshSelection()
            return
        }
        if (transferMode != ManageTransfer.MODE_NONE) {
            performTransfer(shop)
            return
        }
        choose(this, shop.name, actionItems(R.array.type_manage_item_action, 0, 1, 2, 3, 4)) { which ->
            when (which) {
                0 -> enterBatch(shop.id)
                1 -> showShopDetail(shop)
                2 -> startTransfer(shop)
                3 -> startActivity(ShopEditActivity.getIntentForEdit(this, shop.id, bookId))
                4 -> deleteShop(shop)
            }
        }
    }

    private fun addGroup() {
        if (batchMode) {
            toast(this, getString(R.string.detail_type_manage_batch_group))
            return
        }
        selectLastAfterReload = true
        startActivity(ShopGroupEditActivity.createNew(this, bookId))
    }

    private fun addShop() {
        if (batchMode) {
            toast(this, getString(R.string.detail_type_manage_batch_group))
            return
        }
        val groupId = groups.getOrNull(selectedIndex)?.id ?: 0L
        startActivity(ShopEditActivity.getIntentForCreate(this, bookId, groupId, keyword))
    }

    private fun deleteShop(shop: ShopEntity) {
        // 原版 showCommonDeleteChildDialog：除了删除，还给一个「转移明细」出口
        showLedgerMessage(getText(R.string.action_delete),
            getString(R.string.detail_select_type_delete_child_msg, shop.name, getString(R.string.detail_shop_title)),
            getText(R.string.action_delete),
            other = getText(R.string.detail_type_manage_move_detail), onOther = { startTransfer(shop) }) {
            lifecycleScope.launch {
                AppDatabase.get(this@ShopManageActivity).shopDao().softDelete(shop.id)
                reload()
            }
        }
    }

    // ===== 查看明细 / 转移明细（原版 DetailQueryModel + BaseManageActivity） =====

    private fun showShopDetail(shop: ShopEntity) {
        dev.shoreninth.rine.detail.DetailListActivity.startFiltered(
            this,
            from = -1,
            title = shop.name,
            emptyTipRes = R.string.chart_detail_empty_tip_shop,
            allTime = true,
            filter = dev.shoreninth.rine.extra.DetailFilter(shopIds = longArrayOf(shop.id))
        )
    }

    private fun showGroupDetail(group: ShopGroupEntity) {
        val ids = allShops.filter { it.groupId == group.id }.map { it.id }
        dev.shoreninth.rine.detail.DetailListActivity.startFiltered(
            this,
            from = -1,
            title = group.name,
            emptyTipRes = R.string.chart_detail_empty_tip_group,
            allTime = true,
            filter = dev.shoreninth.rine.extra.DetailFilter(shopIds = ids.toLongArray())
        )
    }

    /** 原版 setMoveMode(1/2, child)：进转移模式，actionbar 副标题「将【源】转移至」。 */
    private fun startTransfer(shop: ShopEntity, deleteSource: Boolean = false) {
        transferSource = shop
        transferMode = if (deleteSource) ManageTransfer.MODE_MOVE_DELETE else ManageTransfer.MODE_MOVE
        transferTip = ManageTransfer.moveTip(this, shop.name)
    }

    /** 原版 moveChildItemDetail：确认框里可勾「转移成功后删除【源】」。 */
    private fun startTransferDialog(shop: ShopEntity, target: ShopEntity) {
        ManageTransfer.showDialog(
            this,
            shop.name,
            target.name,
            initialDeleteSource = transferMode == ManageTransfer.MODE_MOVE_DELETE
        ) { deleteSource ->
            lifecycleScope.launch {
                val db = AppDatabase.get(this@ShopManageActivity)
                ManageTransfer.moveShop(db, bookId, shop, target, deleteSource)
                toast(this@ShopManageActivity, getString(R.string.detail_type_manage_move_detail_success))
                exitTransfer()
                reload()
            }
        }
    }

    private fun performTransfer(target: ShopEntity) {
        val source = transferSource
        if (source == null || source.id == target.id) {
            toast(this, getString(R.string.detail_type_manage_move_detail_error))
            return
        }
        startTransferDialog(source, target)
    }

    private fun exitTransfer() {
        transferSource = null
        transferMode = ManageTransfer.MODE_NONE
        transferTip = null
    }

    private fun deleteGroup(group: ShopGroupEntity) {
        // 原版 showCommonDeleteGroupDialog：删除 + 「查看明细」两个出口
        showLedgerMessage(getText(R.string.action_delete),
            getString(R.string.detail_shop_group_delete, group.name),
            getText(R.string.action_delete),
            other = getText(R.string.detail_type_manage_show_detail), onOther = { showGroupDetail(group) }) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@ShopManageActivity)
                db.shopDao().all().filter { it.groupId == group.id }.forEach { db.shopDao().softDelete(it.id) }
                db.shopGroupDao().update(group.copy(isDelete = true))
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
        if (checked) selection.addAll(shops.map { it.id })
        refreshSelection()
    }

    private fun toggleGroupSelection(group: ShopGroupEntity) {
        val children = allShops.filter { it.groupId == group.id }.map { it.id }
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

    private fun groupSelectState(group: ShopGroupEntity): Int {
        val children = allShops.filter { it.groupId == group.id }.map { it.id }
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
                val db = AppDatabase.get(this@ShopManageActivity)
                ids.forEach { db.shopDao().softDelete(it) }
                toast(this@ShopManageActivity, getString(R.string.delete_success))
                selection.clear()
                reload()
                batchBar.update(0)
            }
        }
    }

    private fun copySelectedToBook() {
        val ids = selection.snapshot()
        if (ids.isEmpty()) return
        val selected = allShops.filter { ids.contains(it.id) }
        if (selected.isEmpty()) return
        lifecycleScope.launch {
            val db = AppDatabase.get(this@ShopManageActivity)
            val books = db.accountBookDao().all()
            chooseTargetBook(this@ShopManageActivity, books, bookId) { book ->
                lifecycleScope.launch {
                    copyShopsToBook(db, selected, book.id)
                    toast(this@ShopManageActivity, getString(R.string.copy_success))
                    selection.clear()
                    reload()
                    batchBar.update(0)
                }
            }
        }
    }

    /** 批量把选中的商家归到指定分组（原版 ShopManageActivity.showBatchGroupDialog）。 */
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
                val dao = AppDatabase.get(this@ShopManageActivity).shopDao()
                ids.forEach { id -> dao.find(id)?.let { dao.update(it.copy(groupId = group.id)) } }
                toast(this@ShopManageActivity, getString(R.string.detail_tag_group_success))
                selection.clear()
                reload()
                batchBar.update(0)
            }
        }
    }

    // ===== 适配器 =====

    private class GroupHolder(val binding: DetailTypeManageTypeListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class AddHolder2(val binding: DetailTypeManageListAddItem2Binding) :
        RecyclerView.ViewHolder(binding.root)

    private class ShopHolder(val binding: DetailShopListItemBinding) :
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
                AddHolder2(add)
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
            } else if (holder is AddHolder2) {
                holder.binding.root.setOnClickListener { addGroup() }
            }
        }
    }

    private inner class ChildAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = shops.size + 1

        override fun getItemViewType(position: Int): Int =
            if (position == shops.size) TYPE_ADD else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_ADD) {
                val add = DetailTypeManageListAddItem2Binding.inflate(inflater, parent, false)
                add.tvName.setText(R.string.detail_shop_add_item)
                AddHolder2(add)
            } else {
                ShopHolder(DetailShopListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is ShopHolder) {
                val shop = shops.getOrNull(position) ?: return
                bindShopRow(holder.binding, shop, if (batchMode) selection else null)
                holder.binding.root.setOnClickListener {
                    val index = holder.bindingAdapterPosition
                    if (index != RecyclerView.NO_POSITION) onChildClick(index)
                }
            } else if (holder is AddHolder2) {
                holder.binding.root.setOnClickListener { addShop() }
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
            Intent(context, ShopManageActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId)
    }
}
