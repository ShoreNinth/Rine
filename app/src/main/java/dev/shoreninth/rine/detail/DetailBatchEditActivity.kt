package dev.shoreninth.rine.detail

import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.chooseMany
import dev.shoreninth.rine.ui.inputLedgerText
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import dev.shoreninth.rine.databinding.DetailBatchEditActivityBinding
import dev.shoreninth.rine.scheme.SchemePickers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 批量编辑（原版 `detail/DetailBatchEditActivity`）。
 *
 * 每一行默认「保持不变」，只有被改过的字段才会写进选中的明细。
 * 原版用 -1 / null 表示未改，这里用可空字段表达，语义一致。
 *
 * 已对齐：币种、转入账户、标签/角色/备注替换模式、退款子明细重排（见 docs/audit/detail.md §18）。
 */
class DetailBatchEditActivity : XxActivity() {

    private lateinit var binding: DetailBatchEditActivityBinding
    private lateinit var db: AppDatabase

    private var detailType: Int = 0
    private var ids: LongArray = longArrayOf()

    private var newDate: Long? = null
    private var newClock: Long? = null
    private var newTypeId: Long? = null
    private var newItemTypeId: Long? = null
    private var newTypeName: String? = null
    private var newItemTypeName: String? = null
    private var newAccountId: Long? = null
    private var newAccount2Id: Long? = null
    private var newCurrencyId: Int? = null
    private var newShopId: Long? = null
    private var newShopName: String? = null
    private var newTagIds: List<Long>? = null
    private var newTagName: String? = null
    private var newMemberIds: List<Long>? = null
    /** 标签/角色：0 不变 / 1 修改（整体设为所选）/ 2 新增（追加）/ 3 替换（把 A 换成 B）。 */
    private var tagMode = 0
    private var memberMode = 0
    private var tagReplaceFromIds: List<Long> = emptyList()
    private var tagReplaceToIds: List<Long> = emptyList()
    private var memberReplaceFromIds: List<Long> = emptyList()
    private var memberReplaceToIds: List<Long> = emptyList()
    private val tagReplaceFromNames = ArrayList<String>()
    private val tagReplaceToNames = ArrayList<String>()
    private val memberReplaceFromNames = ArrayList<String>()
    private val memberReplaceToNames = ArrayList<String>()

    /** 备注：0 不变 / 1 设为 / 2 追加 / 3 替换。 */
    private var remarkMode = 0
    private var remarkValue = ""
    private var remarkFrom = ""

    /** 收支 / 预算 / 报销 / 退款：0 = 保持不变。 */
    private var includeMode = 0
    private var budgetMode = 0
    private var bxMode = 0
    private var refundMode = 0

    override fun initContentView() {
        binding = DetailBatchEditActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        db = AppDatabase.get(this)
        ids = intent.getLongArrayExtra(EXTRA_IDS) ?: longArrayOf()
        detailType = intent.getIntExtra(EXTRA_TYPE, DetailEntity.TYPE_SPEEDING)
        if (ids.isEmpty()) {
            finish()
            return
        }
        setupToolbar(toolbar)
        dev.shoreninth.rine.core.util.InsetsUtils.setNavigationBarPadding(binding.bottomBar)
        toolbar.title = getString(R.string.batch_edit)
        toolbar.setNavigationOnClickListener { finish() }
        val suffix = if (detailType == DetailEntity.TYPE_BORROW) getString(R.string.batch_info_borrow) else ""
        binding.tvTip.setText(getString(R.string.batch_info, ids.size, typeLabel()) + suffix)

        resetUi()
        setupFields()
        binding.btnRollback.setOnClickListener { resetAll() }
        binding.btnSave.setOnClickListener { save() }
    }

    private fun typeLabel(): String = when (detailType) {
        DetailEntity.TYPE_INCOME -> "收入"
        DetailEntity.TYPE_TRANSFER -> "转账"
        DetailEntity.TYPE_BORROW -> "借贷"
        else -> "支出"
    }

    private val noChange: String get() = getString(R.string.batch_no_change)

