package dev.shoreninth.rine.setting

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.extra.ExtraCurrency
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import dev.shoreninth.rine.manage.CategoryManageActivity
import dev.shoreninth.rine.manage.MemberManageActivity
import dev.shoreninth.rine.manage.ShopManageActivity
import dev.shoreninth.rine.manage.TagManageActivity
import dev.shoreninth.rine.manage.forBook
import dev.shoreninth.rine.misc.CurrencyManageActivity
import dev.shoreninth.rine.misc.CurrencySupport
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.Choice
import dev.shoreninth.rine.ui.ChoicePanel
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.MenuGlyph
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.showLedgerPicker
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

class BookSettingActivity : LedgerPage() {
    private val settings by lazy { Settings.get(this) }
    private val database by lazy { AppDatabase.get(this) }
    private var counts by mutableStateOf(BookCounts())
    private var currencyName by mutableStateOf("")

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { refresh() }
    }

    @Composable
    override fun Content() {
        val group = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)
        val blue = Color(0xFF2975F4)
        val iris = Color(0xFF7764DF)
        val teal = Color(0xFF0DA38B)
        val coral = Color(0xFFEB704F)
        val slate = Color(0xFF607493)
        val bookId = settings.currentBookId
        Page(getString(R.string.setting_book)) {
            item {
                SmallTitle("类别管理")
                LedgerCard(group) {
                    Entry("支出", R.drawable.ic_ui_expense, coral, counts.categories[0]) { openCategory(0) }
                    Entry("收入", R.drawable.ic_ui_income, teal, counts.categories[1]) { openCategory(1) }
                    Entry("转账", R.drawable.ic_ui_swap, blue, counts.categories[2]) { openCategory(2) }
                    Entry("借贷", R.drawable.ic_ui_loan, iris, counts.categories[3]) { openCategory(3) }
                    Entry("系统", R.drawable.ic_ui_grid, slate, counts.categories[4]) { openCategory(4) }
                }
            }
            if (settings.showTag || settings.showMember || settings.showShop) {
                item {
                    SmallTitle("记账信息")
                    LedgerCard(group) {
                        if (settings.showTag) Entry("标签", R.drawable.ic_ui_tag, iris, counts.tags) {
                            startActivity(TagManageActivity.create(this@BookSettingActivity, bookId))
                        }
                        if (settings.showMember) Entry("角色", R.drawable.ic_member_outline, blue, counts.members) {
                            startActivity(MemberManageActivity.create(this@BookSettingActivity, bookId))
                        }
                        if (settings.showShop) Entry("商家", R.drawable.ic_ui_store, teal, counts.shops) {
                            startActivity(ShopManageActivity.create(this@BookSettingActivity, bookId))
                        }
                    }
                }
            }
            item {
                SmallTitle("账本币种")
                LedgerCard(group) {
                    Entry("本位币", R.drawable.ic_ui_coin, coral, currencyName, ::pickBaseCurrency)
                }
            }
        }
    }

    @Composable
    private fun Entry(title: String, icon: Int, accent: Color, value: String, onClick: () -> Unit) {
        ArrowPreference(title = title, startAction = { MenuGlyph(icon, accent) }, endActions = {
            Text(value, Modifier.widthIn(max = 150.dp).padding(end = 6.dp), fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }, onClick = onClick)
    }

    private fun openCategory(type: Int) {
        startActivity(CategoryManageActivity.create(this, type, settings.currentBookId))
    }

    private data class BookCounts(
        val categories: List<String> = List(5) { "" },
        val tags: String = "",
        val members: String = "",
        val shops: String = ""
    )

    private suspend fun refresh() {
        val bookId = settings.currentBookId
        // 每类使用对应管理页的账本过滤条件，兼容早期未分账本的数据。
        val categories = database.categoryDao().all().groupBy { it.detailType }
        counts = BookCounts(
            categories = List(5) { type ->
                categories[type].orEmpty().forBook(bookId) { it.bookId }.size.toString()
            },
            tags = database.tagDao().all().count { it.bookId == bookId || it.bookId == 0L }.toString(),
            members = database.memberDao().all().forBook(bookId) { it.bookId }.size.toString(),
            shops = database.shopDao().all().count { it.bookId == bookId || it.bookId == 0L }.toString()
        )
        val book = database.accountBookDao().find(bookId)
        currencyName = ExtraCurrencyTable.load(database, settings).nameOf(book?.currency ?: 0)
    }

    private fun pickBaseCurrency() {
        if (!settings.showCurrency) {
            SettingNav.toast(this, getString(R.string.home_currency_no_open_tip))
            return
        }
        val bookId = settings.currentBookId
        lifecycleScope.launch {
            CurrencySupport.ensureSeed(database, settings)
            val book = database.accountBookDao().find(bookId) ?: return@launch
            val table = ExtraCurrencyTable.load(database, settings)
            val enabled = database.currencyDao().all()
                .filter { it.use && !it.isDelete }
                .sortedBy { it.order }
            val rows = LinkedHashMap<Int, ExtraCurrency>()
            val base = table.entity(book.currency)
            rows[base.id] = base
            if (base.id != ExtraCurrencyTable.RMB.id) rows[ExtraCurrencyTable.RMB.id] = ExtraCurrencyTable.RMB
            enabled.forEach { entity ->
                val currency = ExtraCurrency(entity.id.toInt(), entity.name, entity.code, entity.rate)
                if (!rows.containsKey(currency.id)) rows[currency.id] = currency
            }
            val choices = rows.values.map { Choice(it.id.toLong(), it.name + " " + it.code) }
            showLedgerPicker { close ->
                ChoicePanel("本位币", choices, listOf(book.currency.toLong()), close,
                    onManage = { CurrencyManageActivity.start(this@BookSettingActivity) }) { ids, _ ->
                    val chosen = ids.single().toInt()
                    if (chosen != book.currency) {
                        lifecycleScope.launch {
                            val entity = database.accountBookDao().find(bookId)
                            if (entity != null) {
                                entity.currency = chosen
                                database.accountBookDao().update(entity)
                            }
                            currencyName = table.nameOf(chosen)
                        }
                    }
                }
            }
        }
    }
}
