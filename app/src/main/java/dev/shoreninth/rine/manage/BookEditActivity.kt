package dev.shoreninth.rine.manage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.extra.BookCoverActivity
import dev.shoreninth.rine.extra.ExtraBookTemplates
import dev.shoreninth.rine.misc.CurrencyManageActivity
import dev.shoreninth.rine.misc.CurrencySupport
import dev.shoreninth.rine.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

class BookEditActivity : GlassPage() {
    private val db by lazy { AppDatabase.get(this) }
    private val bookId by lazy { intent.getLongExtra(EXTRA_BOOK_ID, 0L) }
    private val isEdit get() = bookId > 0L
    private val template by lazy { ExtraBookTemplates.of(intent.getIntExtra(EXTRA_TEMPLATE, 0)) }
    private var bookName by mutableStateOf("")
    private var cover by mutableStateOf<String?>(null)
    private var darkText by mutableStateOf(true)
    private var hidden by mutableStateOf(false)
    private var currency by mutableIntStateOf(0)
    private var currencyLabel by mutableStateOf("人民币 CNY")
    private var ready by mutableStateOf(false)
    private var saving by mutableStateOf(false)
    private var nameError by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val book = if (isEdit) db.accountBookDao().find(bookId) else null
            if (isEdit && book == null) {
                toast(this@BookEditActivity, getString(R.string.error_entity_null))
                finish()
                return@launch
            }
            if (savedInstanceState?.containsKey("name") == true) {
                bookName = savedInstanceState.getString("name").orEmpty()
                cover = savedInstanceState.getString("cover")
                darkText = savedInstanceState.getBoolean("dark")
                hidden = savedInstanceState.getBoolean("hidden")
                currency = savedInstanceState.getInt("currency")
            } else {
                val initial = intent.getStringExtra(EXTRA_NAME)?.trim().orEmpty()
                bookName = book?.name ?: initial.ifBlank { if (template.type == 1) "" else template.name }.take(MAX_NAME)
                cover = if (book == null) template.cover else book.icon
                darkText = book == null || book.useCount == 1L
                hidden = book?.isHide == true
                currency = book?.currency ?: 0
            }
            CurrencySupport.ensureSeed(db, Settings.get(this@BookEditActivity))
            updateCurrencyLabel()
            ready = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!ready) return
        outState.putString("name", bookName)
        outState.putString("cover", cover)
        outState.putBoolean("dark", darkText)
        outState.putBoolean("hidden", hidden)
        outState.putInt("currency", currency)
    }

    @Composable
    override fun Content() {
        val colors = MiuixTheme.colorScheme
        val focus = LocalFocusManager.current
        val label = if (isEdit) "编辑账本" else "创建账本"
        Page(label, bottomBar = {
            if (ready) FormButtons(when {
                saving -> "正在保存…"
                isEdit -> "保存修改"
                else -> label
            }, delete = if (isEdit) ::deleteBook else null) {
                focus.clearFocus()
                save()
            }
        }) {
            if (!ready) return@Page
            item { CoverPreview() }
            item {
                Card(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("账本名称", Modifier.weight(1f), fontSize = 15.sp, color = colors.onSurfaceVariantSummary)
                            Text("${bookName.length}/$MAX_NAME", fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
                        }
                        BasicTextField(bookName, { value ->
                            if (value.length <= MAX_NAME) {
                                bookName = value
                                nameError = null
                            }
                        }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                            cursorBrush = SolidColor(colors.primary),
                            textStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Medium, color = colors.onSurface),
                            decorationBox = { input ->
                                Box {
                                    if (bookName.isEmpty()) Text("输入账本名称", fontSize = 18.sp, color = colors.onSurfaceVariantSummary)
                                    input()
                                }
                            })
                    }
                }
            }
            nameError?.let { message -> item {
                LedgerNotice(message, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), error = true)
            } }
            item {
                Card(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 11.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("封面文字", Modifier.weight(1f), fontSize = 17.sp)
                        LedgerSegments(listOf("浅色", "深色"), if (darkText) 1 else 0, Modifier.fillMaxWidth(.54f)) { darkText = it == 1 }
                    }
                    Row(Modifier.fillMaxWidth().clickable { focus.clearFocus(); chooseCurrency() }
                        .padding(horizontal = 18.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("本位币", fontSize = 17.sp)
                        Spacer(Modifier.weight(1f))
                        Text(currencyLabel, Modifier.widthIn(max = 180.dp), fontSize = 15.sp, color = colors.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(painterResource(R.drawable.ot_arrow), null, Modifier.size(18.dp), tint = colors.onSurfaceVariantSummary)
                    }
                    SwitchPreference(title = "隐藏账本", checked = hidden, onCheckedChange = { hidden = it })
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    @Composable
    private fun CoverPreview() {
        val foreground = if (darkText) Color(0xFF102955) else Color.White
        val shade = if (darkText) Color(0xFFE5F1FF) else Color(0xFF0D1B3F)
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(24.dp))
            .background(shade).clickable { BookCoverActivity.start(this, REQUEST_COVER, cover) }) {
            BookArtwork(cover, Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().heightIn(min = 154.dp)
                .background(Brush.horizontalGradient(listOf(shade.copy(.95f), shade.copy(.58f), shade.copy(.05f))))
                .padding(19.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(bookName.trim().ifEmpty { "账本名称" }, Modifier.fillMaxWidth(.8f), fontWeight = FontWeight.SemiBold,
                    color = foreground, fontSize = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 12.dp).background(shade.copy(.84f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(R.drawable.ot_palette), null, Modifier.size(17.dp), tint = foreground)
                    Text("更换封面", color = foreground, fontSize = 14.sp)
                }
            }
        }
    }

    private suspend fun updateCurrencyLabel() {
        val entity = if (currency == 0) null else db.currencyDao().find(currency.toLong())
        currencyLabel = if (entity == null) "人民币 CNY" else entity.name + " " + entity.code
    }

    private fun chooseCurrency() {
        lifecycleScope.launch {
            val enabled = db.currencyDao().all().filter { !it.isDelete && (it.use || it.id == currency.toLong()) }
            val options = listOf(Choice(0, "人民币 CNY")) + enabled.sortedBy { it.order }.map {
                Choice(it.id, it.name + " " + it.code)
            }
            showLedgerPicker { close ->
                ChoicePanel("本位币", options, listOf(currency.toLong()), close,
                    onManage = { CurrencyManageActivity.start(this@BookEditActivity) }) { ids, _ ->
                    currency = ids.single().toInt()
                    currencyLabel = options.first { it.id == ids.single() }.name
                }
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_COVER && resultCode == RESULT_OK) {
            cover = data?.getStringExtra(BookCoverActivity.EXTRA_RESULT)?.ifEmpty { null }
        }
    }

    private fun save() {
        if (!ready || saving) return
        val name = bookName.trim()
        if (name.isEmpty()) {
            nameError = getString(R.string.book_create_tip)
            return
        }
        val values = AccountBookEntity(name = name, icon = cover, isHide = hidden,
            useCount = if (darkText) 1L else 0L, currency = currency, order = System.currentTimeMillis())
        saving = true
        lifecycleScope.launch {
            try {
                val saved = db.withTransaction {
                    val dao = db.accountBookDao()
                    if (dao.all().any { it.id != bookId && it.name == name }) return@withTransaction false
                    if (isEdit) {
                        val current = checkNotNull(dao.find(bookId))
                        dao.update(current.copy(name = name, icon = values.icon, isHide = values.isHide,
                            useCount = values.useCount, currency = values.currency))
                        if (BaseCurrencyRecalc.needed(current.currency, values.currency) &&
                            bookId == Settings.get(this@BookEditActivity).currentBookId) {
                            BaseCurrencyRecalc.recalc(db, bookId, values.currency)
                        }
                    } else {
                        val id = dao.insert(values)
                        BookSeeder.seedNewBook(db, id, template.type)
                    }
                    true
                }
                if (saved) {
                    setResult(RESULT_OK)
                    finish()
                } else nameError = getString(R.string.book_create_tip_some)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                nameError = "账本保存失败，请重试"
            } finally {
                saving = false
            }
        }
    }

    private fun deleteBook() {
        if (saving) return
        if (bookId == BookSeeder.DEFAULT_BOOK_ID) {
            showLedgerMessage("默认账本", getText(R.string.book_delete_not_allow_msg),
                other = getText(R.string.book_clear_detail), onOther = ::confirmClearDetails)
            return
        }
        if (bookId == Settings.get(this).currentBookId) {
            showLedgerMessage("正在使用此账本", getText(R.string.book_delete_not_allow_msg2))
            return
        }
        showLedgerMessage("删除账本", getText(R.string.book_delete_msg), getText(R.string.action_delete)) {
            lifecycleScope.launch {
                db.withTransaction {
                    val now = System.currentTimeMillis()
                    db.detailDao().softDeleteAll(bookId, now)
                    db.accountDao().all()
                        .filter { it.books.contains(bookId) }
                        .forEach { account ->
                            if (account.books.size <= 1) {
                                db.accountDao().softDelete(account.id, 1)
                            } else {
                                db.accountDao().update(account.copy(books = account.books - bookId))
                            }
                        }
                    db.accountBookDao().all().forEach { book ->
                        if (book.id != bookId && book.chartBooks.contains(bookId)) {
                            val next = book.chartBooks - bookId
                            db.accountBookDao().update(
                                book.copy(chartBooks = if (next.isEmpty()) listOf(book.id) else next)
                            )
                        }
                    }
                    db.accountBookDao().softDelete(bookId)
                }
                setResult(RESULT_OK)
                finish()
            }
        }
    }

    private fun confirmClearDetails() {
        showLedgerMessage("清空明细", getText(R.string.book_clear_detail_msg), "清空") {
            lifecycleScope.launch {
                db.detailDao().softDeleteAll(bookId, System.currentTimeMillis())
                toast(this@BookEditActivity, getString(R.string.book_clear_detail_success))
                setResult(RESULT_OK)
            }
        }
    }

    companion object {
        internal const val EXTRA_BOOK_ID = "book_id"
        private const val EXTRA_TEMPLATE = "template"
        private const val EXTRA_NAME = "name"
        private const val REQUEST_COVER = 0
        private const val MAX_NAME = 16

        fun getIntentForCreate(context: Context, template: Int = 0, name: String? = null): Intent =
            Intent(context, BookEditActivity::class.java).putExtra(EXTRA_TEMPLATE, template).putExtra(EXTRA_NAME, name)

        fun getIntentForEdit(context: Context, entity: AccountBookEntity): Intent =
            Intent(context, BookEditActivity::class.java).putExtra(EXTRA_BOOK_ID, entity.id)
    }
}
