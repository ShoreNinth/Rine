package dev.shoreninth.rine.account

import dev.shoreninth.rine.ui.showLedgerMessage
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.ui.ledgerFormActions
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.chooseMany
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.databinding.AccountCreateActivityBinding
import kotlinx.coroutines.launch

/**
 * 新建 / 编辑账户（原版 AccountEditActivity + account_create_activity.xml + AccountEditViewModel）。
 *
 * 余额是派生值：新建时若有初始余额、或编辑时余额有变化，写一条「余额变更」系统明细
 * （detailType=4、from=7、typeName=系统、itemTypeName=余额变更）再重算余额。
 */
class AccountEditActivity : XxSettingActivity() {

    private lateinit var binding: AccountCreateActivityBinding
    private lateinit var repository: AccountRepository

    private var isCreate = true
    private var account: AccountEntity = AccountEntity()
    private var typeName: String = ""

    /** 金额输入值：非信用账户是余额，信用账户是欠款（正数）。 */
    private var amountValue: Double = 0.0
    private var limitValue: Double = 0.0

    /** 新建信用卡/理财账户时的帮助页与提示条配置键（原版 AccountEditActivity.java:263-271）。 */
    private val CREDIT_HELP_URL get() = "file:///android_asset/support/common/4.html"
    private val INVEST_HELP_URL get() = "file:///android_asset/support/common/8.html"
    private val CREDIT_TIP_KEY get() = "account_create_credit_tip"
    private val INVEST_TIP_KEY get() = "account_create_invest_tip"

    /** 额度共享的目标账户 id（原版 AccountEntity.shareId，0 = 不共享）。 */
    private var shareId: Long = 0

    /** 币种表（原版 setting/currency.c）与「适用账本」选择（空 = 全部）。 */
    private var currencyTable: dev.shoreninth.rine.extra.ExtraCurrencyTable? = null
    private val selectedBooks = mutableListOf<Long>()

