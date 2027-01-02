package dev.shoreninth.rine.manage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.extra.BookTemplateActivity
import dev.shoreninth.rine.extra.ExtraBookCover
import dev.shoreninth.rine.ui.BookArtwork
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.PickerSearch
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 账本管理 / 选择账本（原版 book.BookManageActivity，布局 book_list_activity.xml）：
 * 网格展示账本封面与明细数量，点击切换当前账本，右上角「+」新建账本。
 *
 * 与原版对齐的部分：
 * * 菜单 activity_menu_book（搜索 / 添加账本 / 查看隐藏账本），隐藏账本页只有搜索；
 * * 普通模式只列非隐藏账本，隐藏账本模式下标题为 book_hide_title、只列隐藏账本；
 * * 搜索按账本名称过滤；搜索时禁用拖动排序（过滤子集会让 order 写乱）；
 * * 长按账本卡片拖动重排，顺序写回账本 order。
 */
class BookManageActivity : LedgerPage() {

    private var hideMode = false
    private var editMode = false

    private var searching by mutableStateOf(false)
    private var query by mutableStateOf("")
    private var loading by mutableStateOf(false)
    private val allBooks = mutableStateListOf<AccountBookEntity>()
    private val counts = mutableStateMapOf<Long, Long>()

    private val keyword: String get() = query.trim()

    /** 搜索按名称过滤（原版 BookAdapter.applyFilter）。 */
    private val books: List<AccountBookEntity>
        get() = if (keyword.isBlank()) allBooks
        else allBooks.filter { it.name.contains(keyword, ignoreCase = true) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Settings.get(this)
        // 原版 BookManageActivity.java:190-196：隐藏账本栏（x9.d.I）时直接提示并返回
        if (settings.hideBookBar) {
            toast(this, getString(R.string.home_book_no_open_tip))
            finish()
            return
        }
        hideMode = intent.getBooleanExtra(EXTRA_HIDE, false)
        editMode = intent.getBooleanExtra(EXTRA_EDIT, false)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { reload() }
    }

    private suspend fun reload() {
        val db = AppDatabase.get(this)
        // 原版：普通模式排除隐藏账本，隐藏账本模式只列隐藏账本
        val loaded = db.accountBookDao().all().filter { it.isHide == hideMode }
        counts.clear()
        loaded.forEach { counts[it.id] = db.detailDao().count(it.id) }
        allBooks.clear()
        allBooks.addAll(loaded)
    }

