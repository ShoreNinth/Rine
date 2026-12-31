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
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.extra.CommonlyTypeActivity
import dev.shoreninth.rine.databinding.DetailTypeManageListAddItem2Binding
import dev.shoreninth.rine.databinding.DetailTypeManageListItemBinding
import dev.shoreninth.rine.databinding.DetailTypeManageTypeListItemBinding
import kotlinx.coroutines.launch

/**
 * 分类管理（原版 setting.type.TypeManageActivity，布局 detail_type_manage_activity.xml）。
 *
 * 左侧一级分类 + 右侧二级分类：点击切换/编辑、长按拖动排序、末尾「新增」项进入编辑页。
 * 该页面同时服务 支出(0)/收入(1)/转账(2)/借贷(3)/系统(4) 五个类别维度。
 *
 * 与原版对齐的部分：
 * * 标题取自原版 initView（setting_speeding_manage / setting_income_manage / ...）；
 * * 搜索由 ManageActivity 提供。
 * * 二级分类操作弹窗 type_manage_item_action（批量操作 / 编辑 / 删除）；
 * * 一级分类操作弹窗 type_manage_group_action（编辑 / 删除）；
 * * 批量模式（detail_type_batch_edit_layout）：全选、计数、跨账本复制、删除，返回键退出；
 * * 一级分类列只在 hasBigType 时显示（支出固定显示，收入取决于「收入大类」开关）；
 * * 借贷/系统维度只允许改图标（原版 isOnlyEditIcon）。
 */
class CategoryManageActivity : ManageActivity() {

    private lateinit var groupAdapter: GroupAdapter
    private lateinit var childAdapter: ChildAdapter
    private lateinit var batchBar: ManageBatchBar

    private var detailType = 0
    private var bookId = 0L
    private var selectedIndex = 0
    private var selectLastAfterReload = false

    /** 转移模式（原版 BaseManageActivity.mMoveMode）。 */
    private var transferMode = ManageTransfer.MODE_NONE
    private var transferSource: dev.shoreninth.rine.data.entity.SubCategoryEntity? = null

    private val selection = ManageSelection()
    private val categories = mutableListOf<CategoryEntity>()
    private val subs = mutableListOf<SubCategoryEntity>()

    /** 当前维度下所有二级分类（搜索与「整组选择」用，跨一级分类）。 */
    private val allSubs = mutableListOf<SubCategoryEntity>()

    /** 原版 TypeManageViewModel.hasBigType：支出一定有左侧一级分类，收入看「收入大类」开关。 */
    private val hasGroup: Boolean
        get() = detailType == 0 || (detailType == 1 && Settings.get(this).showIncomeBig)

    /** 原版 TypeManageViewModel.isOnlyEditIcon：借贷/系统维度只允许改图标，不可删除、不可批量。 */
    private val onlyEditIcon: Boolean get() = detailType == 3 || detailType == 4

