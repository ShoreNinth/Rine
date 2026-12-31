package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.chooseOne
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.BudgetPeriod
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.core.widget.WidgetUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.MainSearchFilterActivityBinding
import dev.shoreninth.rine.databinding.SearchCommonFilterItemBinding
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * 高级筛选（原版 detail/search/SearchFilterActivity，布局 main_search_filter_activity.xml）。
 *
 * 入口：明细列表 / 日历 / 报表 / 应收应付 / 对账页的「筛选」按钮。
 * 出参（RESULT_OK）：RESULT_FILTER（DetailFilter 的 JSON），调用方用 DetailFilter.fromJson 还原后，
 * 按条件自行过滤明细（也可直接用 DetailFilter.filter(list)）。
 *
 * 与原版一致的行为：
 * - 快捷日期芯片（今天/本周/本月/本年/近 7~365 天/全部）；
 * - 起止日期、金额区间、类别/账户/标签/角色/商家/币种/账本/来源/报销/预算/收付状态等维度；
 * - 其它芯片：有图片 / 有退款 / 有优惠 / 不计入收支 / 待报销 / 已报销；
 * - 「重置」清空全部条件；菜单「存为常用」把当前条件存成方案（底部横向列表可点用/长按删）。
 *
 * 三个此前「有 UI 无实现」的维度已落地（0.0.69）：对账状态按 refundAccountId == -100 判定，
 * 地理位置 / 关联按「有 / 无」过滤（明细只存 locationId / linkId，没有可搜索的文本）。
 */
class SearchFilterActivity : XxActivity() {

    private lateinit var binding: MainSearchFilterActivityBinding
    private lateinit var commonAdapter: CommonFilterAdapter

    private var filter = DetailFilter()
    private var from: Int = FROM_SEARCH
    private var detailTypeMode: Int = 0

    private val prefs by lazy { ExtraPrefs(this) }
    private val settings by lazy { Settings.get(this) }

    private var savedFilters = mutableListOf<SavedFilter>()

    private var typeNames: Map<Long, String> = emptyMap()
    private var accountNames: Map<Long, String> = emptyMap()
    private var tagNames: Map<Long, String> = emptyMap()
    private var memberNames: Map<Long, String> = emptyMap()
    private var shopNames: Map<Long, String> = emptyMap()
    private var bookNames: Map<Long, String> = emptyMap()
    private var currencyNames: Map<Long, String> = emptyMap()

    override fun getAppBarLiftTargetView(view: View?): View? = binding.scrollView

