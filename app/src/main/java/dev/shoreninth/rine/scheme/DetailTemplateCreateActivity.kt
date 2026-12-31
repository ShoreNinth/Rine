package dev.shoreninth.rine.scheme

import dev.shoreninth.rine.ui.showLedgerMessage
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.tabs.TabLayout
import dev.shoreninth.rine.R
import dev.shoreninth.rine.budget.SimpleDialogs
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.BaseActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.InsetsUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CurrencyEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.databinding.DetailTemplateCreateActivityBinding
import kotlinx.coroutines.launch

/**
 * 记账模板编辑（原版 detail/DetailTemplateCreateActivity + detail_template_create_activity.xml）。
 *
 * 四个 Tab 对应 支出/收入/转账/借贷（原版 TabLayout + DetailTemplateCreateViewModel），
 * 行可见性与校验规则对齐原版 updateView()/verifyEntity()：
 * - 支出/收入：类别、账户、角色、商家、预算、不计入收支、预收预支；支出额外有报销、优惠；
 * - 转账：转出/转入账户 + 手续费；借贷：借出/借入账户 + 利息；
 * - 「快速保存」打开时必须填金额（template_error_auto）。
 *
 * 与原版的差异（见交付说明）：
 * - 优惠/手续费/利息用输入弹窗（原本是独立选择器页面/键盘面板）；
 * - 类别、账户、标签、角色、商家都用单选/多选弹窗（原本是单独的 BottomSheet 选择器）；
 * - 模板存进 AppConfigEntity 的 JSON（[SchemeStore]），不动 Room 结构。
 */
class DetailTemplateCreateActivity : BaseActivity() {

    private lateinit var binding: DetailTemplateCreateActivityBinding

    private var model = SchemeModel()

    /** 编辑已有模板的 id（0 = 新建） */
    private var schemeId: Long = 0L

    /** 从某笔明细生成模板（原版 init3） */
    private var fromDetailId: Long = 0L

    private var loaded = false

    /** render() 期间屏蔽开关监听，避免程序化赋值写回 model。 */
    private var rendering = false

    private var accounts: List<AccountEntity> = emptyList()
    private var currencies: List<CurrencyEntity> = emptyList()
    private var tags: List<TagEntity> = emptyList()
    private var members: List<MemberEntity> = emptyList()
    private var shops: List<ShopEntity> = emptyList()
    private var typePicks: List<TypePick> = emptyList()

    // ---- 生命周期 ----

    override fun initContentView() {
        binding = DetailTemplateCreateActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        setupToolbar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        InsetsUtils.setNavigationBarPadding(binding.bottomBar)

        schemeId = intent.getLongExtra(EXTRA_SCHEME_ID, 0L)
        fromDetailId = intent.getLongExtra(EXTRA_DETAIL_ID, 0L)

        setActionBarTitle(
            if (schemeId > 0L) R.string.template_edit_title else R.string.template_add_title
        )
        binding.btnDelete.visibility = if (schemeId > 0L) View.VISIBLE else View.GONE
        binding.btnSave.setOnClickListener { save() }
        binding.btnDelete.setOnClickListener { confirmDelete() }
        binding.edtName.doAfterTextChanged { editable -> model.name = editable?.toString().orEmpty() }

        setupTabs()
        setupClicks()
        loadData()
    }

    private fun setupTabs() {
        binding.tab.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (rendering || !loaded) return
                onDetailTypeChanged(tab.position)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit

            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
    }

    private fun setupClicks() {
        binding.layoutItemType.setOnClickListener { pickType() }
        binding.layoutAccount.setOnClickListener { pickAccount(second = false) }
        binding.tvAccountFrom.setOnClickListener { pickAccount(second = false) }
        binding.tvAccountTo.setOnClickListener { pickAccount(second = true) }
        binding.layoutCurrency.setOnClickListener { pickCurrency() }
        binding.layoutAmount.setOnClickListener { pickAmount() }
        binding.layoutPreferential.setOnClickListener { pickPreferential() }
        binding.layoutHandlingFee.setOnClickListener { pickHandlingFee() }
        binding.layoutInterest.setOnClickListener { pickInterest() }
        binding.layoutRemark.setOnClickListener { pickRemark() }
        binding.layoutTag.setOnClickListener { pickTags() }
        binding.layoutMember.setOnClickListener { pickMembers() }
        binding.layoutShop.setOnClickListener { pickShop() }

        binding.layoutBx.setOnCheckedChangeListener { _, checked ->
            if (!rendering) model.bx = checked
        }
        binding.layoutBudget.setOnCheckedChangeListener { _, checked ->
            if (!rendering) model.budgetExclude = checked
        }
        binding.layoutInclude.setOnCheckedChangeListener { _, checked ->
            if (!rendering) model.isNotInclude = checked
        }
        binding.layoutPre.setOnCheckedChangeListener { _, checked ->
            if (!rendering) model.isPre = checked
        }
        binding.layoutAuto.setOnCheckedChangeListener { _, checked ->
            if (!rendering) model.isAuto = checked
        }
    }