    private fun resetUi() {
        binding.tvDate.setText(noChange)
        binding.tvTime.setText(noChange)
        binding.tvType.setText(noChange)
        binding.tvAccount.setText(noChange)
        binding.tvTag.setText(noChange)
        binding.tvMember.setText(noChange)
        binding.tvShop.setText(noChange)
        binding.tvRemark.setText(noChange)
        binding.tvInclude.setText(noChange)
        binding.tvBudget.setText(noChange)
        binding.tvBx.setText(noChange)
        binding.tvRefund.setText(noChange)
        binding.layoutRemarkReplace.visibility = View.GONE
        binding.layoutMemberReplace.visibility = View.GONE
        binding.layoutTagReplace.visibility = View.GONE

        // 原版 DetailBatchEditActivity：借贷（type=3）隐藏分类/账户行；账户标题按类型切换
        binding.tvType.visibility =
            if (detailType == DetailEntity.TYPE_BORROW) View.GONE else View.VISIBLE
        binding.tvAccount.visibility =
            if (detailType == DetailEntity.TYPE_BORROW) View.GONE else View.VISIBLE
        binding.tvAccount.setTitle(
            if (detailType == DetailEntity.TYPE_SPEEDING || detailType == DetailEntity.TYPE_INCOME ||
                detailType == DetailEntity.TYPE_SYSTEM
            ) R.string.auto_widget_account else R.string.batch_account
        )
        // 原版 updateAccount2()：仅转账（detailType == 2）显示「转入账户」。
        binding.tvAccount2.visibility =
            if (detailType == DetailEntity.TYPE_TRANSFER) View.VISIBLE else View.GONE

        val expense = detailType == DetailEntity.TYPE_SPEEDING
        val incomeOrExpense = expense || detailType == DetailEntity.TYPE_INCOME
        // 原版 updateBx()/updateRefund()：仅支出（detailType == 0）。
        binding.tvBx.visibility = if (expense) View.VISIBLE else View.GONE
        binding.tvRefund.visibility = if (expense) View.VISIBLE else View.GONE
        // 原版 updateBudget()/updateIncludeSpeeding()：支出与收入。
        binding.tvBudget.visibility = if (incomeOrExpense) View.VISIBLE else View.GONE
        binding.tvInclude.visibility = if (incomeOrExpense) View.VISIBLE else View.GONE
        // 原版 updateMember()/updateShop()：DetailEntity.w(type) = 0/1/4。
        val memberOrShop = detailType == DetailEntity.TYPE_SPEEDING ||
            detailType == DetailEntity.TYPE_INCOME || detailType == DetailEntity.TYPE_SYSTEM
        binding.tvMember.visibility = if (memberOrShop) View.VISIBLE else View.GONE
        binding.tvShop.visibility = if (memberOrShop) View.VISIBLE else View.GONE
        binding.tvTag.visibility = View.VISIBLE
        binding.tvCurrency.visibility = View.VISIBLE

        // 原版 updateAll() 末尾的二次隐藏：按功能开关再关掉对应行。
        // x9.d.O = hide_currency、x9.d.v() = hide_budget、x9.d.L/K/M = hide_shop/member/tag。
        val settings = Settings.get(this)
        if (settings.hideCurrency) binding.tvCurrency.visibility = View.GONE
        if (!settings.showBudget) binding.tvBudget.visibility = View.GONE
        if (settings.hideShop) binding.tvShop.visibility = View.GONE
        if (settings.hideMember) binding.tvMember.visibility = View.GONE
        if (settings.hideTag) binding.tvTag.visibility = View.GONE
    }

    private fun resetAll() {
        newDate = null
        newClock = null
        newTypeId = null
        newItemTypeId = null
        newTypeName = null
        newItemTypeName = null
        newAccountId = null
        newAccount2Id = null
        newCurrencyId = null
        newShopId = null
        newShopName = null
        newTagIds = null
        newTagName = null
        newMemberIds = null
        tagMode = 0
        memberMode = 0
        tagReplaceFromIds = emptyList()
        tagReplaceToIds = emptyList()
        memberReplaceFromIds = emptyList()
        memberReplaceToIds = emptyList()
        tagReplaceFromNames.clear()
        tagReplaceToNames.clear()
        memberReplaceFromNames.clear()
        memberReplaceToNames.clear()
        remarkMode = 0
        remarkValue = ""
        remarkFrom = ""
        includeMode = 0
        budgetMode = 0
        bxMode = 0
        refundMode = 0
        resetUi()
    }

