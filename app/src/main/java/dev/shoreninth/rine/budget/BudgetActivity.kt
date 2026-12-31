package dev.shoreninth.rine.budget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentManager
import dev.shoreninth.rine.ui.LedgerSegments
import dev.shoreninth.rine.ui.ledgerContent
import androidx.fragment.app.FragmentPagerAdapter
import androidx.lifecycle.lifecycleScope
import androidx.viewpager.widget.ViewPager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AppConfigEntity
import dev.shoreninth.rine.databinding.BudgetActivityBinding
import dev.shoreninth.rine.extra.HelpActivity
import kotlinx.coroutines.launch

/**
 * 预算首页（原版 main/budget/BudgetActivity，AndroidManifest label=budget_label_home「预算与目标」）。
 *
 * 布局：res/layout/budget_activity.xml（AppBar + LedgerSegments + ViewPager + FAB）。
 * 三个 Tab：支出预算 / 收入目标 / 结余目标（detailType 0/1/2），内容见 [BudgetFragment]。
 *
 * 菜单 activity_menu_budget：info → 帮助页 common/14.html；「隐藏项」→ 同页 showHide=true
 * （隐藏项模式下不显示菜单、标题为 budget_show_hide、隐藏 FAB）。
 * Tab 索引持久化键 budget_tab_index（原版 BudgetViewModel.KEY_TAB）。
 */
class BudgetActivity : BaseActivity() {

    private lateinit var binding: BudgetActivityBinding
    private lateinit var pagerAdapter: BudgetPagerAdapter

    private var showHide: Boolean = false
    private var requestTab: Int = TAB_NONE

    /** 上次 Tab 恢复完成前不写回，避免 ViewPager 初始化时的 onPageSelected(0) 覆盖已保存值。 */
    private var tabRestored: Boolean = false

    override fun initContentView() {
        binding = BudgetActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        setupToolbar(binding.toolbar)
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarMargin(
            binding.fab, resources.getDimensionPixelSize(R.dimen.fab_margin)
        )
        showHide = intent.getBooleanExtra(EXTRA_SHOW_HIDE, false)
        requestTab = intent.getIntExtra(EXTRA_TAB, TAB_NONE)

        pagerAdapter = BudgetPagerAdapter(supportFragmentManager)
        binding.viewpager.adapter = pagerAdapter
        binding.viewpager.offscreenPageLimit = 3
        val selected = mutableIntStateOf(binding.viewpager.currentItem)
        val labels = List(pagerAdapter.count) { pagerAdapter.getPageTitle(it).toString() }
        binding.tabs.ledgerContent {
            LedgerSegments(labels, selected.intValue, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                onSelect = ::selectTab)
        }
        binding.viewpager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                selected.intValue = position
                if (tabRestored) saveTabIndex(position)
            }
        })

        if (showHide) {
            setActionBarTitle(getString(R.string.budget_show_hide))
            binding.fab.visibility = View.GONE
            selectTab(0)
        } else {
            setActionBarTitle(getString(R.string.budget_label_home))
            binding.fab.setOnClickListener {
                BudgetEditActivity.startCreate(this, currentDetailType())
            }
            if (requestTab >= 0) {
                selectTab(requestTab)
                tabRestored = true
            } else {
                restoreTabIndex()
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (showHide) return true
        menuInflater.inflate(R.menu.activity_menu_budget, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_show_hidden) {
            start(this, 0, true)
            return true
        }
        if (item.itemId == R.id.action_info) {
            // 原版 BudgetActivity：action_info → 帮助页 common/14.html
            HelpActivity.start(this, "file:///android_asset/support/common/14.html")
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    /** 当前 Tab 对应的 detailType（0 支出 / 1 收入 / 2 结余）。 */
    private fun currentDetailType(): Int = binding.viewpager.currentItem.coerceIn(0, 2)

    private fun selectTab(position: Int) {
        binding.viewpager.currentItem = position.coerceIn(0, 2)
    }

    /** Tab 索引持久化（原版 budget_tab_index）。 */
    private fun saveTabIndex(position: Int) {
        lifecycleScope.launch {
            try {
                AppDatabase.get(applicationContext).appConfigDao()
                    .put(AppConfigEntity(key = KEY_TAB, value = position.toString()))
            } catch (e: Exception) {
                // 配置写入失败不影响主流程
            }
        }
    }

    private fun restoreTabIndex() {
        lifecycleScope.launch {
            val value = try {
                AppDatabase.get(applicationContext).appConfigDao().get(KEY_TAB)
            } catch (e: Exception) {
                null
            }
            val position = value?.toIntOrNull() ?: 0
            selectTab(position)
            tabRestored = true
        }
    }

    private inner class BudgetPagerAdapter(fm: FragmentManager) :
        FragmentPagerAdapter(fm, FragmentPagerAdapter.BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {

        private val titles = arrayOf(
            R.string.budget_speeding,
            R.string.budget_income,
            R.string.budget_balance
        )

        override fun getCount(): Int = titles.size

        override fun getItem(position: Int) = BudgetFragment.newInstance(position, showHide)

        override fun getPageTitle(position: Int): CharSequence = getString(titles[position])
    }

    companion object {
        private const val EXTRA_TAB = "init"
        private const val EXTRA_SHOW_HIDE = "init2"
        private const val TAB_NONE = -1
        private const val KEY_TAB = "budget_tab_index"

        /** 打开预算页（tab: 0 支出预算 / 1 收入目标 / 2 结余目标；-1 表示沿用上次的 Tab）。 */
        fun start(context: Context) {
            start(context, TAB_NONE, false)
        }

        fun start(context: Context, tab: Int, showHide: Boolean) {
            val intent = Intent(context, BudgetActivity::class.java)
            intent.putExtra(EXTRA_TAB, tab)
            intent.putExtra(EXTRA_SHOW_HIDE, showHide)
            context.startActivity(intent)
        }
    }
}
