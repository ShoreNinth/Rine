package dev.shoreninth.rine.bx

import dev.shoreninth.rine.ui.showLedgerMessage
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentStatePagerAdapter
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.BxActivityBinding
import dev.shoreninth.rine.extra.DetailFilter
import dev.shoreninth.rine.extra.SearchFilterActivity
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import dev.shoreninth.rine.widget.BookSelectSheet
import kotlinx.coroutines.launch

/**
 * 应收应付（原版 com.cxincx.xxjz.detail.PreActivity，复用 bx_activity.xml 外壳）。
 *
 * - 两个 Tab：应收款（detailType=1，pre_income）/ 应付款（detailType=0，pre_speeding）
 * - 子页 [PreListFragment]（pre_income_activity.xml）：未结清（isPre=true）明细列表
 * - 菜单「添加」→ 主记账页预制模式（原版 DetailCreateStarter）
 * - 首次进入弹一次说明（pre_title / pre_income_tip），不可取消
 */
class PreActivity : BaseActivity() {

    private lateinit var binding: BxActivityBinding
    private lateinit var repository: BxRepository
    private var bookId: Long = 0L
    private var filterItem: MenuItem? = null

    /** 原版 BxParams：改记到应收/应付时仅显示来源明细对应方向的单 Tab。 */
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
        // 原版 detail/PreActivity.java:69-95：带 BxParams 时隐藏 TabLayout，只挂单个方向列表
        if (relink != null) binding.tabs.visibility = View.GONE
        // 菜单必须在 onCreateOptionsMenu 声明：setupToolbar 后直接 inflateMenu 会被 ActionBar 覆盖
        binding.title.tvTitle.setOnClickListener { showBookPicker() }
        lifecycleScope.launch {
            bookId = relink?.bookId?.takeIf { it > 0L } ?: repository.resolveBookId()
            binding.title.tvTitle.text = repository.bookName(bookId)
            rebuildPager()
            if (relink == null) {
                val init = intent.getIntExtra(EXTRA_TAB, 1)
                binding.viewpager.currentItem = if (init == 0) 1 else 0
            }
            showFirstTipIfNeeded()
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
                if (currentDetailType() == DetailEntity.TYPE_SPEEDING) {
                    DetailCreateActivity.startForPreSpeeding(this)
                } else {
                    DetailCreateActivity.startForPreIncome(this, bookId)
                }
                true
            }
            R.id.action_filter -> {
                // 原版 detail/PreActivity.java:175-180：筛选条件默认带上本页账本
                val base = filterLive.value ?: DetailFilter()
                SearchFilterActivity.startForResult(
                    this,
                    base.copy(bookIds = longArrayOf(bookId)),
                    REQUEST_FILTER,
                    SearchFilterActivity.FROM_PRE_INCOME,
                    3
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
        val tab = binding.viewpager.currentItem
        val adapter = PrePagerAdapter(supportFragmentManager, bookId, relink)
        binding.viewpager.offscreenPageLimit = if (relink != null) 1 else 2
        binding.viewpager.adapter = adapter
        binding.tabs.setupWithViewPager(binding.viewpager)
        if (relink == null && tab in 0..1) binding.viewpager.currentItem = tab
    }

    /** 当前 Tab 对应的明细类型：0=应收（收入） 1=应付（支出），与原版 detail/PreActivity.java:101-105 一致。 */
    private fun currentDetailType(): Int {
        relink?.let { return if (it.detailType == DetailEntity.TYPE_SPEEDING) DetailEntity.TYPE_SPEEDING else DetailEntity.TYPE_INCOME }
        return if (binding.viewpager.currentItem == 0) DetailEntity.TYPE_INCOME else DetailEntity.TYPE_SPEEDING
    }

    private fun showBookPicker() {
        lifecycleScope.launch {
            val books = AppDatabase.get(this@PreActivity).accountBookDao().all()
            if (books.isEmpty()) return@launch
            BookSelectSheet.show(this@PreActivity, books, bookId) { book ->
                if (book == null) return@show
                // 原版 main/home/f.java:304-314：只切本页账本，不改全局当前账本
                bookId = book.id
                binding.title.tvTitle.text = book.name
                rebuildPager()
            }
        }
    }

    private suspend fun showFirstTipIfNeeded() {
        val dao = AppDatabase.get(this@PreActivity).appConfigDao()
        // 原版 entity/AppConfigEntity.java:14-16 是布尔语义（Boolean.parseBoolean），
        // 不能再用「存在即已读」——否则任何写 "false" 的路径都会把提示永久吞掉。
        if (dao.get(KEY_PRE_TIP)?.toBoolean() == true) return
        // 原版 dialog.d.v(activity, pre_title, pre_income_tip, false)：第四参 false = 不可取消
        showLedgerMessage(getText(R.string.pre_title), getText(R.string.pre_income_tip),
            getText(R.string.tip_confirm), cancelable = false)
        dao.put(AppConfigEntity(key = KEY_PRE_TIP, value = "true"))
    }

    private inner class PrePagerAdapter(
        fm: FragmentManager,
        private val bookId: Long,
        private val relink: BxRelinkParams?
    ) : FragmentStatePagerAdapter(fm, FragmentStatePagerAdapter.BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {

        override fun getCount(): Int = if (relink != null) 1 else 2

        override fun getItem(position: Int): Fragment {
            if (relink != null) {
                val type = if (relink.detailType == DetailEntity.TYPE_SPEEDING) DetailEntity.TYPE_SPEEDING else DetailEntity.TYPE_INCOME
                return PreListFragment.newInstance(bookId, type, relink)
            }
            return if (position == 0) PreListFragment.newInstance(bookId, DetailEntity.TYPE_INCOME)
            else PreListFragment.newInstance(bookId, DetailEntity.TYPE_SPEEDING)
        }

        override fun getPageTitle(position: Int): CharSequence {
            if (relink != null) {
                return getString(
                    if (relink.detailType == DetailEntity.TYPE_SPEEDING) R.string.pre_speeding else R.string.pre_income
                )
            }
            return getString(if (position == 0) R.string.pre_income else R.string.pre_speeding)
        }
    }

    companion object {
        const val EXTRA_TAB = "init"
        private const val REQUEST_FILTER = 0
        private const val KEY_PRE_TIP = "show_pre_income_tip"

        /** 原版 PreActivity.start(context, tab)：tab=0 应付、1 应收。 */
        fun start(context: android.content.Context, tab: Int = 1) {
            val intent = android.content.Intent(context, PreActivity::class.java)
                .putExtra(EXTRA_TAB, tab)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        /**
         * 原版 detail/widget/q.java case 1/5：带 BxParams 启动 PreActivity。
         * 按源明细类型只显示应收（收入）或应付（支出）单 Tab，确认页预填源明细金额/账户/日期。
         */
        fun startRelink(context: android.content.Context, detail: DetailEntity, ownAmount: Double) {
            val params = BxRelinkParams.of(detail, ownAmount)
            val intent = android.content.Intent(context, PreActivity::class.java)
            BxRelinkParams.put(intent, params)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