    /**
     * 原版 TypeManageViewModel.isOnlyEditIcon(ItemTypeEntity)：除维度级限制外，转账维度里的
     * 「账户互转」「信用还款」也只能改图标（不可删除）。
     */
    private fun isOnlyEditIconItem(sub: SubCategoryEntity): Boolean =
        onlyEditIcon || (detailType == 2 && (sub.name == ACCOUNT_TRANSFER || sub.name == CREDIT_REPAY))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, 0)
        bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L).takeIf { it > 0 } ?: manageBookId(this)
        pageTitle = getString(titleRes())
        setupTip()
        setupLists()
        batchBar = ManageBatchBar(
            layout = binding.layoutEdit,
            onSelectAll = { checked -> selectAll(checked) },
            onCopy = { copySelectedToBook() },
            onDelete = { confirmBatchDelete() }
        )
    }

    override val pageActions: List<Pair<String, () -> Unit>>
        get() = buildList {
            if (detailType == 0 || detailType == 1) {
                add(getString(R.string.detail_type_manage_reset) to ::confirmReset)
            }
            if (detailType == 1) {
                add("收入大类开关" to {
                    startActivity(Intent(this@CategoryManageActivity, dev.shoreninth.rine.setting.FeatureSettingActivity::class.java))
                })
            }
        }

    /** 原版 TypeManageActivity.resetType：确认后重置该维度所有类别为初始类别。 */
    private fun confirmReset() {
        if (detailType != 0 && detailType != 1) return
        val dimension = getString(if (detailType == 0) R.string.speeding else R.string.income)
        confirm(
            context = this,
            title = getString(R.string.detail_type_manage_reset),
            message = getString(R.string.detail_type_manage_reset_msg, dimension),
            positive = getString(R.string.action_confirm)
        ) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@CategoryManageActivity)
                CategoryReset.reset(db, bookId, detailType)
                selectLastAfterReload = false
                selectedIndex = 0
                reload()
            }
        }
    }

    override fun exitMode() {
        if (transferMode != ManageTransfer.MODE_NONE) exitTransfer() else exitBatch()
    }

    override fun onResume() {
        super.onResume()
        // 原版收到「隐藏收入大类」事件后 recreate()，这里在返回时重刷提示与分组列
        setupTip()
        lifecycleScope.launch { reload() }
    }

    // ===== 标题 / 提示 =====

    private fun titleRes(): Int = when (detailType) {
        0 -> R.string.setting_speeding_manage
        1 -> R.string.setting_income_manage
        2 -> R.string.setting_transfer_manage
        3 -> R.string.setting_borrow_manage
        else -> R.string.setting_system_manage
    }

    private fun setupTip() {
        when (detailType) {
            0 -> {
                binding.tvEditTip.setText(R.string.setting_speeding_manage_tip)
                binding.tvEditTip.autoVisibility("show_speeding_manage_tip")
            }
            1 -> {
                // 原版：开启「收入大类」时提示点法与支出一致，未开启时提示去功能开关开启
                binding.tvEditTip.setText(
                    if (hasGroup) R.string.setting_speeding_manage_tip
                    else R.string.setting_income_manage_tip
                )
                binding.tvEditTip.autoVisibility("show_income_manage_tip")
            }
            else -> {
                binding.tvEditTip.visibility = View.GONE
            }
        }
        // 常用类别（原版 tvCommonly）：借贷/系统维度（仅图标）不显示
        if (onlyEditIcon) {
            binding.tvCommonly.visibility = View.GONE
        } else {
            binding.tvCommonly.visibility = View.VISIBLE
            binding.tvCommonly.setOnClickListener {
                CommonlyTypeActivity.start(this, detailType, bookId)
            }
        }
    }

    /** 右上「常用类别」卡片数量（原版 TypeManageViewModel.getCommonlyCount）。 */
    private fun updateCommonlyCount() {
        if (onlyEditIcon) return
        binding.tvCommonly.setText(allSubs.count { it.commonlyOrder > 0 }.toString())
    }

    /** 点星标切换常用（原版 TypeManageActivity 的 mCommonlyListener）。 */
    private fun toggleCommonly(sub: SubCategoryEntity) {
        sub.commonlyOrder = if (sub.commonlyOrder > 0) 0L else System.currentTimeMillis()
        lifecycleScope.launch {
            AppDatabase.get(this@CategoryManageActivity).subCategoryDao().update(sub)
            updateCommonlyCount()
            childAdapter.notifyDataSetChanged()
        }
    }

    private fun setupLists() {
        groupAdapter = GroupAdapter()
        childAdapter = ChildAdapter()
        binding.rvGroup.layoutManager = LinearLayoutManager(this)
        binding.rvGroup.adapter = groupAdapter
        binding.rvGroup.visibility = if (hasGroup) View.VISIBLE else View.GONE
        binding.rvItem.layoutManager = LinearLayoutManager(this)
        binding.rvItem.adapter = childAdapter
        ManageDrag.attach(binding.rvGroup, canDrag = { canDrag() && hasGroup && it < categories.size }) { from, to ->
            if (from == selectedIndex) {
                selectedIndex = to
            } else if (to == selectedIndex) {
                selectedIndex = from
            }
            categories.add(to, categories.removeAt(from))
            persistCategoryOrder()
        }
        ManageDrag.attach(binding.rvItem, canDrag = { canDrag() && it < subs.size }) { from, to ->
            subs.add(to, subs.removeAt(from))
            persistSubOrder()
        }
    }

    /** 批量模式或搜索态下禁用拖动排序（原版搜索时列表是检索结果）。 */
    private fun canDrag(): Boolean = !batchMode && keyword.isBlank()

    // ===== 数据 =====

    private suspend fun reload() {
        val db = AppDatabase.get(this)
        val list = db.categoryDao().list(detailType).forBook(bookId) { it.bookId }
        categories.clear()
        categories.addAll(list)
        if (categories.isEmpty()) {
            selectedIndex = 0
        } else {
            if (selectedIndex !in categories.indices) selectedIndex = 0
            if (selectLastAfterReload) {
                selectedIndex = categories.size - 1
                selectLastAfterReload = false
            }
        }
        // 二级分类按「当前维度的一级分类」取，避免依赖 subCategory.detailType 冗余字段
        val categoryIds = categories.map { it.id }.toSet()
        allSubs.clear()
        allSubs.addAll(
            db.subCategoryDao().all()
                .filter { it.categoryId in categoryIds }
                .forBook(bookId) { it.bookId }
        )
        applyFilter()
        updateCommonlyCount()
    }

    /** 按当前搜索词/选中一级分类重算右侧列表（原版 handleQueryTextChange + updateChildView）。 */
    override fun applyFilter() {
        subs.clear()
        if (keyword.isBlank()) {
            val categoryId = categories.getOrNull(selectedIndex)?.id
            if (categoryId != null) subs.addAll(allSubs.filter { it.categoryId == categoryId })
        } else {
            subs.addAll(allSubs.filter { it.name.contains(keyword, ignoreCase = true) })
        }
        binding.rvGroup.visibility = if (hasGroup && keyword.isBlank()) View.VISIBLE else View.GONE
        groupAdapter.notifyDataSetChanged()
        childAdapter.notifyDataSetChanged()
        if (::batchBar.isInitialized) batchBar.update(selection.size)
    }

    private fun persistCategoryOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@CategoryManageActivity).categoryDao()
            categories.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    private fun persistSubOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@CategoryManageActivity).subCategoryDao()
            subs.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    // ===== 交互 =====

    private fun onGroupClick(position: Int) {
        val category = categories.getOrNull(position) ?: return
        if (batchMode) {
            // 原版 BaseManageActivity.isNotBatchClickGroup：批量模式下点其它分组并不拦截，
            // 而是照常切组（已勾选条目跨组保留）；只有再次点当前分组才做整组勾选/取消。
            if (position != selectedIndex) {
                selectedIndex = position
                groupAdapter.notifyDataSetChanged()
                applyFilter()
                return
            }
            toggleGroupSelection(category)
            return
        }
        if (position != selectedIndex) {
            selectedIndex = position
            groupAdapter.notifyDataSetChanged()
            applyFilter()
            return
        }
        if (onlyEditIcon) return
        if (transferMode != ManageTransfer.MODE_NONE) {
            toast(this, getString(R.string.detail_type_manage_move_detail_tip))
            return
        }
        choose(this, category.name, actionItems(R.array.type_manage_group_action, 0, 1, 2)) { which ->
            when (which) {
                0 -> showCategoryDetail(category)
                1 -> startActivity(CategoryEditActivity.createForCategory(this, category.id))
                2 -> deleteCategory(category)
            }
        }
    }

    private fun onChildClick(position: Int) {
        val sub = subs.getOrNull(position) ?: return
        if (batchMode) {
            selection.toggle(sub.id)
            refreshSelection()
            return
        }
        if (isOnlyEditIconItem(sub)) {
            // 原版 showChildItemActionDialog：只能改图标的项直接进编辑页，不给操作弹窗
            startActivity(CategoryEditActivity.createForSub(this, sub.id))
            return
        }
        if (transferMode != ManageTransfer.MODE_NONE) {
            performTransfer(sub)
            return
        }
        choose(this, sub.name, actionItems(R.array.type_manage_item_action, 0, 1, 2, 3, 4)) { which ->
            when (which) {
                0 -> enterBatch(sub.id)
                1 -> showSubDetail(sub)
                2 -> startTransfer(sub)
                3 -> startActivity(CategoryEditActivity.createForSub(this, sub.id))
                4 -> deleteSub(sub)
            }
        }
    }

    private fun addCategory() {
        if (batchMode) {
            toast(this, getString(R.string.detail_type_manage_batch_group))
            return
        }
        selectLastAfterReload = true
        startActivity(CategoryEditActivity.createCategory(this, detailType, bookId))
    }

    private fun addSub() {
        if (batchMode) {
            toast(this, getString(R.string.detail_type_manage_batch_group))
            return
        }
        val category = categories.getOrNull(selectedIndex) ?: return
        startActivity(CategoryEditActivity.createSub(this, category.id, category.detailType, bookId))
    }

    private fun deleteCategory(category: CategoryEntity) {
        // 原版 showCommonDeleteGroupDialog：删除 + 「查看明细」两个出口
        showLedgerMessage(getText(R.string.action_delete),
            getString(
                R.string.detail_select_type_delete_group_msg,
                category.name,
                getString(R.string.detail_filter_type)
            ),
            getText(R.string.action_delete),
            other = getText(R.string.detail_type_manage_show_detail), onOther = { showCategoryDetail(category) }) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@CategoryManageActivity)
                db.subCategoryDao().listByCategory(category.id).forEach { db.subCategoryDao().softDelete(it.id) }
                db.categoryDao().softDelete(category.id)
                selectedIndex = 0
                reload()
            }
        }
    }

    private fun deleteSub(sub: SubCategoryEntity) {
        if (isOnlyEditIconItem(sub)) {
            toast(this, getString(R.string.detail_select_type_delete_no_allow))
            return
        }
        showLedgerMessage(getText(R.string.action_delete),
            getString(
                R.string.detail_select_type_delete_child_msg,
                sub.name,
                getString(R.string.detail_filter_type)
            ),
            getText(R.string.action_delete),
            other = getText(R.string.detail_type_manage_move_detail), onOther = { startTransfer(sub, deleteSource = true) }) {
            lifecycleScope.launch {
                AppDatabase.get(this@CategoryManageActivity).subCategoryDao().softDelete(sub.id)
                reload()
            }
        }
    }

    // ===== 查看明细 / 转移明细（原版 TypeManageActivity + BaseManageActivity） =====

    private fun showCategoryDetail(category: dev.shoreninth.rine.data.entity.CategoryEntity) {
        // 原版 TypeManageActivity.showGroupItemDetailActivity 只传大类 id（f1855m）；
        // 不能把子类 id 也塞进同一个数组，否则会和别的大类 id 撞号（如子类「午餐」id 与「交通」大类 id 相同）。
        dev.shoreninth.rine.detail.DetailListActivity.startFiltered(
            this,
            from = -1,
            title = category.name,
            emptyTipRes = R.string.chart_detail_empty_tip,
            allTime = true,
            filter = dev.shoreninth.rine.extra.DetailFilter(categoryIds = longArrayOf(category.id))
        )
    }

    private fun showSubDetail(sub: dev.shoreninth.rine.data.entity.SubCategoryEntity) {
        dev.shoreninth.rine.detail.DetailListActivity.startFiltered(
            this,
            from = -1,
            title = sub.name,
            emptyTipRes = R.string.chart_detail_empty_tip,
            allTime = true,
            filter = dev.shoreninth.rine.extra.DetailFilter(subTypeIds = longArrayOf(sub.id))
        )
    }

    private fun startTransfer(sub: dev.shoreninth.rine.data.entity.SubCategoryEntity, deleteSource: Boolean = false) {
        transferSource = sub
        transferMode = if (deleteSource) ManageTransfer.MODE_MOVE_DELETE else ManageTransfer.MODE_MOVE
        transferTip = ManageTransfer.moveTip(this, sub.name)
    }

    private fun performTransfer(target: dev.shoreninth.rine.data.entity.SubCategoryEntity) {
        val source = transferSource
        if (source == null || source.id == target.id) {
            toast(this, getString(R.string.detail_type_manage_move_detail_error))
            return
        }
        val parentName = categories.firstOrNull { it.id == target.categoryId }?.name.orEmpty()
        ManageTransfer.showDialog(
            this,
            source.name,
            target.name,
            initialDeleteSource = transferMode == ManageTransfer.MODE_MOVE_DELETE
        ) { deleteSource ->
            lifecycleScope.launch {
                val db = AppDatabase.get(this@CategoryManageActivity)
                ManageTransfer.moveSubType(db, bookId, source, target, parentName, deleteSource)
                toast(this@CategoryManageActivity, getString(R.string.detail_type_manage_move_detail_success))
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
        if (checked) selection.addAll(subs.map { it.id })
        refreshSelection()
    }

    private fun toggleGroupSelection(category: CategoryEntity) {
        val children = allSubs.filter { it.categoryId == category.id }.map { it.id }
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

    private fun groupSelectState(category: CategoryEntity): Int {
        val children = allSubs.filter { it.categoryId == category.id }.map { it.id }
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
        // 原版 TypeManageViewModel.deleteAll：isOnlyEditIcon 的系统分类（账户互转/信用还款/借贷/系统）
        // 只能改图标，批量删除时必须跳过，否则会把转账/借贷明细的分类删掉。
        val protectedIds = allSubs.filter { ids.contains(it.id) && isOnlyEditIconItem(it) }.map { it.id }
        val deletable = ids.filterNot { protectedIds.contains(it) }
        if (deletable.isEmpty()) {
            toast(this, getString(R.string.detail_select_type_delete_no_allow))
            return
        }
        confirm(
            this,
            getString(R.string.action_delete),
            getString(R.string.detail_select_delete_all, deletable.size),
            getString(R.string.action_delete)
        ) {
            lifecycleScope.launch {
                val db = AppDatabase.get(this@CategoryManageActivity)
                deletable.forEach { db.subCategoryDao().softDelete(it) }
                toast(
                    this@CategoryManageActivity,
                    if (protectedIds.isEmpty()) getString(R.string.delete_success)
                    else getString(R.string.delete_success) + "，" +
                        getString(R.string.detail_select_type_delete_no_allow)
                )
                selection.clear()
                reload()
                batchBar.update(0)
            }
        }
    }

    private fun copySelectedToBook() {
        val ids = selection.snapshot()
        if (ids.isEmpty()) return
        val selected = allSubs.filter { ids.contains(it.id) }
        if (selected.isEmpty()) return
        lifecycleScope.launch {
            val db = AppDatabase.get(this@CategoryManageActivity)
            val books = db.accountBookDao().all()
            chooseTargetBook(this@CategoryManageActivity, books, bookId) { book ->
                lifecycleScope.launch {
                    copySubCategoriesToBook(db, selected, book.id)
                    toast(this@CategoryManageActivity, getString(R.string.copy_success))
                    selection.clear()
                    reload()
                    batchBar.update(0)
                }
            }
        }
    }

    // ===== 适配器 =====

    private class GroupHolder(val binding: DetailTypeManageTypeListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class ChildHolder(val binding: DetailTypeManageListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class AddHolder2(val binding: DetailTypeManageListAddItem2Binding) :
        RecyclerView.ViewHolder(binding.root)

    private inner class GroupAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = categories.size + 1

        override fun getItemViewType(position: Int): Int =
            if (position == categories.size) TYPE_ADD else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_ADD) {
                val add = DetailTypeManageListAddItem2Binding.inflate(inflater, parent, false)
                add.tvName.setText(R.string.detail_select_type)
                AddHolder2(add)
            } else {
                GroupHolder(DetailTypeManageTypeListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is GroupHolder) {
                val category = categories.getOrNull(position) ?: return
                val context = holder.binding.root.context
                val selected = position == selectedIndex
                holder.binding.tvName.text = category.name
                holder.binding.tvName.setTextColor(
                    if (selected) WidgetUtils.colorPrimary(context)
                    else WidgetUtils.colorOnSurfaceVariant(context)
                )
                if (batchMode) {
                    // 原版 BaseManageGroupAdapter.updateGroupCheckBox：整组全选/半选
                    val state = groupSelectState(category)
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
                holder.binding.root.setOnClickListener { addCategory() }
            }
        }
    }

    private inner class ChildAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        // 原版 TypeManageActivity.java:167-171：借贷(3)/系统(4) 维度不渲染「新增二级分类」行
        // （view.setVisibility(8)），这两个维度的二级分类只能改图标、不能新增。
        private val showAdd: Boolean get() = detailType != 3 && detailType != 4

        override fun getItemCount(): Int = subs.size + if (showAdd) 1 else 0

        override fun getItemViewType(position: Int): Int =
            if (showAdd && position == subs.size) TYPE_ADD else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_ADD) {
                val add = DetailTypeManageListAddItem2Binding.inflate(inflater, parent, false)
                add.tvName.setText(
                    if (detailType == 0) R.string.detail_select_type_add_item
                    else R.string.detail_select_type_add_item2
                )
                AddHolder2(add)
            } else {
                ChildHolder(DetailTypeManageListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is ChildHolder) {
                val sub = subs.getOrNull(position) ?: return
                bindSubCategoryRow(holder.binding, sub, if (batchMode) selection else null)
                if (batchMode || onlyEditIcon) {
                    holder.binding.imgCommonly.visibility = View.GONE
                    holder.binding.imgCommonly.setOnClickListener(null)
                } else {
                    holder.binding.imgCommonly.visibility = View.VISIBLE
                    holder.binding.imgCommonly.setImageResource(
                        if (sub.commonlyOrder > 0) R.drawable.ic_star else R.drawable.ic_star_outline
                    )
                    holder.binding.imgCommonly.setOnClickListener { toggleCommonly(sub) }
                }
                holder.binding.root.setOnClickListener {
                    val index = holder.bindingAdapterPosition
                    if (index != RecyclerView.NO_POSITION) onChildClick(index)
                }
            } else if (holder is AddHolder2) {
                holder.binding.root.setOnClickListener { addSub() }
            }
        }
    }

    companion object {
        private const val TYPE_ITEM = 0
        private const val TYPE_ADD = 1

        private const val GROUP_SELECT_NONE = 0
        private const val GROUP_SELECT_ALL = 1
        private const val GROUP_SELECT_PART = 2

        /** 转账维度里只允许改图标的两个内置二级分类（原版硬编码名称判断）。 */
        private const val ACCOUNT_TRANSFER = "账户互转"
        private const val CREDIT_REPAY = "信用还款"

        internal const val EXTRA_DETAIL_TYPE = "detail_type"
        internal const val EXTRA_BOOK_ID = "book_id"

        fun create(context: Context, detailType: Int, bookId: Long = 0L): Intent =
            Intent(context, CategoryManageActivity::class.java)
                .putExtra(EXTRA_DETAIL_TYPE, detailType)
                .putExtra(EXTRA_BOOK_ID, bookId)

        fun start(context: Context, detailType: Int) {
            context.startActivity(create(context, detailType))
        }
    }
}
