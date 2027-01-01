package dev.shoreninth.rine.auto

import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import com.google.gson.Gson
import com.google.gson.JsonObject
import dev.shoreninth.rine.R
import dev.shoreninth.rine.auto.data.AutoSettings
import dev.shoreninth.rine.auto.parser.ParserModel
import dev.shoreninth.rine.bx.BxActivity
import dev.shoreninth.rine.bx.BxRelinkParams
import dev.shoreninth.rine.bx.PreActivity
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.util.CategoryIconBinder
import dev.shoreninth.rine.core.util.DateUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountBookEntity
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.CategoryEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.data.entity.MemberEntity
import dev.shoreninth.rine.data.entity.ShopEntity
import dev.shoreninth.rine.data.entity.SubCategoryEntity
import dev.shoreninth.rine.data.entity.TagEntity
import dev.shoreninth.rine.data.repo.EntryRepository
import dev.shoreninth.rine.data.repo.LedgerRepository
import dev.shoreninth.rine.data.repo.bookIdMatches
import dev.shoreninth.rine.databinding.AutoConfirmPanelBinding
import dev.shoreninth.rine.detail.DetailFormat
import dev.shoreninth.rine.detail.extra.ComboSplitter
import dev.shoreninth.rine.detail.extra.FeeSplitter
import dev.shoreninth.rine.detail.extra.InstallmentCreateActivity
import dev.shoreninth.rine.detail.extra.RefundParams
import dev.shoreninth.rine.detail.extra.RefundSearchActivity
import dev.shoreninth.rine.detail.widget.DetailActionChip
import dev.shoreninth.rine.extra.ExtraCurrency
import dev.shoreninth.rine.extra.ExtraCurrencyTable
import dev.shoreninth.rine.main.entry.CommonTypeAdapter
import dev.shoreninth.rine.main.entry.CommonTypeItem
import dev.shoreninth.rine.main.entry.EntryCategoryPicker
import dev.shoreninth.rine.main.entry.EntryModeTabs
import dev.shoreninth.rine.main.entry.EntryState
import dev.shoreninth.rine.main.entry.MultiAccountEntry
import dev.shoreninth.rine.main.entry.categoryColumns
import dev.shoreninth.rine.sms.SmsAuto
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.ui.Choice
import dev.shoreninth.rine.ui.ChoicePanel
import dev.shoreninth.rine.ui.DatePart
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.RemarkPanel
import dev.shoreninth.rine.ui.DatePanel
import dev.shoreninth.rine.main.entry.EntryAccounts
import dev.shoreninth.rine.ui.LedgerTheme
import dev.shoreninth.rine.data.repo.bookIdMatches
import dev.shoreninth.rine.data.entity.TagGroupEntity
import dev.shoreninth.rine.data.entity.ShopGroupEntity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 面板初始化需要一次性读出的数据。 */
private class LoadedData(
    val entity: DetailEntity,
    val books: List<AccountBookEntity>,
    val book: AccountBookEntity,
    val categories: List<CategoryEntity>,
    val subCategories: List<SubCategoryEntity>,
    val accounts: List<AccountEntity>,
    val tags: List<TagEntity>,
    val tagGroups: List<TagGroupEntity>,
    val shopGroups: List<ShopGroupEntity>,
    val members: List<MemberEntity>,
    val shops: List<ShopEntity>,
    val chipConfigs: Map<Int, DetailActionChip.Config>,
    val currencyTable: ExtraCurrencyTable,
    val usedCurrencies: List<ExtraCurrency>,
    val multiAccounts: List<MultiAccountEntry>,
    val category: CategoryEntity?,
    val subCategory: SubCategoryEntity?,
    val account: AccountEntity?,
    val account2: AccountEntity?
)

/** 切换 Tab / 账本后重新解析出来的默认值。 */
private class TypeDefaults(
    val category: CategoryEntity?,
    val subCategory: SubCategoryEntity?,
    val account: AccountEntity?
)

/**
 * 自动记账确认面板控制器（对齐原版 com.cxincx.xxjz.setting.auto.AutoWidget）。
 *
 * 原版是 BaseBottomSheetDialog + 多种 Dialog/Fragment 选择器；本工程悬浮窗里不能弹 Dialog，
 * 所以布局仍用原版 auto_widget_layout（四 Tab、分类、金额、常用分类宫格、账户、备注、chips、
 * 取消/草稿/保存），选择器统一改为面板内的 auto_confirm_picker 浮层。
 *
 * 与原版一致的交互：
 * - Tab 切换会重置当前 Tab 的类别/账户/报销/优惠等输入（原版 updateDetailType）；
 * - 常用分类宫格点击直接换类别；类别行可打开两级分类选择；
 * - 账户行选择付款/转出账户，转账时中间箭头可互换两个账户；
 * - chips 支持日期时间、角色、标签、商家、优惠、手续费、利息、还款日、报销、应收应付、统计设置；
 * - 存草稿走 AutoPipeline.saveDraft（原版草稿保存不关闭面板），保存走 AutoPipeline.saveConfirmed；
 * - 取消 = 关闭面板（忽略本条识别结果）。
 */
