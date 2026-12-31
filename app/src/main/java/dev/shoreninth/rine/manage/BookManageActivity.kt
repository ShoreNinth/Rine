package dev.shoreninth.rine.manage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.ListSpacing
import dev.shoreninth.rine.core.util.UiUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.extra.BookTemplateActivity
import dev.shoreninth.rine.extra.ExtraBookCover
import dev.shoreninth.rine.databinding.BookListActivityBinding
import dev.shoreninth.rine.databinding.BookListItemBinding
import kotlinx.coroutines.launch

/**
 * 账本管理 / 选择账本（原版 book.BookManageActivity，布局 book_list_activity.xml）：
 * 网格展示账本封面与明细数量，点击切换当前账本，右上角「+」新建账本。
 *
 * 与原版对齐的部分：
 * * 菜单 activity_menu_book（搜索 / 添加账本 / 查看隐藏账本），隐藏账本页只有搜索；
 * * 普通模式只列非隐藏账本，隐藏账本模式下标题为 book_hide_title、只列隐藏账本；
 * * 搜索按账本名称过滤。
 */
class BookManageActivity : XxActivity() {

    private lateinit var binding: BookListActivityBinding
    private lateinit var adapter: BookAdapter

    private var hideMode = false

    /** 原版 BookManageActivity.create(Context, hide, edit)：编辑模式下隐藏「编辑」按钮、标题变「账本管理」、点卡片进编辑。 */
    private var editMode = false
    private var keyword = ""
    private var dragTouchHelper: ItemTouchHelper? = null

    private val allBooks = mutableListOf<AccountBookEntity>()
    private val books = mutableListOf<AccountBookEntity>()
    private val counts = mutableMapOf<Long, Long>()

    override fun initContentView() {
        binding = BookListActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        val settings = Settings.get(this)
        // 原版 BookManageActivity.java:190-196：隐藏账本栏（x9.d.I）时直接提示并返回
        if (settings.hideBookBar) {
            toast(this, getString(R.string.home_book_no_open_tip))
            finish()
            return
        }
        hideMode = intent.getBooleanExtra(EXTRA_HIDE, false)
        editMode = intent.getBooleanExtra(EXTRA_EDIT, false)
        // 原版 BookManageActivity：普通模式用 activity label book_title（选择账本），两位参数格式为
        // book_edit（编辑态「账本管理」）/ book_hide_title（隐藏账本），隐藏态优先。
        setActionBarTitle(
            when {
                hideMode -> R.string.book_hide_title
                editMode -> R.string.book_edit
                else -> R.string.book_title
            }
        )
        adapter = BookAdapter()
        binding.rvList.layoutManager = GridLayoutManager(this, 1)
        binding.rvList.addItemDecoration(ListSpacing(UiUtils.dp(this, 12f)))
        binding.rvList.adapter = adapter
        if (hideMode) binding.rvList.setEmptyView(binding.emptyView)
        setupDrag()
    }

