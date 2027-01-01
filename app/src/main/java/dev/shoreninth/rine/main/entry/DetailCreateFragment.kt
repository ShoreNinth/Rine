package dev.shoreninth.rine.main.entry

import dev.shoreninth.rine.ui.pickTransferFee
import dev.shoreninth.rine.ui.pickInterest
import android.os.Bundle
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.data.repo.bookIdMatches
import dev.shoreninth.rine.budget.BudgetCalc
import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.MemberSplit
import dev.shoreninth.rine.ui.chooseMany
import dev.shoreninth.rine.ui.Choice
import dev.shoreninth.rine.ui.ChoicePanel
import dev.shoreninth.rine.ui.DatePart
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.RemarkPanel
import dev.shoreninth.rine.ui.DatePanel
import com.google.gson.Gson
import com.google.gson.JsonObject
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.repo.EntryRepository
import dev.shoreninth.rine.detail.widget.DetailActionChip
import dev.shoreninth.rine.databinding.DetailCreateFragmentBinding
import dev.shoreninth.rine.core.base.XxFragment
import kotlinx.coroutines.launch
import java.util.Calendar

/** 记一笔：单个账目类型的编辑页（4 个 tab 共享 Activity 的 EntryState）。 */
class DetailCreateFragment : XxFragment<DetailCreateFragmentBinding>() {

    private val state: EntryState get() = (requireActivity() as DetailCreateActivity).state
    private val entryBookId get() = (requireActivity() as DetailCreateActivity).entryBookId()
    private lateinit var repository: EntryRepository
    private lateinit var adapter: CommonTypeAdapter
    private var mode = 0
    /** 当前 Fragment 对应的 Tab 私有状态（原版每个 Tab 一份 ViewModel）。 */
    private val tab: TabEntryState get() = state.tabs[mode.coerceIn(0, 3)]
    /** 本 Tab 的账目类型：0=支出 1=收入 2=转账 3=借贷。 */
    private fun detailType(): Int = mode.coerceIn(0, 3)

    /** 当前 Fragment 对应的 Tab 下标（Activity 用它定位当前页，Fragment 的 tag 不可靠）。 */
    fun modeIndex(): Int = mode.coerceIn(0, 3)
    private fun isTransfer(): Boolean = mode == 2

    private var categories: List<CategoryEntity> = emptyList()
    private var subCategories: List<dev.shoreninth.rine.data.entity.SubCategoryEntity> = emptyList()
    private var typeIcon: String? = null

    private var tags: List<dev.shoreninth.rine.data.entity.TagEntity> = emptyList()
    private var shops: List<dev.shoreninth.rine.data.entity.ShopEntity> = emptyList()
    private var members: List<dev.shoreninth.rine.data.entity.MemberEntity> = emptyList()
    private var photoHelper: dev.shoreninth.rine.misc.PhotoPickHelper? = null

    /** 用户是否手动选过账户/角色：选过之后不再被「自动记忆」覆盖（原版 isSelectXXXFromUser）。 */
    private var accountPickedByUser = false
    private var memberPickedByUser = false

    /** 标签弹窗里最后停留的分组（新建标签返回后重开弹窗时回到该分组）。 */
    private var pendingTagGroupId = 0L

    /** 金额/币种默认文字色（原版 q2.c.i(context) = colorOnSurface），不上色时恢复用。 */
    private var amountDefaultColor = 0