    // ---- 数据 ----

    private fun loadData() {
        lifecycleScope.launch {
            accounts = SchemePickers.accounts(this@DetailTemplateCreateActivity, 0)
            currencies = SchemePickers.currencies(this@DetailTemplateCreateActivity)
            tags = SchemePickers.tags(this@DetailTemplateCreateActivity)
            members = SchemePickers.members(this@DetailTemplateCreateActivity)
            shops = SchemePickers.shops(this@DetailTemplateCreateActivity)

            val existing = when {
                schemeId > 0L -> SchemeStore.find(this@DetailTemplateCreateActivity, schemeId)
                fromDetailId > 0L -> SchemeStore.fromDetail(this@DetailTemplateCreateActivity, fromDetailId)
                else -> null
            }
            model = existing?.copy() ?: SchemeModel(order = System.currentTimeMillis())
            if (model.detailType !in 0..3) model.detailType = 0

            typePicks = SchemePickers.types(this@DetailTemplateCreateActivity, model.detailType)
            if (existing == null) {
                applyDefaultType()
                applyDefaultAccounts()
            }

            rendering = true
            if (model.name.isNotEmpty()) {
                binding.edtName.setText(model.name)
                binding.edtName.setSelection(binding.edtName.length())
            }
            binding.tab.getTabAt(model.detailType)?.select()
            rendering = false

            loaded = true
            render()
        }
    }

    /** 切换记账类型（原版 DetailTemplateCreateViewModel.initEntity）。 */
    private fun onDetailTypeChanged(type: Int) {
        if (model.detailType == type) return
        model.detailType = type
        model.typeId = 0L
        model.itemTypeId = 0L
        model.typeName = ""
        model.itemTypeName = ""
        model.icon = null
        model.accountId = 0L
        model.account2Id = 0L
        lifecycleScope.launch {
            typePicks = SchemePickers.types(this@DetailTemplateCreateActivity, type)
            applyDefaultType()
            applyDefaultAccounts()
            loaded = true
            render()
        }
    }

    private fun applyDefaultType() {
        if (model.typeId != 0L) return
        val pick = typePicks.firstOrNull() ?: return
        model.typeId = pick.typeId
        model.itemTypeId = pick.itemTypeId
        model.typeName = pick.typeName
        model.itemTypeName = pick.itemTypeName
        model.icon = pick.icon
    }

    private fun applyDefaultAccounts() {
        val preferred = accounts.filter {
            if (model.detailType == 3) it.type == AccountEntity.TYPE_BORROW
            else it.type != AccountEntity.TYPE_BORROW
        }
        val candidates = preferred.ifEmpty { accounts }
        if (model.accountId == 0L) model.accountId = candidates.firstOrNull()?.id ?: 0L
        if (model.detailType >= 2 && (model.account2Id == 0L || model.account2Id == model.accountId)) {
            model.account2Id = candidates.firstOrNull { it.id != model.accountId }?.id ?: 0L
        }
    }

    // ---- 渲染（原版 updateView）----