    /**
     * 原版 BookManageActivity：长按账本卡片 startDrag 重排（网格四向），顺序写回 order。
     * 工程里的 EmptySwipeRecyclerView 直接继承 RecyclerView，这里用 ItemTouchHelper 实现同样效果：
     * 关闭长按整体拖动，改为卡片长按后才 startDrag（与原版 root 的 OnLongClickListener 一致）。
     */
    private fun setupDrag() {
        val helper = ItemTouchHelper(object : ItemTouchHelper.Callback() {

            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int = makeMovementFlags(
                ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
                0
            )

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) return false
                // 搜索结果是过滤后的子集，拖动会让 order 写乱，先禁用
                if (keyword.isNotBlank()) return false
                if (from !in books.indices || to !in books.indices) return false
                books.add(to, books.removeAt(from))
                adapter.notifyItemMoved(from, to)
                persistOrder()
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = false

            override fun isItemViewSwipeEnabled(): Boolean = false
        })
        helper.attachToRecyclerView(binding.rvList)
        dragTouchHelper = helper
    }

    /** 拖动排序后把 0..n-1 写回账本 order。 */
    private fun persistOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@BookManageActivity).accountBookDao()
            books.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    /** 原版 BookManageActivity.onCreateOptionsMenu：隐藏账本模式只保留搜索。 */
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (hideMode) {
            menuInflater.inflate(R.menu.common_action_menu_search_view, menu)
        } else {
            menuInflater.inflate(R.menu.activity_menu_book, menu)
        }
        menu.setupManageSearch { text ->
            keyword = text
            applyFilter()
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_add -> {
                // 原版 action_add：先进入 BookTemplateActivity 选择模板
                startActivity(BookTemplateActivity.createIntent(this, keyword.trim()))
                return true
            }
            R.id.action_show_hidden -> {
                startActivity(create(this, hideMode = true, editMode = editMode))
                return true
            }
        }
        return super.onOptionsItemSelected(item)
    }

    override fun getAppBarLiftTargetView(view: View?): View = binding.rvList

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) lifecycleScope.launch { reload() }
    }

    private suspend fun reload() {
        val db = AppDatabase.get(this)
        allBooks.clear()
        // 原版：普通模式排除隐藏账本，隐藏账本模式只列隐藏账本
        allBooks.addAll(db.accountBookDao().all().filter { it.isHide == hideMode })
        counts.clear()
        allBooks.forEach { counts[it.id] = db.detailDao().count(it.id) }
        applyFilter()
    }

    private fun applyFilter() {
        books.clear()
        if (keyword.isBlank()) {
            books.addAll(allBooks)
        } else {
            books.addAll(allBooks.filter { it.name.contains(keyword, ignoreCase = true) })
        }
        adapter.notifyDataSetChanged()
    }

    private fun switchBook(book: AccountBookEntity) {
        val settings = Settings.get(this)
        val previousCurrency = allBooks.firstOrNull { it.id == settings.currentBookId }?.currency ?: 0
        settings.currentBookId = book.id
        // 组件按「当前账本」算数，切完账本要立刻重绘（原版 book/f.java:314 AppWidget.c）
        runCatching { dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh(this) }
        setResult(RESULT_OK, Intent().putExtra(RESULT_BOOK_ID, book.id))
        // 原版 book/BookManageActivity.changeBook：两边本位币不同时先按新本位币重算历史明细再切。
        if (!BaseCurrencyRecalc.needed(previousCurrency, book.currency)) {
            finish()
            return
        }
        showLoadingDialog(R.string.doing)
        lifecycleScope.launch {
            runCatching { BaseCurrencyRecalc.recalc(AppDatabase.get(this@BookManageActivity), book.id, book.currency) }
            dismissLoadingDialog()
            finish()
        }
    }

    private class BookHolder(val binding: BookListItemBinding) : RecyclerView.ViewHolder(binding.root)

    private inner class BookAdapter : RecyclerView.Adapter<BookHolder>() {

        override fun getItemCount(): Int = books.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BookHolder =
            BookHolder(BookListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: BookHolder, position: Int) {
            val book = books.getOrNull(position) ?: return
            val view = holder.binding
            view.tvName.text = book.name
            view.tvSubName.text = getString(R.string.book_item_sub, counts[book.id] ?: 0L)
            val selected = Settings.get(this@BookManageActivity).currentBookId == book.id
            val image = view.imgBg
            val art = ExtraBookCover.artwork(book.icon)
            // Each glass cover has its subject on the right of the panoramic image.
            image.updateLayoutParams {
                width = if (art == null) ViewGroup.LayoutParams.MATCH_PARENT else UiUtils.dp(image.context, 160f)
            }
            if (art != null) {
                com.bumptech.glide.Glide.with(image).load(art).centerCrop().into(image)
            } else {
                ExtraBookCover.load(image.context, book.icon, image)
            }
            view.tvUse.visibility = if (selected) View.VISIBLE else View.GONE
            view.root.strokeWidth = if (selected) UiUtils.dp(this@BookManageActivity, 2f) else 0
            view.root.alpha = if (book.isHide) 0.6f else 1f
            view.btnEdit.visibility = if (editMode) View.GONE else View.VISIBLE
            view.btnEdit.setOnClickListener {
                startActivity(BookEditActivity.getIntentForEdit(this@BookManageActivity, book))
            }
            // 原版 book/k.java：编辑态点卡片进编辑页，否则切换账本。
            view.root.setOnClickListener {
                if (editMode) {
                    startActivity(BookEditActivity.getIntentForEdit(this@BookManageActivity, book))
                } else {
                    switchBook(book)
                }
            }
            view.root.setOnLongClickListener {
                dragTouchHelper?.startDrag(holder)
                true
            }
        }
    }

    companion object {
        internal const val RESULT_BOOK_ID = "book_id"
        private const val EXTRA_HIDE = "hide"
        private const val EXTRA_EDIT = "edit"

        fun create(context: Context, hideMode: Boolean = false, editMode: Boolean = false): Intent =
            Intent(context, BookManageActivity::class.java)
                .putExtra(EXTRA_HIDE, hideMode)
                .putExtra(EXTRA_EDIT, editMode)
    }
}