class AutoConfirmPanelController(
    private val context: Context,
    private val binding: AutoConfirmPanelBinding,
    private val model: ParserModel,
    private val packageName: String,
    /** 命中重复账单时为那条明细的 id，>0 时面板直接进入「该账单已添加」模式。 */
    private val existingDetailId: Long = 0L,
    /** 「打开明细」：宿主负责关面板并以新任务拉起明细编辑页。 */
    private val onOpenExisting: (Long) -> Unit = {},
    /** 「继续识别 / 删除重记」：宿主关面板后重新弹面板，true 表示先删掉命中的那条明细。 */
    private val onRestart: (Boolean) -> Unit = {},
    private val onClosed: () -> Unit
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val db by lazy { AppDatabase.get(context) }
    private val settingsCore by lazy { Settings.get(context) }
    private val autoSettings by lazy { AutoSettings.get(context) }
    private val mapper by lazy { AutoMapper(context, db, autoSettings) }
    private val repo by lazy { EntryRepository(db) }
    private val ledger by lazy { LedgerRepository(db) }
    private val gson by lazy { Gson() }

    private val state = EntryState()
    private val gridAdapter = CommonTypeAdapter(::onCommonTypeClick)

    private var entity: DetailEntity = DetailEntity()
    private var book: AccountBookEntity? = null
    private var allBooks: List<AccountBookEntity> = emptyList()
    private var allCategories: List<CategoryEntity> = emptyList()
    private var allSubs: List<SubCategoryEntity> = emptyList()
    private var accounts: List<AccountEntity> = emptyList()
    private var tagGroups: List<TagGroupEntity> = emptyList()
    private var shopGroups: List<ShopGroupEntity> = emptyList()
    private var tags: List<TagEntity> = emptyList()
    private var members: List<MemberEntity> = emptyList()
    private var shops: List<ShopEntity> = emptyList()
    private var chipConfigs: Map<Int, DetailActionChip.Config> = emptyMap()
    private var detailType by mutableIntStateOf(DetailEntity.TYPE_SPEEDING)

    /** 面板币种 id（原版 AutoWidget 只在短信来源显示币种 chip；0 = 人民币）。 */
    private var currencyId: Int = 0
    private var currencyTable: ExtraCurrencyTable? = null
    private var usedCurrencies: List<ExtraCurrency> = emptyList()

    /** 原版 AutoWidget:179 仅在来源为短信（i10 == 1/2）且未隐藏币种时显示币种 chip。 */
    private val allowCurrency: Boolean get() = packageName == SmsAuto.SOURCE

    private var chipDate: DetailActionChip? = null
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
    /** chips2 13/14/15：原版 AutoWidget 的「记为报销款 / 记为退款 / 记为应收应付」快捷关联。 */
    private var chipToBx: DetailActionChip? = null
    private var chipToRefund: DetailActionChip? = null
    private var chipToPre: DetailActionChip? = null

    private var pickerContent: View? = null

    /** 「下滑临时收起」状态机（原版 AutoWidget 的 BottomSheetBehavior 配置）。 */
    private var sheetCollapse: ConfirmSheetCollapse? = null

    private var loaded = false
    private var bound = false
    private var closed = false
    private var saving = false

    // ---------------------------------------------------------------- 宿主生命周期

    fun bind() {
        if (bound || closed) return
        bound = true
        val w = binding.autoWidget
        w.layoutCreate.isVisible = true
        w.layoutTip.isVisible = false
        w.tvTip.isVisible = false
        w.imgCamera.isVisible = false
        w.tvRemark.setOnClickListener { showRemarkPicker() }
        w.imgHistory.setOnClickListener { showRemarkPicker() }
        w.tvBook.setOnClickListener { if (!settingsCore.hideBook) showBookPicker() }
        w.layoutType.setOnClickListener { showTypePicker() }
        w.layoutAccount.setOnClickListener { showAccountPicker(false) }
        w.layoutAccount2.setOnClickListener { showAccountPicker(true) }
        w.imgTransfer.setOnClickListener { if (detailType == DetailEntity.TYPE_TRANSFER) swapAccounts() }
        w.btnCancel.setOnClickListener { close() }
        w.btnDraft.isVisible = true
        w.btnDraft.setOnClickListener { saveDraft() }
        w.btnSave.setOnClickListener { save() }
        (w.btnSave.layoutParams as? LinearLayout.LayoutParams)?.weight = 2f
        w.rvList.numColumns = categoryColumns(context)
        w.rvList.adapter = gridAdapter
        w.rvList.isNestedScrollingEnabled = false
        w.tab.ledgerContent {
            EntryModeTabs(selectedMode = detailType, onSelect = ::onTabChanged)
        }
        w.tvAmount.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                state.amountText = s?.toString().orEmpty()
                updateAmountColor()
                updateBalanceTip()
            }
        })
        // 原版 z.java case 0：点 dim 区在「展开 / 收起」之间切换（不是关闭；关闭走取消与返回键）。
        // 命中重复账单（已存在记录）时原版走普通 BottomSheetDialog，点外部即关闭。
        binding.autoConfirmDim.setOnClickListener {
            if (existingDetailId > 0L) close() else sheetCollapse?.toggle()
        }
        binding.autoConfirmPicker.setOnClickListener { hidePicker() }
        if (existingDetailId > 0L) {
            applyAlreadyAddedMode()
        } else {
            setupSheetCollapse()
            setupChips()
            load()
        }
    }

    /** 手势 + 收起/展开状态（只在新建账单的面板里启用，对齐原版 vm.c > 0 时不改 behavior）。 */
    private fun setupSheetCollapse() {
        val helper = ConfirmSheetCollapse(binding)
        sheetCollapse = helper
        helper.bind()
    }

    /** 宿主销毁时调用（原版 dismiss）。 */
    fun onHostDestroyed() {
        hidePicker()
        closed = true
        scope.cancel()
    }

    private fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        onClosed()
    }

    // ------------------------------------------------ 「该账单已添加」模式（原版 initViewOnEdit）

    /**
     * 原版 AutoWidget.initViewOnEdit：命中重复账单时不再展示新建区，只提示「该账单已添加」，
     * 三个按钮改成 打开明细（btnSave）/ 继续识别（btnDraft）/ 删除重记（btnCancel）。
     */
    private fun applyAlreadyAddedMode() {
        val w = binding.autoWidget
        val detailId = existingDetailId
        w.layoutCreate.isVisible = false
        w.layoutTip.isVisible = false
        w.tvBook.text = context.getString(R.string.app_name)
        w.tvBook.background = null
        w.tvBook.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
        w.tvBook.isClickable = false
        w.tvTip.error = false
        w.tvTip.setText(R.string.auto_tip_already_add)
        w.tvTip.isVisible = true
        if (autoSettings.editTipSeen) {
            w.layoutTip.isVisible = false
        } else {
            w.layoutTip.isVisible = true
            w.layoutTip.setOnClickCloseButtonListener { collapseEditTip(w.layoutTip) }
        }
        w.btnCancel.text = context.getString(R.string.auto_edit_replace)
        w.btnCancel.setTextColor(colorPrimary())
        w.btnCancel.setOnClickListener { restartWithModel(true) }
        w.btnDraft.isVisible = true
        w.btnDraft.text = context.getString(R.string.auto_create_already_add)
        w.btnDraft.setOnClickListener { restartWithModel(false) }
        w.btnSave.text = context.getString(R.string.auto_edit_already_add)
        w.btnSave.setOnClickListener { openExisting(detailId) }
        (w.btnSave.layoutParams as? LinearLayout.LayoutParams)?.weight = 2f
    }

    /** 原版 w.java case0：持久化「我知道了」，再用 300ms 高度动画把提示卡收起。 */
    private fun collapseEditTip(tip: View) {
        autoSettings.editTipSeen = true
        val height = tip.height
        if (height <= 0) {
            tip.isVisible = false
            return
        }
        val animator = ValueAnimator.ofInt(height, 0)
        animator.duration = 300L
        animator.addUpdateListener { animation ->
            tip.layoutParams = tip.layoutParams.also { it.height = animation.animatedValue as Int }
            tip.requestLayout()
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                tip.isVisible = false
            }
        })
        animator.start()
    }

    private fun openExisting(detailId: Long) {
        if (closed || detailId <= 0L) return
        close()
        onOpenExisting(detailId)
    }

    private fun restartWithModel(deleteExisting: Boolean) {
        if (closed) return
        close()
        onRestart(deleteExisting)
    }

    // ---------------------------------------------------------------- 加载

    private fun load() {
        scope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching { loadData() }.getOrNull()
            }
            if (closed) return@launch
            if (data == null) {
                showError(context.getString(R.string.auto_confirm_save_failed))
                return@launch
            }
            applyLoaded(data)
        }
    }

    private suspend fun loadData(): LoadedData {
        val built = mapper.buildEntity(model)
        val books = db.accountBookDao().all()
        val currentBook = books.firstOrNull { it.id == built.bookId } ?: mapper.currentBook()
        val categories = db.categoryDao().all()
        val subs = db.subCategoryDao().all()
        val allAccounts = db.accountDao().all()
        val tagList = db.tagDao().all()
        val memberList = db.memberDao().all()
        val shopList = db.shopDao().all()
        val chipJson = db.configDao().get()?.detailAction
        val currencies = db.currencyDao().all()
        val type = model.entity.detailType.coerceIn(0, 3)
        val usable = usableAccountsOf(allAccounts, currentBook.id)
        val multiAccounts = model.multiAccount?.mapNotNull { item ->
            val matched = mapper.resolveAccount(currentBook.id, item.name, fallback = false)
            if (matched == null || item.amount <= 0.0) null else MultiAccountEntry(matched.id, item.amount)
        }.orEmpty()
        val account = if (model.multiAccount != null) null else {
            usable.firstOrNull { it.id == built.accountId }
                ?: mapper.resolveAccount(currentBook.id, model.account)
                ?: usable.maxByOrNull { it.recentUseData }
        }
        var account2 = if (type == 2 || type == 3) usable.firstOrNull { it.id == built.account2Id } else null
        if ((type == 2 || type == 3) && account2 != null && account2.id == account?.id) {
            account2 = usable.firstOrNull { it.id != account?.id }
        }
        if ((type == 2 || type == 3) && account2 == null) {
            account2 = usable.firstOrNull { it.id != account?.id }
        }
        val (category, subCategory) = if (type == DetailEntity.TYPE_BORROW) {
            mapper.resolveType(currentBook, type, model.shop, built.time)
        } else {
            categories.firstOrNull { it.id == built.typeId } to subs.firstOrNull { it.id == built.itemTypeId }
        }
        return LoadedData(
            entity = built,
            books = books,
            book = currentBook,
            categories = categories,
            subCategories = subs,
            accounts = allAccounts,
            tags = tagList,
            tagGroups = db.tagGroupDao().all(),
            shopGroups = db.shopGroupDao().all(),
            members = memberList,
            shops = shopList,
            chipConfigs = parseChipConfigs(chipJson),
            currencyTable = ExtraCurrencyTable(
                currencies.map { ExtraCurrency(it.id.toInt(), it.name, it.code, it.rate) },
                currentBook.currency
            ),
            usedCurrencies = currencies
                .filter { it.use && !it.isDelete }
                .map { ExtraCurrency(it.id.toInt(), it.name, it.code, it.rate) },
            multiAccounts = multiAccounts,
            category = category,
            subCategory = subCategory,
            account = account,
            account2 = account2
        )
    }

    private fun applyLoaded(data: LoadedData) {
        book = data.book
        allBooks = data.books
        allCategories = data.categories
        allSubs = data.subCategories
        accounts = data.accounts
        tags = data.tags
        tagGroups = data.tagGroups
        shopGroups = data.shopGroups
        members = data.members
        shops = data.shops
        chipConfigs = data.chipConfigs
        currencyTable = data.currencyTable
        usedCurrencies = data.usedCurrencies
        currencyId = if (allowCurrency) data.entity.currency else 0
        entity = data.entity
        detailType = model.entity.detailType.coerceIn(0, 3)
        state.mode = detailType
        state.time = if (data.entity.time > 0L) data.entity.time else System.currentTimeMillis()
        state.amountText = if (data.entity.amount > 0.0) AmountUtils.trim(data.entity.amount) else ""
        state.remark = data.entity.remark.orEmpty()
        val tab = state.tab()
        tab.typeId = data.category?.id ?: 0L
        tab.itemTypeId = data.subCategory?.id ?: 0L
        tab.typeName = data.category?.name.orEmpty()
        tab.itemTypeName = data.subCategory?.name.orEmpty()
        tab.accountId = data.account?.id ?: data.multiAccounts.firstOrNull()?.accountId ?: 0L
        tab.account2Id = data.account2?.id ?: 0L
        tab.multiAccounts = data.multiAccounts.toMutableList()
        state.tagIds = data.entity.tagIds
        state.tagName = data.entity.tagName.orEmpty()
        state.shopId = data.entity.shopId
        state.shopName = data.entity.shopName.orEmpty()
        tab.memberIds = data.entity.memberIds.ifEmpty {
            defaultMember()?.let { listOf(it.id) } ?: emptyList()
        }
        tab.memberName = memberNames(tab.memberIds)
        tab.preferentialAmount = data.entity.preferentialAmount
        tab.handlingFee = model.handlingFee
        tab.handlingFeeOutInclude = model.outIncludeHandlingFee
        tab.interest = model.interest
        loaded = true
        setupChips()
        renderAll()
    }

    // ---------------------------------------------------------------- Tab 切换

    private fun onTabChanged(position: Int) {
        if (!loaded || closed || saving || position == detailType) return
        detailType = position.coerceIn(0, 3)
        state.mode = detailType
        renderAll()
        if (state.tab().typeId == 0L) applyDefaultsForTab()
    }

    /** 切换 Tab / 账本后按当前账本重新解析类别、账户默认值（原版 updateDetailType 的重解析）。 */
    private fun applyDefaultsForTab() {
        val type = detailType
        val currentBook = book ?: return
        scope.launch {
            val defaults = withContext(Dispatchers.IO) {
                runCatching {
                    val (category, sub) = mapper.resolveType(currentBook, type, model.shop, state.time)
                    val account = mapper.resolveAccount(currentBook.id, model.account)
                    TypeDefaults(category, sub, account)
                }.getOrNull()
            }
            if (closed || type != detailType || book?.id != currentBook.id) return@launch
            val tab = state.tab()
            // 用户可能已经通过常用分类或选择器完成选择。
            if (tab.typeId == 0L) {
                tab.typeId = defaults?.category?.id ?: 0L
                tab.itemTypeId = defaults?.subCategory?.id ?: 0L
                tab.typeName = defaults?.category?.name.orEmpty()
                tab.itemTypeName = defaults?.subCategory?.name.orEmpty()
            }
            if (tab.accountId == 0L) {
                tab.accountId = defaults?.account?.id ?: usableAccounts().firstOrNull()?.id ?: 0L
            }
            if (tab.accountId == 0L && tab.multiAccounts.isNotEmpty()) {
                tab.accountId = tab.multiAccounts.first().accountId
            }
            val member = defaultMember()
            if (member != null && tab.memberIds.isEmpty()) {
                tab.memberIds = listOf(member.id)
                tab.memberName = member.name
            }
            renderAll()
        }
    }

    // ---------------------------------------------------------------- 渲染

    private fun renderAll() {
        renderBook()
        renderType()
        renderAmountText()
        renderModeRows()
        renderAccounts()
        renderRemark()
        renderChips()
        updateChipVisibility()
        updateAmountColor()
        updateCommonTypes()
    }

    private fun renderBook() {
        val w = binding.autoWidget
        val hide = settingsCore.hideBook
        w.tvBook.text = if (hide) context.getString(R.string.app_name) else (book?.name ?: context.getString(R.string.app_name))
        w.tvBook.setCompoundDrawablesRelativeWithIntrinsicBounds(
            0, 0, if (hide) 0 else R.drawable.ic_ui_down, 0
        )
        w.tvBook.isClickable = !hide
    }

    private fun renderType() {
        val w = binding.autoWidget
        val tab = state.tab()
        if (tab.typeId == 0L) {
            w.tvType.text = if (model.shop.isNullOrBlank()) {
                context.getString(R.string.auto_no_type)
            } else {
                context.getString(R.string.auto_no_match_type)
            }
            w.tvType.setTextColor(colorOnSurfaceVariant())
            w.imgType.isVisible = false
        } else {
            w.tvType.text = tab.itemTypeName.ifEmpty { tab.typeName }
            w.tvType.setTextColor(dev.shoreninth.rine.core.widget.WidgetUtils.colorOnSurface(context))
            w.imgType.isVisible = true
            val cat = allCategories.firstOrNull { it.id == tab.typeId }
            val sub = allSubs.firstOrNull { it.id == tab.itemTypeId }
            val key = sub?.icon ?: cat?.icon
            CategoryIconBinder.bindEntryIcon(w.imgType, key, w.tvType.text.toString())
        }
        gridAdapter.setSelected(tab.typeId, tab.itemTypeId)
    }

    private fun renderAmountText() {
        val w = binding.autoWidget
        val text = state.amountText
        if (w.tvAmount.text.toString() != text) {
            w.tvAmount.setText(text)
            w.tvAmount.setSelection(text.length)
        }
    }

    private fun renderModeRows() {
        val w = binding.autoWidget
        val two = detailType == DetailEntity.TYPE_TRANSFER || detailType == DetailEntity.TYPE_BORROW
        w.layoutAccount2.isVisible = two
        w.imgTransfer.isVisible = two
        w.imgTransfer.isClickable = detailType == DetailEntity.TYPE_TRANSFER
        if (two) {
            w.imgTransfer.setImageResource(
                if (detailType == DetailEntity.TYPE_TRANSFER) R.drawable.ic_arrow_swap
                else R.drawable.ic_arrow_transfer
            )
        }
        w.tvAccountTitle.isVisible = detailType == DetailEntity.TYPE_SPEEDING || detailType == DetailEntity.TYPE_INCOME
        w.tvAccountTitle.setText(
            when (detailType) {
                DetailEntity.TYPE_SPEEDING -> R.string.new_detail_account_title_speeding
                DetailEntity.TYPE_INCOME -> R.string.new_detail_account_title_income
                else -> R.string.auto_widget_account
            }
        )
    }

    private fun renderAccounts() {
        val w = binding.autoWidget
        val tab = state.tab()
        val account = findAccount(tab.accountId)
        // 原版 AutoWidget:579-584：组合账户时账户行显示「账户名 金额」逐行摘要
        val comboText = ComboSplitter.accountText(tab.multiAccounts.toList(), accountNames())
        if (comboText != null) {
            w.tvAccount.text = comboText
            w.tvAccount.setTextColor(colorPrimary())
            val first = findAccount(tab.multiAccounts.first().accountId)
            w.imgIcon.isVisible = first != null
            if (first != null) AccountIconBinder.bind(w.imgIcon, first)
        } else {
            bindAccountText(w.tvAccount, w.imgIcon, account, model.account)
        }
        if (detailType == DetailEntity.TYPE_TRANSFER || detailType == DetailEntity.TYPE_BORROW) {
            val account2 = findAccount(tab.account2Id)
            bindAccountText(w.tvAccount2, w.imgIcon2, account2, model.account2)
        }
        updateBalanceTip()
        // 原版 updateAccountText：信用卡 + 支出时展示「分期」chip
        chipInstallment?.isVisible = detailType == DetailEntity.TYPE_SPEEDING &&
            tab.multiAccounts.isEmpty() &&
            account?.type == AccountEntity.TYPE_CREDIT
        binding.autoWidget.layoutMore.isVisible = listOf(
            chipBx, chipRefund, chipInstallment, chipPre, chipInclude,
            chipToBx, chipToRefund, chipToPre
        ).any { it?.isVisible == true }
    }

    private fun bindAccountText(view: TextView, icon: ImageView, account: AccountEntity?, parsed: String?) {
        if (account != null) {
            view.text = account.name
            view.setTextColor(colorPrimary())
            icon.isVisible = true
            AccountIconBinder.bind(icon, account)
        } else {
            view.text = if (!parsed.isNullOrBlank()) {
                context.getString(R.string.auto_no_match_account)
            } else {
                context.getString(R.string.auto_no_account)
            }
            view.setTextColor(colorOnSurfaceVariant())
            icon.isVisible = false
        }
    }

    private fun updateBalanceTip() {
        val w = binding.autoWidget
        val tab = state.tab()
        // 组合账户时单个账户的余额提示没有意义（原版只在单账户分支比较）
        if (tab.multiAccounts.isNotEmpty()) {
            w.tvAccountBalanceTip.isVisible = false
            return
        }
        val account = findAccount(tab.accountId)
        val amount = baseAmountOf(parseAmount(state.amountText))
        w.tvAccountBalanceTip.isVisible = autoSettings.balanceTip &&
            detailType != DetailEntity.TYPE_INCOME &&
            account != null &&
            account.type != 2 && account.type != 7 &&
            account.balance < amount && amount > 0.0
    }

    private fun renderRemark() {
        binding.autoWidget.tvRemark.text = state.remark
    }

    private fun updateCommonTypes() {
        if (!autoSettings.commonType) {
            binding.autoWidget.rvList.isVisible = false
            return
        }
        val tab = state.tab()
        val limit = if (detailType == DetailEntity.TYPE_BORROW) 4 else settingsCore.typeCount
        val items = repo.commonTypes(detailType, limit, currentCategories(), currentSubs())
        gridAdapter.submit(items, tab.typeId, tab.itemTypeId)
        binding.autoWidget.rvList.isVisible = items.isNotEmpty()
    }

    private fun currentCategories() = allCategories.filter {
        bookIdMatches(it.bookId, book?.id ?: 0L) && it.detailType == detailType && !it.isDelete
    }

    private fun currentSubs() = allSubs.filter {
        bookIdMatches(it.bookId, book?.id ?: 0L) && it.detailType == detailType && !it.isDelete
    }

    private fun onCommonTypeClick(item: CommonTypeItem) {
        if (closed || saving) return
        val category = allCategories.firstOrNull { it.id == item.typeId }
        val sub = allSubs.firstOrNull { it.id == item.itemTypeId }
        if (category == null && item.typeId > 0L) return
        applyType(category, sub)
    }

    // ---------------------------------------------------------------- chips

    private fun setupChips() {
        val w = binding.autoWidget
        w.chips.removeAllViews()
        w.chips.buildChips(true, chipConfigs)
        w.chips2.removeAllViews()
        w.chips2.buildChips(true, chipConfigs)
        chipDate = w.chips.chip0
        chipMember = w.chips.chip2
        chipTag = w.chips.chip3
        chipShop = w.chips.chip4
        chipPreferential = w.chips.chipPreferentialNone
        chipHandlingFee = w.chips.chipHandlingFee
        chipInterest = w.chips.chipInterest
        chipBorrowDate = w.chips.chip6
        chipCurrency = w.chips.chip7
        chipBx = w.chips2.chip8
        chipRefund = w.chips2.chip9
        chipInstallment = w.chips2.chip10
        chipPre = w.chips2.chip11
        chipInclude = w.chips2.chip12
        chipToBx = w.chips2.chip13
        chipToRefund = w.chips2.chip14
        chipToPre = w.chips2.chip15
        bindChipClicks()
    }

    private fun bindChipClicks() {
        chipDate?.setOnClickListener { showDateTimePicker(false) { state.time = it; renderChips() } }
        chipMember?.setOnClickListener { showMemberPicker() }
        chipTag?.setOnClickListener { showTagPicker() }
        chipShop?.setOnClickListener { showShopPicker() }
        chipPreferential?.setOnClickListener {
            showAmountPicker(
                title = context.getString(R.string.auto_widget_pick_preferential),
                initial = state.tab().preferentialAmount,
                hint = R.string.auto_widget_pref_hint,
                allowNegative = false
            ) { value ->
                state.tab().preferentialAmount = value
                renderChips()
            }
        }
        chipHandlingFee?.setOnClickListener {
            showAmountPicker(
                title = context.getString(R.string.auto_widget_pick_handling_fee),
                initial = state.tab().handlingFee,
                hint = R.string.auto_widget_fee_hint,
                allowNegative = true
            ) { value ->
                state.tab().handlingFee = value
                state.tab().handlingFeeOutInclude = value >= 0.0
                renderChips()
            }
        }
        chipInterest?.setOnClickListener {
            showAmountPicker(
                title = context.getString(R.string.auto_widget_pick_interest),
                initial = state.tab().interest,
                hint = R.string.auto_widget_interest_hint,
                allowNegative = false
            ) { value ->
                state.tab().interest = value
                renderChips()
            }
        }
        chipBorrowDate?.setOnClickListener { showBorrowDatePicker() }
        chipCurrency?.setOnClickListener { showCurrencyPicker() }
        chipBx?.setOnClickListener {
            // 原版 AutoWidget 只做 0/1 两态切换（case 10：bx==0 ? 1 : 0）。
            state.tab().bx = if (state.tab().bx == 0) DetailEntity.BX_WAIT else 0
            renderChips()
            updateAmountColor()
        }
        chipPre?.setOnClickListener {
            state.tab().isPre = !state.tab().isPre
            renderChips()
        }
        chipInclude?.setOnClickListener { showIncludePicker() }
        chipInstallment?.setOnClickListener {
            // 原版 w.java case 15 → save(true) → b0 case 0：保存当前明细后进入分期创建页
            if (!saving && !closed) save(openInstallment = true)
        }
        chipToRefund?.setOnClickListener { openRefundLink() }
        chipToBx?.setOnClickListener { openBxLink() }
        chipToPre?.setOnClickListener { openPreLink() }
    }

    private fun renderChips() {
        val tab = state.tab()
        val short = settingsCore.shortDateFormat
        chipDate?.setText(
            DateUtils.dayChip(state.time, short) + " " + DateUtils.timeOfDay(state.time)
        )
        chipDate?.updateTextColor(true)
        val memberName = tab.memberName.ifEmpty { defaultMember()?.name.orEmpty() }
        chipMember?.setText(memberName.ifEmpty { context.getString(R.string.auto_widget_none) })
        chipTag?.setText(
            if (state.tagIds.isEmpty()) context.getString(R.string.detail_tag_none)
            else "#" + state.tagName.replace(",", " #")
        )
        chipShop?.setText(
            if (state.shopName.isEmpty()) context.getString(R.string.detail_shop_none) else state.shopName
        )
        chipPreferential?.setText(
            if (tab.preferentialAmount > 0) {
                context.getString(
                    R.string.detail_create_preferential,
                    AmountUtils.display(tab.preferentialAmount, false)
                )
            } else {
                context.getString(R.string.detail_create_preferential_none)
            }
        )
        chipPreferential?.updateTextColor(tab.preferentialAmount > 0)
        chipHandlingFee?.setText(
            when {
                tab.handlingFee > 0 -> context.getString(
                    R.string.detail_create_handling_fee2,
                    AmountUtils.display(tab.handlingFee, false)
                )
                tab.handlingFee < 0 -> context.getString(
                    R.string.detail_create_handling_fee3,
                    AmountUtils.display(-tab.handlingFee, false)
                )
                else -> context.getString(R.string.detail_create_handling_fee)
            }
        )
        chipHandlingFee?.updateTextColor(tab.handlingFee != 0.0)
        chipInterest?.setText(
            if (tab.interest > 0) {
                context.getString(
                    R.string.detail_create_interest2,
                    AmountUtils.display(tab.interest, false)
                )
            } else {
                context.getString(R.string.detail_create_interest)
            }
        )
        chipInterest?.updateTextColor(tab.interest > 0)
        chipBorrowDate?.setText(borrowDateText(tab))
        chipBorrowDate?.updateTextColor(tab.borrowDate > 0)
        val table = currencyTable
        chipCurrency?.setText(table?.nameOf(currencyId) ?: ExtraCurrencyTable.RMB.name)
        chipCurrency?.updateTextColor(currencyId != 0 && table?.isBase(currencyId) == false)
        chipBx?.setText(
            when (tab.bx) {
                DetailEntity.BX_WAIT -> R.string.bx_wait
                DetailEntity.BX_FINISH -> R.string.bx_finish
                else -> R.string.bx_none
            }
        )
        chipBx?.updateTextColor(tab.bx != DetailEntity.BX_NONE)
        val income = detailType == DetailEntity.TYPE_INCOME
        chipPre?.setText(
            if (tab.isPre) (if (income) R.string.pre_income else R.string.pre_speeding)
            else (if (income) R.string.pre_income_none else R.string.pre_speeding_none)
        )
        chipPre?.updateTextColor(tab.isPre)
        chipInclude?.setText(includeText(tab))
        chipInclude?.updateTextColor(tab.isNotInclude || tab.notIncludeBudget)
        chipToRefund?.setText(
            if (income) R.string.auto_income_to_refund_income
            else R.string.auto_income_to_refund_speeding
        )
        chipToPre?.setText(
            if (income) R.string.auto_income_to_pre_income
            else R.string.auto_income_to_pre_speeding
        )
    }

    private fun updateChipVisibility() {
        val w = binding.autoWidget
        val s = settingsCore
        val tab = state.tab()
        chipDate?.isVisible = true
        chipMember?.isVisible = (detailType == 0 || detailType == 1) && !s.hideMember
        chipTag?.isVisible = !s.hideTag
        chipShop?.isVisible = (detailType == 0 || detailType == 1) && !s.hideShop
        chipPreferential?.isVisible = detailType == DetailEntity.TYPE_SPEEDING && !s.hidePreferential
        chipHandlingFee?.isVisible = detailType == DetailEntity.TYPE_TRANSFER
        chipInterest?.isVisible = detailType == DetailEntity.TYPE_BORROW && isRepayOrCollect(tab)
        chipBorrowDate?.isVisible = detailType == DetailEntity.TYPE_BORROW && !isRepayOrCollect(tab)
        chipCurrency?.isVisible = allowCurrency && !s.hideCurrency
        chipBx?.isVisible = detailType == DetailEntity.TYPE_SPEEDING
        chipRefund?.isVisible = false
        chipInstallment?.isVisible = detailType == DetailEntity.TYPE_SPEEDING &&
            tab.multiAccounts.isEmpty() &&
            findAccount(tab.accountId)?.type == AccountEntity.TYPE_CREDIT
        chipPre?.isVisible = detailType == 0 || detailType == 1
        chipInclude?.isVisible = detailType == 0 || detailType == 1
        // 原版 AutoWidget.updateDetailType：收入显示「记为报销款 / 记为退款」；
        // 支出显示「记为退款」；支出/收入都显示「记为应收/应付结算」。
        chipToBx?.isVisible = detailType == DetailEntity.TYPE_INCOME
        chipToRefund?.isVisible = detailType == 0 || detailType == 1
        chipToPre?.isVisible = detailType == 0 || detailType == 1
        w.layoutMore.isVisible = listOf(
            chipBx, chipRefund, chipInstallment, chipPre, chipInclude,
            chipToBx, chipToRefund, chipToPre
        ).any { it?.isVisible == true }
        renderChips()
    }

    private fun borrowDateText(tab: dev.shoreninth.rine.main.entry.TabEntryState): CharSequence {
        val collect = tab.typeName == "借出" || tab.itemTypeName == "借出"
        val label = context.getString(
            if (collect) R.string.detail_create_borrow_date_collect
            else R.string.detail_create_borrow_date_repay
        )
        return if (tab.borrowDate > 0) {
            DetailFormat.dayText(tab.borrowDate, settingsCore.shortDateFormat) + " " + label
        } else {
            label
        }
    }

    private fun isRepayOrCollect(tab: dev.shoreninth.rine.main.entry.TabEntryState): Boolean =
        tab.itemTypeName == "还款" || tab.itemTypeName == "收款"

    private fun includeText(tab: dev.shoreninth.rine.main.entry.TabEntryState): Int = when {
        tab.isNotInclude && tab.notIncludeBudget -> R.string.detail_not_include_all
        tab.isNotInclude -> R.string.detail_not_include_speeding
        tab.notIncludeBudget -> R.string.budget_not_include
        else -> R.string.detail_include_all
    }

    private fun updateAmountColor() {
        binding.autoWidget.tvAmount.setTextColor(
            DetailFormat.amountColor(context, detailType, state.tab().bx, state.tab().isNotInclude)
        )
    }

    // ---------------------------------------------------------------- 选择器浮层

    fun dismissPicker(): Boolean {
        if (!binding.autoConfirmPicker.isVisible) return false
        hidePicker()
        return true
    }

    private fun hidePicker() {
        if (closed) return
        binding.autoConfirmPicker.isVisible = false
        pickerContent?.let { binding.autoConfirmPicker.removeView(it) }
        pickerContent = null
    }

    private fun showTypePicker() {
        if (!loaded || closed || saving || pickerContent != null) return
        val tab = state.tab()
        val picker = EntryCategoryPicker(context, detailType, currentCategories(), currentSubs(),
            tab.typeId, tab.itemTypeId, onPick = { category, sub -> applyType(category, sub) },
            onClose = ::hidePicker, excluded = tab.isNotInclude)
        pickerContent = picker
        binding.autoConfirmPicker.isVisible = true
        binding.autoConfirmPicker.addView(picker, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.BOTTOM))
        picker.requestFocus()
    }

    private fun applyType(category: CategoryEntity?, sub: SubCategoryEntity?) {
        val tab = state.tab()
        tab.typeId = category?.id ?: 0L
        tab.typeName = category?.name.orEmpty()
        tab.itemTypeId = sub?.id ?: 0L
        tab.itemTypeName = sub?.name.orEmpty()
        renderType()
        updateChipVisibility()
        updateAmountColor()
        if (detailType == DetailEntity.TYPE_BORROW) renderAccounts()
    }

    private fun showAccountPicker(second: Boolean) {
        val list = usableAccounts()
        val tab = state.tab()
        val total = parseAmount(binding.autoWidget.tvAmount.text.toString())
        fun updateCombo(entries: List<MultiAccountEntry>) {
            tab.multiAccounts = entries.toMutableList()
            tab.accountId = entries.firstOrNull()?.accountId ?: 0L
            renderAccounts()
        }
        showChoice {
            EntryAccounts(list, if (second) tab.account2Id else tab.accountId, total,
                if (second) emptyList() else tab.multiAccounts, ::hidePicker,
                onCombo = if (!second && list.size >= 2) ::updateCombo else null, fixedTotal = true,
                onPick = { account ->
                    if (second) {
                        if (account.id == tab.accountId) swapAccounts() else tab.account2Id = account.id
                    } else {
                        tab.accountId = account.id
                        tab.multiAccounts.clear()
                        if (tab.account2Id == account.id) tab.account2Id = 0L
                    }
                    renderAccounts()
                })
        }
    }

    private fun showChoice(content: @Composable () -> Unit) {
        if (!loaded || closed || saving || pickerContent != null) return
        val picker = ComposeView(context).apply { setContent { LedgerTheme { content() } } }
        pickerContent = picker
        binding.autoConfirmPicker.isVisible = true
        binding.autoConfirmPicker.addView(picker, FrameLayout.LayoutParams(MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    private fun showTagPicker() {
        val bookId = book?.id ?: return
        val options = tags.filter { !it.isDelete && bookIdMatches(it.bookId, bookId) }
            .sortedWith(compareBy({ it.order }, { it.id })).map { Choice(it.id, it.name, it.groupId) }
        val groups = tagGroups.filter { !it.isDelete && bookIdMatches(it.bookId, bookId) }.map { Choice(it.id, it.name) }
        showChoice {
            ChoicePanel("标签", options, state.tagIds, ::hidePicker, multi = settingsCore.tagMulti || state.tagIds.size > 1,
                switchable = true, searchable = true, clearable = true, groups = groups) { ids, _ ->
                state.tagIds = ids
                state.tagName = options.filter { it.id in ids }.joinToString(",") { it.name }
                renderChips()
            }
        }
    }

    private fun showMemberPicker() {
        val bookId = book?.id ?: return
        val options = members.filter { !it.isDelete && bookIdMatches(it.bookId, bookId) }
            .sortedWith(compareBy({ it.order }, { it.id })).map { Choice(it.id, it.name) }
        val tab = state.tab()
        showChoice {
            ChoicePanel("角色", options, tab.memberIds, ::hidePicker, multi = tab.memberIds.size > 1,
                switchable = true, searchable = true, clearable = true) { ids, _ ->
                tab.memberIds = ids
                tab.memberName = memberNames(ids)
                renderChips()
            }
        }
    }

    private fun showShopPicker() {
        val bookId = book?.id ?: return
        val options = shops.filter { !it.isDelete && bookIdMatches(it.bookId, bookId) }
            .sortedWith(compareBy({ it.order }, { it.id })).map { Choice(it.id, it.name, it.groupId) }
        val groups = shopGroups.filter { !it.isDelete && bookIdMatches(it.bookId, bookId) }.map { Choice(it.id, it.name) }
        showChoice {
            ChoicePanel("商家", options, listOf(state.shopId), ::hidePicker, searchable = true, clearable = true,
                groups = groups) { ids, _ ->
                val shop = options.firstOrNull { it.id == ids.firstOrNull() }
                state.shopId = shop?.id ?: 0L
                state.shopName = shop?.name.orEmpty()
                renderChips()
            }
        }
    }

    private fun showRemarkPicker() {
        showChoice {
            RemarkPanel(state.remark, ::hidePicker) { text ->
                state.remark = text.trim()
                renderRemark()
            }
        }
    }

    private fun showDateTimePicker(dateOnly: Boolean, onPicked: (Long) -> Unit) {
        val initial = if (dateOnly) state.tab().borrowDate.takeIf { it > 0 } ?: state.time else state.time
        val clear: (() -> Unit)? = if (dateOnly) ({ hidePicker(); onPicked(0L) }) else null
        showChoice {
            DatePanel(initial, if (dateOnly) DatePart.DATE else DatePart.BOTH, ::hidePicker, clear) {
                hidePicker()
                onPicked(if (dateOnly) dev.shoreninth.rine.core.util.DateUtils.dayStart(it) else it)
            }
        }
    }

    private fun showBorrowDatePicker() {
        showDateTimePicker(true) { value ->
            state.tab().borrowDate = value
            renderChips()
        }
    }

    /** 币种选择（原版 AutoWidget 点击币种 chip → setting.currency.c.l，这里用面板内浮层）。 */
    private fun showCurrencyPicker() {
        val table = currencyTable ?: return
        val options = ExtraCurrencyTable.selectable(table, usedCurrencies).map {
            Choice(it.id.toLong(), it.name + " " + it.code)
        }
        showChoice {
            ChoicePanel("币种", options, listOf(currencyId.toLong()), ::hidePicker, searchable = true) { ids, _ ->
                currencyId = ids.single().toInt()
                renderChips()
            }
        }
    }

    private fun showAmountPicker(
        title: String,
        initial: Double,
        hint: Int,
        allowNegative: Boolean,
        onResult: (Double) -> Unit
    ) {
        showChoice {
            AmountPanel(title, initial, ::hidePicker, signed = allowNegative, hint = context.getString(hint), save = onResult)
        }
    }

    private fun showIncludePicker() {
        val tab = state.tab()
        val selected = buildList {
            if (tab.isNotInclude) add(1L)
            if (tab.notIncludeBudget) add(2L)
        }
        showChoice {
            ChoicePanel("统计设置", listOf(Choice(1, "不计入收支"), Choice(2, "不计入预算")),
                selected, ::hidePicker, multi = true) { ids, _ ->
                tab.isNotInclude = 1L in ids
                tab.notIncludeBudget = 2L in ids
                renderChips()
                updateAmountColor()
            }
        }
    }

    private fun showBookPicker() {
        val current = book?.id ?: return
        val books = allBooks.map { Choice(it.id, it.name) }
        showChoice {
            ChoicePanel("账本", books, listOf(current), ::hidePicker) { ids, _ ->
                if (ids.single() != current) allBooks.firstOrNull { it.id == ids.single() }?.let(::switchBook)
            }
        }
    }

    private fun switchBook(newBook: AccountBookEntity) {
        book = newBook
        state.tabs.forEach { it.reset() }
        renderAll()
        applyDefaultsForTab()
    }

    // ---------------------------------------------------------------- 保存 / 草稿 / 忽略

    private fun save(openInstallment: Boolean = false) {
        if (saving || closed) return
        state.amountText = binding.autoWidget.tvAmount.text.toString().trim()
        val amount = parseAmount(state.amountText)
        if (amount <= 0.0) {
            showError(context.getString(R.string.common_error_amount_invalid))
            return
        }
        val tab = state.tab()
        if (tab.typeId == 0L) {
            showError(context.getString(R.string.new_detail_tip_type_error))
            return
        }
        if (tab.accountId == 0L) {
            showError(context.getString(R.string.new_detail_tip_account_error))
            return
        }
        if (detailType == DetailEntity.TYPE_TRANSFER || detailType == DetailEntity.TYPE_BORROW) {
            if (tab.account2Id == 0L) {
                showError(context.getString(R.string.auto_widget_error_account2))
                return
            }
            if (tab.account2Id == tab.accountId) {
                showError(context.getString(R.string.new_detail_tip_account_same_error))
                return
            }
        }
        val multi = tab.multiAccounts.toList()
        if (multi.isNotEmpty()) {
            if (multi.size < 2) {
                showError(context.getString(R.string.account_multi_none))
                return
            }
            if (kotlin.math.abs(ComboSplitter.sum(multi) - amount) > 0.005) {
                showError(context.getString(R.string.account_multi_amount_error))
                return
            }
            if ((detailType == DetailEntity.TYPE_TRANSFER || detailType == DetailEntity.TYPE_BORROW) &&
                multi.any { it.accountId == tab.account2Id }
            ) {
                showError(context.getString(R.string.new_detail_tip_account_same_error))
                return
            }
        }
        saving = true
        scope.launch {
            val id = withContext(Dispatchers.IO) {
                runCatching { savePanelDetail(amount, multi) }.getOrDefault(0L)
            }
            saving = false
            if (id > 0L) {
                if (openInstallment) {
                    InstallmentCreateActivity.start(context, id, true)
                }
                close()
            } else {
                if (!closed) showError(context.getString(R.string.auto_confirm_save_failed))
            }
        }
    }

    /**
     * 落库：单账户走「主行 + 手续费/利息衍生行」，组合账户走 ComboSplitter 拆行。
     * 两条路径都与记账页（DetailCreateActivity）保持同一套口径。
     */
    private suspend fun savePanelDetail(amount: Double, multi: List<MultiAccountEntry>): Long {
        val tab = state.tab()
        val template = buildSaveEntity(amount)
        val fee = if (detailType == DetailEntity.TYPE_TRANSFER) tab.handlingFee else 0.0
        val interest = if (detailType == DetailEntity.TYPE_BORROW && isRepayOrCollect(tab)) tab.interest else 0.0
        if (multi.isNotEmpty()) {
            // 原版 AutoWidget:269 → c3.m.k：组合账户按账户拆行，手续费/利息落在第一条容得下的明细
            val touched = ComboSplitter.save(
                db = db,
                template = template,
                items = multi,
                fee = fee,
                outInclude = tab.handlingFeeOutInclude,
                interest = interest
            )
            touched.forEach { ledger.recomputeAccountBalance(it) }
            AutoPipeline.saveComboConfirmed(context, model, template)
            return 1L
        }
        // 原版 c3.i：主行只记本金，手续费/补贴/利息各自拆成独立明细
        val split = FeeSplitter.adjustAmounts(
            db = db,
            bookId = template.bookId,
            amount = template.amount,
            currency = template.currency,
            currencyAmount = template.currencyAmount,
            accountAmount = template.accountAmount,
            accountAmount2 = template.accountAmount2,
            accountId = template.accountId,
            account2Id = template.account2Id,
            fee = fee,
            outInclude = tab.handlingFeeOutInclude,
            interest = interest
        )
        template.amount = split[0]
        template.currencyAmount = split[1]
        template.accountAmount = split[2]
        template.accountAmount2 = split[3]
        val id = AutoPipeline.saveConfirmed(context, model, template)
        if (id > 0L) {
            FeeSplitter.createDerived(db, template.copy(id = id), fee, interest)
            // 衍生行同样挂在主行账户上，主行余额在插入时已重算，这里再算一次兜底
            ledger.recomputeAccountBalance(template.accountId)
            if (template.account2Id > 0L) ledger.recomputeAccountBalance(template.account2Id)
        }
        return id
    }

    // ------------------------------------------------ 快捷关联（原版 AutoWidget b0 case 1/2/3）

    /** 当前面板金额按原版 preSave 的 DetailEntity.C 口径折算为本位币。 */
    private fun preparedBaseAmount(): Double =
        baseAmountOf(parseAmount(binding.autoWidget.tvAmount.text.toString()))

    private fun currentBookId(): Long =
        book?.id?.takeIf { it > 0L } ?: entity.bookId.takeIf { it > 0L } ?: 0L

    private fun launchIntent(intent: Intent) {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * 原版 AutoWidget.showLinkRefund → b0 case 1：
     * 打开退款原单搜索，把当前面板金额/账户/时间/备注作为 RefundParams；
     * 搜索目标原明细方向取当前方向的相反值（支出→收入，收入→支出）。
     */
    private fun openRefundLink() {
        if (closed) return
        val tab = state.tab()
        val params = RefundParams(
            time = state.time,
            amount = preparedBaseAmount(),
            remark = state.remark,
            accountId = tab.accountId,
            bookId = currentBookId()
        )
        val targetType = if (detailType != 0) {
            DetailEntity.TYPE_SPEEDING
        } else {
            DetailEntity.TYPE_INCOME
        }
        RefundSearchActivity.start(context, params, targetType)
        close()
    }

    /** 原版 AutoWidget.showLinkBx → b0 case 3：带报销参数打开报销管理（选择原明细后直接预填确认页）。 */
    private fun openBxLink() {
        if (closed) return
        val tab = state.tab()
        val params = BxRelinkParams(
            amount = preparedBaseAmount(),
            accountId = tab.accountId.takeIf { it > 0L } ?: -1L,
            time = state.time,
            bookId = currentBookId(),
            detailType = detailType
        )
        val intent = Intent(context, BxActivity::class.java)
        BxRelinkParams.put(intent, params)
        launchIntent(intent)
        close()
    }

    /** 原版 AutoWidget.showLinkPre → b0 case 2：带应收应付参数打开单页应收应付列表。 */
    private fun openPreLink() {
        if (closed) return
        val tab = state.tab()
        val params = BxRelinkParams(
            amount = preparedBaseAmount(),
            accountId = tab.accountId.takeIf { it > 0L } ?: -1L,
            time = state.time,
            bookId = currentBookId(),
            detailType = if (detailType == DetailEntity.TYPE_SPEEDING) {
                DetailEntity.TYPE_SPEEDING
            } else {
                DetailEntity.TYPE_INCOME
            }
        )
        val intent = Intent(context, PreActivity::class.java)
        BxRelinkParams.put(intent, params)
        launchIntent(intent)
        close()
    }

    private fun saveDraft() {
        if (saving || closed) return
        state.amountText = binding.autoWidget.tvAmount.text.toString().trim()
        val amount = parseAmount(state.amountText)
        if (amount <= 0.0) {
            showError(context.getString(R.string.common_error_amount_invalid))
            return
        }
        val tab = state.tab()
        if (tab.typeId == 0L) {
            showError(context.getString(R.string.new_detail_tip_type_error))
            return
        }
        // 原版 save(true) 走同一套 preSave，草稿也带上当前面板改过的类型/金额/备注。
        model.entity = model.entity.copy(
            amount = amount,
            detailType = detailType,
            time = state.time,
            remark = state.remark.ifBlank { null },
            preferentialAmount = tab.preferentialAmount
        )
        val selection = buildSaveEntity(amount)
        saving = true
        scope.launch {
            try {
                AutoPipeline.saveDraft(context, model, packageName, selection)
            } catch (e: Exception) {
                if (!closed) showError(context.getString(R.string.auto_confirm_save_failed))
            } finally {
                saving = false
            }
        }
    }

    private fun buildSaveEntity(amount: Double): DetailEntity {
        val tab = state.tab()
        val isTransfer = detailType == DetailEntity.TYPE_TRANSFER
        val isBorrow = detailType == DetailEntity.TYPE_BORROW
        // 原版 AutoWidget.preSave → DetailEntity.C(amount, currency)：输入金额按所选币种理解，
        // 落库时 amount/账户金额都换成本位币，currencyAmount 保留输入值。
        val foreign = allowCurrency && currencyId != 0 &&
            currencyTable?.let { !it.isBase(currencyId) } == true
        val baseAmount = if (foreign) currencyTable!!.toBase(amount, currencyId) else amount
        // 手续费/补贴/利息不在这里折算：与记账页一致，统一交给 FeeSplitter.adjustAmounts
        // 拆出主行本金 + 独立衍生行，避免两处口径不一致
        val accountAmount = baseAmount
        val accountAmount2 = if (isTransfer || isBorrow) baseAmount else 0.0
        val lendDate = isBorrow && tab.itemTypeName != "还款" && tab.itemTypeName != "收款"
        return entity.copy(
            bookId = book?.id ?: entity.bookId,
            detailType = detailType,
            typeId = tab.typeId,
            itemTypeId = tab.itemTypeId,
            typeName = tab.typeName.ifEmpty { null },
            itemTypeName = tab.itemTypeName.ifEmpty { null },
            accountId = tab.accountId,
            account2Id = if (isTransfer || isBorrow) tab.account2Id else 0L,
            time = state.time,
            amount = baseAmount,
            currency = if (foreign) currencyId else 0,
            currencyAmount = if (foreign) amount else baseAmount,
            accountAmount = accountAmount,
            accountAmount2 = accountAmount2,
            remark = state.remark.ifBlank { null },
            shopId = state.shopId,
            shopName = state.shopName.ifEmpty { null },
            tagIds = state.tagIds,
            tagName = tagNames(state.tagIds).ifEmpty { null },
            memberIds = tab.memberIds,
            memberSumAmount = -1.0,
            preferentialAmount = if (detailType == DetailEntity.TYPE_SPEEDING) tab.preferentialAmount else 0.0,
            bx = if (detailType == DetailEntity.TYPE_SPEEDING) tab.bx else DetailEntity.BX_NONE,
            isPre = if (detailType == 0 || detailType == 1) tab.isPre else false,
            isNotInclude = if (detailType == 0 || detailType == 1) tab.isNotInclude else false,
            isReimbursement = if (detailType == 0 || detailType == 1) tab.notIncludeBudget else false,
            borrowDate = if (lendDate) tab.borrowDate else 0L,
            refundAmount = 0.0,
            refundCurrencyAmount = 0.0,
            refundAccountId = 0L,
            refundList = null,
            installment = 0,
            from = DetailEntity.FROM_AUTO,
            isDelete = false,
            lastUpdateTime = System.currentTimeMillis()
        )
    }

    private fun showError(message: CharSequence) {
        val w = binding.autoWidget
        w.tvDragTip.isVisible = false
        w.tvTip.error = true
        w.tvTip.setText(message)
        w.tvTip.isVisible = true
    }

    // ---------------------------------------------------------------- 工具

    private fun parseAmount(text: String): Double =
        text.trim().replace(",", "").toDoubleOrNull() ?: 0.0

    /** 输入金额换算成本位币（原版 DetailEntity.C 里 amount 的口径）。 */
    private fun baseAmountOf(amount: Double): Double {
        val table = currencyTable
        return if (allowCurrency && currencyId != 0 && table != null && !table.isBase(currencyId)) {
            table.toBase(amount, currencyId)
        } else {
            amount
        }
    }

    private fun findAccount(id: Long): AccountEntity? =
        if (id <= 0L) null else accounts.firstOrNull { it.id == id }

    private fun accountNames(): Map<Long, String> = accounts.associate { it.id to it.name }

    private fun usableAccounts(): List<AccountEntity> =
        usableAccountsOf(accounts, book?.id ?: 0L).sortedByDescending { it.recentUseData }

    private fun usableAccountsOf(list: List<AccountEntity>, bookId: Long): List<AccountEntity> = list.filter {
        !it.isDelete && it.type != AccountEntity.TYPE_BORROW &&
            (it.books.isEmpty() || it.books.contains(bookId))
    }

    private fun defaultMember(): MemberEntity? {
        val currentBookId = book?.id ?: 0L
        return members.firstOrNull { it.bookId == currentBookId && !it.isDelete && it.isDefault }
            ?: members.firstOrNull { it.bookId == currentBookId && !it.isDelete }
    }

    private fun memberNames(ids: List<Long>): String =
        ids.mapNotNull { id -> members.firstOrNull { it.id == id }?.name }.joinToString(",")

    private fun tagNames(ids: List<Long>): String =
        ids.mapNotNull { id -> tags.firstOrNull { it.id == id }?.name }.joinToString(",")

    private fun swapAccounts() {
        if (detailType != DetailEntity.TYPE_TRANSFER) return
        val tab = state.tab()
        val account = tab.accountId
        tab.accountId = tab.account2Id
        tab.account2Id = account
        renderAccounts()
    }

    private fun colorPrimary(): Int = MaterialColors.getColor(
        context, R.attr.colorPrimary, 0xFF6750A4.toInt()
    )

    private fun colorOnSurfaceVariant(): Int = MaterialColors.getColor(
        context, R.attr.colorOnSurfaceVariant, 0xFF49454F.toInt()
    )


    private fun parseChipConfigs(json: String?): Map<Int, DetailActionChip.Config> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = gson.fromJson(json, JsonObject::class.java)
            val list = root?.getAsJsonArray("list") ?: return emptyMap()
            val map = HashMap<Int, DetailActionChip.Config>()
            for (element in list) {
                val group = element.asJsonObject
                val items = group.getAsJsonArray("items") ?: continue
                for (item in items) {
                    val obj = item.asJsonObject
                    val type = obj.get("type")?.asInt ?: continue
                    val order = obj.get("order")?.asInt ?: 0
                    val hide = obj.get("hide")?.asBoolean ?: false
                    map[type] = DetailActionChip.Config(order, hide)
                }
            }
            map
        }.getOrDefault(emptyMap())
    }
}
