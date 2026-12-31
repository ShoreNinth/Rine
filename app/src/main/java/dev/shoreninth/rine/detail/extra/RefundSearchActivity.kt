package dev.shoreninth.rine.detail.extra

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.MainSearchActivityBinding
import dev.shoreninth.rine.detail.DetailGrouping
import dev.shoreninth.rine.detail.DetailListAdapter
import dev.shoreninth.rine.detail.DetailStats
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 退款原单搜索（原版 detail/search/RefundSearchActivity）。
 *
 * 布局：复用 res/layout/main_search_activity.xml（与原版一致，继承搜索页外观）。
 * 对齐原版：进入后按入参类型（INIT_DETAIL_TYPE，默认 0 支出）直接列出原明细所属账本里的
 * 相反类型非预收预付明细（关键字为空时列出全部，有关键字时按空格分词逐词匹配分类/备注/商家/金额）；
 * 点击/长按原账单后直接进入退款页或退款记录页（原版 c0.b.o），不再回传调用方。
 * 搜索历史、高级筛选按原版隐藏。
 */
class RefundSearchActivity : BaseActivity() {

    private lateinit var binding: MainSearchActivityBinding
    private lateinit var adapter: DetailListAdapter
    private lateinit var db: AppDatabase

    private var bookId: Long = 0L
    private var bookCurrency: Int = 0
    private var searchJob: Job? = null
    private var detailType: Int = DETAIL_TYPE_ALL
    private var params: RefundParams? = null

    override fun initContentView() {
        binding = MainSearchActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        detailType = intent.getIntExtra(EXTRA_DETAIL_TYPE, DetailEntity.TYPE_SPEEDING)
        params = RefundParamsCodec.read(intent)

        setupToolbar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        setActionBarTitle(getString(R.string.detail_refund))
        // 原版隐藏搜索历史与提示文案
        binding.layoutHistory.visibility = View.GONE
        binding.tvTip1.visibility = View.GONE
        binding.tvTip2.visibility = View.GONE
        binding.edt.setHint("请搜索原账单进行退款")

        adapter = DetailListAdapter(
            onItemClick = { detail -> pick(detail) },
            onItemLongClick = { detail -> pick(detail) }
        )
        adapter.showStats = false
        adapter.showSortRow = false
        adapter.listTitle = ""
        adapter.renderer.showDate = true
        binding.mainList.layoutManager = LinearLayoutManager(this)
        binding.mainList.adapter = adapter
        binding.mainList.itemAnimator = null
        binding.emptyView.setText(R.string.search_empty_tip)
        binding.emptyView.visibility = View.GONE
        binding.layout.visibility = View.GONE

        binding.imgClear.visibility = View.GONE
        binding.edt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.imgClear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                schedule(s?.toString().orEmpty())
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })
        binding.edt.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideInput()
                search(binding.edt.text.toString())
                true
            } else {
                false
            }
        }
        binding.imgClear.setOnClickListener { binding.edt.setText("") }

        lifecycleScope.launch {
            ensureBookLoaded()
            // 原版 MvvmActivity 首帧即 loadData；RefundSearch 的 filterModel 恒非空，空关键字也会列出原账单
            search(binding.edt.text.toString())
        }
        focusInput()
    }

    // ---------------- 搜索 ----------------

    private fun schedule(keyword: String) {
        searchJob?.cancel()
        searchJob = lifecycleScope.launch {
            delay(SEARCH_DELAY)
            search(keyword)
        }
    }

    private fun search(keyword: String) {
        val value = keyword.trim()
        lifecycleScope.launch {
            ensureBookLoaded()
            val all = db.detailDao().listAlive(bookId)
            val list = all
                .asSequence()
                .filter { !it.isPre }
                .filter { detailType == DETAIL_TYPE_ALL || it.detailType == detailType }
                .filter { matchesKeyword(it, value) }
                .toList()
            adapter.renderer.accountNames = db.accountDao().all().associate { it.id to it.name }
            adapter.renderer.subCategoryIcons = db.subCategoryDao().all().associate { it.id to it.icon }
            adapter.submit(DetailGrouping.build(list, DetailGrouping.SORT_DATE_DESC), DetailStats())
            binding.layout.visibility = View.VISIBLE
            val empty = list.isEmpty()
            binding.mainList.visibility = if (empty) View.GONE else View.VISIBLE
            binding.emptyView.visibility = if (empty) View.VISIBLE else View.GONE
        }
    }

    /** 原版 RefundSearchActivity：RefundParams 非空时只查原明细账本，否则查当前账本。 */
    private suspend fun ensureBookLoaded() {
        if (bookId > 0L) return
        val currentBook = ExtraDb.bookId(this@RefundSearchActivity, db)
        bookId = params?.bookId?.takeIf { it > 0L } ?: currentBook
        bookCurrency = ExtraDb.bookCurrency(db, bookId)
    }

    /**
     * 原版 c3.q.R 关键字匹配：空格分词，每个词都需命中分类/类型/标签/备注/商家/金额显示之一
     * （不区分大小写）；关键字为空时命中全部。
     */
    private fun matchesKeyword(detail: DetailEntity, keyword: String): Boolean {
        if (keyword.isEmpty()) return true
        val tokens = keyword.split(" ").filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        val fields = listOfNotNull(
            detail.itemTypeName,
            detail.typeName,
            detail.tagName,
            detail.remark,
            detail.shopName,
            AmountUtils.plain(detail.amount),
            AmountUtils.grouped(detail.amount),
            AmountUtils.plain(detail.currencyAmount),
            AmountUtils.grouped(detail.currencyAmount)
        )
        return tokens.all { token -> fields.any { it.contains(token, ignoreCase = true) } }
    }

    /**
     * 原版 RefundSearchActivity.onListItemClick → c0.b.o(this, detail, mRefundParams)：
     * 选中原账单后直接进入退款页/退款记录页（带预填参数），不再返回调用页。
     */
    private fun pick(detail: DetailEntity) {
        ExtraEntries.refund(this, detail, params)
    }

    // ---------------- 输入法 ----------------

    private fun focusInput() {
        binding.edt.requestFocus()
        binding.edt.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(binding.edt, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun hideInput() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.edt.windowToken, 0)
    }

    companion object {

        private const val SEARCH_DELAY = 300L
        private const val DETAIL_TYPE_ALL = -1

        /** 入参：限定明细类型（0 支出 / 1 收入 / -1 不限）。 */
        private const val EXTRA_DETAIL_TYPE = "INIT_DETAIL_TYPE"

        /** 返回：选中的原明细 id。 */
        const val EXTRA_RESULT_DETAIL_ID = "result_detail_id"

        fun start(
            context: Context,
            params: RefundParams? = null,
            detailType: Int = DetailEntity.TYPE_SPEEDING
        ) {
            val intent = Intent(context, RefundSearchActivity::class.java)
            intent.putExtra(EXTRA_DETAIL_TYPE, detailType)
            RefundParamsCodec.write(intent, params)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
