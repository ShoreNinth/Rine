package dev.shoreninth.rine.setting

import android.app.Activity
import android.content.Intent
import android.widget.ImageView
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.extra.BookCoverActivity
import dev.shoreninth.rine.extra.ExtraBookCover
import dev.shoreninth.rine.main.home.BookDataConfig
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.BalanceCard
import dev.shoreninth.rine.ui.BasicComponent
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.LedgerNotice
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 自定义首页（原版 com.cxincx.xxjz.setting.HomeDataSettingActivity，布局 setting_home_data_activity.xml）。
 *
 * 原版 initView：
 * - 封面（点封面进 BookCoverActivity 选图，回传 result 写入账本 icon）、封面文字浅/深（写账本 useCount 0/1）；
 * - 三栏口径（layout1/2/3 点开条目列表选，标题同步 tvTitle1..3）；
 * - 最近明细数量 4/5/6 条、首页下拉操作、显示快捷入口、显示预算 / 隐藏「更多预算」、点击封面切换账本；
 * - 卡片顺序：长按拖动排序，退出时保存；
 * - 预算功能关闭时隐藏两个预算开关，账本功能关闭时隐藏「点击封面切换账本」。
 *
 * 迁移说明：顶部预览卡复用主页的 [BalanceCard]；卡片顺序改为 Compose 长按拖动。
 */
class HomeSettingActivity : LedgerPage() {

    private val settings by lazy { Settings.get(this) }
    private val database by lazy { AppDatabase.get(this) }

    /** 当前账本 dataConfig（h1/h2/h3 按账本独立，原版 ConfigEntity.DataConfig）。 */
    private var dataConfig: BookDataConfig = BookDataConfig()

    /** dataConfig 是否已从数据库读出；未读出前禁止改栏位，避免用默认值覆盖已保存配置。 */
    private var dataConfigReady = false

    // Compose 状态
    private var coverKey by mutableStateOf<String?>(null)
    private var coverTextDark by mutableStateOf(false)
    private var coverTick by mutableIntStateOf(0)   // 封面变化后强制重载缩略图
    private var columnsTick by mutableIntStateOf(0) // dataConfig 变化后刷新三栏文案
    private val order = mutableStateListOf<Int>()

    override fun onStart() {
        super.onStart()
        if (order.isEmpty()) order.addAll(SettingOptions.parseHomeOrder(settings.homeOrder))
        lifecycleScope.launch { loadBookCover() }
        lifecycleScope.launch {
            // P0-3：三栏口径按当前账本 dataConfig（原版 ConfigEntity.DataConfig，缺省从旧全局设置迁移）
            dataConfig = BookDataConfig.load(database, settings.currentBookId, settings)
            dataConfigReady = true
            columnsTick++
        }
    }

    override fun onBackPressed() {
        persistOrder()
        super.onBackPressed()
    }