    // ---------------- 各字段选择 ----------------

    private fun setupFields() {
        binding.tvDate.setOnClickListener {
            val base = newDate?.takeIf { it > 0 } ?: System.currentTimeMillis()
            dev.shoreninth.rine.bx.BxUi.pickDate(this, base) { picked ->
                newDate = picked
                binding.tvDate.setText(
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(picked))
                )
            }
        }

        binding.tvTime.setOnClickListener {
            val base = newClock?.takeIf { it > 0 } ?: System.currentTimeMillis()
            dev.shoreninth.rine.bx.BxUi.pickTime(this, base) { picked ->
                newClock = picked
                val cal = Calendar.getInstance().apply { timeInMillis = picked }
                binding.tvTime.setText(
                    String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                )
            }
        }

        binding.tvType.setOnClickListener {
            lifecycleScope.launch {
                val picks = SchemePickers.types(this@DetailBatchEditActivity, detailType)
                if (picks.isEmpty()) return@launch
                chooseOne("选择分类", picks.map { it.title }, -1) { which ->
                    val pick = picks[which]
                    newTypeId = pick.typeId
                    newItemTypeId = pick.itemTypeId
                    newTypeName = pick.typeName
                    newItemTypeName = pick.itemTypeName
                    binding.tvType.setText(pick.title)
                }
            }
        }

        binding.tvAccount.setOnClickListener {
            lifecycleScope.launch {
                val accounts = SchemePickers.accounts(this@DetailBatchEditActivity, detailType)
                if (accounts.isEmpty()) return@launch
                chooseOne("选择账户", accounts.map { it.name }, -1) { which ->
                    newAccountId = accounts[which].id
                    binding.tvAccount.setText(accounts[which].name)
                }
            }
        }

        binding.tvAccount2.setOnClickListener {
            lifecycleScope.launch {
                val accounts = SchemePickers.accounts(this@DetailBatchEditActivity, detailType)
                if (accounts.isEmpty()) return@launch
                chooseOne("选择转入账户", accounts.map { it.name }, -1) { which ->
                    newAccount2Id = accounts[which].id
                    binding.tvAccount2.setText(accounts[which].name)
                }
            }
        }

        binding.tvCurrency.setOnClickListener {
            lifecycleScope.launch {
                val currencies = SchemePickers.currencies(this@DetailBatchEditActivity)
                if (currencies.isEmpty()) return@launch
                chooseOne("选择币种", currencies.map { it.name }, -1) { which ->
                    newCurrencyId = currencies[which].id.toInt()
                    binding.tvCurrency.setText(currencies[which].name)
                }
            }
        }

        binding.tvTag.setOnClickListener { showTagModeDialog() }
        binding.tvTagReplace1.setOnClickListener { pickTagReplace(true) }
        binding.tvTagReplace2.setOnClickListener { pickTagReplace(false) }

        binding.tvMember.setOnClickListener { showMemberModeDialog() }
        binding.tvMemberReplace1.setOnClickListener { pickMemberReplace(true) }
        binding.tvMemberReplace2.setOnClickListener { pickMemberReplace(false) }

        binding.tvShop.setOnClickListener {
            lifecycleScope.launch {
                val shops = SchemePickers.shops(this@DetailBatchEditActivity)
                val names = ArrayList<CharSequence>()
                names.add(getString(R.string.detail_shop_none))
                shops.forEach { names.add(it.name) }
                chooseOne("选择商家", names, -1) { which ->
                    if (which == 0) {
                        newShopId = 0L
                        newShopName = null
                        binding.tvShop.setText(getString(R.string.detail_shop_none))
                    } else {
                        newShopId = shops[which - 1].id
                        newShopName = shops[which - 1].name
                        binding.tvShop.setText(shops[which - 1].name)
                    }
                }
            }
        }

        binding.tvRemark.setOnClickListener { pickRemarkMode() }

        binding.tvInclude.setOnClickListener {
            val items = resources.getStringArray(R.array.batch_include_items)
            chooseOne("是否计入收支", items.toList(), -1) { which ->
                includeMode = which
                binding.tvInclude.setText(items[which])
            }
        }