    @Composable
    override fun Content() = Box(Modifier.fillMaxSize()) {
        // 原版 BookManageActivity：普通模式用 activity label book_title（选择账本），两位参数格式为
        // book_edit（编辑态「账本管理」）/ book_hide_title（隐藏账本），隐藏态优先。
        val title = stringResource(
            when {
                hideMode -> R.string.book_hide_title
                editMode -> R.string.book_edit
                else -> R.string.book_title
            }
        )
        ListPage(title, actions = {
            IconButton(onClick = {
                searching = !searching
                if (!searching) query = ""
            }) {
                Icon(
                    painterResource(R.drawable.ic_ui_search),
                    if (searching) "关闭搜索" else "搜索",
                    Modifier.size(23.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            if (!hideMode) {
                // 原版 action_add：先进入 BookTemplateActivity 选择模板
                IconButton(onClick = {
                    startActivity(BookTemplateActivity.createIntent(this@BookManageActivity, keyword))
                }) {
                    Icon(
                        painterResource(R.drawable.ic_ui_add), "添加账本",
                        Modifier.size(23.dp), tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                // 原版 action_show_hidden：进入隐藏账本列表
                IconButton(onClick = {
                    startActivity(create(this@BookManageActivity, hideMode = true, editMode = editMode))
                }) {
                    Icon(
                        painterResource(R.drawable.ic_ui_eye), "查看隐藏账本",
                        Modifier.size(23.dp), tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }) {
            if (searching) {
                PickerSearch(title.removeSuffix("管理"), query) { query = it }
            }
            val list = books
            if (list.isEmpty()) {
                // 原版隐藏账本模式绑定了 emptyView（book_hide_empty）
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.book_hide_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                }
            } else {
                BookList(list, Modifier.fillMaxWidth().weight(1f))
            }
        }
        // 切换账本本位币重算时的加载遮罩（原版 showLoadingDialog(R.string.doing)）
        if (loading) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
        }
    }

    /** 账本卡片列表：点击切换账本，长按拖动重排（原版 ItemTouchHelper 四向拖动）。 */
    @Composable
    private fun BookList(list: List<AccountBookEntity>, modifier: Modifier) {
        val density = LocalDensity.current
        // 卡片高约 104dp（封面 80 + 上下 padding 12×2）+ 间距 12dp
        val stepPx = with(density) { 116.dp.toPx() }
        var draggingIndex by remember { mutableIntStateOf(-1) }
        var dragOffset by remember { mutableFloatStateOf(0f) }

        LazyColumn(
            modifier,
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(list, key = { _, item -> item.id }) { index, book ->
                val selected = Settings.get(this@BookManageActivity).currentBookId == book.id
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .alpha(if (book.isHide) 0.6f else 1f)
                        .zIndex(if (index == draggingIndex) 1f else 0f)
                        .graphicsLayer { translationY = if (index == draggingIndex) dragOffset else 0f }
                        .clickable {
                            // 原版 book/k.java：编辑态点卡片进编辑页，否则切换账本
                            if (editMode) {
                                startActivity(BookEditActivity.getIntentForEdit(this@BookManageActivity, book))
                            } else {
                                switchBook(book)
                            }
                        }
                        .pointerInput(keyword, book.id) {
                            // 搜索结果是过滤后的子集，拖动会让 order 写乱，禁用（原版 onMove 检查）
                            if (keyword.isBlank()) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        val current = allBooks.indexOfFirst { it.id == book.id }
                                        if (current >= 0) {
                                            draggingIndex = current
                                            dragOffset = 0f
                                        }
                                    },
                                    onDrag = { change, drag ->
                                        if (draggingIndex !in allBooks.indices) return@detectDragGesturesAfterLongPress
                                        change.consume()
                                        dragOffset += drag.y
                                        val shift = (dragOffset / stepPx).roundToInt()
                                        if (shift != 0) {
                                            val target = (draggingIndex + shift).coerceIn(0, allBooks.size - 1)
                                            if (target != draggingIndex) {
                                                val moved = allBooks.removeAt(draggingIndex)
                                                allBooks.add(target, moved)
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
                        }
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 封面 88x80dp 圆角 17dp；全景图主体在右侧，宽 160dp 右对齐（原版 updateLayoutParams）
                        Box(
                            Modifier.size(width = 88.dp, height = 80.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            val art = ExtraBookCover.artwork(book.icon)
                            BookArtwork(
                                book.icon,
                                Modifier
                                    .fillMaxHeight()
                                    .then(if (art != null) Modifier.width(160.dp) else Modifier.fillMaxWidth())
                            )
                        }
                        Column(
                            Modifier.weight(1f).padding(start = 15.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (selected) {
                                Text(
                                    stringResource(R.string.book_use),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                book.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2
                            )
                            Text(
                                stringResource(R.string.book_item_sub, counts[book.id] ?: 0L),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        // 原版：编辑模式下隐藏「编辑」按钮（点卡片即进编辑）
                        if (!editMode) {
                            IconButton(onClick = {
                                startActivity(BookEditActivity.getIntentForEdit(this@BookManageActivity, book))
                            }) {
                                Icon(
                                    painterResource(R.drawable.ic_ui_edit), stringResource(R.string.action_edit),
                                    Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /** 拖动排序后把 0..n-1 写回账本 order。 */
    private fun persistOrder() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@BookManageActivity).accountBookDao()
            allBooks.forEachIndexed { index, entity ->
                if (entity.order != index.toLong()) {
                    entity.order = index.toLong()
                    dao.update(entity)
                }
            }
        }
    }

    /** 原版 book/BookManageActivity.changeBook：切换当前账本；两边本位币不同时先按新本位币重算历史明细再切。 */
    private fun switchBook(book: AccountBookEntity) {
        val settings = Settings.get(this)
        val previousCurrency = allBooks.firstOrNull { it.id == settings.currentBookId }?.currency ?: 0
        settings.currentBookId = book.id
        // 组件按「当前账本」算数，切完账本要立刻重绘（原版 book/f.java:314 AppWidget.c）
        runCatching { dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh(this) }
        setResult(RESULT_OK, Intent().putExtra(RESULT_BOOK_ID, book.id))
        if (!BaseCurrencyRecalc.needed(previousCurrency, book.currency)) {
            finish()
            return
        }
        loading = true
        lifecycleScope.launch {
            runCatching { BaseCurrencyRecalc.recalc(AppDatabase.get(this@BookManageActivity), book.id, book.currency) }
            loading = false
            finish()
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