    private fun render() {
        if (!loaded) return
        rendering = true
        try {
            val type = model.detailType
            val single = type == 0 || type == 1

            binding.layoutAccount.visibility = if (single) View.VISIBLE else View.GONE
            binding.layoutAccount2.visibility = if (single) View.GONE else View.VISIBLE
            binding.layoutMember.visibility = if (single) View.VISIBLE else View.GONE
            binding.layoutShop.visibility = if (single) View.VISIBLE else View.GONE
            binding.layoutBudget.visibility = if (single) View.VISIBLE else View.GONE
            binding.layoutInclude.visibility = if (single) View.VISIBLE else View.GONE
            binding.layoutPre.visibility = if (single) View.VISIBLE else View.GONE
            binding.layoutBx.visibility = if (type == 0) View.VISIBLE else View.GONE
            binding.layoutPreferential.visibility = if (type == 0) View.VISIBLE else View.GONE
            binding.layoutHandlingFee.visibility = if (type == 2) View.VISIBLE else View.GONE
            binding.layoutInterest.visibility = if (type == 3) View.VISIBLE else View.GONE

            binding.layoutItemType.setText(buildTypeText())
            binding.layoutAccount.setText(accountName(model.accountId))
            binding.tvAccountFrom.text = accountName(model.accountId)
            binding.tvAccountFrom.hint = getString(R.string.no_select)
            binding.tvAccountTo.text = accountName(model.account2Id)
            binding.tvAccountTo.hint = getString(R.string.no_select)
            binding.layoutCurrency.setText(SchemePickers.currencyName(currencies, model.currency))
            binding.layoutAmount.setText(if (model.amount > 0.0) AmountUtils.plain(model.amount) else "")
            binding.layoutPreferential.setText(
                if (model.preferentialAmount > 0.0) {
                    getString(
                        R.string.detail_create_preferential,
                        "¥" + AmountUtils.plain(model.preferentialAmount)
                    )
                } else {
                    getString(R.string.detail_create_preferential_none)
                }
            )
            val fee = model.handlingFee
            binding.layoutHandlingFee.setText(
                when {
                    fee == 0.0 -> getString(R.string.detail_create_handling_fee)
                    fee > 0.0 -> getString(
                        R.string.detail_create_handling_fee2,
                        "¥" + AmountUtils.plain(fee)
                    )

                    else -> getString(
                        R.string.detail_create_handling_fee3,
                        "¥" + AmountUtils.plain(-fee)
                    )
                }
            )
            binding.layoutInterest.setText(
                if (model.interest > 0.0) {
                    getString(R.string.detail_create_interest2, "¥" + AmountUtils.plain(model.interest))
                } else {
                    getString(R.string.detail_create_interest)
                }
            )
            binding.layoutRemark.setText(model.remark)
            binding.layoutTag.setText(model.tagName)
            binding.layoutMember.setText(model.memberName)
            binding.layoutShop.setText(model.shopName.ifEmpty { "无商家" })

            binding.layoutPre.setTitle(if (type == 1) R.string.pre_income else R.string.pre_speeding)
            binding.layoutBx.setChecked(model.bx)
            binding.layoutBudget.setChecked(model.budgetExclude)
            binding.layoutInclude.setChecked(model.isNotInclude)
            binding.layoutPre.setChecked(model.isPre)
            binding.layoutAuto.setChecked(model.isAuto)

            applyFeatureVisibility()
        } finally {
            rendering = false
        }
    }

    /** 原版的「功能开关」隐藏逻辑（x9.d.M/K/L/v()/O/P）。 */
    private fun applyFeatureVisibility() {
        val settings = Settings.get(this)
        if (!settings.showTag) binding.layoutTag.visibility = View.GONE
        if (!settings.showMember) binding.layoutMember.visibility = View.GONE
        if (!settings.showShop) binding.layoutShop.visibility = View.GONE
        if (!settings.showCurrency) binding.layoutCurrency.visibility = View.GONE
        if (!settings.showPreferential) binding.layoutPreferential.visibility = View.GONE
        if (!settings.showBudget) binding.layoutBudget.visibility = View.GONE
    }

    private fun buildTypeText(): String {
        if (model.typeId == 0L) return ""
        return if (model.itemTypeName.isEmpty()) model.typeName else model.typeName + " / " + model.itemTypeName
    }

    private fun accountName(id: Long): String =
        if (id == 0L) "" else accounts.firstOrNull { it.id == id }?.name.orEmpty()

    // ---- 选择器 ----

    private fun pickType() {
        lifecycleScope.launch {
            typePicks = SchemePickers.types(this@DetailTemplateCreateActivity, model.detailType)
            if (typePicks.isEmpty()) {
                toast("该记账类型下还没有分类，请先到「类别管理」添加")
                return@launch
            }
            val labels = typePicks.map { it.title }
            val checked = typePicks.indexOfFirst {
                it.itemTypeId == model.itemTypeId && it.typeId == model.typeId
            }
            SimpleDialogs.singleChoice(
                this@DetailTemplateCreateActivity,
                getString(R.string.detail_filter_type),
                labels,
                checked.coerceAtLeast(0)
            ) { index ->
                val pick = typePicks[index]
                model.typeId = pick.typeId
                model.itemTypeId = pick.itemTypeId
                model.typeName = pick.typeName
                model.itemTypeName = pick.itemTypeName
                model.icon = pick.icon
                render()
            }
        }
    }