    /** 币种页返回（原版 REQUEST_CODE = 9）。 */
    private val currencyLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result -> onCurrencyPicked(result.resultCode, result.data) }

    /** 退款页返回（原版 REQUEST_CODE = 7）。 */
    private val refundLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result -> onRefundPicked(result.resultCode, result.data) }

    /**
     * 无退款时原版直接打开 DetailRefundActivity（detail/u.java:74-81），
     * 有退款才打开退款记录列表（:82-83）。这里单独接收单条记录。
     */
    private val refundFormLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            val record = runCatching {
                dev.shoreninth.rine.detail.extra.RefundCodec.recordFromJson(
                    result.data!!.getStringExtra(dev.shoreninth.rine.detail.extra.DetailRefundActivity.EXTRA_RESULT)
                )
            }.getOrNull()
            if (record != null) {
                applyRefundRecords(if (record.amount > 0.0) listOf(record) else emptyList())
            }
        }
    }

    private val categoryEditor = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) {
        loadData(reopenCategories = true)
    }

    /** 新建标签页返回：刷新标签列表并重新打开标签弹窗（原版选择器添加后刷新列表）。 */
    private val tagCreateLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) {
        viewLifecycleOwner.lifecycleScope.launch {
            val bookId = entryBookId
            tags = runCatching {
                AppDatabase.get(requireContext()).tagDao().all()
                    .filter { bookIdMatches(it.bookId, bookId) }
            }.getOrDefault(tags)
            showTagDialog()
        }
    }

    /** 位置编辑页返回（原版 REQUEST_CODE = 10）：按 id 重新读定位并刷新 chip。 */
    private val locationLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val id = result.data?.getLongExtra(
                dev.shoreninth.rine.extra.LocationEditActivity.RESULT_LOCATION_ID, 0L
            ) ?: 0L
            if (id > 0L) {
                viewLifecycleOwner.lifecycleScope.launch {
                    state.location = runCatching {
                        AppDatabase.get(requireContext()).locationDao().find(id)
                    }.getOrNull()
                    render()
                }
            }
        }
    }

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): DetailCreateFragmentBinding =
        DetailCreateFragmentBinding.inflate(inflater, container, false)

    override fun initView(savedInstanceState: Bundle?) {
        mode = arguments?.getInt(ARG_MODE) ?: 0
        amountDefaultColor = binding.tvAmount.currentTextColor
        repository = EntryRepository(AppDatabase.get(requireContext()))

        adapter = CommonTypeAdapter { item -> selectTypeItem(item) }
        binding.gridItemType.numColumns = categoryColumns(requireContext())
        binding.gridItemType.adapter = adapter

        accountPickedByUser = savedInstanceState?.getBoolean("accountPickedByUser") == true
        memberPickedByUser = savedInstanceState?.getBoolean("memberPickedByUser") == true

        // 原版借贷页不注册分类点击（DetailCreateFragment.java:599-607）
        binding.layoutType.setOnClickListener { if (mode != 3) showTypeDialog() }
        // 点金额后直接重输，数字键盘始终留在表单下方。
        binding.layoutAmount.setOnClickListener { (activity as? DetailCreateActivity)?.prefillAmount() }
        // 原版 DetailCreateFragment.java:532-534：单行/转出行传 z4=true，转入行传 z4=false
        binding.layoutAccount.setOnClickListener { showAccountDialog(toAccount = false, fromRow = true) }
        binding.layoutAccountTo.setOnClickListener { showAccountDialog(toAccount = true, fromRow = false) }
        binding.layoutAccountFrom.setOnClickListener { showAccountDialog(toAccount = false, fromRow = true) }
        binding.layoutRemark.setOnClickListener { showRemarkDialog() }
        photoHelper = dev.shoreninth.rine.misc.PhotoPickHelper.create(this, onPicked = { path ->
            if (!path.isNullOrEmpty()) {
                state.images = state.images + path
                render()
            }
        }, onError = { res -> toast(getString(res)) })
        binding.imgCamera.setOnClickListener { photoHelper?.pickFromGallery() }
        binding.tvPhoto.setOnClickListener { photoHelper?.takePhoto() }

        setupChips()
        loadData()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("accountPickedByUser", accountPickedByUser)
        outState.putBoolean("memberPickedByUser", memberPickedByUser)
        super.onSaveInstanceState(outState)
    }

    /**
     * Tab 切换后重绘。原版每个 Tab 各有一份 ViewModel（DetailCreateFragmentViewModel），
     * 切 Tab 不会清空分类，只按该 Tab 自己的状态重绘；Activity.onModeChanged 通知所有存活片段。
     */
    fun renderNow() {
        refreshChips()
        render()
        applyModeUi()
    }

    // ---------------- 数据 ----------------

    private fun loadData(reopenCategories: Boolean = false) {
        viewLifecycleOwner.lifecycleScope.launch {
            // 原版 DetailCreateFragmentViewModel.java:802-817 reloadTypeData 按当前账本过滤：
            // bookId > 1 精确匹配，默认账本（<= 1）额外兼容 bookId = 0 的历史数据。
            val bookId = entryBookId
            categories = repository.categories(detailType()).filter { bookIdMatches(it.bookId, bookId) }
            subCategories = repository.subCategories(detailType()).filter { bookIdMatches(it.bookId, bookId) }
            state.accounts = repository.accounts()
            val db = AppDatabase.get(requireContext())
            // 与分类一致走 bookIdMatches：默认账本要兼容 bookId = 0 的历史标签/商家/成员，
            // 否则切换到非默认账本后这些旧数据会从记账页消失。
            tags = db.tagDao().all().filter { bookIdMatches(it.bookId, bookId) }
            shops = db.shopDao().all().filter { bookIdMatches(it.bookId, bookId) }
            members = db.memberDao().all().filter { bookIdMatches(it.bookId, bookId) }
            // 明细功能「排序/隐藏」配置（ConfigEntity.detailAction）+ 币种表
            chipConfigJson = runCatching { db.configDao().get()?.detailAction }.getOrNull()
            chipConfigs = parseChipConfigs(chipConfigJson)
            currencyTable = runCatching {
                ExtraCurrencyTable.load(db, Settings.get(requireContext()))
            }.getOrNull()

            val limit = if (detailType() == 3) 4 else Settings.get(requireContext()).typeCount
            val common = repository.commonTypes(detailType(), limit, categories, subCategories)

            // 当前选中的分类可能属于别的账本（新建后切账本），按原版 reloadTypeData 的规则重选：
            // 先按 id、再按名称匹配本账本分类，都找不到时取默认分类。
            val matched = categories.firstOrNull { it.id == tab.typeId }
                ?: categories.firstOrNull { tab.typeName.isNotEmpty() && it.name == tab.typeName }
            if (matched == null) {
                val default = repository.defaultType(detailType(), categories, subCategories)
                tab.typeId = default?.first?.id ?: 0L
                tab.typeName = default?.first?.name.orEmpty()
                tab.itemTypeId = default?.second?.id ?: 0L
                tab.itemTypeName = default?.second?.name.orEmpty()
            } else if (matched.id != tab.typeId || reopenCategories) {
                val children = subCategories.filter { it.categoryId == matched.id }
                val sub = children.firstOrNull { it.id == tab.itemTypeId }
                    ?: children.firstOrNull { it.name == tab.itemTypeName }
                    ?: children.firstOrNull()
                tab.typeId = matched.id
                tab.typeName = matched.name
                tab.itemTypeId = sub?.id ?: 0L
                tab.itemTypeName = sub?.name.orEmpty()
            }
            // 切账本后角色按新账本重置（原版 loadMembers 取该账本默认角色）。
            if (tab.memberIds.any { id -> members.none { it.id == id } }) {
                val defaultMember = members.firstOrNull { it.isDefault }
                tab.memberIds = if (defaultMember != null) listOf(defaultMember.id) else emptyList()
                tab.memberName = defaultMember?.name ?: ""
            }
            if (detailType() != 3 && tab.accountId == 0L) {
                repository.defaultAccount()?.let { tab.accountId = it.id }
            }
            // 原版 loadAccount() 转账分支（DetailCreateFragmentViewModel.java）：
            // from/to 都取最近使用的非借贷账户，只有一个账户时两边相同；
            // 借方已由语音/分类记忆指定时，转入取最近使用且不是它的那个。
            if (detailType() == 2 && tab.account2Id == 0L) {
                val recent = repository.recentAccounts(2)
                tab.account2Id = recent.firstOrNull { it.id != tab.accountId }?.id
                    ?: tab.accountId
            }
            applyVoicePreselect(db)
            // 借贷 Tab：按原版 loadAccount() 把借贷对象/资金账户放到正确的一行
            applyBorrowAccountLayout()
            typeIcon = repository.iconName(detailType(), tab.typeId, tab.itemTypeId)
            adapter.submit(common, tab.typeId, tab.itemTypeId)
            refreshChips()
            render()
            if (reopenCategories) showTypeDialog() else applyTypeMap()
        }
    }

    /**
     * 原版 DetailCreateFragment.java:388-392 onEventDetailBookUpdateEvent：
     * 切账本后重新加载分类/角色/账户（reloadTypeData + loadMembers + loadAccount）。
     */
    fun reloadForBookChange() {
        loadData()
    }

    /**
     * 语音记账说到的分类/账户（原版 VoiceResultModel.c/e）预选。
     *
     * 只在新建态生效、且每个字段只消费一次：预选后立刻清空 state 上的语音标记，
     * 否则用户「再记」一笔时会被上一次的语音结果反复覆盖。
     */
    private fun applyVoicePreselect(db: AppDatabase) {
        if (state.editingId > 0L) return
        if (state.voiceItemTypeId <= 0L && state.voiceTypeId <= 0L && state.voiceAccountId <= 0L) return
        val voiceTypeId = state.voiceTypeId
        val voiceItemId = state.voiceItemTypeId
        val voiceAccountId = state.voiceAccountId
        state.voiceTypeId = 0
        state.voiceItemTypeId = 0
        state.voiceAccountId = 0
        viewLifecycleOwner.lifecycleScope.launch {
            // 语音可能跨 Tab（说「工资 5000」应落到收入页）：命中二级分类时按它的 detailType 归位
            var matched: Pair<CategoryEntity, dev.shoreninth.rine.data.entity.SubCategoryEntity?>? = null
            if (voiceItemId > 0L) {
                val sub = runCatching { db.subCategoryDao().find(voiceItemId) }.getOrNull()
                val category = sub?.let { runCatching { db.categoryDao().find(it.categoryId) }.getOrNull() }
                if (sub != null && category != null) matched = category to sub
            }
            if (matched == null && voiceTypeId > 0L) {
                val category = runCatching { db.categoryDao().find(voiceTypeId) }.getOrNull()
                // 命中一级分类时补一个默认二级分类，否则保存校验（必须选到二级）会拦下
                val sub = category?.let {
                    runCatching { db.subCategoryDao().listByCategory(it.id) }.getOrNull()?.firstOrNull()
                }
                if (category != null) matched = category to sub
            }
            matched?.let { (category, sub) ->
                if (category.detailType != detailType()) {
                    (activity as? DetailCreateActivity)?.switchMode(category.detailType)
                }
                val target = state.tabs[category.detailType.coerceIn(0, 3)]
                target.typeId = category.id
                target.typeName = category.name
                if (sub != null) {
                    target.itemTypeId = sub.id
                    target.itemTypeName = sub.name
                }
                if (detailType() == category.detailType) {
                    tab.typeId = category.id
                    tab.typeName = category.name
                    if (sub != null) {
                        tab.itemTypeId = sub.id
                        tab.itemTypeName = sub.name
                    }
                    typeIcon = repository.iconName(detailType(), tab.typeId, tab.itemTypeId)
                    adapter.setSelected(tab.typeId, tab.itemTypeId)
                }
            }
            if (voiceAccountId > 0L) {
                val account = state.accounts.firstOrNull { it.id == voiceAccountId }
                if (account != null && account.type != AccountEntity.TYPE_BORROW) {
                    tab.accountId = account.id
                    accountPickedByUser = true
                }
            }
            refreshChips()
            render()
        }
    }

    /**
     * 原版 DetailCreateFragmentViewModel.loadAccount() 的借贷分支：
     * 借贷对象（type=7）固定占「借贷对象」那一行，资金账户占另一行；
     * 借入/收款 时借贷对象在左（account/from）、资金账户在右（account2/to），
     * 借出/还款 时左右互换（from 是资金来源）。两行都为空时补最近使用的借贷对象
     * 与最近使用的资金账户；切换分类时按同样规则重新归位。
     */
    fun applyBorrowAccountLayout() {
        if (detailType() != 3) return
        val borrowType = AccountEntity.TYPE_BORROW
        fun typeOf(id: Long): Int? = state.accounts.firstOrNull { it.id == id }?.type
        var borrowId = 0L
        var fundingId = 0L
        when {
            typeOf(tab.accountId) == borrowType -> {
                borrowId = tab.accountId
                fundingId = tab.account2Id
            }
            typeOf(tab.account2Id) == borrowType -> {
                borrowId = tab.account2Id
                fundingId = tab.accountId
            }
            tab.accountId != 0L -> fundingId = tab.accountId
            tab.account2Id != 0L -> fundingId = tab.account2Id
            else -> {
                borrowId = state.accounts.filter { it.type == borrowType }
                    .maxByOrNull { it.recentUseData }?.id ?: 0L
                fundingId = state.accounts.filter { it.type != borrowType }
                    .maxByOrNull { it.recentUseData }?.id ?: 0L
            }
        }
        val borrowIn = tab.itemTypeName == "借入" || tab.itemTypeName == "收款"
        if (borrowIn) {
            tab.accountId = borrowId
            tab.account2Id = fundingId
        } else {
            tab.accountId = fundingId
            tab.account2Id = borrowId
        }
    }

    private fun selectTypeItem(item: CommonTypeItem) {
        tab.typeId = item.typeId
        tab.typeName = item.typeName
        tab.itemTypeId = item.itemTypeId
        tab.itemTypeName = item.itemTypeName
        typeIcon = item.icon
        adapter.setSelected(item.typeId, item.itemTypeId)
        applyBorrowAccountLayout()
        render()
        applyTypeMap()
        (activity as? DetailCreateActivity)?.onTypeChanged()
    }

    /**
     * 「自动记忆账户 / 自动记忆角色」：切到某个二级类别时，带出该类别上次用过的账户与角色。
     *
     * 原版语义：只在**新建**时生效；用户手动选过账户/角色后不再覆盖。
     */
    private fun applyTypeMap() {
        if (state.editingId > 0L) return
        val itemTypeId = tab.itemTypeId
        if (itemTypeId <= 0L) return
        val settings = Settings.get(requireContext())
        if (!settings.changeAccountByType && !settings.changeMemberByType) return
        val context = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            val map = runCatching { AppDatabase.get(context).typeMapDao().find(itemTypeId) }.getOrNull()
                ?: return@launch
            var changed = false
            // 原版只对支出/收入（DetailCreateFragmentViewModel.loadAccount 前两个分支）
            // 用「类别默认账户」；转账/借贷的账户由各自的 loadAccount 分支决定，不读映射。
            if ((detailType() == 0 || detailType() == 1) &&
                settings.changeAccountByType && !accountPickedByUser && map.accountId > 0L
            ) {
                val account = state.accounts.firstOrNull { it.id == map.accountId }
                if (account != null && tab.accountId != account.id) {
                    tab.accountId = account.id
                    changed = true
                }
            }
            if (settings.changeMemberByType && !memberPickedByUser && !map.memberIds.isNullOrBlank()) {
                val ids = map.memberIds.orEmpty().split(",").mapNotNull { it.trim().toLongOrNull() }
                val picked = members.filter { it.id in ids }
                if (picked.isNotEmpty() && tab.memberIds != picked.map { it.id }) {
                    tab.memberIds = picked.map { it.id }
                    tab.memberName = picked.joinToString(",") { it.name }
                    changed = true
                }
            }
            if (changed) render()
        }
    }

    /** 用户手动选完账户/角色后，把「这个类别上次用的」记下来。 */
    private fun saveTypeMap(accountId: Long? = null, memberIds: List<Long>? = null) {
        val itemTypeId = tab.itemTypeId
        if (itemTypeId <= 0L) return
        val context = requireContext()
        val typeId = tab.typeId
        viewLifecycleOwner.lifecycleScope.launch {
            val dao = AppDatabase.get(context).typeMapDao()
            val old = runCatching { dao.find(itemTypeId) }.getOrNull()
                ?: dev.shoreninth.rine.data.entity.TypeMapEntity(itemTypeId = itemTypeId, typeId = typeId)
            runCatching {
                dao.put(
                    old.copy(
                        typeId = typeId,
                        accountId = accountId ?: old.accountId,
                        memberIds = memberIds?.joinToString(",") ?: old.memberIds
                    )
                )
            }
        }
    }

    // ---------------- 渲染 ----------------

    fun render() {
        binding.tvTypeName.text =
            if (TextUtils.isEmpty(tab.itemTypeName)) tab.typeName.ifEmpty { "未选择" }
            else tab.itemTypeName
        binding.imgIcon.visibility = View.VISIBLE
        CategoryIconBinder.bindEntryIcon(binding.imgIcon, typeIcon, binding.tvTypeName.text.toString())
        // 原版 DetailEntity.q(context, detailType, bxState, isNotIncludeSpeedingIncome)（entity/DetailEntity.java:137-147）：
        // 只有「非报销 (bx==0) 且 计入收支」时才上色，其余回到默认文字色；
        // 支出=红/收入=绿，受设置「支出金额红色」反转（原版 x9.d.f9785e ↔ Settings.amountColorRed）。
        val amountColorRes = when (detailType()) {
            0 -> if (Settings.get(requireContext()).amountColorRed) R.color.amount_red else R.color.amount_green
            1 -> if (Settings.get(requireContext()).amountColorRed) R.color.amount_green else R.color.amount_red
            else -> 0
        }
        val amountColor = if (amountColorRes != 0 && tab.bx == 0 && !tab.isNotInclude) {
            androidx.core.content.ContextCompat.getColor(requireContext(), amountColorRes)
        } else {
            amountDefaultColor
        }
        // 原版 updateAmountTextColor() 把同一个颜色同时设给金额和币种两个 TextView
        binding.tvAmount.setTextColor(amountColor)
        binding.tvCurrency.setTextColor(amountColor)

        val amount = parseAmount(state.amountText)
        binding.tvAmount.text = if (amount == 0.0 && state.amountText == "0") "0.00" else AmountUtils.plain(amount)

        val account = state.accounts.firstOrNull { it.id == tab.accountId }
        // 原版 DetailCreateFragment.27：组合账户时账户行换成「账户 金额」多行文本（主色、隐藏图标）
        val multiText = dev.shoreninth.rine.detail.extra.ComboSplitter.accountText(
            tab.multiAccounts,
            state.accounts.associate { it.id to it.name }
        )
        val accountTextColor = dev.shoreninth.rine.core.widget.WidgetUtils.colorOnSurface(requireContext())
        val accountPrimaryColor = dev.shoreninth.rine.core.widget.WidgetUtils.colorPrimary(requireContext())
        binding.tvAccount.text = multiText ?: account?.name ?: getString(R.string.new_detail_no_type)
        binding.tvAccount.isSingleLine = multiText == null
        binding.tvAccount.setTextColor(if (multiText != null) accountPrimaryColor else accountTextColor)
        binding.imgAccount.visibility = if (multiText != null) View.GONE else View.VISIBLE
        if (multiText == null) {
            dev.shoreninth.rine.core.util.AccountIconBinder.bind(binding.imgAccount, account)
        }

        // 转账/借贷都换成「转出 → 转入」两行（原版 layout_account2），
        // 之前这里只判 isTransfer()，借贷页任何一次 render 都会把两行账户行整体隐藏
        val twoAccounts = detailType() == 2 || detailType() == 3
        binding.layoutAccount.visibility = if (twoAccounts) View.GONE else View.VISIBLE
        binding.layoutAccount2.visibility = if (twoAccounts) View.VISIBLE else View.GONE
        val account2 = state.accounts.firstOrNull { it.id == tab.account2Id }
        binding.tvAccountFrom.text = multiText ?: account?.name ?: getString(R.string.new_detail_no_type)
        binding.tvAccountFrom.isSingleLine = multiText == null
        binding.tvAccountFrom.setTextColor(if (multiText != null) accountPrimaryColor else accountTextColor)
        binding.imgAccountFrom.visibility = if (multiText != null) View.GONE else View.VISIBLE
        if (multiText == null) {
            dev.shoreninth.rine.core.util.AccountIconBinder.bind(binding.imgAccountFrom, account)
        }
        binding.tvAccountTo.text = account2?.name ?: getString(R.string.new_detail_no_type)
        dev.shoreninth.rine.core.util.AccountIconBinder.bind(binding.imgAccountTo, account2)

        val cal = Calendar.getInstance().apply { timeInMillis = state.time }
        chipDate?.setText(
            DateUtils.dayChip(state.time, Settings.get(requireContext()).shortDateFormat)
        )
        chipTime?.setText(
            String.format(java.util.Locale.getDefault(), "%02d:%02d",
                cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        )
        chipMember?.setText(tab.memberName.ifEmpty { "自己" })
        chipTag?.setText(if (state.tagIds.isEmpty()) getString(R.string.detail_tag_none) else "#" + state.tagName.replace(",", " #"))
        chipShop?.setText(state.shopName.ifEmpty { getString(R.string.detail_shop_none) })
        chipPreferential?.setText(
            if (tab.preferentialAmount > 0) getString(
                R.string.detail_create_preferential, AmountUtils.display(tab.preferentialAmount, false)
            ) else getString(R.string.detail_create_preferential_none)
        )
        chipPreferential?.updateTextColor(tab.preferentialAmount > 0)
        // 原版 DetailCreateFragment.27：组合支付时隐藏优惠 chip（chips2.f1926n）
        chipPreferential?.visibility =
            if (multiText != null && detailType() == 0) View.GONE else View.VISIBLE
        // 应收/应付：应付款/应收款高亮，已付款/已收款不高亮（原版 pre_income 系列）
        val income = detailType() == 1
        chipPre?.setText(
            when {
                tab.isPre -> if (income) getString(R.string.pre_income) else getString(R.string.pre_speeding)
                income -> getString(R.string.pre_income_none)
                else -> getString(R.string.pre_speeding_none)
            }
        )
        chipPre?.updateTextColor(tab.isPre)
        chipInclude?.setText(includeChipText())
        // 原版 DetailCreateFragment.java:229：任一开关为真即高亮（不计入预算 或 不计入预收预支）
        chipInclude?.updateTextColor(tab.isNotInclude || tab.notIncludeBudget)
        // 借贷页「收款日 / 还款日」（原版 updateBorrowDateText：借出=收款日，其余=还款日）
        if (detailType() == 3) {
            val lend = tab.itemTypeName == "借出"
            chipBorrowDate?.setText(
                if (tab.borrowDate > 0)
                    DateUtils.relativeDay(tab.borrowDate) + " " + getString(
                        if (lend) R.string.detail_create_borrow_date_collect2
                        else R.string.detail_create_borrow_date_repay2
                    )
                else getString(
                    if (lend) R.string.detail_create_borrow_date_collect
                    else R.string.detail_create_borrow_date_repay
                )
            )
            chipBorrowDate?.updateTextColor(tab.borrowDate > 0)
        }
        // 币种行（原版 DetailCreateFragment.java:808-815）：只有「明细币种 ≠ 本位币」才显示，
        // 文案「明细币种→本位币 = 折合」；明细币种默认跟随账户币种，可在币种 chip 里改。
        val table = currencyTable
        val accountCurrency = account?.currency ?: 0
        val detailCurrency = if (state.currency >= 0) state.currency else accountCurrency
        val showCurrency = Settings.get(requireContext()).showCurrency
        if (table == null || !showCurrency || detailCurrency == table.baseCurrencyId || table.isBase(detailCurrency)) {
            binding.tvCurrency.visibility = View.GONE
        } else {
            binding.tvCurrency.visibility = View.VISIBLE
            // 原版 DetailCreateFragment.java:808-815 传的是本位币金额 f1877a（= 原币金额按汇率折算），
            // 之前用 fromBase 把方向弄反了，显示的仍是原币金额。
            val baseAmount = if (state.currencyAmount > 0) {
                table.toBase(state.currencyAmount, detailCurrency)
            } else {
                amount
            }
            binding.tvCurrency.text = getString(
                R.string.currency_to_rmb,
                table.entity(detailCurrency).code,
                table.entity(table.baseCurrencyId).code,
                AmountUtils.plain(baseAmount)
            )
        }
        // 手续费/利息/退款/币种/报销 chip 的文案与高亮
        renderBxChip()
        renderHandlingFeeChip()
        renderInterestChip()
        renderRefundChip()
        renderCurrencyChip()
        renderInstallmentChip()
        renderLocation()
        updateChipVisibility()
        binding.tvPhoto.text = if (state.images.isEmpty()) "图片" else state.images.size.toString() + " 张图片"
        binding.tvRemark.text = state.remark.ifEmpty { getString(R.string.new_detail_remark) }
    }

    private var chipDate: DetailActionChip? = null
    private var chipTime: DetailActionChip? = null
    private var chipMember: DetailActionChip? = null
    private var chipTag: DetailActionChip? = null
    private var chipShop: DetailActionChip? = null
    private var chipPreferential: DetailActionChip? = null
    private var chipHandlingFee: DetailActionChip? = null
    private var chipInterest: DetailActionChip? = null
    private var chipBorrowDate: DetailActionChip? = null
    private var chipCurrency: DetailActionChip? = null
    private var chipBx: DetailActionChip? = null
    private var chipRefund: DetailActionChip? = null
    private var chipInstallment: DetailActionChip? = null
    private var chipPre: DetailActionChip? = null
    private var chipInclude: DetailActionChip? = null
    /** 明细功能「排序/隐藏」配置（ConfigEntity.detailAction）：type -> Config(order, hide)。 */
    private var chipConfigs: Map<Int, DetailActionChip.Config> = emptyMap()
    private var chipConfigJson: String? = null
    /** 币种表，用于「币种→本位币」行（原版 :808-815）。 */
    private var currencyTable: ExtraCurrencyTable? = null
    private var chipSignature: List<Any?>? = null
    /**
     * chip 显隐，对齐原版 DetailCreateFragment.updateChip()：只有支出/收入才有第二行
     * （报销/退款/应收应付/计入收支），转账与借贷整行隐藏；优惠只有支出；
     * 分期只有「信用卡 + 支出」，但编辑分期明细时文案显示「分期第 N 期」。
     */
    private fun updateChipVisibility() {
        val s = Settings.get(requireContext())
        val type = detailType()
        val credit = state.accounts.firstOrNull { it.id == tab.accountId }?.type == AccountEntity.TYPE_CREDIT
        // 借贷页「还款 / 收款」分类没有日期 chip（原版 selected.g() 判断）
        val repay = type == 3 && (tab.itemTypeName == "还款" || tab.itemTypeName == "收款")
        // 原版 DetailCreateFragment.updateChip()（:151-190）的 chip 显隐矩阵
        setChipVisible(chipTime, 1, !s.hideTime)
        setChipVisible(chipMember, 2, type in 0..1 && !s.hideMember)
        setChipVisible(chipTag, 3, !s.hideTag)
        setChipVisible(chipShop, 4, type in 0..1 && !s.hideShop)
        // 原版 DetailCreateFragment.27：组合支付时优惠 chip 整行隐藏
        setChipVisible(
            chipPreferential, 5,
            type == 0 && !s.hidePreferential && tab.multiAccounts.isEmpty()
        )
        // 手续费只有转账（5/2）、利息只有借贷的还款/收款（5/3），配置未分 subType 故不按 hide 隐藏。
        // 编辑已有明细时这两个 chip 不显示（原版 DetailCreateFragment.java:167-177 updateChip() 的编辑态门控）。
        setChipVisible(chipHandlingFee, -1, type == 2 && state.editingId == 0L)
        setChipVisible(chipInterest, -1, type == 3 && repay && state.editingId == 0L)
        // 借贷未选分类时不显示收款日/还款日（原版 updateBorrowDateText() :103-111）
        setChipVisible(chipBorrowDate, 6, type == 3 && !repay && tab.itemTypeId > 0L)
        setChipVisible(chipCurrency, 7, !s.hideCurrency)
        setChipVisible(chipBx, 8, type == 0)
        // 组合支付时退款 chip 隐藏（原版 updateRefundText() :272-287）
        setChipVisible(chipRefund, 9, type in 0..1 && tab.multiAccounts.isEmpty())
        // 分期 chip（原版 DetailCreateFragment.java:703-707 账户观察者）：支出 + 信用卡即可见，
        // 新建态点它「保存后去设分期」，编辑分期明细时文案变「分期第 N 期」（:628-633）；
        // 组合支付隐藏（:768-770）。
        setChipVisible(chipInstallment, 10, type == 0 && credit && tab.multiAccounts.isEmpty())
        setChipVisible(chipPre, 11, type in 0..1)
        setChipVisible(chipInclude, 12, type in 0..1)
        // 第二行 chips（layout_more）只有支出/收入才有
        binding.chips2.visibility = if (type in 0..1) View.VISIBLE else View.GONE
    }

    /**
     * 单个 chip 的显隐：先看本 Tab 的条件，再看明细功能配置里的「隐藏」。
     * [configType] < 0 表示该 chip 的配置无法按类型区分（如手续费/利息共用 type 5）。
     */
    private fun setChipVisible(chip: DetailActionChip?, configType: Int, visible: Boolean) {
        chip ?: return
        val hiddenByConfig = configType >= 0 && chipConfigs[configType]?.hide == true
        chip.visibility = if (visible && !hiddenByConfig) View.VISIBLE else View.GONE
    }

    /** 记账页显示项（hide_*）或明细功能配置可能在设置页改过，回到本页时按需重建 chip 行。 */
    fun refreshChips() {
        if (chipSignatureOf() == chipSignature) return
        setupChips()
        render()
    }

    private fun chipSignatureOf(): List<Any?> {
        val s = Settings.get(requireContext())
        return listOf(
            s.hideTime, s.hideMember, s.hideTag, s.hideShop, s.hidePreferential,
            s.hideCurrency, s.showCurrency, chipConfigJson
        )
    }

    /**
     * 解析 ConfigEntity.detailAction（JSON，见 manage/DetailActionConfigActivity）：
     * {"list":[{"items":[{"type":0,"order":0,"hide":false}]}]} -> type -> Config。
     */
    private fun parseChipConfigs(json: String?): Map<Int, DetailActionChip.Config> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = Gson().fromJson(json, JsonObject::class.java)
            val map = HashMap<Int, DetailActionChip.Config>()
            root?.getAsJsonArray("list")?.forEach { group ->
                group.asJsonObject.getAsJsonArray("items")?.forEach { item ->
                    val obj = item.asJsonObject
                    val typeElement = obj.get("type") ?: return@forEach
                    val type = typeElement.asInt
                    map[type] = DetailActionChip.Config(
                        order = obj.get("order")?.asInt ?: type,
                        hide = obj.get("hide")?.asBoolean ?: false
                    )
                }
            }
            map
        }.getOrDefault(emptyMap())
    }
    /**
     * 生成 chip 行（原版 DetailCreateFragment.java:519-520 的 chips.c(false) / chips2.b(false)）：
     * 顺序与隐藏来自明细功能配置，文案与显隐由 render() / updateChipVisibility() 设置。
     */
    private fun setupChips() {
        chipSignature = chipSignatureOf()
        val s = Settings.get(requireContext())

        binding.chips.removeAllViews()
        binding.chips.buildChips(false, chipConfigs)
        binding.chips2.removeAllViews()
        binding.chips2.buildChips(false, chipConfigs)

        chipDate = binding.chips.chip0
        chipTime = binding.chips.chip1
        chipMember = binding.chips.chip2
        chipTag = binding.chips.chip3
        chipShop = binding.chips.chip4
        chipPreferential = binding.chips.chipPreferentialNone
        chipHandlingFee = binding.chips.chipHandlingFee
        chipInterest = binding.chips.chipInterest
        chipBorrowDate = binding.chips.chip6
        chipCurrency = binding.chips.chip7
        // 原版 DetailCreateFragment.java:815：币种 chip 文案 = 当前明细币种名（见 renderCurrencyChip）
        chipCurrency?.setText(ExtraCurrencyTable.RMB.name)
        chipBx = binding.chips2.chip8
        chipRefund = binding.chips2.chip9
        chipInstallment = binding.chips2.chip10
        chipPre = binding.chips2.chip11
        chipInclude = binding.chips2.chip12

        // 原版 DetailCreateFragment.java:594-648 的点击接线
        chipDate?.setOnClickListener { pickDate() }
        chipTime?.setOnClickListener { pickTime() }
        chipTime?.visibility = if (s.hideTime) View.GONE else View.VISIBLE
        chipMember?.setOnClickListener { showMemberDialog() }
        chipMember?.visibility = if (s.hideMember) View.GONE else View.VISIBLE
        chipTag?.setOnClickListener { showTagDialog() }
        chipTag?.visibility = if (s.hideTag) View.GONE else View.VISIBLE
        chipShop?.setOnClickListener { showShopDialog() }
        chipShop?.visibility = if (s.hideShop) View.GONE else View.VISIBLE
        chipPreferential?.setOnClickListener { showPreferentialDialog() }
        chipBorrowDate?.setOnClickListener { pickBorrowDate() }
        chipCurrency?.visibility = if (s.hideCurrency) View.GONE else View.VISIBLE
        chipBx?.setOnClickListener {
            // 原版 detail/v.java:123-141 case5：
            // 非报销 → 待报销；待报销 → 非报销；已报销 → 二次确认后回到「待报销」（不是直接回到非报销）
            when (tab.bx) {
                2 -> dev.shoreninth.rine.bx.BxUi.confirm(
                    requireContext(),
                    R.string.bx_finish_tip_title,
                    R.string.bx_finish_tip_msg,
                    R.string.bx_finish_tip_btn
                ) {
                    tab.bx = 1
                    renderBxChip()
                }
                1 -> {
                    tab.bx = 0
                    renderBxChip()
                }
                else -> {
                    tab.bx = 1
                    renderBxChip()
                }
            }
        }
        // 原版 DetailCreateFragment.java:594-648 的点击接线
        chipHandlingFee?.setOnClickListener { showHandlingFeeDialog() }
        chipInterest?.setOnClickListener { showInterestDialog() }
        chipCurrency?.setOnClickListener { showCurrencyDialog() }
        chipRefund?.setOnClickListener { openRefund() }
        chipInstallment?.setOnClickListener { onInstallmentClick() }
        chipPre?.setOnClickListener {
            tab.isPre = !tab.isPre
            render()
        }
        chipInclude?.setOnClickListener { showIncludeDialog() }
        // 原版 DetailCreateFragment.java:521-523：编辑态才可点位置 chip
        binding.tvAddress.setOnClickListener { if (state.editingId > 0L) showLocationDialog() }

        renderBxChip()
        renderHandlingFeeChip()
        renderInterestChip()
        renderRefundChip()
        renderCurrencyChip()
        renderLocation()
        applyModeUi()
        updateChipVisibility()
    }

    /**
     * 按当前 Tab 调整账户行、次行 chips 与分类入口（对齐原版 DetailCreateFragment.java:511-648）：
     * - 支出/收入：显示普通账户行，标题「付款账户」「收款账户」
     * - 转账/借贷：隐藏普通账户行，改用「转出 → 转入」两行，且次行 chips（layout_more）不显示
     * - 转账：中间图标为「互换」，点击交换两个账户
     * - 借贷：分类不可点（原版不注册点击，且 tv_type_name 无右侧箭头）
     */
    private fun applyModeUi() {
        val type = detailType()
        val twoAccounts = type == 2 || type == 3

        // 原版 :542-555：账户行标题按记账类型给
        binding.tvAccountTitle.setText(
            if (type == 1) R.string.new_detail_account_title_income else R.string.new_detail_account_title_speeding
        )
        binding.layoutAccount.visibility = if (twoAccounts) View.GONE else View.VISIBLE
        binding.layoutAccount2.visibility = if (twoAccounts) View.VISIBLE else View.GONE

        // 原版 :644-648：只有支出/收入才显示第二行 chip（layout_more）
        binding.layoutMore.visibility = if (type in 0..1) View.VISIBLE else View.GONE

        // 原版 :560-570：转账时中间图标是「互换」，点击交换转出/转入账户
        if (type == 2) {
            binding.imgTransfer.setImageResource(R.drawable.ic_arrow_swap)
            binding.imgTransfer.setOnClickListener {
                val from = tab.accountId
                tab.accountId = tab.account2Id
                tab.account2Id = from
                render()
            }
        } else {
            binding.imgTransfer.setImageResource(R.drawable.ic_arrow_transfer)
            binding.imgTransfer.setOnClickListener(null)
        }

        // 原版 DetailCreateFragment.java:599-607：借贷页分类不能改
        val borrow = type == 3
        binding.layoutType.isClickable = !borrow
        if (borrow) {
            binding.tvTypeName.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
        } else {
            binding.tvTypeName.setCompoundDrawablesWithIntrinsicBounds(
                0, 0, R.drawable.ic_ui_arrow, 0
            )
        }
        updateChipVisibility()
    }

    /** 「计入收支和预算」chip 文案：两个勾选状态组合出四种（原版 detail_not_include_* 四态）。 */
    private fun includeChipText(): String = getString(
        when {
            tab.isNotInclude && tab.notIncludeBudget -> R.string.detail_not_include_all
            tab.isNotInclude -> R.string.detail_not_include_speeding
            tab.notIncludeBudget -> R.string.budget_not_include
            else -> R.string.detail_include_all
        }
    )

    /**
     * 原版「统计设置」对话框：两个独立勾选项（不计入收支 / 不计入预算），
     * 关闭时把结果写回 chip 与状态。
     */
    private fun showIncludeDialog() {
        val checked = booleanArrayOf(tab.isNotInclude, tab.notIncludeBudget)
        requireContext().chooseMany("统计设置", listOf("不计入收支", "不计入预算"), checked) { result ->
            tab.isNotInclude = result[0]
            tab.notIncludeBudget = result[1]
            chipInclude?.setText(includeChipText())
            chipInclude?.updateTextColor(tab.isNotInclude || tab.notIncludeBudget)
            render()
        }
    }

    /** 报销 chip 文案与着色（非报销/待报销/已报销）。 */
    private fun renderBxChip() {
        val chip = chipBx ?: return
        chip.setText(
            when (tab.bx) {
                1 -> getString(R.string.bx_wait)
                2 -> getString(R.string.bx_finish)
                else -> getString(R.string.bx_none)
            }
        )
        chip.updateTextColor(tab.bx != 0)
    }

    private fun showPreferentialDialog() {
        requireContext().showLedgerPicker { close ->
            AmountPanel("优惠金额", tab.preferentialAmount, close) { value ->
                tab.preferentialAmount = value
                render()
            }
        }
    }

    /** 手续费 chip（原版 updateHandlingFeeText：0=无手续费/补贴，>0=手续费，<0=补贴）。 */
    private fun renderHandlingFeeChip() {
        val fee = tab.handlingFee
        chipHandlingFee?.setText(
            when {
                fee > 0 -> getString(R.string.detail_create_handling_fee2, AmountUtils.display(fee, false))
                fee < 0 -> getString(R.string.detail_create_handling_fee3, AmountUtils.display(-fee, false))
                else -> getString(R.string.detail_create_handling_fee)
            }
        )
        chipHandlingFee?.updateTextColor(fee != 0.0)
    }

    /** 利息 chip（原版 updateInterestText：0=无利息，>0=含利息）。 */
    private fun renderInterestChip() {
        val interest = tab.interest
        chipInterest?.setText(
            if (interest > 0) getString(R.string.detail_create_interest2, AmountUtils.display(interest, false))
            else getString(R.string.detail_create_interest)
        )
        chipInterest?.updateTextColor(interest > 0)
    }

    /** 退款 chip（原版 updateRefundText：无退款 / 已退款 %s）。 */
    private fun renderRefundChip() {
        val refund = tab.refundAmount
        chipRefund?.setText(
            if (refund > 0) getString(R.string.detail_refund_amount, AmountUtils.display(refund, false))
            else getString(R.string.detail_refund_amount_none)
        )
        chipRefund?.updateTextColor(refund > 0)
    }

    /** 分期 chip（原版 DetailCreateFragment.java:628-633：编辑分期明细时显示「分期第 N 期」）。 */
    private fun renderInstallmentChip() {
        val count = tab.installment
        chipInstallment?.setText(
            if (count > 0) getString(R.string.cycle_installment_item_count2, count)
            else getString(R.string.cycle_installment)
        )
        chipInstallment?.updateTextColor(count > 0)
    }

    /**
     * 位置 chip（原版 DetailCreateFragment.java:828-838）：只有编辑态且定位有效才显示；
     * 文案取 LocationEntity.a()（完整/简略地址随 x9.d.d 切换），空则提示未解析到地址。
     */
    private fun renderLocation() {
        val location = state.location
        val text = locationText(location)
        val valid = state.editingId > 0L && location != null &&
            !(location.latitude == 0.0 && location.longitude == 0.0 && text.isEmpty())
        binding.tvAddress.visibility = if (valid) View.VISIBLE else View.GONE
        if (valid) {
            binding.tvAddress.text = text.ifEmpty { getString(R.string.setting_location_no_address) }
        }
    }

    /** 原版 LocationEntity.a()：完整地址优先与否由「显示完整/简略地址」静态开关决定。 */
    private fun locationText(location: dev.shoreninth.rine.data.entity.LocationEntity?): String {
        if (location == null) return ""
        val address = location.address.orEmpty()
        val detail = location.addressDetail.orEmpty()
        return if (state.locationShowDetail) detail.ifEmpty { address } else address.ifEmpty { detail }
    }

    /**
     * 位置 chip 点击（原版 detail/v.java:103-121 case 4 + account/p.java:66-106）：
     * 完整/简略地址都齐全时 4 项（可切换简略/完整显示），否则 3 项；顺序为
     * 在地图中查看 / [显示简略地址] / 编辑地址 / 删除（保存后生效）。
     */
    private fun showLocationDialog() {
        val location = state.location
        if (location == null) {
            toast(getString(R.string.error_context_null))
            return
        }
        val address = location.address.orEmpty()
        val detail = location.addressDetail.orEmpty()
        val hasBoth = address.isNotEmpty() && detail.isNotEmpty() && address != detail
        val items = resources.getStringArray(
            if (hasBoth) R.array.detail_location else R.array.detail_location2
        ).toMutableList()
        if (hasBoth && state.locationShowDetail) {
            items[1] = getString(R.string.detail_location_item)
        }
        dev.shoreninth.rine.transfer.TransferUi.listPick(requireContext(), items) { which ->
            // 3 项：0=地图 1=编辑 2=删除；4 项：0=地图 1=切换显示 2=编辑 3=删除
            val editIndex = if (hasBoth) 2 else 1
            val deleteIndex = if (hasBoth) 3 else 2
            when {
                which == 0 -> openLocationInMap(location)
                which == 1 && hasBoth -> {
                    state.locationShowDetail = !state.locationShowDetail
                    // 原版 c3/e.java:192 把 x9.d.d 落库 app_config "location_show_detail"，跨明细/重启保持
                    val value = state.locationShowDetail
                    viewLifecycleOwner.lifecycleScope.launch {
                        runCatching {
                            AppDatabase.get(requireContext()).appConfigDao().put(
                                dev.shoreninth.rine.data.entity.AppConfigEntity(
                                    key = "location_show_detail",
                                    value = value.toString()
                                )
                            )
                        }
                        render()
                    }
                }
                which == editIndex -> editLocation(location)
                which == deleteIndex -> {
                    state.location = null
                    render()
                }
            }
        }
    }

    private fun openLocationInMap(location: dev.shoreninth.rine.data.entity.LocationEntity) {
        try {
            startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("geo:${location.latitude},${location.longitude}")
                )
            )
        } catch (e: Exception) {
            toast("请先安装地图应用，如高德地图、百度地图等")
        }
    }

    private fun editLocation(location: dev.shoreninth.rine.data.entity.LocationEntity) {
        // 原版走 onActivityResult(REQUEST=10)；这里必须用 ActivityResult launcher，否则 chip 不刷新。
        locationLauncher.launch(dev.shoreninth.rine.extra.LocationEditActivity.create(requireContext(), location.id))
    }

    /**
     * 分期 chip 点击（原版 detail/v.java:73-101 case 3）：
     * - 预记账不允许分期，弹「应付款与分期不支持同时设置哦」；
     * - 新建支出：保存后直接进分期创建页；
     * - 编辑分期明细：存在对应分期任务就打开任务详情，任务已删则清掉分期标记再保存；
     * - 编辑普通明细：直接保存（原版 executeSave(false, true, false)）。
     */
    private fun onInstallmentClick() {
        val activity = activity as? DetailCreateActivity ?: return
        if (tab.isPre) {
            toast(getString(R.string.detail_pre_not_support_installment))
            return
        }
        if (state.editingId == 0L) {
            activity.saveForInstallment()
            return
        }
        val detail = activity.editingDetail()
        if (detail != null && detail.from == DetailEntity.FROM_CYCLE && tab.installment > 0) {
            viewLifecycleOwner.lifecycleScope.launch {
                val cycle = runCatching {
                    AppDatabase.get(requireContext()).cycleDao().find(detail.cycleId)
                }.getOrNull()
                if (cycle != null) {
                    dev.shoreninth.rine.detail.extra.InstallmentDetailActivity.start(
                        requireContext(), detail.cycleId
                    )
                } else {
                    tab.installment = 0
                    renderInstallmentChip()
                    activity.saveNow()
                }
            }
        } else {
            activity.saveNow()
        }
    }

    /** 币种 chip（原版 DetailCreateFragment.java:815：全 Tab 可见，文案 = 明细币种名）。 */
    private fun renderCurrencyChip() {
        val accountCurrency = state.accounts.firstOrNull { it.id == tab.accountId }?.currency ?: 0
        val currency = if (state.currency >= 0) state.currency else accountCurrency
        chipCurrency?.setText(currencyTable?.nameOf(currency) ?: ExtraCurrencyTable.RMB.name)
    }

    private fun showHandlingFeeDialog() {
        if (detailType() != 2) return
        val amount = parseAmount(state.amountText)
        if (amount <= 0.005) {
            toast(getString(R.string.detail_create_handling_tip))
            return
        }
        requireContext().pickTransferFee(amount, tab.handlingFee, tab.handlingFeeOutInclude) { fee, included ->
            tab.handlingFee = fee
            tab.handlingFeeOutInclude = included
            renderHandlingFeeChip()
        }
    }

    private fun showInterestDialog() {
        if (detailType() != 3) return
        val amount = parseAmount(state.amountText)
        if (amount <= 0.005) {
            toast(getString(R.string.detail_create_handling_tip))
            return
        }
        requireContext().pickInterest(amount, tab.interest) { interest ->
            tab.interest = interest
            renderInterestChip()
        }
    }

    /**
     * 币种（原版 showCurrencyDialog）：打开 DetailCurrencyActivity，
     * 返回 明细金额 / 明细币种金额 / 明细币种 / 两个账户金额，回填后重绘。
     */
    private fun showCurrencyDialog() {
        val account = state.accounts.firstOrNull { it.id == tab.accountId }
        val account2 = state.accounts.firstOrNull { it.id == tab.account2Id }
        val amount = parseAmount(state.amountText)
        val currency = if (state.currency >= 0) state.currency else (account?.currency ?: 0)
        val intent = dev.shoreninth.rine.extra.DetailCurrencyActivity.create(
            requireContext(),
            amount,
            if (state.currencyAmount > 0) state.currencyAmount else amount,
            currency,
            account?.currency ?: 0,
            if (tab.accountAmount > 0) tab.accountAmount else amount,
            account2?.currency ?: 0,
            if (tab.accountAmount2 > 0) tab.accountAmount2 else amount,
            detailType()
        )
        currencyLauncher.launch(intent)
    }

    private fun onCurrencyPicked(resultCode: Int, data: android.content.Intent?) {
        if (resultCode != android.app.Activity.RESULT_OK || data == null) return
        state.currency = data.getIntExtra(
            dev.shoreninth.rine.extra.DetailCurrencyActivity.EXTRA_RESULT_CURRENCY, state.currency
        )
        state.currencyAmount = data.getDoubleExtra(
            dev.shoreninth.rine.extra.DetailCurrencyActivity.EXTRA_RESULT_CURRENCY_AMOUNT, state.currencyAmount
        )
        tab.accountAmount = data.getDoubleExtra(
            dev.shoreninth.rine.extra.DetailCurrencyActivity.EXTRA_RESULT_ACCOUNT_AMOUNT, tab.accountAmount
        )
        tab.accountAmount2 = data.getDoubleExtra(
            dev.shoreninth.rine.extra.DetailCurrencyActivity.EXTRA_RESULT_ACCOUNT_AMOUNT2, tab.accountAmount2
        )
        val amount = data.getDoubleExtra(
            dev.shoreninth.rine.extra.DetailCurrencyActivity.EXTRA_RESULT_AMOUNT, 0.0
        )
        if (amount > 0) (activity as? DetailCreateActivity)?.setAmount(amount)
        render()
    }

    /**
     * 退款（原版 showRefundDialog）：新建明细时只是为了「预填退款记录」，
     * 所以 saveDb=false、detailId=0，返回的 JSON 存进本 Tab 状态，保存时随明细落库。
     */
    private fun openRefund() {
        if (detailType() !in 0..1) return
        val amount = parseAmount(state.amountText)
        if (amount <= 0.005) {
            toast(getString(R.string.detail_create_handling_tip))
            return
        }
        val records = runCatching {
            dev.shoreninth.rine.detail.extra.RefundCodec.listFromJson(tab.refundJson)
        }.getOrDefault(emptyList())
        // 原版 detail/u.java:74-83：当前没有退款记录时直接打开退款录入页，有记录才进列表。
        if (tab.refundAmount <= 0.005) {
            val currency = if (state.currency >= 0) state.currency else 0
            val record = dev.shoreninth.rine.detail.extra.RefundRecord(
                amount = amount,
                currency = currency,
                time = System.currentTimeMillis(),
                accountId = tab.accountId,
                baseAmount = amount,
                accountAmount = amount
            )
            refundFormLauncher.launch(
                dev.shoreninth.rine.detail.extra.DetailRefundActivity.create(
                    requireContext(), detailType(), record, false, false, 0L
                )
            )
            return
        }
        val intent = dev.shoreninth.rine.detail.extra.DetailRefundListActivity.create(
            requireContext(),
            detailType(),
            records,
            (amount - tab.refundAmount).takeIf { it > 0 } ?: amount,
            tab.accountId,
            if (state.currency >= 0) state.currency else 0,
            false,
            0L
        )
        refundLauncher.launch(intent)
    }

    private fun onRefundPicked(resultCode: Int, data: android.content.Intent?) {
        if (resultCode != android.app.Activity.RESULT_OK || data == null) return
        val records = runCatching {
            dev.shoreninth.rine.detail.extra.RefundCodec.listFromJson(
                data.getStringExtra(dev.shoreninth.rine.detail.extra.DetailRefundListActivity.EXTRA_RESULT)
            )
        }.getOrDefault(emptyList())
        applyRefundRecords(records)
    }

    private fun applyRefundRecords(records: List<dev.shoreninth.rine.detail.extra.RefundRecord>) {
        tab.refundJson = dev.shoreninth.rine.detail.extra.RefundCodec.listToJson(records)
        tab.refundAmount = records.sumOf { if (it.baseAmount > 0) it.baseAmount else it.amount }
        tab.refundCurrencyAmount = records.sumOf { it.amount }
        tab.refundAccountId = records.lastOrNull()?.accountId ?: 0L
        render()
    }

    // ---------------- 选择器 ----------------

    private fun pickDate() {
        dev.shoreninth.rine.bx.BxUi.pickDate(requireContext(), state.time) { picked ->
            state.time = picked
            render()
        }
    }

    private fun pickTime() {
        dev.shoreninth.rine.bx.BxUi.pickTime(requireContext(), state.time) { picked ->
            state.time = picked
            render()
        }
    }

    private fun pickBorrowDate() {
        fun update(value: Long) {
            tab.borrowDate = value
            render()
        }
        requireContext().showLedgerPicker { close ->
            DatePanel(tab.borrowDate, DatePart.DATE, close, clear = { close(); update(0L) },
                title = getString(R.string.detail_borrow_date_title)) { close(); update(it) }
        }
    }

    private fun showTypeDialog() {
        val context = requireContext()
        EntryCategoryPicker(context, detailType(), categories, subCategories, tab.typeId, tab.itemTypeId,
            onPick = { category, sub ->
                applyType(category.id, category.name, sub?.id ?: 0L, sub?.name.orEmpty(), sub?.icon ?: category.icon)
            },
            managementBook = entryBookId,
            launchEditor = { categoryEditor.launch(it) },
            excluded = tab.isNotInclude
        ).show()
    }

    /** 选中某个分类（一级 + 可选二级），同步到状态并刷新。 */
    private fun applyType(catId: Long, catName: String, subId: Long, subName: String, icon: String? = null) {
        tab.typeId = catId
        tab.typeName = catName
        tab.itemTypeId = subId
        tab.itemTypeName = subName
        typeIcon = icon
        adapter.setSelected(tab.typeId, subId)
        applyBorrowAccountLayout()
        render()
        applyTypeMap()
    }

    /**
     * 账户选择：原版是 AccountSelectDialog（底部弹窗：顶栏「← 账户」+「单选 | 组合」+
     * 按账户类型分组的账户列表，每行「图标 名称 余额」）。
     * 「组合」按账户拆行落库见 [dev.shoreninth.rine.detail.extra.ComboSplitter]：新建时保存拆行，
     * 编辑已存的组合明细时按关联组还原每个账户的金额，保存时整组重建。
     */
    /** 原版 DetailCreateFragmentViewModel.getAccountShowType(z4)：z4=true 对应「转出行/单行」。 */
    private fun accountShowType(isFromRow: Boolean): Int {
        val type = detailType()
        if (type != 2 && type != 3) return 0
        val name = tab.itemTypeName
        if (name.isEmpty()) return if (type == 2) 2 else 0
        if (type == 3) {
            val borrowIn = name == "借入" || name == "收款"
            return if (borrowIn) (if (isFromRow) 1 else 2) else (if (isFromRow) 2 else 1)
        }
        return if (name == "信用还款") (if (isFromRow) 4 else 5) else 2
    }

    /** 原版 AccountManageViewModel.loadList() 的 showType 过滤规则。 */
    private fun filterAccountsByShowType(accounts: List<AccountEntity>, showType: Int): List<AccountEntity> =
        when (showType) {
            1 -> accounts.filter { it.type == AccountEntity.TYPE_BORROW }
            2 -> accounts.filter { it.type != AccountEntity.TYPE_BORROW }
            3 -> accounts.filter { it.isHide }
            4 -> accounts.filter { it.type == AccountEntity.TYPE_CREDIT }
            5 -> accounts.filter { it.type != AccountEntity.TYPE_CREDIT && it.type != AccountEntity.TYPE_BORROW }
            else -> accounts
        }

    /** 原版 AccountSelectDialog.getAddChildIntent()：借贷对象单独走「借贷」类型新建。 */
    private fun showAccountAddIntent(showType: Int) {
        val context = requireContext()
        val names = resources.getStringArray(R.array.account_type_name)
        when (showType) {
            1 -> dev.shoreninth.rine.account.AccountEditActivity.start(
                context, AccountEntity.TYPE_BORROW, R.drawable.ic_account_borrow, "", names[AccountEntity.TYPE_BORROW]
            )
            4 -> dev.shoreninth.rine.extra.AccountBankSelectActivity.start(context, AccountEntity.TYPE_CREDIT)
            else -> dev.shoreninth.rine.account.AccountTypeSelectActivity.start(context)
        }
    }

    private fun showAccountDialog(toAccount: Boolean, fromRow: Boolean = !toAccount) {
        val showType = accountShowType(fromRow)
        val accounts = filterAccountsByShowType(state.accounts, showType)
        val canMulti = !toAccount && (state.editingId == 0L || tab.multiAccounts.isNotEmpty())
        val total = parseAmount(state.amountText)
        val empty = when (showType) {
            1 -> R.string.account_empty_tip_borrow
            4 -> R.string.account_empty_tip_credit
            else -> R.string.account_empty_tip
        }
        fun updateCombo(entries: List<MultiAccountEntry>) {
            tab.multiAccounts = entries.toMutableList()
            if (entries.isNotEmpty()) tab.accountId = entries.first().accountId
            (activity as? DetailCreateActivity)?.setAmount(dev.shoreninth.rine.detail.extra.ComboSplitter.sum(entries))
            render()
        }
        requireContext().showLedgerPicker { close ->
            EntryAccounts(accounts, if (toAccount) tab.account2Id else tab.accountId, total,
                if (toAccount) emptyList() else tab.multiAccounts, close,
                onAdd = { showAccountAddIntent(showType) }, allowColumns = showType != 1 && showType != 4,
                emptyText = getString(empty), onCombo = if (canMulti) ::updateCombo else null,
                onPick = { account ->
                    if (toAccount) {
                        tab.account2Id = account.id
                    } else {
                        tab.multiAccounts.clear()
                        tab.accountId = account.id
                        accountPickedByUser = true
                        saveTypeMap(accountId = account.id)
                    }
                    render()
                })
        }
    }

    private fun showTagDialog() {
        val context = requireContext()
        val bookId = entryBookId
        val options = tags.filterNot { it.isDelete }.map { Choice(it.id, it.name, it.groupId) }
        fun apply(ids: List<Long>) {
            state.tagIds = ids
            state.tagName = options.filter { it.id in ids }.joinToString(",") { it.name }
            render()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val groups = AppDatabase.get(context).tagGroupDao().all()
                .filter { !it.isDelete && bookIdMatches(it.bookId, bookId) }.map { Choice(it.id, it.name) }
            context.showLedgerPicker { close ->
                ChoicePanel("标签", options, state.tagIds, close, searchable = true, clearable = true,
                    multi = state.tagIds.size > 1 || Settings.get(context).tagMulti, switchable = true,
                    groups = groups, initialGroup = pendingTagGroupId, onDraft = ::apply, onAdd = { group ->
                        pendingTagGroupId = group
                        tagCreateLauncher.launch(dev.shoreninth.rine.manage.TagEditActivity.getIntentForCreate(context, bookId, group))
                    }) { ids, _ -> apply(ids) }
            }
        }
    }

    private fun showShopDialog() {
        val context = requireContext()
        val bookId = entryBookId
        val options = shops.filterNot { it.isDelete }.map { Choice(it.id, it.name, it.groupId) }
        viewLifecycleOwner.lifecycleScope.launch {
            val groups = AppDatabase.get(context).shopGroupDao().all()
                .filter { !it.isDelete && bookIdMatches(it.bookId, bookId) }.map { Choice(it.id, it.name) }
            context.showLedgerPicker { close ->
                ChoicePanel("商家", options, listOf(state.shopId), close, searchable = true, clearable = true,
                    groups = groups) { ids, _ ->
                    val shop = options.firstOrNull { it.id == ids.firstOrNull() }
                    state.shopId = shop?.id ?: 0L
                    state.shopName = shop?.name.orEmpty()
                    render()
                }
            }
        }
    }

    private fun showMemberDialog() {
        val options = members.filterNot { it.isDelete }.map { Choice(it.id, it.name) }
        val table = currencyTable
        val bookCurrency = table?.baseCurrencyId ?: 0
        val currency = if (state.currency > 0) state.currency else bookCurrency
        val bookAmount = parseAmount(state.amountText)
        val detailAmount = if (currency == bookCurrency) bookAmount
        else state.currencyAmount.takeIf { it > 0.0 } ?: bookAmount
        val detailRefund = if (currency == bookCurrency) tab.refundAmount else tab.refundCurrencyAmount
        val amountTarget = (detailAmount - detailRefund).coerceAtLeast(0.0)

        val split = MemberSplit(amountTarget, tab.memberAmounts) { value, save ->
            requireContext().showLedgerPicker { close ->
                AmountPanel(getString(R.string.vip_text_member_title), value, close, save = save)
            }
        }
        requireContext().showLedgerPicker { close ->
            ChoicePanel("角色", options, tab.memberIds, close, multi = tab.memberIds.size > 1,
                switchable = true, searchable = true, clearable = true, split = split) { ids, custom ->
                tab.memberIds = ids
                tab.memberName = options.filter { it.id in ids }.joinToString(",") { it.name }
                tab.memberAmounts = custom
                memberPickedByUser = true
                saveTypeMap(memberIds = ids)
                val allocated = BudgetCalc.allocateMemberAmounts(ids, custom, amountTarget).values.sum()
                if (allocated > amountTarget + 0.005) (activity as? DetailCreateActivity)?.setAmount(allocated)
                render()
            }
        }
    }

    private fun showRemarkDialog() {
        requireContext().showLedgerPicker { close ->
            RemarkPanel(state.remark, close) { text ->
                state.remark = text
                render()
            }
        }
    }

    private fun parseAmount(text: String): Double = try {
        if (text.isEmpty() || text == "-") 0.0 else text.toDouble()
    } catch (e: Exception) {
        0.0
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val ARG_MODE = "mode"

        fun newInstance(mode: Int): DetailCreateFragment = DetailCreateFragment().apply {
            arguments = Bundle().apply { putInt(ARG_MODE, mode) }
        }
    }
}
