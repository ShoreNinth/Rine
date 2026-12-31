package dev.shoreninth.rine.manage

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.databinding.DetailTypeManageListAddItem2Binding
import dev.shoreninth.rine.databinding.DetailTypeManageListItemBinding
import kotlinx.coroutines.launch

/**
 * 选择所属大类（原版 setting.type.BigTypeSelectActivity，布局复用 detail_type_manage_activity.xml）。
 *
 * 整页列出该维度下的全部一级分类，列表末尾是「新增大类」；选中返回分类 id，新增后直接刷新本页列表。
 * 原版：initView 只显示 rv_item（隐藏 rv_group）并设置标题 detail_select_big_type_title_income/_speeding。
 */
class BigTypeSelectActivity : ManageActivity() {

    override val searchable = false
    private var detailType = 0
    private var bookId = 0L

    private val items = mutableListOf<CategoryEntity>()
    private var adapter: BigTypeAdapter? = null

    private val createLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val id = result.data?.getLongExtra(RESULT_ID, -1L) ?: -1L
        if (id <= 0L) return@registerForActivityResult
        lifecycleScope.launch {
            val category = AppDatabase.get(this@BigTypeSelectActivity).categoryDao().find(id)
            if (category != null) {
                items.add(category)
                adapter?.notifyItemInserted(items.size - 1)
                binding.rvItem.scrollToPosition(items.size - 1)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, 0)
        bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L).takeIf { it > 0 } ?: manageBookId(this)
        pageTitle = getString(
            if (detailType == 1) R.string.detail_select_big_type_title_income
            else R.string.detail_select_big_type_title_speeding
        )
        binding.rvItem.layoutManager = LinearLayoutManager(this)
        binding.rvItem.setHasFixedSize(true)
        adapter = BigTypeAdapter()
        binding.rvItem.adapter = adapter
        lifecycleScope.launch { reload() }
    }

    private suspend fun reload() {
        val db = AppDatabase.get(this)
        items.clear()
        items.addAll(db.categoryDao().list(detailType).forBook(bookId) { it.bookId })
        adapter?.notifyDataSetChanged()
    }

    private fun select(category: CategoryEntity) {
        setResult(
            Activity.RESULT_OK,
            Intent().putExtra(RESULT_ID, category.id)
        )
        finish()
    }

    private fun addCategory() {
        createLauncher.launch(CategoryEditActivity.createCategory(this, detailType, bookId))
    }

    private inner class TypeHolder(val binding: DetailTypeManageListItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    private inner class AddHolder(val binding: DetailTypeManageListAddItem2Binding) :
        RecyclerView.ViewHolder(binding.root)

    private inner class BigTypeAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemCount(): Int = items.size + 1

        override fun getItemViewType(position: Int): Int =
            if (position == items.size) VIEW_ADD else VIEW_TYPE

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == VIEW_ADD) {
                AddHolder(DetailTypeManageListAddItem2Binding.inflate(inflater, parent, false))
            } else {
                TypeHolder(DetailTypeManageListItemBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is AddHolder) {
                holder.binding.tvName.setText(R.string.detail_select_type_add)
                holder.binding.root.setOnClickListener { addCategory() }
                return
            }
            val category = items.getOrNull(position) ?: return
            val typeHolder = holder as TypeHolder
            typeHolder.binding.ckb.visibility = View.GONE
            typeHolder.binding.imgMove.visibility = View.GONE
            typeHolder.binding.imgCommonly.visibility = View.GONE
            typeHolder.binding.tvName.text = category.name
            ManageIcons.applyCategory(typeHolder.binding.imgIcon, category)
            typeHolder.binding.root.setOnClickListener { select(category) }
        }
    }

    companion object {
        private const val VIEW_TYPE = 0
        private const val VIEW_ADD = 1

        internal const val EXTRA_DETAIL_TYPE = "detail_type"
        internal const val EXTRA_BOOK_ID = "book_id"
        internal const val RESULT_ID = "result"

        fun create(context: Context, detailType: Int, bookId: Long = 0L): Intent =
            Intent(context, BigTypeSelectActivity::class.java)
                .putExtra(EXTRA_DETAIL_TYPE, detailType)
                .putExtra(EXTRA_BOOK_ID, bookId)
    }
}