    private fun pickAccount(second: Boolean) {
        lifecycleScope.launch {
            val usable = if (model.detailType == 3) {
                accounts
            } else {
                accounts.filter { it.type != AccountEntity.TYPE_BORROW }
            }
            val candidates = usable.ifEmpty { accounts }
            if (candidates.isEmpty()) {
                toast("还没有账户，请先到账户页添加")
                return@launch
            }
            val current = if (second) model.account2Id else model.accountId
            val checked = candidates.indexOfFirst { it.id == current }.coerceAtLeast(0)
            SimpleDialogs.singleChoice(
                this@DetailTemplateCreateActivity,
                getString(R.string.detail_filter_account),
                candidates.map { it.name },
                checked
            ) { index ->
                val account = candidates[index]
                if (second) model.account2Id = account.id else model.accountId = account.id
                render()
            }
        }
    }

    private fun pickCurrency() {
        if (currencies.isEmpty()) {
            toast("还没有币种数据")
            return
        }
        val labels = currencies.map { it.name + " (" + it.code + ")" }
        val checked = currencies.indexOfFirst { it.id == model.currency.toLong() }.coerceAtLeast(0)
        SimpleDialogs.singleChoice(
            this,
            getString(R.string.detail_filter_currency),
            labels,
            checked
        ) { index ->
            model.currency = currencies[index].id.toInt()
            render()
        }
    }

    private fun pickAmount() {
        SimpleDialogs.inputAmount(
            this,
            R.string.auto_widget_amount,
            model.amount,
            allowNegative = false
        ) { value ->
            model.amount = value
            render()
        }
    }

    private fun pickPreferential() {
        SimpleDialogs.inputAmount(
            this,
            R.string.detail_create_preferential_title,
            model.preferentialAmount,
            allowNegative = false
        ) { value ->
            model.preferentialAmount = value
            render()
        }
    }

    private fun pickHandlingFee() {
        SimpleDialogs.inputAmount(
            this,
            R.string.detail_create_handling_fee_dialog_title,
            model.handlingFee,
            allowNegative = true
        ) { value ->
            model.handlingFee = value
            render()
        }
    }

    private fun pickInterest() {
        SimpleDialogs.inputAmount(
            this,
            R.string.detail_create_interest_title,
            model.interest,
            allowNegative = false
        ) { value ->
            model.interest = value
            render()
        }
    }

    private fun pickRemark() {
        SimpleDialogs.inputText(
            this,
            R.string.auto_widget_remark,
            model.remark
        ) { text ->
            model.remark = text
            render()
        }
    }

    private fun pickTags() {
        if (tags.isEmpty()) {
            toast("还没有标签，请先到「标签管理」添加")
            return
        }
        val checked = BooleanArray(tags.size) { model.tagIds.contains(tags[it].id) }
        SimpleDialogs.multiChoice(
            this,
            getString(R.string.detail_tag),
            tags.map { it.name },
            checked
        ) { result ->
            val picked = tags.filterIndexed { index, _ -> result[index] }
            model.tagIds = picked.map { it.id }
            model.tagName = picked.joinToString(",") { it.name }
            render()
        }
    }

    private fun pickMembers() {
        if (members.isEmpty()) {
            toast("还没有角色，请先到「角色管理」添加")
            return
        }
        val checked = BooleanArray(members.size) { model.memberIds.contains(members[it].id) }
        SimpleDialogs.multiChoice(
            this,
            getString(R.string.detail_filter_member),
            members.map { it.name },
            checked
        ) { result ->
            val picked = members.filterIndexed { index, _ -> result[index] }
            model.memberIds = picked.map { it.id }
            model.memberName = picked.joinToString(",") { it.name }
            render()
        }
    }

    private fun pickShop() {
        if (shops.isEmpty()) {
            toast("还没有商家，请先到「商家管理」添加")
            return
        }
        val labels = ArrayList<String>(shops.size + 1)
        labels.add("无商家")
        shops.forEach { labels.add(it.name) }
        val checked = if (model.shopId == 0L) {
            0
        } else {
            shops.indexOfFirst { it.id == model.shopId }.let { if (it < 0) 0 else it + 1 }
        }
        SimpleDialogs.singleChoice(this, getString(R.string.detail_shop_title), labels, checked) { index ->
            if (index == 0) {
                model.shopId = 0L
                model.shopName = ""
            } else {
                val shop = shops[index - 1]
                model.shopId = shop.id
                model.shopName = shop.name
            }
            render()
        }
    }

    // ---- 保存 / 删除 ----

    private fun save() {
        model.name = binding.edtName.text?.toString()?.trim().orEmpty()
        val error = verify()
        if (error != null) {
            toast(error)
            return
        }
        lifecycleScope.launch {
            try {
                ensureDefaultMember()
                SchemeStore.save(this@DetailTemplateCreateActivity, model)
                toast(getString(R.string.action_save) + "成功")
                finish()
            } catch (e: Exception) {
                toast("保存失败，请稍后重试")
            }
        }
    }

