package dev.shoreninth.rine.bx

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentStatePagerAdapter
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.BxActivityBinding
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.SearchFilterActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.widget.BookSelectSheet
import kotlinx.coroutines.launch

/**
 * 报销管理（原版 com.cxincx.xxjz.setting.bx.BxActivity）。
 *
 * 布局：res/layout/bx_activity.xml（工具栏 + 账本标题 + TabLayout + ViewPager）
 * 子页：
 * - [BxWaitFragment] 待报销（bx_wait_fragment.xml）
 * - [BxFinishFragment] 已报销（bx_finish_fragment.xml）
 *
 * 筛选条件由本页持有，子页 reload 时读取并过滤（原版 BxFragment 从 Activity 的
 * mFilterModel 取值）；账本切换后重建 PagerAdapter。
 */
class BxActivity : BaseActivity() {

    private lateinit var binding: BxActivityBinding
    private lateinit var repository: BxRepository
    private var bookId: Long = 0L
    private var filterItem: MenuItem? = null

    /** 原版 BxParams：改记到报销时携带（账本/金额/账户/日期）。 */
    private var relink: BxRelinkParams? = null

    /** 当前筛选条件；子页观察它刷新列表。 */
    val filterLive = MutableLiveData<DetailFilter?>()

    override fun initContentView() {
        binding = BxActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        repository = BxRepository(this)
        relink = BxRelinkParams.from(intent)
        setupToolbar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        // 设置「隐藏账本」时收起标题栏（原版 P2-4 对齐）
        if (Settings.get(this).hideBookBar) binding.title.root.visibility = View.GONE
        // 菜单必须在 onCreateOptionsMenu 声明：setupToolbar 后直接 inflateMenu 会被 ActionBar 覆盖
        binding.title.tvTitle.setOnClickListener { showBookPicker() }
        lifecycleScope.launch {
            bookId = relink?.bookId?.takeIf { it > 0L } ?: repository.resolveBookId()
            binding.title.tvTitle.text = repository.bookName(bookId)
            rebuildPager()
        }
    }

    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.activity_menu_bx, menu)
        filterItem = menu.findItem(R.id.action_filter)
        filterItem?.setIcon(
            if (filterLive.value == null || filterLive.value?.isEmpty == true) R.drawable.ic_action_filter
            else R.drawable.ic_action_filter_check
        )
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_add -> {
                DetailCreateActivity.startForBx(this, bookId)
                true
            }
            R.id.action_filter -> {
                // 原版 setting/bx/BxActivity.java:140：筛选条件默认带上本页账本
                val base = filterLive.value ?: DetailFilter()
                SearchFilterActivity.startForResult(
                    this,
                    base.copy(bookIds = longArrayOf(bookId)),
                    REQUEST_FILTER,
                    SearchFilterActivity.FROM_BX,
                    1
                )
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_FILTER && resultCode == RESULT_OK) {
            val filter = DetailFilter.fromJson(data?.getStringExtra(SearchFilterActivity.RESULT_FILTER))
            filterLive.value = filter
            filterItem?.setIcon(
                if (filter == null || filter.isEmpty) R.drawable.ic_action_filter
                else R.drawable.ic_action_filter_check
            )
        }
    }

    private fun rebuildPager() {
        val adapter = BxPagerAdapter(supportFragmentManager, bookId, relink)
        binding.viewpager.offscreenPageLimit = 2
        binding.viewpager.adapter = adapter
        binding.tabs.setupWithViewPager(binding.viewpager)
    }

    private fun showBookPicker() {
        lifecycleScope.launch {
            val books = dev.shoreninth.rine.data.AppDatabase.get(this@BxActivity).accountBookDao().all()
            if (books.isEmpty()) return@launch
            BookSelectSheet.show(this@BxActivity, books, bookId) { book ->
                if (book == null) return@show
                // 原版 main/home/f.java:304-314：只切本页账本，不改全局当前账本
                bookId = book.id
                binding.title.tvTitle.text = book.name
                rebuildPager()
            }
        }
    }

    private inner class BxPagerAdapter(
        fm: FragmentManager,
        private val bookId: Long,
        private val relink: BxRelinkParams?
    ) : FragmentStatePagerAdapter(fm, FragmentStatePagerAdapter.BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {

        override fun getCount(): Int = 2

        override fun getItem(position: Int): Fragment =
            if (position == 0) BxWaitFragment.newInstance(bookId, relink)
            else BxFinishFragment.newInstance(bookId)

        override fun getPageTitle(position: Int): CharSequence =
            getString(if (position == 0) R.string.bx_wait else R.string.bx_finish)
    }

    companion object {
        private const val REQUEST_FILTER = 0

        /** 原版 detail/widget/q.java case 0：带 BxParams 启动报销页（账本取源明细账本）。 */
        fun startRelink(context: android.content.Context, detail: DetailEntity, ownAmount: Double) {
            val params = BxRelinkParams.of(detail, ownAmount).copy(detailType = DetailEntity.TYPE_SPEEDING)
            val intent = android.content.Intent(context, BxActivity::class.java)
            BxRelinkParams.put(intent, params)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
