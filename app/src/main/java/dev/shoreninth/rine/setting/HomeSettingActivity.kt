package dev.shoreninth.rine.setting

import android.app.Activity
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.UiUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.databinding.HomeOrderItemBinding
import dev.shoreninth.rine.databinding.SettingHomeDataActivityBinding
import dev.shoreninth.rine.extra.BookCoverActivity
import dev.shoreninth.rine.extra.ExtraBookCover
import dev.shoreninth.rine.main.home.BookDataConfig
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 自定义首页（原版 com.cxincx.xxjz.setting.HomeDataSettingActivity，布局 setting_home_data_activity.xml）。
 *
 * 原版 initView：
 * - 封面（点封面进 BookCoverActivity 选图，回传 result 写入账本 icon）、封面文字浅/深（写账本 useCount 0/1）；
 * - 三栏口径（layout1/2/3 点开条目列表选，标题同步 tvTitle1..3）；
 * - 最近明细数量 4/5/6 条、首页下拉操作、显示快捷入口、显示预算 / 隐藏「更多预算」、点击封面切换账本；
 * - 卡片顺序：长按拖动排序，退出时保存；
 * - 预算功能关闭时隐藏两个预算开关，账本功能关闭时隐藏「点击封面切换账本」。
 */
class HomeSettingActivity : XxSettingActivity() {

    private lateinit var binding: SettingHomeDataActivityBinding
    private lateinit var adapter: OrderAdapter
    private val settings by lazy { Settings.get(this) }
    private val database by lazy { AppDatabase.get(this) }

    /** 当前账本 dataConfig（h1/h2/h3 按账本独立，原版 ConfigEntity.DataConfig）。 */
    private var dataConfig: BookDataConfig = BookDataConfig()

    /** dataConfig 是否已从数据库读出；未读出前禁止改栏位，避免用默认值覆盖已保存配置。 */
    private var dataConfigReady = false