    @Composable
    override fun Content() {
        val colors = MaterialTheme.colorScheme
        val coverTextNames = resources.getStringArray(R.array.book_cover_text)
        val refreshNames = resources.getStringArray(R.array.setting_refresh)
        val countNames = arrayOf("4条", "5条", "6条")
        val showBudget = settings.showBudget
        val hideBookBar = settings.hideBookBar
        // 读取两处 tick 状态：dataConfig / 封面变化后触发本页重组，刷新文案与缩略图
        val columns = columnsTick
        val coverTickLocal = coverTick
        // 显示设置区的本地开关/取值状态（直接读 settings 不会触发重组）
        var homeRefresh by remember { mutableStateOf(settings.homeRefresh) }
        var homeDetailCount by remember { mutableStateOf(settings.homeDetailCount) }
        var homeShowQuickEntry by remember { mutableStateOf(settings.homeShowQuickEntry) }
        var homeBudgetItem by remember { mutableStateOf(settings.homeBudgetItem) }
        var homeBudgetHideMore by remember { mutableStateOf(settings.homeBudgetHideMore) }
        var clickCoverToBook by remember { mutableStateOf(settings.clickCoverToBook) }

        Page(getString(R.string.setting_home_data)) {
            item {
                // 顶部预览卡（复用主页 BalanceCard；金额取进入页面时传入的示例值）
                Column(Modifier.padding(horizontal = 12.dp).padding(top = 4.dp, bottom = 12.dp)) {
                    BalanceCard(
                        amounts = listOf(
                            SettingOptions.homeColumnName(dataConfig.h1) to
                                AmountUtils.grouped(intent.getDoubleExtra("init", 0.0)),
                            SettingOptions.homeColumnName(dataConfig.h2) to
                                AmountUtils.grouped(intent.getDoubleExtra("init2", 0.0)),
                            SettingOptions.homeColumnName(dataConfig.h3) to
                                AmountUtils.grouped(intent.getDoubleExtra("init3", 0.0))
                        ),
                        hidden = false,
                        onToggle = {},
                        onOpen = {},
                        cover = coverKey,
                        darkText = coverTextDark
                    )
                }
            }
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    ArrowPreference(
                        title = getString(R.string.setting_data1),
                        endActions = { ValueText(SettingOptions.homeColumnName(dataConfig.h1)) },
                        onClick = { pickColumn(1) }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_data2),
                        endActions = { ValueText(SettingOptions.homeColumnName(dataConfig.h2)) },
                        onClick = { pickColumn(2) }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_data3),
                        endActions = { ValueText(SettingOptions.homeColumnName(dataConfig.h3)) },
                        onClick = { pickColumn(3) }
                    )
                    // 封面（点行进 BookCoverActivity 选图，回传 result 写入账本 icon）
                    BasicComponent(
                        title = getString(R.string.book_cover),
                        onClick = {
                            lifecycleScope.launch {
                                val cover = database.accountBookDao().find(settings.currentBookId)?.icon
                                BookCoverActivity.start(this@HomeSettingActivity, REQ_COVER, cover)
                            }
                        },
                        endActions = {
                            CoverThumb(coverKey, coverTickLocal)
                            Icon(painterResource(R.drawable.ic_ui_arrow), null,
                                Modifier.padding(start = 8.dp).size(18.dp), tint = colors.onSurfaceVariant)
                        }
                    )
                    // 原版：点行切换封面文字深浅，写账本 useCount 0/1
                    ArrowPreference(
                        title = getString(R.string.book_cover_text),
                        endActions = { ValueText(coverTextNames[if (coverTextDark) 1 else 0]) },
                        onClick = {
                            lifecycleScope.launch {
                                val book = database.accountBookDao().find(settings.currentBookId)
                                val dark = if (book != null) book.useCount != 1L else !settings.coverTextDark
                                if (book != null) {
                                    book.useCount = if (dark) 1L else 0L
                                    database.accountBookDao().update(book)
                                }
                                settings.coverTextDark = dark
                                coverTextDark = dark
                            }
                        }
                    )
                }
            }
            item {
                SmallTitle(getString(R.string.home_show_setting))
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
                    ArrowPreference(
                        title = getString(R.string.setting_refresh),
                        endActions = {
                            ValueText(refreshNames[homeRefresh.coerceIn(0, refreshNames.size - 1)])
                        },
                        onClick = {
                            // 原版 k0 case 0 -> dialog.d.l：无标题、无「取消」的条目列表
                            SettingNav.list(this@HomeSettingActivity, null, refreshNames) { which ->
                                homeRefresh = which
                                settings.homeRefresh = which
                            }
                        }
                    )
                    ArrowPreference(
                        title = getString(R.string.setting_detail_count1),
                        endActions = {
                            ValueText(countNames[(homeDetailCount - 4).coerceIn(0, 2)])
                        },
                        onClick = {
                            // 原版 k0 case 1 -> dialog.d.q：PopupMenu 贴在值上，这里用条目列表承载同一交互
                            SettingNav.list(this@HomeSettingActivity, null, countNames) { which ->
                                homeDetailCount = which + 4
                                settings.homeDetailCount = which + 4
                            }
                        }
                    )
                    SwitchPreference(
                        checked = homeShowQuickEntry,
                        onCheckedChange = {
                            homeShowQuickEntry = it
                            settings.homeShowQuickEntry = it
                        },
                        title = getString(R.string.home_show_quick)
                    )
                    // 预算功能关闭时整组隐藏（原版 x9.d.v()）
                    if (showBudget) {
                        SwitchPreference(
                            checked = homeBudgetItem,
                            onCheckedChange = {
                                homeBudgetItem = it
                                settings.homeBudgetItem = it
                            },
                            title = getString(R.string.home_show_budget_item)
                        )
                        if (homeBudgetItem) {
                            SwitchPreference(
                                checked = homeBudgetHideMore,
                                onCheckedChange = {
                                    homeBudgetHideMore = it
                                    settings.homeBudgetHideMore = it
                                },
                                title = "隐藏「更多预算」按钮",
                                summary = "隐藏后可通过长按预算进入更多预算界面"
                            )
                        }
                    }
                    // 账本功能关闭时隐藏（原版 x9.d.I）
                    if (!hideBookBar) {
                        SwitchPreference(
                            checked = clickCoverToBook,
                            onCheckedChange = {
                                clickCoverToBook = it
                                settings.clickCoverToBook = it
                            },
                            title = "点击封面切换账本",
                            summary = "开启后点击封面可直接切换账本，「自定义首页」则通过「设置-主题与显示」进入"
                        )
                    }
                }
            }
            item {
                SmallTitle(getString(R.string.home_order_setting))
                OrderList()
                LedgerNotice(
                    message = getString(R.string.home_order_setting_tip),
                    icon = R.drawable.ic_ui_tune,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }

    @Composable
    private fun ValueText(text: String) {
        Text(
            text,
            Modifier.padding(end = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp
        )
    }

    /** 小封面缩略图（60x30dp，圆角 8dp，Glide 加载，与原版 CardView 一致）。 */
    @Composable
    private fun CoverThumb(key: String?, tick: Int) {
        Surface(shape = RoundedCornerShape(8.dp), modifier = Modifier.padding(end = 8.dp)) {
            AndroidView(
                factory = { context ->
                    ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                },
                update = { ExtraBookCover.load(it.context, key, it) },
                modifier = Modifier.size(60.dp, 30.dp)
            )
        }
    }

    /** 原版 showItems：无标题的条目列表（ConfigEntity.k() 的口径名），选中的下标再映射回口径 key。 */
    private fun pickColumn(slot: Int) {
        // 数据还没加载完就点栏目，会用默认 h1/h2/h3 覆盖账本已存的配置，先直接返回。
        if (!dataConfigReady) return
        SettingNav.list(
            this,
            null,
            SettingOptions.HOME_COLUMNS,
            cancelable = true
        ) { which ->
            val key = SettingOptions.homeColumnKey(which)
            when (slot) {
                1 -> dataConfig.h1 = key
                2 -> dataConfig.h2 = key
                else -> dataConfig.h3 = key
            }
            // 原版 ConfigEntity.l(DataConfig)：写回当前账本 dataConfig JSON
            lifecycleScope.launch {
                BookDataConfig.save(database, settings.currentBookId, dataConfig)
                // 同步旧全局值，供首次迁移与老版本兼容
                settings.homeColumn1 = dataConfig.h1
                settings.homeColumn2 = dataConfig.h2
                settings.homeColumn3 = dataConfig.h3
                columnsTick++
            }
        }
    }

    // ---------------- 卡片顺序（原版 OrderAdapter + ItemTouchHelper） ----------------

    /** 长按拖动排序的首页模块卡（日历 → 明细 → 预算 → 快捷入口）。 */
    @Composable
    private fun OrderList() {
        val colors = MaterialTheme.colorScheme
        val density = LocalDensity.current
        val stepPx = with(density) { 56.dp.toPx() } // 卡 48dp + 间距 8dp
        var draggingIndex by remember { mutableIntStateOf(-1) }
        var dragOffset by remember { mutableFloatStateOf(0f) }

        Column(
            Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            order.forEachIndexed { index, type ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .zIndex(if (index == draggingIndex) 1f else 0f)
                        .graphicsLayer { translationY = if (index == draggingIndex) dragOffset else 0f }
                        .pointerInput(order.size, index) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingIndex = index
                                    dragOffset = 0f
                                },
                                onDrag = { change, drag ->
                                    if (draggingIndex !in order.indices) return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    dragOffset += drag.y
                                    val shift = (dragOffset / stepPx).roundToInt()
                                    if (shift != 0) {
                                        val target = (draggingIndex + shift).coerceIn(0, order.size - 1)
                                        if (target != draggingIndex) {
                                            val moved = order.removeAt(draggingIndex)
                                            order.add(target, moved)
                                            dragOffset -= (target - draggingIndex) * stepPx
                                            draggingIndex = target
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (draggingIndex >= 0) persistOrder()
                                    draggingIndex = -1
                                    dragOffset = 0f
                                },
                                onDragCancel = {
                                    draggingIndex = -1
                                    dragOffset = 0f
                                }
                            )
                        }
                ) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            SettingOptions.homeOrderName(this@HomeSettingActivity, type),
                            Modifier.weight(1f),
                            color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium
                        )
                        Icon(
                            painterResource(R.drawable.ic_sort), null,
                            Modifier.size(18.dp), tint = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    /** 松手后把整份卡片顺序落库（原版 OrderAdapter.persist / onBackPressedCompat）。 */
    private fun persistOrder() {
        if (order.isEmpty()) return
        settings.homeOrder = SettingOptions.joinHomeOrder(order)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_COVER || resultCode != Activity.RESULT_OK || data == null) return
        val key = data.getStringExtra(BookCoverActivity.EXTRA_RESULT) ?: return
        lifecycleScope.launch {
            val book = database.accountBookDao().find(settings.currentBookId)
            if (book != null) {
                book.icon = key
                database.accountBookDao().update(book)
            }
            // 原版 setting/HomeDataSettingActivity.java:169-183 只写账本 icon；
            // settings.homeCover 仅作老数据迁移兼容，不再写入（P1-5）
            loadBookCover()
        }
    }

    // ---------------- 封面 ----------------

    private suspend fun loadBookCover() {
        // 原版 HomeDataSettingActivity：封面图唯一来源是账本 a3.icon（不再读全局 homeCover）
        val book = database.accountBookDao().find(settings.currentBookId)
        val key = book?.icon?.takeIf { it.isNotEmpty() }
        coverKey = key
        coverTextDark = if (book != null) book.useCount == 1L else settings.coverTextDark
        coverTick++
    }

    companion object {
        private const val REQ_COVER = 0
    }
}
