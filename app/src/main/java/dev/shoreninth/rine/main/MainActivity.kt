package dev.shoreninth.rine.main

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.shoreninth.rine.ui.LedgerAction
import dev.shoreninth.rine.ui.showLedgerActions
import dev.shoreninth.rine.R
import dev.shoreninth.rine.ui.LedgerMenu
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.account.AccountFragment
import dev.shoreninth.rine.auto.AutoConfirmHost
import dev.shoreninth.rine.chart.ChartFragment
import dev.shoreninth.rine.core.base.XxFragment
import dev.shoreninth.rine.core.util.applyRecentsSetting
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.MainActivityBinding

/**
 * 主框架：ViewPager 三页（明细/账户/报表）+ 底部导航 + 左侧抽屉。
 */
class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_IMPORTED_BOOK = "dev.shoreninth.rine.IMPORTED_BOOK"
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(dev.shoreninth.rine.core.util.FontScaleHelper.wrap(newBase))
    }

    private lateinit var binding: MainActivityBinding

    private lateinit var pager: ViewPager2
    private var tabOrder by mutableStateOf(listOf(0, 1, 2))
    private var currentPage by mutableIntStateOf(0)
    private var showNavigation by mutableStateOf(true)
    private var addPosition by mutableIntStateOf(0)

    /** 数据恢复后重建页面，让首页/账户/报表立刻读到新数据（原版 g4/c.java:22-25 的全局刷新）。 */
    private val restoredReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (isFinishing || isDestroyed) return
            android.util.Log.i("XxRestore", "数据恢复完成，重建首页")
            recreate()
        }
    }

    /** 系统时间变化时刷新桌面小组件（原版 main/MainActivity.java:70-76 的运行期注册；ACTION_TIME_TICK 只能动态注册）。 */
    private val timeReceiver = dev.shoreninth.rine.appwidget.SystemTimeReceiver()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            dev.shoreninth.rine.core.Settings.get(this).dynamicTheme
        ) {
            com.google.android.material.color.DynamicColors.applyToActivityIfAvailable(this)
        }
        enableEdgeToEdge()
        binding = MainActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        dev.shoreninth.rine.core.util.SystemBars.apply(this)
        binding.layoutLock.visibility = View.GONE

        applyBottomBarSettings()
        currentPage = savedInstanceState?.getInt("page")
            ?: if (intent.getBooleanExtra(EXTRA_IMPORTED_BOOK, false)) 0 else tabOrder.first()
        binding.ledgerShell.ledgerContent { LedgerShell() }
        onBackPressedDispatcher.addCallback(this) {
            when {
                binding.drawerLayout.isDrawerOpen(GravityCompat.START) -> binding.drawerLayout.closeDrawer(GravityCompat.START)
                currentPage != 0 && ::pager.isInitialized -> pager.setCurrentItem(0, false)
                else -> finishAfterTransition()
            }
        }
        setupDrawer()
        // 悬浮窗在主页上直接入账时，底下的页面始终处于 RESUMED，不会再收到 onResume。
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                AppDatabase.get(this@MainActivity).invalidationTracker
                    .createFlow("detail", emitInitialState = false)
                    .collect {
                        supportFragmentManager.fragments.filterIsInstance<XxFragment<*>>()
                            .filter { it.isResumed }.forEach { it.onShow() }
                    }
            }
        }
        ContextCompat.registerReceiver(
            this,
            restoredReceiver,
            IntentFilter(dev.shoreninth.rine.transfer.backup.BackupManager.ACTION_DATA_RESTORED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val timeFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(this, timeReceiver, timeFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (t: Throwable) {
            // 注册失败不影响主流程
        }
        // 原版 MainActivity.java:226 → MainViewModel.setupShortcuts(this)：桌面长按动态快捷方式（记一笔/模板/搜索）
        lifecycleScope.launch(Dispatchers.IO) { dev.shoreninth.rine.core.AppShortcuts.setupDynamic(applicationContext) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_IMPORTED_BOOK, false)) {
            // Rebind all three pages after the import transaction changes the active book.
            currentPage = 0
            recreate()
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(restoredReceiver)
        } catch (t: Throwable) {
            // 未注册或重复注销时忽略
        }
        try {
            unregisterReceiver(timeReceiver)
        } catch (t: Throwable) {
            // 未注册或重复注销时忽略
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("page", currentPage)
        super.onSaveInstanceState(outState)
    }

    // AndroidView attaches after Activity state restoration. Let the adapter bind
    // restored fragment views to their page containers when they become available.
    private fun newPager(context: Context): ViewPager2 {
        pager = ViewPager2(context).apply { id = R.id.viewpager }
        pager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount() = 3
            override fun createFragment(position: Int): Fragment = when (position) {
                0 -> HomeFragment()
                1 -> AccountFragment()
                else -> ChartFragment()
            }
        }
        pager.setCurrentItem(currentPage, false)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) { currentPage = position }
        })
        return pager
    }

    private fun applyBottomBarSettings() {
        val settings = Settings.get(this)
        showNavigation = settings.showBottomBar
        addPosition = settings.fabPosition.coerceIn(0, 2)
        tabOrder = when (settings.bottomBarStyle) {
            1 -> listOf(0, 2, 1)
            2 -> listOf(1, 0, 2)
            else -> listOf(0, 1, 2)
        }
    }

    @Composable
    private fun LedgerShell() {
        Box(Modifier.fillMaxSize()) {
            val centered = addPosition == 1
            val extraSpace = if (centered && showNavigation) 92.dp else 0.dp
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                // Keep the status inset on the shell when ViewPager2 recycles a page.
                AndroidView(factory = ::newPager,
                    modifier = Modifier.fillMaxSize().statusBarsPadding().padding(bottom = extraSpace))
            }
            if (centered) {
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp + extraSpace)) {
                    AddButton()
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = 480.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (addPosition == 2) AddButton()
                if (showNavigation) {
                    BottomTabs(Modifier.weight(1f))
                } else Spacer(Modifier.weight(1f))
                if (addPosition == 0) AddButton()
            }
        }
    }

    /** 新增按钮：点击记账，长按按设置打开语音/模板或选择长按行为。 */
    @Composable
    private fun AddButton() {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 6.dp
        ) {
            Box(
                modifier = Modifier.fillMaxSize().clip(CircleShape).combinedClickable(
                    role = Role.Button,
                    onClickLabel = "记一笔",
                    onLongClickLabel = "长按加号",
                    onClick = { startActivity(Intent(this@MainActivity, dev.shoreninth.rine.main.entry.DetailCreateActivity::class.java)) },
                    onLongClick = ::longPressAdd
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_ui_add), contentDescription = "记一笔", modifier = Modifier.size(32.dp))
            }
        }
    }

    /** 底部导航：标准 MD3 NavigationBar，顺序遵循 tabOrder 设置。 */
    @Composable
    private fun BottomTabs(modifier: Modifier = Modifier) {
        val labels = listOf("首页", "账户", "报表")
        val icons = listOf(R.drawable.ic_ui_home, R.drawable.ic_ui_wallet, R.drawable.ic_ui_stats)
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 4.dp
        ) {
            NavigationBar(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets(0, 0, 0, 0)
            ) {
                tabOrder.forEach { page ->
                    key(page) {
                        NavigationBarItem(
                            selected = currentPage == page,
                            onClick = { pager.setCurrentItem(page, false) },
                            icon = {
                                Icon(painterResource(icons[page]), contentDescription = labels[page], modifier = Modifier.size(24.dp))
                            },
                            label = { Text(labels[page], fontSize = 12.sp) }
                        )
                    }
                }
            }
        }
    }

    private fun longPressAdd() {
        val settings = Settings.get(this)
        fun voice() = dev.shoreninth.rine.voice.VoiceEntryActivity.start(this)
        fun template() = startActivity(Intent(this, dev.shoreninth.rine.main.entry.DetailCreateActivity::class.java)
            .putExtra(dev.shoreninth.rine.core.AppShortcuts.EXTRA_INIT_TEMPLATE, true))
        when (settings.longClickAction) {
            0 -> voice()
            1 -> template()
            else -> showLedgerActions(
                title = "长按加号",
                subtitle = "选择今后长按时打开的功能，可在记账设置中更改。",
                actions = listOf(
                    LedgerAction(getString(R.string.home_voice), R.drawable.ic_action_voice) {
                        settings.longClickAction = 0
                        voice()
                    },
                    LedgerAction(getString(R.string.template_label), R.drawable.ic_ui_template) {
                        settings.longClickAction = 1
                        template()
                    }
                )
            )
        }
    }

    private fun setupDrawer() {
        val settings = Settings.get(this)
        val now = System.currentTimeMillis()
        if (settings.firstStart == 0L) settings.firstStart = now
        val days = kotlin.math.ceil((now - settings.firstStart) / 86400000.0).toInt().coerceAtLeast(1)
        binding.leftNavView.ledgerContent { LedgerMenu(days, ::openMenuItem) }
    }

    private fun openMenuItem(id: Int) {
        binding.drawerLayout.closeDrawer(GravityCompat.START)
        when (id) {
            R.id.navigation_auto -> dev.shoreninth.rine.auto.AutoSettingActivity.start(this)
            R.id.navigation_cycle -> dev.shoreninth.rine.budget.CycleListActivity.start(this)
            R.id.navigation_bx -> startActivity(android.content.Intent(this, dev.shoreninth.rine.bx.BxActivity::class.java))
            R.id.navigation_pre -> dev.shoreninth.rine.bx.PreActivity.start(this, 1)
            R.id.navigation_setting -> startActivity(android.content.Intent(this, dev.shoreninth.rine.setting.SettingActivity::class.java))
            R.id.navigation_backup -> dev.shoreninth.rine.transfer.TransferEntry.openBackup(this)
            R.id.navigation_export -> dev.shoreninth.rine.transfer.TransferEntry.openImportExport(this)
            R.id.navigation_recycle -> startActivity(
                android.content.Intent(this, dev.shoreninth.rine.extra.RecycleTypeActivity::class.java)
            )
            R.id.navigation_feedback -> dev.shoreninth.rine.extra.HelpActivity.start(this)
            R.id.navigation_vip -> dev.shoreninth.rine.setting.SettingNav.open(this, "dev.shoreninth.rine.setting.AboutActivity")
        }
    }

    override fun onResume() {
        super.onResume()
        applyRecentsSetting()
        applyBottomBarSettings()
        runCatching { dev.shoreninth.rine.appwidget.AppWidget.refresh(this) }
        // 自动记账识别结果在后台没能弹面板（无悬浮窗权限 + 后台启动限制）时，回到前台补弹确认
        runCatching { AutoConfirmHost.showPending(this) }
    }

    fun openDrawer() {
        if (!binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        }
    }
}