    private val typeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@registerForActivityResult
            account.type = data.getIntExtra(AccountTypeSelectActivity.EXTRA_RESULT_TYPE, account.type)
            typeName = data.getStringExtra(AccountTypeSelectActivity.EXTRA_RESULT_TYPE_NAME).orEmpty()
            binding.layoutType.setText(typeName)
            bindTypeBlock()
        }
    }

    /** 账户图标：原版直接跳到 AccountIconActivity（分组图标 + 相册自定义）。 */
    private val iconLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val key = result.data?.getStringExtra(dev.shoreninth.rine.extra.AccountIconActivity.EXTRA_RESULT)
            if (!key.isNullOrEmpty()) {
                account.icon = key
                account.iconRes = 0
                binding.imgIcon.setImageDrawable(null)
                dev.shoreninth.rine.core.util.AccountIconBinder.bind(binding.imgIcon, account)
            }
        }
    }

    override fun initContentView() {
        binding = AccountCreateActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        repository = AccountRepository(AppDatabase.get(this))
        readIntent()
        setupStaticUi()
        setupCreateTip()
        lifecycleScope.launch {
            if (!isCreate) {
                val entity = repository.account(account.id)
                if (entity == null) {
                    finish()
                    return@launch
                }
                account = entity
                typeName = dev.shoreninth.rine.extra.ExtraAccountTypes.nameOf(this@AccountEditActivity,
                    AppDatabase.get(this@AccountEditActivity), entity.type)
                val computed = repository.recomputeBalance(entity.id)
                account.balance = computed
                account.balanceCurrency = computed
            }
            bindEntity()
            bindTypeBlock()
            loadCurrencyAndBooks()
            ledgerFormActions(if (isCreate) "添加账户" else "保存", if (isCreate) null else ::confirmDelete, ::save)
        }
    }

    // ---------------- 初始化 ----------------

    private fun readIntent() {
        val intent = intent
        isCreate = intent.getBooleanExtra(EXTRA_IS_CREATE, true)
        if (isCreate) {
            val type = intent.getIntExtra(EXTRA_INIT, AccountEntity.TYPE_CASH)
            val iconRes = intent.getIntExtra(EXTRA_INIT2, 0)
            typeName = intent.getStringExtra(EXTRA_INIT4).orEmpty()
            if (typeName.isEmpty()) typeName = AccountTypes.nameOf(this, type)
            account = AccountEntity(
                name = intent.getStringExtra(EXTRA_INIT3).orEmpty(),
                type = type,
                icon = null,
                iconRes = iconRes,
                order = System.currentTimeMillis()
            )
            setActionBarTitle(getString(R.string.account_create_title, typeName))
        } else {
            account = AccountEntity(id = intent.getLongExtra(EXTRA_INIT, 0L))
            setActionBarTitle(getString(R.string.account_edit_title))
        }
    }

    private fun setupStaticUi() {
        // 原版：关闭「币种」功能时隐藏币种行；开启「隐藏账本栏」时隐藏适用账本行
        val settings = Settings.get(this)
        binding.tvCurrency.visibility = View.VISIBLE
        binding.layoutBook.visibility = if (settings.hideBookBar) View.GONE else View.VISIBLE
        binding.layoutBook.setSubTitle(R.string.account_create_book_sub)
        // 原版 tv_limit_share / tv_tip 由 credit 分支与 autoVisibility 控制，这里不预设隐藏

        binding.tvCurrency.setOnClickListener { chooseCurrency() }
        binding.layoutBook.setOnClickListener { chooseBooks() }

        binding.layoutIcon.setOnClickListener { showIconPicker() }
        binding.tvAmount.setOnClickListener {
            inputAmount(R.string.account_create_amount, amountValue) { amountValue = it; refreshAmountText() }
        }
        binding.tvLimit.setOnClickListener {
            inputAmount(R.string.account_create_credit_limit, limitValue) { limitValue = it; refreshLimitText() }
        }
        binding.tvBilling.setOnClickListener { chooseDay(R.string.account_create_credit_billing, account.billingDate) { account.billingDate = it; refreshBillingText() } }
        binding.tvRepay.setOnClickListener { chooseDay(R.string.account_create_credit_repay, account.repayDate) { account.repayDate = it; refreshRepayText() } }
        binding.tvRepayType.setOnClickListener { chooseRepayType() }
        binding.tvRepayNotify.setOnClickListener { chooseNotifyType() }
        binding.layoutType.setOnClickListener {
            if (isCreate) return@setOnClickListener
            typeLauncher.launch(AccountTypeSelectActivity.createForEdit(this))
        }
        binding.switchHideAuto.setOnCheckedChangeListener { _, checked ->
            if (checked) binding.switchHide.setChecked(false)
        }
    }

    private fun bindEntity() {
        binding.edtName.setText(account.name)
        binding.edtName.setSelection(binding.edtName.text?.length ?: 0)
        binding.edtRemark.setText(account.remark.orEmpty())
        binding.edtCard.setText(account.cardNum.orEmpty())
        binding.edtOther.setText(account.otherInfo.orEmpty())
        dev.shoreninth.rine.core.util.AccountIconBinder.bind(binding.imgIcon, account)

        binding.switchRecord.setChecked(account.isRecordNetAssets)
        binding.switchHide.setChecked(account.isHide)
        binding.switchHideAuto.isChecked = account.hideType == AccountEntity.HIDE_TYPE_BALANCE_EQUAL_ZERO
        binding.switchInclude.setChecked(account.isInclude)
        binding.switchRanking.setChecked(!account.isNotRanking)

        // 信用账户编辑时，金额框里是欠款（正数）
        amountValue = if (AccountTypes.isCredit(account.type)) -account.balanceCurrency else account.balanceCurrency
        limitValue = account.limit
        shareId = account.shareId
        refreshAmountText()
        refreshLimitText()
        refreshBillingText()
        refreshRepayText()
        refreshRepayTypeText()
        refreshNotifyText()
    }

    /** 按类型切换可见块与文案（对应原版 updateView）。 */
    private fun bindTypeBlock() {
        val type = account.type
        binding.layoutType.setText(typeName)
        binding.layoutType.visibility =
            if (!isCreate && !AccountTypes.isBorrow(type)) View.VISIBLE else View.GONE

        binding.edtCardLayout.visibility = if (type == AccountEntity.TYPE_CASH) View.GONE else View.VISIBLE

        when {
            AccountTypes.isCredit(type) -> {
                binding.layoutCredit.visibility = View.VISIBLE
                binding.tvAmount.setTitle(getString(R.string.account_create_amount_credit))
                binding.tvAmount.setSubTitle(getString(R.string.account_create_credit_tip))
                binding.edtNameLayout.hint = getString(R.string.account_create_name)
                dev.shoreninth.rine.core.util.AccountIconBinder.bind(binding.imgIcon, account)
                // 原版 AccountEditActivity.java:158-159：信用账户显示「额度共享」行并绑定选择弹窗
                binding.tvLimitShare.visibility = View.VISIBLE
                binding.tvLimitShare.setOnClickListener { chooseShareAccount() }
                refreshShareText()
            }
            AccountTypes.isBorrow(type) -> {
                binding.layoutCredit.visibility = View.GONE
                binding.tvLimitShare.visibility = View.GONE
                binding.tvAmount.setTitle(getString(R.string.account_create_amount))
                binding.tvAmount.setSubTitle(getString(R.string.account_create_amount_borrow))
                binding.edtNameLayout.hint = getString(R.string.account_create_name_borrow)
            }
            else -> {
                binding.layoutCredit.visibility = View.GONE
                binding.tvLimitShare.visibility = View.GONE
                binding.tvAmount.setTitle(getString(R.string.account_create_amount))
                binding.tvAmount.setSubTitle("")
                binding.edtNameLayout.hint = getString(R.string.account_create_name)
            }
        }
    }

    // ---------------- 文案刷新 ----------------

    private fun refreshAmountText() {
        binding.tvAmount.setText(AmountUtils.plain(amountValue))
    }

    private fun refreshLimitText() {
        binding.tvLimit.setText(AmountUtils.plain(limitValue))
    }

    private fun refreshBillingText() {
        binding.tvBilling.setText(AccountCredit.monthDayText(this, account.billingDate))
    }

    private fun refreshRepayText() {
        binding.tvRepay.setTitle(
            if (account.repayDayType == AccountEntity.REPAY_DAY_TYPE_DELAY) R.string.account_create_credit_repay2
            else R.string.account_create_credit_repay
        )
        binding.tvRepay.setText(
            if (account.repayDayType == AccountEntity.REPAY_DAY_TYPE_DELAY)
                getString(R.string.account_create_credit_delay, account.repayDate.coerceIn(1, 28))
            else AccountCredit.monthDayText(this, account.repayDate)
        )
    }

    private fun refreshRepayTypeText() {
        binding.tvRepayType.setText(
            if (account.repayDayType == AccountEntity.REPAY_DAY_TYPE_DELAY)
                R.string.account_create_credit_repay_type_delay
            else R.string.account_create_credit_repay_type_fix
        )
    }

    private fun refreshNotifyText() {
        binding.tvRepayNotify.setText(
            when (account.notifyType) {
                AccountEntity.NOTIFY_NONE -> R.string.account_create_credit_repay_notify_none
                AccountEntity.NOTIFY_CURRENT -> R.string.account_create_credit_repay_notify_current
                AccountEntity.NOTIFY_CURRENT_AND_7 -> R.string.account_create_credit_repay_notify_current_7
                else -> R.string.account_create_credit_repay_notify_current_3
            }
        )
    }

    // ---------------- 币种 / 适用账本 ----------------

    private suspend fun loadCurrencyAndBooks() {
        val db = AppDatabase.get(this@AccountEditActivity)
        currencyTable = dev.shoreninth.rine.extra.ExtraCurrencyTable.load(db, Settings.get(this@AccountEditActivity))
        refreshCurrencyText()
        selectedBooks.clear()
        // 先读实体字段（原版 AccountEntity.books），没有再兼容旧版写在 app_config 的数据
        selectedBooks.addAll(account.books)
        if (selectedBooks.isEmpty()) {
            val raw = dev.shoreninth.rine.extra.ExtraConfig.get(db, bookKey())
            raw?.split(",")?.forEach { token -> token.trim().toLongOrNull()?.let { selectedBooks.add(it) } }
        }
        refreshBookText()
    }

    private fun bookKey(): String = "account_books_" + (if (account.id > 0) account.id else 0)

    private fun refreshCurrencyText() {
        val table = currencyTable ?: return
        binding.tvCurrency.setText(table.entity(account.currency).name)
    }

    private fun refreshBookText() {
        if (selectedBooks.isEmpty()) {
            binding.layoutBook.setText(R.string.detail_type_all)
            return
        }
        lifecycleScope.launch {
            val names = repository.books().filter { selectedBooks.contains(it.id) }.map { it.name }
            binding.layoutBook.setText(if (names.isEmpty()) getString(R.string.detail_type_all) else names.joinToString("、"))
        }
    }

    private fun chooseCurrency() {
        val table = currencyTable ?: return
        val items = table.all()
        if (items.isEmpty()) return
        val names = items.map { if (it.code.isEmpty()) it.name else "${it.name} (${it.code})" }
        val index = items.indexOfFirst { it.id == account.currency }
        chooseOne(getString(R.string.account_create_currency), names, index) { which ->
            account.currency = items[which].id
            refreshCurrencyText()
        }
    }

    private fun chooseBooks() {
        lifecycleScope.launch {
            val books = repository.books()
            if (books.isEmpty()) return@launch
            val checked = BooleanArray(books.size) { index -> books[index].id in selectedBooks }
            chooseMany(getString(R.string.book_title), books.map { it.name }, checked) { result ->
                selectedBooks.clear()
                books.forEachIndexed { index, book -> if (result[index]) selectedBooks.add(book.id) }
                refreshBookText()
            }
        }
    }

    /**
     * 新建账户时的帮助提示条（原版 AccountEditActivity.java:263-271）。
     * 信用卡显示「信用卡的消费与还款如何记账？」，理财显示「理财场景如何记账？」。
     */
    private fun setupCreateTip() {
        if (!isCreate) {
            binding.tvTip.visibility = View.GONE
            return
        }
        when (account.type) {
            AccountEntity.TYPE_CREDIT -> {
                binding.tvTip.setText("信用卡的消费与还款如何记账？")
                binding.tvTip.setOnClickListener {
                    dev.shoreninth.rine.extra.HelpActivity.start(this, CREDIT_HELP_URL)
                }
                binding.tvTip.autoVisibility(CREDIT_TIP_KEY)
            }
            AccountEntity.TYPE_INVEST -> {
                binding.tvTip.setText("理财场景如何记账？")
                binding.tvTip.setOnClickListener {
                    dev.shoreninth.rine.extra.HelpActivity.start(this, INVEST_HELP_URL)
                }
                binding.tvTip.autoVisibility(INVEST_TIP_KEY)
            }
            else -> binding.tvTip.visibility = View.GONE
        }
    }

    // ---------------- 额度共享（原版 AccountEditViewModel.getShareAccountName / x.java case 1） ----------------

    /** 共享对象名：shareId 有效则显示对方账户名；否则看是否已被关联，都不是则「无」。 */
    private fun refreshShareText() {
        if (shareId <= 0) {
            lifecycleScope.launch {
                binding.tvLimitShare.setText(if (isLimitShared()) "已被关联" else "无")
            }
            return
        }
        lifecycleScope.launch {
            val target = repository.account(shareId)
            if (target == null || target.isDelete) {
                // 原版：目标账户查不到时把 shareId 归零并显示「无」
                shareId = 0
                binding.tvLimitShare.setText("无")
            } else {
                binding.tvLimitShare.setText(target.name)
            }
        }
    }

    /** 是否已有其他账户把 shareId 指向本账户（原版 isLimitShared）。 */
    private suspend fun isLimitShared(): Boolean {
        if (account.id <= 0 || shareId != 0L) return false
        return repository.accounts().any { it.id != account.id && it.shareId == account.id }
    }

    /** 选择共享账户：[无] + 其他未删除且未共享的信用卡（原版 getShareAccountList）。 */
    private fun chooseShareAccount() {
        lifecycleScope.launch {
            if (isLimitShared()) {
                toast(getString(R.string.account_create_credit_limit_share_tip))
                return@launch
            }
            val candidates = repository.accounts().filter {
                !it.isDelete && it.type == AccountEntity.TYPE_CREDIT &&
                    it.id != account.id && it.shareId == 0L
            }
            if (candidates.isEmpty()) {
                toast(getString(R.string.account_create_credit_limit_share_empty))
                return@launch
            }
            val labels = ArrayList<CharSequence>()
            labels.add("无")
            candidates.forEach { labels.add(it.name) }
            val current = candidates.indexOfFirst { it.id == shareId } + 1
            chooseOne(getString(R.string.account_create_credit_limit_share), labels, current) { which ->
                val target = candidates.getOrNull(which - 1)
                if (target != null && target.currency != account.currency) {
                    toast(getString(R.string.account_create_credit_limit_share_currency))
                } else {
                    shareId = target?.id ?: 0L
                    refreshShareText()
                }
            }
        }
    }

    // ---------------- 弹窗 ----------------

    /** 原版：金额类输入用底部数字键盘（widget/keyboard/KeyboardDialog）。 */
    private fun inputAmount(titleRes: Int, initial: Double, onConfirm: (Double) -> Unit) {
        val dialog = dev.shoreninth.rine.widget.keyboard.KeyboardDialog(this)
        dialog.setSupportNegative(false)
        dialog.setInitValue(initial)
        dialog.setKbOnConfirmListener { _, _ ->
            val value = dialog.getValue()
            onConfirm(AccountRepository.round(parseAmount(value)))
        }
        dialog.show()
    }

    private fun chooseDay(titleRes: Int, current: Int, onSelect: (Int) -> Unit) {
        val dayList = ArrayList<CharSequence>()
        (1..28).forEach { dayList.add(getString(R.string.account_create_credit_date, it)) }
        chooseOne(getString(titleRes), dayList, current.coerceIn(1, 28) - 1) { onSelect(it + 1) }
    }

    private fun chooseRepayType() {
        val items = arrayOf<CharSequence>(
            getString(R.string.account_create_credit_repay_type_fix),
            getString(R.string.account_create_credit_repay_type_delay)
        )
        chooseOne(getString(R.string.account_create_credit_repay_type), items.toList(), account.repayDayType) { which ->
            account.repayDayType = which
            refreshRepayTypeText()
            refreshRepayText()
        }
    }

    private fun chooseNotifyType() {
        val items = arrayOf<CharSequence>(
            getString(R.string.account_create_credit_repay_notify_none),
            getString(R.string.account_create_credit_repay_notify_current),
            getString(R.string.account_create_credit_repay_notify_current_3),
            getString(R.string.account_create_credit_repay_notify_current_7)
        )
        chooseOne(getString(R.string.account_create_credit_repay_notify), items.toList(), account.notifyType.coerceIn(0, 3)) { which ->
            account.notifyType = which
            refreshNotifyText()
        }
    }

    private fun showIconPicker() {
        iconLauncher.launch(dev.shoreninth.rine.extra.AccountIconActivity.createIntent(this))
    }

    // ---------------- 保存 / 删除 ----------------

    private var saving = false

    private fun save() {
        if (saving) return
        val name = binding.edtName.text?.toString()?.trim().orEmpty()
        if (name.isEmpty()) {
            toast(getString(R.string.account_create_error_empty))
            binding.edtName.requestFocus()
            return
        }
        val credit = AccountTypes.isCredit(account.type)
        val newBalance = AccountRepository.round(if (credit) -amountValue else amountValue)

        account.name = name
        account.remark = binding.edtRemark.text?.toString()?.trim().orEmpty().takeIf { it.isNotEmpty() }
        account.cardNum = binding.edtCard.text?.toString()?.trim().orEmpty().takeIf { it.isNotEmpty() }
        account.otherInfo = binding.edtOther.text?.toString()?.trim().orEmpty().takeIf { it.isNotEmpty() }
        account.isRecordNetAssets = binding.switchRecord.getSwitch().isChecked
        account.isHide = binding.switchHide.getSwitch().isChecked
        account.hideType =
            if (binding.switchHideAuto.isChecked) AccountEntity.HIDE_TYPE_BALANCE_EQUAL_ZERO
            else AccountEntity.HIDE_TYPE_NORMAL
        if (credit) {
            account.limit = AccountRepository.round(limitValue)
            account.isInclude = binding.switchInclude.getSwitch().isChecked
            account.isNotRanking = !binding.switchRanking.getSwitch().isChecked
            account.shareId = shareId
        }
        if (account.hideType == AccountEntity.HIDE_TYPE_BALANCE_EQUAL_ZERO) {
            account.isHide = newBalance == 0.0
        }

        saving = true
        lifecycleScope.launch {
            val accounts = repository.accounts()
            val duplicated = accounts.any {
                it.id != account.id && it.name == account.name && it.type == account.type
            }
            if (duplicated) {
                toast(getString(R.string.account_create_error_some))
                return@launch
            }
            // 原版 AccountEditActivity.java:61 doSave 保存前同样校验共享账户币种
            if (credit && shareId > 0) {
                val target = accounts.firstOrNull { it.id == shareId }
                if (target != null && target.currency != account.currency) {
                    toast(getString(R.string.account_create_credit_limit_share_currency))
                    return@launch
                }
            }

            val bookId = resolveBookId()
            // 「适用账本」落实体字段（原版 AccountEntity.books），小组件净资产等按它过滤
            account.books = selectedBooks.toList()
            val currentBalance = if (isCreate) 0.0 else AccountRepository.balanceOf(account.id, repository.allDetails())
            val delta = AccountRepository.round(newBalance - currentBalance)
            if (isCreate) {
                account.balance = 0.0
                account.balanceCurrency = 0.0
                account.id = repository.insert(account)
            } else {
                repository.update(account)
            }
            if (delta != 0.0) {
                repository.addBalanceChangeDetail(account, delta, bookId)
                repository.recomputeBalance(account.id)
            }
            // 还款日/提醒方式可能改了，重排这张卡片的还款提醒（原版 AccountEditViewModel 保存后同样重排）
            dev.shoreninth.rine.setting.DueNotify.scheduleCreditFor(this@AccountEditActivity, account.id)
            // 原版 setting/AppWidgetDataSettingActivity.java:41 等：账户/净资产口径变更后刷新桌面小组件
            runCatching { dev.shoreninth.rine.appwidget.AppWidgetRefresher.refresh(this@AccountEditActivity) }
            dev.shoreninth.rine.extra.ExtraConfig.put(
                AppDatabase.get(this@AccountEditActivity),
                bookKey(),
                selectedBooks.joinToString(",")
            )
            toast(getString(R.string.action_save))
            finish()
        }.invokeOnCompletion { saving = false }
    }

    private fun confirmDelete() {
        showLedgerMessage(getText(R.string.action_delete), getText(R.string.account_delete_msg),
            getText(R.string.action_delete)) {
            lifecycleScope.launch {
                repository.delete(account)
                finish()
            }
        }
    }

    private suspend fun resolveBookId(): Long {
        val settings = Settings.get(this)
        var bookId = settings.currentBookId
        if (bookId <= 0L) {
            bookId = repository.bookId()
            settings.currentBookId = bookId
        }
        return bookId
    }

    private fun parseAmount(text: String?): Double =
        text?.trim()?.toDoubleOrNull() ?: 0.0

    private fun toast(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_IS_CREATE = "key_is_create"
        private const val EXTRA_INIT = "init"
        private const val EXTRA_INIT2 = "init2"
        private const val EXTRA_INIT3 = "init3"
        private const val EXTRA_INIT4 = "init4"

        /** 新建账户：type=账户类型、iconRes=默认图标、name=初始名称、typeName=类型名。 */
        fun start(context: Context, type: Int, iconRes: Int, name: String, typeName: String) {
            val intent = Intent(context, AccountEditActivity::class.java).apply {
                putExtra(EXTRA_IS_CREATE, true)
                putExtra(EXTRA_INIT, type)
                putExtra(EXTRA_INIT2, iconRes)
                putExtra(EXTRA_INIT3, name)
                putExtra(EXTRA_INIT4, typeName)
            }
            context.startActivity(intent)
        }

        /** 编辑账户。 */
        fun startToEdit(context: Context, account: AccountEntity) {
            val intent = Intent(context, AccountEditActivity::class.java).apply {
                putExtra(EXTRA_IS_CREATE, false)
                putExtra(EXTRA_INIT, account.id)
            }
            context.startActivity(intent)
        }
    }
}