    override fun initContentView() {
        binding = MainSearchFilterActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        from = intent.getIntExtra(EXTRA_FROM, FROM_SEARCH)
        detailTypeMode = intent.getIntExtra(EXTRA_MODE, 0)
        filter = DetailFilter.fromJson(intent.getStringExtra(EXTRA_FILTER)) ?: DetailFilter()
        savedFilters = SavedFilter.listFromJson(prefs.commonFilters)

        toolbar.title = getString(R.string.search_filter)
        toolbar.inflateMenu(R.menu.activity_menu_filter)
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_save) {
                saveCommonFilter()
                true
            } else {
                false
            }
        }

        bindClicks()
        setupCommonList()
        applyTabVisibility()
        updateView()
        loadNames()
    }

    // ---------------- 点击绑定 ----------------

    private fun bindClicks() {
        binding.tvAmountStart.setOnClickListener { pickAmount(true) }
        binding.tvAmountEnd.setOnClickListener { pickAmount(false) }
        binding.tvDateStart.setOnClickListener { pickDate(true) }
        binding.tvDateEnd.setOnClickListener { pickDate(false) }

        binding.tvAll.setOnClickListener { clearDate() }
        binding.tv1.setOnClickListener { applyRecentDays(0) }
        binding.tv7.setOnClickListener { applyRecentDays(7) }
        binding.tv30.setOnClickListener { applyRecentDays(30) }
        binding.tv90.setOnClickListener { applyRecentDays(90) }
        binding.tv180.setOnClickListener { applyRecentDays(180) }
        binding.tv365.setOnClickListener { applyRecentDays(365) }
        binding.tvWeek.setOnClickListener { applyWeek() }
        binding.tvMonth.setOnClickListener { applyMonth() }
        binding.tvYear.setOnClickListener { applyYear() }

        binding.tvBook.setOnClickListener {
            pickIds(SearchFilterSelectActivity.KIND_BOOK, filter.bookIds, REQUEST_BOOK)
        }
        binding.tvType.setOnClickListener {
            pickIds(SearchFilterSelectActivity.KIND_TYPE, filter.typeIds, REQUEST_TYPE)
        }
        binding.tvAccount.setOnClickListener {
            pickIds(SearchFilterSelectActivity.KIND_ACCOUNT, filter.accountIds, REQUEST_ACCOUNT)
        }
        binding.tvTag.setOnClickListener {
            pickIds(SearchFilterSelectActivity.KIND_TAG, filter.tagIds, REQUEST_TAG)
        }
        binding.tvMember.setOnClickListener {
            pickIds(SearchFilterSelectActivity.KIND_MEMBER, filter.memberIds, REQUEST_MEMBER)
        }
        binding.tvShop.setOnClickListener {
            pickIds(SearchFilterSelectActivity.KIND_SHOP, filter.shopIds, REQUEST_SHOP)
        }
        binding.tvCurrency.setOnClickListener {
            pickIds(
                SearchFilterSelectActivity.KIND_CURRENCY,
                filter.currencyIds?.toLongArrayOrNull(),
                REQUEST_CURRENCY
            )
        }
        binding.tvFrom.setOnClickListener {
            pickIds(
                SearchFilterSelectActivity.KIND_FROM,
                filter.froms?.toLongArrayOrNull(),
                REQUEST_FROM
            )
        }
        binding.tvBx.setOnClickListener {
            pickIds(SearchFilterSelectActivity.KIND_BX, filter.bx?.toLongArrayOrNull(), REQUEST_BX)
        }
        binding.tvBudget.setOnClickListener {
            pickIds(
                SearchFilterSelectActivity.KIND_BUDGET,
                filter.budgetFlags?.toLongArrayOrNull(),
                REQUEST_BUDGET
            )
        }
        binding.tvPre.setOnClickListener {
            pickIds(
                SearchFilterSelectActivity.KIND_PRE,
                filter.preFlags?.toLongArrayOrNull(),
                REQUEST_PRE
            )
        }
        binding.tvCheck.setOnClickListener {
            pickIds(
                SearchFilterSelectActivity.KIND_CHECK,
                filter.checkFlags?.toLongArrayOrNull(),
                REQUEST_CHECK
            )
        }

        binding.tvRemark.setOnClickListener {
            extraInputText(
                this,
                getString(R.string.auto_widget_remark),
                filter.remark,
                getString(R.string.detail_filter_remark_hint)
            ) { text ->
                filter.remark = text
                updateView()
            }
        }
        // 地理位置 / 关联：明细只存 locationId / linkId，没有可搜索的文本，
        // 因此这里改成「有 / 无」两选（原版按地址文本模糊匹配，本工程无该文本）
        binding.tvAddress.setOnClickListener {
            pickHasNone(
                getString(R.string.detail_filter_location),
                filter.address
            ) { value ->
                filter.address = value
                updateView()
            }
        }
        binding.tvLink.setOnClickListener {
            pickHasNone(
                getString(R.string.detail_link_name),
                filter.link
            ) { value ->
                filter.link = value
                updateView()
            }
        }

        binding.chipImage.setOnClickListener {
            filter.image = !filter.image
            updateView()
        }
        binding.chipRefund.setOnClickListener {
            filter.refund = !filter.refund
            updateView()
        }
        binding.chipPreferential.setOnClickListener {
            filter.preferential = !filter.preferential
            updateView()
        }
        binding.chipInclude.setOnClickListener {
            filter.include = !filter.include
            updateView()
        }
        binding.chipBxWait.setOnClickListener { toggleBx(DetailEntity.BX_WAIT) }
        binding.chipBxFinish.setOnClickListener { toggleBx(DetailEntity.BX_FINISH) }

        binding.btnRollback.setOnClickListener {
            filter.reset()
            updateView()
        }
        binding.btnSave.setOnClickListener { submit() }
    }

    private fun pickIds(kind: Int, selected: LongArray?, requestCode: Int) {
        SearchFilterSelectActivity.startForResult(
            this,
            kind,
            selected,
            detailTypeMode,
            requestCode
        )
    }

    // ---------------- 日期 / 金额 ----------------

    private fun pickDate(isStart: Boolean) {
        val initial = if (isStart) filter.dateStart else filter.dateEnd
        extraPickDate(this, initial) { value ->
            if (isStart) {
                filter.dateStart = value
                if (filter.dateEnd in 1L until value) filter.dateEnd = value
            } else {
                filter.dateEnd = value
                if (filter.dateStart in 1L until value) filter.dateStart = value
            }
            updateView()
        }
    }

    private fun pickAmount(isMin: Boolean) {
        val initial = if (isMin) filter.amountMin else filter.amountMax
        extraInputAmount(
            this,
            getString(R.string.detail_filter_amount),
            Math.max(0.0, initial),
            false
        ) { value ->
            if (isMin) filter.amountMin = value else filter.amountMax = value
            updateView()
        }
    }

    /** 快捷日期：days = 0 表示今天。 */
    private fun applyRecentDays(days: Int) {
        val todayStart = DateUtils.dayStart(System.currentTimeMillis())
        val start = if (days <= 0) todayStart else todayStart - (days - 1) * DAY
        filter.dateStart = start
        filter.dateEnd = todayStart
        updateView()
    }

    private fun applyWeek() {
        val now = DateUtils.dayStart(System.currentTimeMillis())
        val start = BudgetPeriod.startOfWeek(now, settings.weekStartDay)
        filter.dateStart = start
        filter.dateEnd = start + 7 * DAY - DAY
        updateView()
    }

    private fun applyMonth() {
        val cal = Calendar.getInstance()
        val range = DateUtils.monthRange(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            settings.monthStartDay
        )
        filter.dateStart = range.first
        filter.dateEnd = range.second - DAY
        updateView()
    }

    private fun applyYear() {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        cal.clear()
        cal.set(year, Calendar.JANUARY, 1, 0, 0, 0)
        val start = cal.timeInMillis
        cal.add(Calendar.YEAR, 1)
        filter.dateStart = start
        filter.dateEnd = cal.timeInMillis - DAY
        updateView()
    }

    private fun clearDate() {
        filter.dateStart = 0L
        filter.dateEnd = 0L
        updateView()
    }

    // ---------------- 报销芯片 ----------------

    private fun toggleBx(value: Int) {
        val current = filter.bx?.toMutableList() ?: mutableListOf()
        if (current.contains(value)) current.remove(value) else current.add(value)
        filter.bx = if (current.isEmpty()) null else current.toIntArray()
        updateView()
    }

    // ---------------- 名称缓存（维度显示文案） ----------------

    private fun loadNames() {
        lifecycleScope.launch {
            val db = AppDatabase.get(this@SearchFilterActivity)
            typeNames = db.subCategoryDao().all().associate { it.id to it.name } +
                db.categoryDao().all().associate { it.id to it.name }
            accountNames = db.accountDao().all().associate { it.id to it.name }
            tagNames = db.tagDao().all().associate { it.id to it.name }
            memberNames = db.memberDao().all().associate { it.id to it.name }
            shopNames = db.shopDao().all().associate { it.id to it.name }
            bookNames = db.accountBookDao().all().associate { it.id to it.name }
            currencyNames = db.currencyDao().all().associate { it.id.toLong() to it.name }
                .plus(BASE_CURRENCY_NAME_KEY to BASE_CURRENCY_NAME)
            updateView()
        }
    }

    // ---------------- 界面刷新 ----------------

    private fun updateView() {
        val variant = WidgetUtils.colorOnSurfaceVariant(this)
        val active = WidgetUtils.colorPrimary(this)

        if (filter.dateStart > 0L) {
            binding.tvDateStart.setText(detailDateText(filter.dateStart))
            binding.tvDateStart.setTextColor(active)
        } else {
            binding.tvDateStart.setText(R.string.date_picker_date_start)
            binding.tvDateStart.setTextColor(variant)
        }
        if (filter.dateEnd > 0L) {
            binding.tvDateEnd.setText(detailDateText(filter.dateEnd))
            binding.tvDateEnd.setTextColor(active)
        } else {
            binding.tvDateEnd.setText(R.string.date_picker_date_end)
            binding.tvDateEnd.setTextColor(variant)
        }

        if (filter.amountMin >= 0.0) {
            binding.tvAmountStart.setText(AmountUtils.plain(filter.amountMin))
            binding.tvAmountStart.setTextColor(active)
        } else {
            binding.tvAmountStart.setText(R.string.detail_filter_min_amount)
            binding.tvAmountStart.setTextColor(variant)
        }
        if (filter.amountMax >= 0.0) {
            binding.tvAmountEnd.setText(AmountUtils.plain(filter.amountMax))
            binding.tvAmountEnd.setTextColor(active)
        } else {
            binding.tvAmountEnd.setText(R.string.detail_filter_max_amount)
            binding.tvAmountEnd.setTextColor(variant)
        }

        binding.tvBook.setText(namesOf(filter.bookIds, bookNames))
        binding.tvType.setText(namesOf(filter.typeIds, typeNames))
        binding.tvAccount.setText(namesOf(filter.accountIds, accountNames))
        binding.tvTag.setText(namesOf(filter.tagIds, tagNames))
        binding.tvMember.setText(namesOf(filter.memberIds, memberNames))
        binding.tvShop.setText(namesOf(filter.shopIds, shopNames))
        binding.tvCurrency.setText(namesOf(filter.currencyIds?.toLongArrayOrNull(), currencyNames))
        binding.tvFrom.setText(labelsOf(filter.froms?.toLongArrayOrNull(), FROM_LABELS))
        binding.tvBx.setText(labelsOf(filter.bx?.toLongArrayOrNull(), bxLabels()))
        binding.tvBudget.setText(labelsOf(filter.budgetFlags?.toLongArrayOrNull(), budgetLabels()))
        binding.tvPre.setText(labelsOf(filter.preFlags?.toLongArrayOrNull(), preLabels()))
        binding.tvCheck.setText(labelsOf(filter.checkFlags?.toLongArrayOrNull(), checkLabels()))
        binding.tvRemark.setText(if (filter.remark.isBlank()) "" else filter.remark)
        binding.tvAddress.setText(if (filter.address.isBlank()) "" else filter.address)
        binding.tvLink.setText(if (filter.link.isBlank()) "" else filter.link)

        binding.chipImage.isChecked = filter.image
        binding.chipRefund.isChecked = filter.refund
        binding.chipPreferential.isChecked = filter.preferential
        binding.chipInclude.isChecked = filter.include
        binding.chipBxWait.isChecked = filter.bx?.contains(DetailEntity.BX_WAIT) == true
        binding.chipBxFinish.isChecked = filter.bx?.contains(DetailEntity.BX_FINISH) == true
    }

    private fun detailDateText(time: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = time
        return String.format(
            Locale.getDefault(),
            "%d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    private fun namesOf(ids: LongArray?, names: Map<Long, String>): String {
        if (ids == null || ids.isEmpty()) return getString(R.string.detail_type_all)
        return ids.map { names[it] ?: it.toString() }.joinToString(SEPARATOR)
    }

    private fun labelsOf(ids: LongArray?, labels: Array<Label>): String {
        if (ids == null || ids.isEmpty()) return getString(R.string.detail_type_all)
        return ids.toList().mapNotNull { id -> labels.firstOrNull { it.value == id }?.text }
            .joinToString(SEPARATOR)
    }

    /** 维度固定项（值 + 文案）。 */
    data class Label(val value: Long, val text: String)

    private fun bxLabels(): Array<Label> = arrayOf(
        Label(0L, getString(R.string.bx_none)),
        Label(1L, getString(R.string.bx_wait)),
        Label(2L, getString(R.string.bx_finish))
    )

    private fun budgetLabels(): Array<Label> = arrayOf(
        Label(1L, getString(R.string.budget_include_budget)),
        Label(2L, getString(R.string.budget_not_include))
    )

    private fun preLabels(): Array<Label> = arrayOf(
        Label(1L, PRE_NORMAL),
        Label(2L, getString(R.string.pre_title))
    )

    private fun checkLabels(): Array<Label> = arrayOf(
        Label(1L, getString(R.string.account_reconciliation_checked)),
        Label(2L, getString(R.string.account_reconciliation_uncheck))
    )

    // ---------------- 入口可见性（原版按来源页隐藏部分条件） ----------------

    private fun applyTabVisibility() {
        when (from) {
            FROM_ACCOUNT -> {
                binding.tvAccount.visibility = View.GONE
                binding.tvCheck.visibility = View.GONE
                binding.tvPre.visibility = View.GONE
            }
            FROM_BX -> {
                binding.tvBx.visibility = View.GONE
                binding.chipInclude.visibility = View.GONE
                binding.tvPre.visibility = View.GONE
                binding.tvCheck.visibility = View.GONE
            }
            FROM_PRE_INCOME -> {
                binding.tvBx.visibility = View.GONE
                binding.chipRefund.visibility = View.GONE
                binding.chipPreferential.visibility = View.GONE
                binding.tvPre.visibility = View.GONE
                binding.tvCheck.visibility = View.GONE
            }
            FROM_CHART -> {
                binding.tvBook.visibility = if (settings.showBook) View.GONE else View.VISIBLE
                binding.tvBx.visibility = View.GONE
                binding.layoutDate.visibility = View.GONE
                binding.layoutChipDate.visibility = View.GONE
                binding.chipRefund.visibility = View.GONE
                binding.chipInclude.visibility = View.GONE
                binding.chipBxWait.visibility = View.VISIBLE
                binding.chipBxFinish.visibility = View.VISIBLE
            }
            FROM_CALENDAR -> {
                binding.tvBook.visibility = if (settings.showBook) View.GONE else View.VISIBLE
                binding.layoutDate.visibility = View.GONE
                binding.layoutChipDate.visibility = View.GONE
            }
            else -> binding.tvBook.visibility = if (settings.showBook) View.GONE else View.VISIBLE
        }

        if (!settings.showMember) binding.tvMember.visibility = View.GONE
        if (!settings.showShop) binding.tvShop.visibility = View.GONE
        if (!settings.showTag) binding.tvTag.visibility = View.GONE
        if (!settings.showBudget) binding.tvBudget.visibility = View.GONE
        if (!settings.showCurrency) binding.tvCurrency.visibility = View.GONE
        if (!settings.showPreferential) binding.chipPreferential.visibility = View.GONE

        val anyChip = listOf(
            binding.chipInclude,
            binding.chipImage,
            binding.chipRefund,
            binding.chipPreferential
        ).any { it.visibility == View.VISIBLE }
        binding.cardOther.visibility = if (anyChip) View.VISIBLE else View.GONE
    }

    // ---------------- 常用方案 ----------------

    private fun setupCommonList() {
        commonAdapter = CommonFilterAdapter(
            onClick = { saved ->
                filter = saved.filter.copy()
                updateView()
            },
            onLongClick = { saved -> confirmDelete(saved) }
        )
        binding.rvCommonList.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.rvCommonList.adapter = commonAdapter
        commonAdapter.submit(savedFilters)
    }

    private fun saveCommonFilter() {
        extraInputText(
            this,
            getString(R.string.detail_filter_save_common_title),
            "",
            getString(R.string.detail_filter_save_common_hint)
        ) { name ->
            if (name.isEmpty()) return@extraInputText
            if (savedFilters.any { it.name == name }) {
                extraToast(this, R.string.detail_filter_save_common_error)
                return@extraInputText
            }
            savedFilters.add(SavedFilter(name = name, filter = filter.copy()))
            prefs.commonFilters = SavedFilter.listToJson(savedFilters)
            commonAdapter.submit(savedFilters)
            extraToast(this, R.string.action_save)
        }
    }

    private fun confirmDelete(saved: SavedFilter) {
        extraConfirm(
            this,
            getString(R.string.action_delete),
            getString(R.string.detail_filter_save_delete, saved.name)
        ) {
            savedFilters.removeAll { it.name == saved.name }
            prefs.commonFilters = SavedFilter.listToJson(savedFilters)
            commonAdapter.submit(savedFilters)
        }
    }

    /** 「有 / 无 / 不限」三选弹窗（地理位置、关联这类没有文本可搜的维度）。 */
    private fun pickHasNone(title: String, current: String, onPick: (String) -> Unit) {
        val options = listOf("有", "无", "不限")
        val checked = options.indexOf(current.trim()).takeIf { it >= 0 } ?: 2
        chooseOne(title, options, checked) { onPick(if (it == 2) "" else options[it]) }
    }
    // ---------------- 结果 ----------------

    private fun submit() {
        setResult(Activity.RESULT_OK, Intent().putExtra(RESULT_FILTER, DetailFilter.toJson(filter)))
        finish()
    }

    override fun onBackPressedCompat(): Boolean {
        if (!filter.isEmpty) {
            setResult(
                Activity.RESULT_OK,
                Intent().putExtra(RESULT_FILTER, DetailFilter.toJson(filter))
            )
        }
        return false
    }

    // ---------------- onActivityResult（维度选择页回传） ----------------

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data == null) return
        val ids = data.getLongArrayExtra(SearchFilterSelectActivity.RESULT_IDS)
        val values = if (ids == null || ids.isEmpty()) null else ids
        when (requestCode) {
            REQUEST_TYPE -> filter.typeIds = values
            REQUEST_ACCOUNT -> filter.accountIds = values
            REQUEST_TAG -> filter.tagIds = values
            REQUEST_MEMBER -> filter.memberIds = values
            REQUEST_SHOP -> filter.shopIds = values
            REQUEST_BOOK -> filter.bookIds = values
            REQUEST_CURRENCY -> filter.currencyIds = values?.toIntArrayOrNull()
            REQUEST_FROM -> filter.froms = values?.toIntArrayOrNull()
            REQUEST_BX -> filter.bx = values?.toIntArrayOrNull()
            REQUEST_BUDGET -> filter.budgetFlags = values?.toIntArrayOrNull()
            REQUEST_PRE -> filter.preFlags = values?.toIntArrayOrNull()
            REQUEST_CHECK -> filter.checkFlags = values?.toIntArrayOrNull()
            else -> Unit
        }
        updateView()
    }

    // ---------------- 常用方案列表适配器 ----------------

    private class CommonFilterAdapter(
        private val onClick: (SavedFilter) -> Unit,
        private val onLongClick: (SavedFilter) -> Unit
    ) : RecyclerView.Adapter<CommonFilterAdapter.Holder>() {

        private val items = mutableListOf<SavedFilter>()

        fun submit(list: List<SavedFilter>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(
                SearchCommonFilterItemBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.binding.tvName.text = item.name
            holder.binding.tvName.setOnClickListener { onClick(item) }
            holder.binding.tvName.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }

        class Holder(val binding: SearchCommonFilterItemBinding) :
            RecyclerView.ViewHolder(binding.root)
    }

    companion object {
        /** 明细列表 / 搜索页。 */
        const val FROM_SEARCH = 0

        /** 报销页。 */
        const val FROM_BX = 1

        /** 报表页。 */
        const val FROM_CHART = 2

        /** 账户详情。 */
        const val FROM_ACCOUNT = 3

        /** 应收应付。 */
        const val FROM_PRE_INCOME = 4

        /** 日历视图。 */
        const val FROM_CALENDAR = 5

        private const val EXTRA_FILTER = "init"
        private const val EXTRA_FROM = "init2"
        private const val EXTRA_MODE = "init3"

        /** 出参：筛选条件 JSON（用 DetailFilter.fromJson 还原）。 */
        const val RESULT_FILTER = "result"

        private const val BASE_CURRENCY_NAME_KEY = 0L
        private const val BASE_CURRENCY_NAME = "人民币"
        private const val SEPARATOR = "、"
        private const val PRE_NORMAL = "正常（非应收应付）"

        private const val DAY = 24L * 60L * 60L * 1000L

        private const val REQUEST_TYPE = 0
        private const val REQUEST_ACCOUNT = 1
        private const val REQUEST_MEMBER = 2
        private const val REQUEST_TAG = 3
        private const val REQUEST_BX = 4
        private const val REQUEST_FROM = 5
        private const val REQUEST_BOOK = 6
        private const val REQUEST_CURRENCY = 7
        private const val REQUEST_BUDGET = 8
        private const val REQUEST_SHOP = 9
        private const val REQUEST_PRE = 10
        private const val REQUEST_CHECK = 11

        private val FROM_LABELS: Array<Label> = arrayOf(
            Label(0L, "手动记账"),
            Label(1L, "语音记账"),
            Label(2L, "自动记账"),
            Label(3L, "周期记账"),
            Label(4L, "导入"),
            Label(6L, "模板记账"),
            Label(7L, "余额变更"),
            Label(8L, "快捷记账")
        )

        /** 打开高级筛选并等待结果（原版 create(context, DetailFilterModel[, from])）。 */
        fun create(
            context: Context,
            filter: DetailFilter?,
            from: Int = FROM_SEARCH,
            detailTypeMode: Int = 0
        ): Intent = Intent(context, SearchFilterActivity::class.java)
            .putExtra(EXTRA_FILTER, DetailFilter.toJson(filter))
            .putExtra(EXTRA_FROM, from)
            .putExtra(EXTRA_MODE, detailTypeMode)

        @Suppress("DEPRECATION")
        fun startForResult(
            activity: Activity,
            filter: DetailFilter?,
            requestCode: Int,
            from: Int = FROM_SEARCH,
            detailTypeMode: Int = 0
        ) {
            activity.startActivityForResult(
                create(activity, filter, from, detailTypeMode),
                requestCode
            )
        }

        fun start(context: Context, filter: DetailFilter? = null, from: Int = FROM_SEARCH) {
            val intent = create(context, filter, from)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
