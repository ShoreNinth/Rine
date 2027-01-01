package dev.shoreninth.rine.transfer

import android.os.Bundle
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.viewpager.widget.ViewPager
import dev.shoreninth.rine.ui.ledgerContent
import androidx.fragment.app.FragmentPagerAdapter
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.databinding.SettingBackupActivityBinding
import dev.shoreninth.rine.extra.HelpActivity

/**
 * 「账单导入 / 账单导出」Tab 外壳（原版 `setting/export/ExportImportHomeActivity`，
 * 布局 setting_backup_activity.xml：toolbar + M3 PrimaryTabRow + ViewPager）。
 *
 * 与原版一致：
 * - Tab 顺序：账单导入（0）/ 账单导出（1）；
 * - 标题栏文案 = Manifest label menu_export「账单导入与导出」；
 * - 标题栏问号菜单打开内置帮助页 support/common/import.html（原版 HelpActivity.start）。
 */
abstract class TransferTabsActivity : BaseActivity() {

    protected lateinit var binding: SettingBackupActivityBinding
    private var selectedTab by mutableIntStateOf(0)

    /** 每个 Tab：Fragment 工厂 + 标题。 */
    protected abstract fun buildTabs(): List<TabItem>

    /** 默认选中第几个 Tab（原版 getIntExtra("init", 0)）。 */
    protected open val initialTabIndex: Int get() = 0

    /** 标题栏文案。 */
    protected abstract val pageTitleRes: Int

    data class TabItem(val factory: () -> Fragment, val title: String)

    override fun initContentView() {
        binding = SettingBackupActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        setupToolbar(binding.toolbar)
        setActionBarTitle(getString(pageTitleRes))
        val items = buildTabs()
        binding.viewpager.adapter = TabPagerAdapter(items)
        binding.viewpager.offscreenPageLimit = items.size
        binding.viewpager.setCurrentItem(
            initialTabIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
            false
        )
        selectedTab = binding.viewpager.currentItem
        binding.viewpager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) { selectedTab = position }
        })
        binding.tabs.ledgerContent {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                items.forEachIndexed { index, item ->
                    Tab(
                        selected = index == selectedTab,
                        onClick = { binding.viewpager.setCurrentItem(index, true) },
                        text = {
                            Text(
                                text = item.title,
                                color = if (index == selectedTab) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
        InsetsUtils.setNavigationBarPadding(binding.viewpager)
        binding.toolbar.inflateMenu(R.menu.common_action_menu_info_circle)
        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_info) {
                openHelp()
                true
            } else {
                false
            }
        }
    }

    /** 帮助文档：原版 onOptionsItemSelected 里的 import.html。 */
    private fun openHelp() {
        HelpActivity.start(this, HELP_URL)
    }

    private inner class TabPagerAdapter(private val items: List<TabItem>) :
        FragmentPagerAdapter(supportFragmentManager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {

        override fun getCount(): Int = items.size

        override fun getItem(position: Int): Fragment = items[position].factory()

        override fun getPageTitle(position: Int): CharSequence = items[position].title
    }

    companion object {
        /** 原版：file:///android_asset/support/common/import.html */
        const val HELP_URL = "file:///android_asset/support/common/import.html"
    }
}