    override fun initContentView() {
        binding = SettingHomeDataActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        toolbar.title = getString(R.string.setting_home_data)

        setupPreview()
        setupCover()
        setupColumns()
        setupList()

        val countNames = arrayOf("4条", "5条", "6条")
        binding.tvDetailCount.setText(countNames[(settings.homeDetailCount - 4).coerceIn(0, 2)])
        // 原版 k0 case 1 -> dialog.d.q：PopupMenu 贴在「4条」上，不是对话框
        binding.tvDetailCount.setOnClickListener { view ->
            SettingNav.popup(view, countNames, 5) { which ->
                settings.homeDetailCount = which + 4
                binding.tvDetailCount.setText(countNames[which])
            }
        }

        binding.switchQuickEntry.setCheckedWithoutAnim(settings.homeShowQuickEntry)
        binding.switchQuickEntry.setOnCheckedChangeListener { _, checked ->
            settings.homeShowQuickEntry = checked
        }

        // 预算功能关闭时整行隐藏（原版 x9.d.v()）
        if (!settings.showBudget) {
            binding.switchBudgetItem.visibility = View.GONE
            binding.switchBudgetHideMore.visibility = View.GONE
        } else {
            binding.switchBudgetItem.setCheckedWithoutAnim(settings.homeBudgetItem)
            binding.switchBudgetItem.setOnCheckedChangeListener { _, checked ->
                settings.homeBudgetItem = checked
                binding.switchBudgetHideMore.visibility = if (checked) View.VISIBLE else View.GONE
            }
            binding.switchBudgetHideMore.visibility =
                if (settings.homeBudgetItem) View.VISIBLE else View.GONE
            binding.switchBudgetHideMore.setCheckedWithoutAnim(settings.homeBudgetHideMore)
            binding.switchBudgetHideMore.setOnCheckedChangeListener { _, checked ->
                settings.homeBudgetHideMore = checked
            }
        }

        // 账本功能关闭时隐藏（原版 x9.d.I）
        if (settings.hideBookBar) {
            binding.switchEnterBook.visibility = View.GONE
        } else {
            binding.switchEnterBook.setCheckedWithoutAnim(settings.clickCoverToBook)
            binding.switchEnterBook.setOnCheckedChangeListener { _, checked ->
                settings.clickCoverToBook = checked
            }
        }

        val refreshNames = resources.getStringArray(R.array.setting_refresh)
        binding.tvRefresh.setText(refreshNames[settings.homeRefresh.coerceIn(0, refreshNames.size - 1)])
        // 原版 k0 case 0 -> dialog.d.l：无标题、无「取消」的条目列表
        binding.tvRefresh.setOnClickListener {
            SettingNav.list(this, null, refreshNames) { which ->
                settings.homeRefresh = which
                binding.tvRefresh.setText(refreshNames[which])
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::binding.isInitialized) lifecycleScope.launch { loadBookCover() }
    }

    override fun onBackPressedCompat(): Boolean {
        if (::adapter.isInitialized) adapter.persist()
        return false
    }

    // ---------------- 封面 ----------------

    private suspend fun loadBookCover() {
        // 原版 HomeDataSettingActivity：封面图唯一来源是账本 a3.icon（不再读全局 homeCover）
        val book = database.accountBookDao().find(settings.currentBookId)
        val key = book?.icon?.takeIf { it.isNotEmpty() }
        ExtraBookCover.load(this, key, binding.imgCover)
        ExtraBookCover.load(this, key, binding.imgTop)
        val dark = if (book != null) book.useCount == 1L else settings.coverTextDark
        applyCoverTextColor(dark)
    }

    private fun setupCover() {
        binding.layoutCover.setOnClickListener {
            lifecycleScope.launch {
                val cover = database.accountBookDao().find(settings.currentBookId)?.icon
                BookCoverActivity.start(this@HomeSettingActivity, REQ_COVER, cover)
            }
        }
        // 原版：点行切换封面文字深浅，写账本 useCount 0/1
        binding.layoutCoverText.setOnClickListener {
            lifecycleScope.launch {
                val book = database.accountBookDao().find(settings.currentBookId)
                val dark = if (book != null) book.useCount != 1L else !settings.coverTextDark
                if (book != null) {
                    book.useCount = if (dark) 1L else 0L
                    database.accountBookDao().update(book)
                }
                settings.coverTextDark = dark
                applyCoverTextColor(dark)
            }
        }
    }

    private fun applyCoverTextColor(dark: Boolean) {
        val names = resources.getStringArray(R.array.book_cover_text)
        binding.layoutCoverText.setText(names[if (dark) 1 else 0])
        val contentColor = getColor(
            if (dark) R.color.main_app_bar_text_content2 else R.color.main_app_bar_text_content
        )
        val titleColor = getColor(
            if (dark) R.color.main_app_bar_text_title2 else R.color.main_app_bar_text_title
        )
        binding.tvMonthBalance1.setTextColor(contentColor)
        binding.tvMonthBalance2.setTextColor(contentColor)
        binding.tvMonthIncome.setTextColor(contentColor)
        binding.tvMonthSpeeding.setTextColor(contentColor)
        binding.tvTitle1.setTextColor(titleColor)
        binding.tvTitle2.setTextColor(titleColor)
        binding.tvTitle3.setTextColor(titleColor)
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

    // ---------------- 三栏口径 ----------------

    private fun setupPreview() {
        renderPreview(
            intent.getDoubleExtra("init", 0.0),
            intent.getDoubleExtra("init2", 0.0),
            intent.getDoubleExtra("init3", 0.0)
        )
        // P0-3：三栏口径按当前账本 dataConfig（原版 ConfigEntity.DataConfig，缺省从旧全局设置迁移）
        lifecycleScope.launch {
            dataConfig = BookDataConfig.load(database, settings.currentBookId, settings)
            dataConfigReady = true
            refreshColumnText()
        }
    }

    private fun renderPreview(balance: Double, income: Double, expense: Double) {
        // 原版 HomeDataSettingActivity.updateView 用 utils.b.e：结余/收入/支出全部千分位
        val text = AmountUtils.grouped(balance)
        val dot = text.lastIndexOf('.')
        binding.tvMonthBalance1.text = text.substring(0, dot)
        binding.tvMonthBalance2.text = text.substring(dot)
        binding.tvMonthIncome.text = AmountUtils.grouped(income)
        binding.tvMonthSpeeding.text = AmountUtils.grouped(expense)
    }

    private fun refreshColumnText() {
        // 原版 HomeFragment.updateMonthInfo 用 DataConfig.getH1Name()/getH2Name()/getH3Name()
        val c1 = SettingOptions.homeColumnName(dataConfig.h1)
        val c2 = SettingOptions.homeColumnName(dataConfig.h2)
        val c3 = SettingOptions.homeColumnName(dataConfig.h3)
        binding.tvTitle1.text = c1
        binding.tvTitle2.text = c2
        binding.tvTitle3.text = c3
        binding.layout1.setText(c1)
        binding.layout2.setText(c2)
        binding.layout3.setText(c3)
    }

    private fun setupColumns() {
        binding.layout1.setOnClickListener { pickColumn(1) }
        binding.layout2.setOnClickListener { pickColumn(2) }
        binding.layout3.setOnClickListener { pickColumn(3) }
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
                refreshColumnText()
            }
        }
    }

    // ---------------- 卡片顺序 ----------------

    private fun setupList() {
        adapter = OrderAdapter(this)
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.isNestedScrollingEnabled = false
        binding.rvList.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(
                outRect: Rect,
                view: View,
                parent: RecyclerView,
                state: RecyclerView.State
            ) {
                outRect.bottom = UiUtils.dp(this@HomeSettingActivity, 8f)
            }
        })
        binding.rvList.adapter = adapter
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun isLongPressDragEnabled(): Boolean = true

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                if (from == to) return false
                adapter.move(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                // 松手后把整份卡片顺序落库
                adapter.persist()
            }
        }).attachToRecyclerView(binding.rvList)
    }

    private class OrderAdapter(private val host: HomeSettingActivity) :
        RecyclerView.Adapter<OrderAdapter.Holder>() {

        val items: MutableList<Int> = SettingOptions.parseHomeOrder(Settings.get(host).homeOrder)

        class Holder(val itemBinding: HomeOrderItemBinding) :
            RecyclerView.ViewHolder(itemBinding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(HomeOrderItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.itemBinding.tvName.text =
                SettingOptions.homeOrderName(host, items[position])
        }

        fun move(from: Int, to: Int) {
            if (from == to) return
            if (from < 0 || to < 0 || from >= items.size || to >= items.size) return
            val value = items.removeAt(from)
            items.add(to, value)
            notifyItemMoved(from, to)
        }

        fun persist() {
            Settings.get(host).homeOrder = SettingOptions.joinHomeOrder(items)
        }
    }

    companion object {
        private const val REQ_COVER = 0
    }
}
