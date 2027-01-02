package dev.shoreninth.rine.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.room.withTransaction
import dev.shoreninth.rine.R
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.databinding.DetailTypeCommonlyActivityBinding
import dev.shoreninth.rine.databinding.DetailTypeManageListItemBinding
import dev.shoreninth.rine.manage.bindSubCategoryRow
import dev.shoreninth.rine.manage.forBook
import dev.shoreninth.rine.ui.LedgerPage
import kotlinx.coroutines.launch

/**
 * 常用类别管理（原版 setting/type/CommonlyTypeActivity，布局 detail_type_commonly_activity.xml）。
 *
 * 数据：SubCategoryEntity（原版 ItemTypeEntity），筛选条件与原版 CommonlyTypeViewModel 一致：
 *   detailType 相同、isDelete=false、commonlyOrder > 0，按 commonlyOrder 升序。
 * 交互：
 * - 长按拖动排序 → 重排 commonlyOrder 并落库；
 * - 点右侧星标 → 取消常用（commonlyOrder = 0）；
 * - 返回时若改动过，setResult(RESULT_OK) 通知调用方（类别管理页）刷新。
 */
class CommonlyTypeActivity : LedgerPage() {

    private lateinit var binding: DetailTypeCommonlyActivityBinding
    private lateinit var adapter: CommonlyAdapter

    private var detailType: Int = 0
    private var bookId: Long = 0L
    private var count by mutableIntStateOf(0)

    @Composable
    override fun Content() {
        val title = getString(R.string.detail_type_title)
        ListPage(if (count > 0) "$title（$count）" else title) {
            AndroidView(factory = { binding.root }, modifier = Modifier.fillMaxSize())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = DetailTypeCommonlyActivityBinding.inflate(layoutInflater)
        detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, 0)
        bookId = intent.getLongExtra(EXTRA_BOOK_ID, 0L)
        if (bookId <= 0L) bookId = extraBookId(this)

        adapter = CommonlyAdapter(::removeCommonly)
        binding.rvItem.layoutManager = LinearLayoutManager(this)
        binding.rvItem.itemAnimator = null
        binding.rvItem.setEmptyView(binding.emptyView)
        binding.rvItem.adapter = adapter

        ExtraDrag.attach(binding.rvItem) { from, to ->
            adapter.move(from, to)
            persistOrder()
        }

        reload()
    }

    private fun reload() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@CommonlyTypeActivity).subCategoryDao()
            val all = dao.all().filter { it.detailType == detailType && !it.isDelete }
            val scoped = all.forBook(bookId) { it.bookId }
            val commonly = scoped.filter { it.commonlyOrder > 0 }.sortedBy { it.commonlyOrder }
            adapter.submit(commonly)
            count = commonly.size
        }
    }

    /** 取消常用：commonlyOrder 归零并落库。 */
    private fun removeCommonly(sub: SubCategoryEntity) {
        if (sub.commonlyOrder <= 0L) return
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@CommonlyTypeActivity).subCategoryDao()
            sub.commonlyOrder = 0L
            dao.update(sub)
            setResult(RESULT_OK)
            reload()
        }
    }

    /** 拖动后按当前顺序重写 commonlyOrder（1..N）。 */
    private fun persistOrder() {
        val items = adapter.currentItems()
        if (items.isEmpty()) return
        setResult(RESULT_OK)
        lifecycleScope.launch {
            val db = AppDatabase.get(this@CommonlyTypeActivity)
            db.withTransaction {
                val dao = db.subCategoryDao()
                items.forEachIndexed { index, sub ->
                    dao.update(sub.copy(commonlyOrder = (index + 1).toLong()))
                }
            }
        }
    }

    /** 列表适配器：detail_type_manage_list_item.xml（左侧图标 + 名称 + 右侧星标）。 */
    private class CommonlyAdapter(
        private val onRemove: (SubCategoryEntity) -> Unit
    ) : RecyclerView.Adapter<CommonlyAdapter.Holder>() {

        private val items = mutableListOf<SubCategoryEntity>()

        fun submit(list: List<SubCategoryEntity>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        fun currentItems(): List<SubCategoryEntity> = items.toList()

        fun move(from: Int, to: Int) {
            if (from !in items.indices || to !in items.indices) return
            val item = items.removeAt(from)
            items.add(to, item)
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(DetailTypeManageListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val binding = holder.binding
            bindSubCategoryRow(binding, item)
            binding.imgCommonly.visibility = View.VISIBLE
            binding.imgCommonly.setImageResource(R.drawable.ic_star)
            binding.imgCommonly.contentDescription = "取消常用" + item.name
            binding.imgCommonly.setOnClickListener { onRemove(item) }
        }

        class Holder(val binding: DetailTypeManageListItemBinding) :
            RecyclerView.ViewHolder(binding.root)
    }

    companion object {
        private const val EXTRA_DETAIL_TYPE = "init"
        private const val EXTRA_BOOK_ID = "init2"

        /** 常用类别入口（原版 CommonlyTypeActivity.create(ctx, mode, bookId)）。 */
        fun create(context: Context, detailType: Int, bookId: Long): Intent =
            Intent(context, CommonlyTypeActivity::class.java)
                .putExtra(EXTRA_DETAIL_TYPE, detailType)
                .putExtra(EXTRA_BOOK_ID, bookId)

        @Suppress("DEPRECATION")
        fun startForResult(activity: Activity, detailType: Int, bookId: Long, requestCode: Int) {
            activity.startActivityForResult(create(activity, detailType, bookId), requestCode)
        }

        fun start(context: Context, detailType: Int = 0, bookId: Long = 0L) {
            val intent = create(context, detailType, bookId)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
