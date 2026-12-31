package dev.shoreninth.rine.manage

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
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.databinding.DetailTypeManageListAddItem2Binding
import dev.shoreninth.rine.databinding.DetailTypeManageListItemBinding
import kotlinx.coroutines.launch

/**
 * 二级分类管理（单列表形态）：不切一级分类，只管理某一级分类下的二级分类。
 * 复用 detail_type_manage_activity.xml，左侧一级分类列表隐藏。
 * 完整的两级管理见 [CategoryManageActivity]。
 */
class SubCategoryManageActivity : ManageActivity() {

    private lateinit var adapter: ChildAdapter

    private var categoryId = 0L
    private var detailType = 0
    private var bookId = 0L
    private var categoryName = ""

    private val subs = mutableListOf<SubCategoryEntity>()

    /** 该一级分类下所有二级分类（搜索用）。 */
    private val allSubs = mutableListOf<SubCategoryEntity>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        categoryId = intent.getLongExtra(EXTRA_CATEGORY_ID, 0L)
        detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, 0)
        bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L).takeIf { it > 0 } ?: manageBookId(this)
        adapter = ChildAdapter()
        binding.rvItem.layoutManager = LinearLayoutManager(this)
        binding.rvItem.adapter = adapter
        ManageDrag.attach(binding.rvItem, canDrag = { it < subs.size }) { from, to ->
            subs.add(to, subs.removeAt(from))
            persistOrder()
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { reload() }
    }

    private suspend fun reload() {
        val db = AppDatabase.get(this)
        db.categoryDao().find(categoryId)?.let {
            categoryName = it.name
            detailType = it.detailType
        }
        pageTitle = categoryName.ifEmpty { getString(R.string.detail_select_type_add_item2) }
        allSubs.clear()
        allSubs.addAll(db.subCategoryDao().listByCategory(categoryId).forBook(bookId) { it.bookId })
        applyFilter()
    }

    override fun applyFilter() {
        subs.clear()
        if (keyword.isBlank()) {
            subs.addAll(allSubs)
        } else {
            subs.addAll(allSubs.filter { it.name.contains(keyword, ignoreCase = true) })
        }
        adapter.notifyDataSetChanged()
    }

    private fun persistOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@SubCategoryManageActivity).subCategoryDao()
            subs.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    private fun onChildClick(position: Int) {
        val sub = subs.getOrNull(position) ?: return
        choose(
            this,
            sub.name,
            arrayOf<CharSequence>(getString(R.string.action_edit), getString(R.string.action_delete))
        ) { which ->
            when (which) {
                0 -> startActivity(SubCategoryEditActivity.create(this, sub.id))
                1 -> deleteSub(sub)
            }
        }
    }

    private fun addSub() {
        startActivity(SubCategoryEditActivity.createNew(this, categoryId, detailType, bookId))
    }

    private fun deleteSub(sub: SubCategoryEntity) {
        confirm(
            this,
            getString(R.string.action_delete),
            getString(
                R.string.detail_select_type_delete_child_msg,
                sub.name,
                getString(R.string.detail_filter_type)
            ),
            getString(R.string.action_delete)
        ) {
            lifecycleScope.launch {
                AppDatabase.get(this@SubCategoryManageActivity).subCategoryDao().softDelete(sub.id)
                reload()
            }
        }
    }

    private class ChildHolder(val binding: DetailTypeManageListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private class AddHolder(val binding: DetailTypeManageListAddItem2Binding) :
        RecyclerView.ViewHolder(binding.root)

    private inner class ChildAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = subs.size + 1

        override fun getItemViewType(position: Int): Int =
            if (position == subs.size) TYPE_ADD else TYPE_ITEM

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_ADD) {
                val add = DetailTypeManageListAddItem2Binding.inflate(inflater, parent, false)
                add.tvName.setText(
                    if (detailType == 0) R.string.detail_select_type_add_item
                    else R.string.detail_select_type_add_item2
                )
                AddHolder(add)
            } else {
                ChildHolder(DetailTypeManageListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is ChildHolder) {
                val sub = subs.getOrNull(position) ?: return
                bindSubCategoryRow(holder.binding, sub)
                holder.binding.root.setOnClickListener {
                    val index = holder.bindingAdapterPosition
                    if (index != RecyclerView.NO_POSITION) onChildClick(index)
                }
            } else if (holder is AddHolder) {
                holder.binding.root.setOnClickListener { addSub() }
            }
        }
    }

    companion object {
        private const val TYPE_ITEM = 0
        private const val TYPE_ADD = 1

        internal const val EXTRA_CATEGORY_ID = "category_id"
        internal const val EXTRA_DETAIL_TYPE = "detail_type"
        internal const val EXTRA_BOOK_ID = "book_id"

        fun create(context: Context, categoryId: Long, detailType: Int, bookId: Long = 0L): Intent =
            Intent(context, SubCategoryManageActivity::class.java)
                .putExtra(EXTRA_CATEGORY_ID, categoryId)
                .putExtra(EXTRA_DETAIL_TYPE, detailType)
                .putExtra(EXTRA_BOOK_ID, bookId)
    }
}