        binding.tvBudget.setOnClickListener {
            val items = resources.getStringArray(R.array.batch_budget_items)
            chooseOne("是否计入预算", items.toList(), -1) { which ->
                budgetMode = which
                binding.tvBudget.setText(items[which])
            }
        }

        binding.tvBx.setOnClickListener {
            val items = resources.getStringArray(R.array.batch_bx_items)
            chooseOne("报销状态", items.toList(), -1) { which ->
                bxMode = which
                binding.tvBx.setText(items[which])
            }
        }

        binding.tvRefund.setOnClickListener {
            val items = resources.getStringArray(R.array.batch_refund_items)
            chooseOne("退款状态", items.toList(), -1) { which ->
                refundMode = which
                binding.tvRefund.setText(items[which])
            }
        }
    }

    private fun tagTextOf(names: List<String>): String =
        if (names.isEmpty()) getString(R.string.detail_tag_none)
        else names.joinToString(" ") { "#" + it }

    private fun memberTextOf(names: List<String>): String = names.joinToString("，")

    /** 原版 arrays.xml batch_tag = 新增/修改/替换 标签。 */
    private fun showTagModeDialog() {
        val items = resources.getStringArray(R.array.batch_tag)
        chooseOne("标签", items.toList(), -1) { which ->
            when (which) {
                0 -> pickTags(2)
                1 -> pickTags(1)
                else -> {
                    tagMode = 3
                    binding.layoutTagReplace.visibility = View.VISIBLE
                    binding.tvTag.setText(R.string.batch_replace)
                    binding.tvTagReplace1.setText(tagReplaceText(true))
                    binding.tvTagReplace2.setText(tagReplaceText(false))
                }
            }
        }
    }

    /** 原版 arrays.xml batch_member = 新增/修改/替换 角色。 */
    private fun showMemberModeDialog() {
        val items = resources.getStringArray(R.array.batch_member)
        chooseOne("角色", items.toList(), -1) { which ->
            when (which) {
                0 -> pickMembers(2)
                1 -> pickMembers(1)
                else -> {
                    memberMode = 3
                    binding.layoutMemberReplace.visibility = View.VISIBLE
                    binding.tvMember.setText(R.string.batch_replace)
                    binding.tvMemberReplace1.setText(memberReplaceText(true))
                    binding.tvMemberReplace2.setText(memberReplaceText(false))
                }
            }
        }
    }

    private fun tagReplaceText(from: Boolean): String {
        val names = if (from) tagReplaceFromNames else tagReplaceToNames
        return if (names.isEmpty()) getString(R.string.no_select) else tagTextOf(names)
    }

    private fun memberReplaceText(from: Boolean): String {
        val names = if (from) memberReplaceFromNames else memberReplaceToNames
        return if (names.isEmpty()) getString(R.string.no_select) else memberTextOf(names)
    }

    private fun pickTags(mode: Int) {
        lifecycleScope.launch {
            val tags = SchemePickers.tags(this@DetailBatchEditActivity)
            if (tags.isEmpty()) return@launch
            val checked = BooleanArray(tags.size) { newTagIds?.contains(tags[it].id) == true }
            chooseMany("选择标签", tags.map { it.name }, checked) { chosen ->
                val selected = tags.filterIndexed { index, _ -> chosen[index] }
                if (selected.isEmpty()) {
                    tagMode = 0
                    newTagIds = null
                    newTagName = null
                    binding.layoutTagReplace.visibility = View.GONE
                    binding.tvTag.setText(noChange)
                    return@chooseMany
                }
                tagMode = mode
                newTagIds = selected.map { it.id }
                newTagName = selected.joinToString(",") { it.name }
                binding.layoutTagReplace.visibility = View.GONE
                val text = tagTextOf(selected.map { it.name })
                // 原版 updateTag()：追加模式加「新增：」前缀。
                binding.tvTag.setText(if (mode == 2) "新增：$text" else text)
            }
        }
    }

    private fun pickMembers(mode: Int) {
        lifecycleScope.launch {
            val members = SchemePickers.members(this@DetailBatchEditActivity)
            if (members.isEmpty()) return@launch
            val checked = BooleanArray(members.size) { newMemberIds?.contains(members[it].id) == true }
            chooseMany("选择角色", members.map { it.name }, checked) { chosen ->
                val selected = members.filterIndexed { index, _ -> chosen[index] }
                if (selected.isEmpty()) {
                    memberMode = 0
                    newMemberIds = null
                    binding.layoutMemberReplace.visibility = View.GONE
                    binding.tvMember.setText(noChange)
                    return@chooseMany
                }
                memberMode = mode
                newMemberIds = selected.map { it.id }
                binding.layoutMemberReplace.visibility = View.GONE
                val text = memberTextOf(selected.map { it.name })
                // 原版 updateMember()：追加模式加「新增：」前缀。
                binding.tvMember.setText(if (mode == 2) "新增：$text" else text)
            }
        }
    }

    private fun pickTagReplace(from: Boolean) {
        lifecycleScope.launch {
            val tags = SchemePickers.tags(this@DetailBatchEditActivity)
            if (tags.isEmpty()) return@launch
            val prefill = if (from) tagReplaceFromIds else tagReplaceToIds
            val checked = BooleanArray(tags.size) { prefill.contains(tags[it].id) }
            chooseMany(if (from) getString(R.string.batch_replace_1) else getString(R.string.batch_replace_2), tags.map { it.name }, checked) { chosen ->
                val selected = tags.filterIndexed { index, _ -> chosen[index] }
                val names = selected.map { it.name }
                if (from) {
                    tagReplaceFromIds = selected.map { it.id }
                    tagReplaceFromNames.clear()
                    tagReplaceFromNames.addAll(names)
                    binding.tvTagReplace1.setText(tagReplaceText(true))
                } else {
                    tagReplaceToIds = selected.map { it.id }
                    tagReplaceToNames.clear()
                    tagReplaceToNames.addAll(names)
                    binding.tvTagReplace2.setText(tagReplaceText(false))
                }
            }
        }
    }

    private fun pickMemberReplace(from: Boolean) {
        lifecycleScope.launch {
            val members = SchemePickers.members(this@DetailBatchEditActivity)
            if (members.isEmpty()) return@launch
            val prefill = if (from) memberReplaceFromIds else memberReplaceToIds
            val checked = BooleanArray(members.size) { prefill.contains(members[it].id) }
            chooseMany(if (from) getString(R.string.batch_replace_1) else getString(R.string.batch_replace_2), members.map { it.name }, checked) { chosen ->
                val selected = members.filterIndexed { index, _ -> chosen[index] }
                val names = selected.map { it.name }
                if (from) {
                    memberReplaceFromIds = selected.map { it.id }
                    memberReplaceFromNames.clear()
                    memberReplaceFromNames.addAll(names)
                    binding.tvMemberReplace1.setText(memberReplaceText(true))
                } else {
                    memberReplaceToIds = selected.map { it.id }
                    memberReplaceToNames.clear()
                    memberReplaceToNames.addAll(names)
                    binding.tvMemberReplace2.setText(memberReplaceText(false))
                }
            }
        }
    }

    private fun pickRemarkMode() {
        val items = arrayOf(noChange, "替换文本", "追加文本", "设为新备注")
        chooseOne("备注", items.toList(), -1) { which ->
            when (which) {
                0 -> {
                    remarkMode = 0
                    binding.layoutRemarkReplace.visibility = View.GONE
                    binding.tvRemark.setText(noChange)
                }
                1 -> askRemarkText { from ->
                    askRemarkText { to ->
                        remarkMode = 3
                        remarkFrom = from
                        remarkValue = to
                        // 原版 updateRemark()：替换模式用 batch_replace + layoutRemarkReplace 两行展示。
                        binding.tvRemark.setText(R.string.batch_replace)
                        binding.layoutRemarkReplace.visibility = View.VISIBLE
                        binding.tvRemarkReplace1.setText(from)
                        binding.tvRemarkReplace2.setText(to)
                    }
                }
                2 -> askRemarkText { text ->
                    remarkMode = 2
                    remarkValue = text
                    binding.layoutRemarkReplace.visibility = View.GONE
                    binding.tvRemark.setText(getString(R.string.batch_remark_add, text))
                }
                else -> askRemarkText { text ->
                    remarkMode = 1
                    remarkValue = text
                    binding.layoutRemarkReplace.visibility = View.GONE
                    binding.tvRemark.setText(text)
                }
            }
        }
    }

    private fun askRemarkText(onDone: (String) -> Unit) {
        inputLedgerText("备注", null, "填写备注", save = onDone)
    }

    // ---------------- 保存 ----------------

    private fun tagNameOf(ids: List<Long>, names: Map<Long, String>): String? =
        ids.mapNotNull { names[it] }.joinToString(",").ifEmpty { null }

    private fun clearMemberAmount(detail: DetailEntity) {
        detail.memberAmount = null
        detail.memberSumAmount = -1.0
    }

    private fun save() {
        lifecycleScope.launch {
            val repository = LedgerRepository(db)
            val currencyTable = runCatching { ExtraCurrencyTable.load(db, Settings.get(this@DetailBatchEditActivity)) }.getOrNull()
            val tagNameMap = runCatching { db.tagDao().all().associate { it.id to it.name } }
                .getOrDefault(emptyMap())
            val memberNameMap = runCatching { db.memberDao().all().associate { it.id to it.name } }
                .getOrDefault(emptyMap())
            val affected = HashSet<Long>()
            var changed = 0
            ids.forEach { id ->
                val detail = db.detailDao().findById(id) ?: return@forEach
                if (applyTo(detail, currencyTable, tagNameMap, memberNameMap)) {
                    detail.lastUpdateTime = System.currentTimeMillis()
                    db.detailDao().update(detail)
                    affected.add(detail.accountId)
                    if (detail.account2Id > 0L) affected.add(detail.account2Id)
                    changed++
                }
            }
            affected.forEach { accountId ->
                runCatching { repository.recomputeAccountBalance(accountId) }
            }
            runCatching { dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh(this@DetailBatchEditActivity) }
            android.widget.Toast.makeText(
                this@DetailBatchEditActivity,
                getString(R.string.batch_info, changed, typeLabel()),
                android.widget.Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }

    /** 把「改过的字段」写到这一笔上；返回是否有变化。 */
    private fun applyTo(
        detail: DetailEntity,
        table: ExtraCurrencyTable?,
        tagNames: Map<Long, String> = emptyMap(),
        memberNames: Map<Long, String> = emptyMap()
    ): Boolean {
        var changed = false

        newDate?.let { picked ->
            val calendar = Calendar.getInstance().apply { timeInMillis = detail.time }
            val target = Calendar.getInstance().apply { timeInMillis = picked }
            calendar.set(Calendar.YEAR, target.get(Calendar.YEAR))
            calendar.set(Calendar.MONTH, target.get(Calendar.MONTH))
            calendar.set(Calendar.DAY_OF_MONTH, target.get(Calendar.DAY_OF_MONTH))
            detail.time = calendar.timeInMillis
            changed = true
        }
        newClock?.let { picked ->
            val calendar = Calendar.getInstance().apply { timeInMillis = detail.time }
            val target = Calendar.getInstance().apply { timeInMillis = picked }
            calendar.set(Calendar.HOUR_OF_DAY, target.get(Calendar.HOUR_OF_DAY))
            calendar.set(Calendar.MINUTE, target.get(Calendar.MINUTE))
            calendar.set(Calendar.SECOND, 0)
            detail.time = calendar.timeInMillis
            changed = true
        }
        newTypeId?.let { typeId ->
            detail.typeId = typeId
            detail.itemTypeId = newItemTypeId ?: 0L
            detail.typeName = newTypeName
            detail.itemTypeName = newItemTypeName
            changed = true
        }
        newAccountId?.let { accountId ->
            detail.accountId = accountId
            changed = true
        }
        newAccount2Id?.let { account2Id ->
            detail.account2Id = account2Id
            changed = true
        }
        newCurrencyId?.let { currencyId ->
            // 原版批量改币种只改币种；amount 存本位币，故 currencyAmount 按本位币重算。
            detail.currency = currencyId
            detail.currencyAmount = table?.fromBase(detail.amount, currencyId) ?: detail.currencyAmount
            changed = true
        }
        newShopId?.let { shopId ->
            detail.shopId = shopId
            detail.shopName = newShopName
            changed = true
        }
        // 原版 updateTag()：修改=整体设为所选；新增=追加；替换=把「替换前」换成「替换后」。
        when (tagMode) {
            1 -> newTagIds?.let { picked ->
                detail.tagIds = picked
                detail.tagName = tagNameOf(picked, tagNames)
                changed = true
            }
            2 -> newTagIds?.let { picked ->
                detail.tagIds = (detail.tagIds.orEmpty() + picked).distinct()
                detail.tagName = tagNameOf(detail.tagIds.orEmpty(), tagNames)
                changed = true
            }
            3 -> if (tagReplaceFromIds.isNotEmpty()) {
                val old = detail.tagIds.orEmpty()
                if (old.any { it in tagReplaceFromIds }) {
                    detail.tagIds = (old.filterNot { it in tagReplaceFromIds } + tagReplaceToIds).distinct()
                    detail.tagName = tagNameOf(detail.tagIds.orEmpty(), tagNames)
                    changed = true
                }
            }
        }
        when (remarkMode) {
            1 -> {
                detail.remark = remarkValue.ifEmpty { null }
                changed = true
            }
            2 -> {
                val old = detail.remark.orEmpty()
                detail.remark = if (old.isEmpty()) remarkValue else old + " " + remarkValue
                changed = true
            }
            3 -> {
                detail.remark = detail.remark.orEmpty().replace(remarkFrom, remarkValue)
                changed = true
            }
        }
        when (includeMode) {
            1 -> {
                detail.isNotInclude = false
                changed = true
            }
            2 -> {
                detail.isNotInclude = true
                changed = true
            }
        }
        when (budgetMode) {
            1 -> {
                detail.isReimbursement = false
                changed = true
            }
            2 -> {
                detail.isReimbursement = true
                changed = true
            }
        }
        when (bxMode) {
            1 -> {
                detail.bx = DetailEntity.BX_NONE
                changed = true
            }
            2 -> {
                detail.bx = DetailEntity.BX_WAIT
                changed = true
            }
            3 -> {
                detail.bx = DetailEntity.BX_FINISH
                detail.bxAmount = DetailFormat.round(detail.amount - detail.refundAmount)
                changed = true
            }
        }
        when (refundMode) {
            1 -> {
                detail.refundAmount = 0.0
                detail.refundCurrencyAmount = 0.0
                detail.refundAccountId = 0L
                detail.refundList = null
                changed = true
            }
            2 -> {
                if (detail.amount - detail.refundAmount > 0.0) {
                    detail.refundAmount = DetailFormat.round(detail.amount)
                    detail.refundCurrencyAmount = DetailFormat.round(detail.currencyAmount)
                    detail.refundAccountId = detail.accountId
                    changed = true
                }
            }
        }
        // 原版 updateMember()：修改=整体设为所选；新增=追加；替换=把「替换前」换成「替换后」。
        when (memberMode) {
            1 -> newMemberIds?.let { picked ->
                detail.memberIds = picked
                clearMemberAmount(detail)
                changed = true
            }
            2 -> newMemberIds?.let { picked ->
                detail.memberIds = (detail.memberIds.orEmpty() + picked).distinct()
                clearMemberAmount(detail)
                changed = true
            }
            3 -> if (memberReplaceFromIds.isNotEmpty()) {
                val old = detail.memberIds.orEmpty()
                if (old.any { it in memberReplaceFromIds }) {
                    detail.memberIds = (old.filterNot { it in memberReplaceFromIds } + memberReplaceToIds).distinct()
                    clearMemberAmount(detail)
                    changed = true
                }
            }
        }
        return changed
    }

    companion object {
        private const val EXTRA_IDS = "ids"
        private const val EXTRA_TYPE = "type"

        fun start(context: Context, ids: LongArray, detailType: Int) {
            val intent = Intent(context, DetailBatchEditActivity::class.java)
                .putExtra(EXTRA_IDS, ids)
                .putExtra(EXTRA_TYPE, detailType)
            context.startActivity(intent)
        }
    }
}