    /**
     * 原版 DetailTemplateCreateActivity.java:212-258 verifyEntity：
     * 除了名称/金额上限/分类/账户，还要校验「分类属于同一种收支类型」、「借贷方向与借贷对象」，
     * 并在成员为空时补默认成员（此处只做校验，成员补默认在 save 前处理）。
     */
    private fun verify(): String? {
        if (model.name.isEmpty()) return getString(R.string.template_error_name)
        if (model.amount > 9_999_999_999.99) return getString(R.string.common_error_amount_max)
        if (model.typeId == 0L) return getString(R.string.new_detail_tip_type_error)
        // 分类一致性（原版 :225-229 detailType 必须相等）：typePicks 只含当前 detailType 下的分类，
        // 选中的分类不在其中就说明它属于另一种收支类型（如把收入分类存进了支出模板）。
        val matched = typePicks.any { pick ->
            if (model.itemTypeId > 0L) {
                pick.itemTypeId == model.itemTypeId
            } else {
                pick.itemTypeId == 0L && pick.typeId == model.typeId
            }
        }
        if (typePicks.isNotEmpty() && !matched) {
            return getString(R.string.new_detail_tip_type_detail_error)
        }
        if (model.detailType == 0 || model.detailType == 1) {
            if (model.accountId == 0L) return getString(R.string.new_detail_tip_account_error)
        } else {
            if (model.accountId == 0L || model.account2Id == 0L) {
                return getString(R.string.new_detail_tip_account_error)
            }
            if (model.accountId == model.account2Id) {
                return getString(R.string.new_detail_tip_account_same_error)
            }
            // 借贷方向（原版 :243-248）：借入/收款要求转出账户是借贷对象，借出/还款要求转入账户是借贷对象
            if (model.detailType == 3) {
                val borrowName = model.itemTypeName
                val fromType = accounts.firstOrNull { it.id == model.accountId }?.type
                val toType = accounts.firstOrNull { it.id == model.account2Id }?.type
                if ((borrowName == "借入" || borrowName == "收款") && fromType != AccountEntity.TYPE_BORROW) {
                    return getString(R.string.new_detail_tip_account_borrow_error1)
                }
                if ((borrowName == "借出" || borrowName == "还款") && toType != AccountEntity.TYPE_BORROW) {
                    return getString(R.string.new_detail_tip_account_borrow_error2)
                }
            }
        }
        // 快速保存要求有金额（原版 :250-252 为 currencyAmount + preferentialAmount）
        if (model.isAuto && model.amount + model.preferentialAmount <= 0.0) {
            return getString(R.string.template_error_auto)
        }
        return null
    }

    /** 原版 :253-257：成员为空时补一个默认成员（c3.h.o(bookId)）。 */
    private suspend fun ensureDefaultMember() {
        if (model.memberIds.isNotEmpty()) return
        val db = AppDatabase.get(this@DetailTemplateCreateActivity)
        val members = db.memberDao().all()
        val first = members.firstOrNull() ?: return
        model.memberIds = listOf(first.id)
        model.memberName = first.name
    }

    private fun confirmDelete() {
        if (schemeId <= 0L) return
        showLedgerMessage(getText(R.string.action_delete), getString(R.string.template_delete, model.name)) {
            lifecycleScope.launch {
                SchemeStore.delete(this@DetailTemplateCreateActivity, schemeId)
                finish()
            }
        }
    }

    private fun toast(message: CharSequence?) {
        if (message.isNullOrEmpty()) return
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {

        /** 模板 id 参数（> 0 = 编辑已有模板） */
        const val EXTRA_SCHEME_ID = "scheme_id"

        /** 由某笔明细生成模板 */
        const val EXTRA_DETAIL_ID = "detail_id"

        /** 新建模板。 */
        fun start(context: Context) = start(context, 0L)

        /** 编辑已有模板（id = 0 表示新建）。 */
        fun start(context: Context, schemeId: Long) {
            val intent = Intent(context, DetailTemplateCreateActivity::class.java)
                .putExtra(EXTRA_SCHEME_ID, schemeId)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        /** 由一笔明细「存为模板」（原版 start(context, detailEntity)）。 */
        fun startFromDetail(context: Context, detailId: Long) {
            val intent = Intent(context, DetailTemplateCreateActivity::class.java)
                .putExtra(EXTRA_DETAIL_ID, detailId)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
