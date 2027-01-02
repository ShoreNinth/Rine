package dev.shoreninth.rine.account

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.util.AccountIconBinder
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.ui.ArrowPreference
import dev.shoreninth.rine.ui.FormButtons
import dev.shoreninth.rine.ui.LedgerPage
import dev.shoreninth.rine.ui.LedgerCard
import dev.shoreninth.rine.ui.LedgerNotice
import dev.shoreninth.rine.ui.SmallTitle
import dev.shoreninth.rine.ui.SwitchPreference
import dev.shoreninth.rine.ui.chooseMany
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.showLedgerMessage
import kotlinx.coroutines.launch

/**
 * 新建 / 编辑账户（原版 AccountEditActivity + account_create_activity.xml + AccountEditViewModel）。
 *
 * 余额是派生值：新建时若有初始余额、或编辑时余额有变化，写一条「余额变更」系统明细
 * （detailType=4、from=7、typeName=系统、itemTypeName=余额变更）再重算余额。
 */
class AccountEditActivity : LedgerPage() {

    private lateinit var repository: AccountRepository

    // AccountEntity 是可变实体（非 data class），字段变更不触发重组；用 tick 统一驱动刷新。
    private var tick by mutableIntStateOf(0)

    private var isCreate = true
    private var account: AccountEntity = AccountEntity()
    private var typeName by mutableStateOf("")

    /** 金额输入值：非信用账户是余额，信用账户是欠款（正数）。 */
    private var amountValue by mutableDoubleStateOf(0.0)
    private var limitValue by mutableDoubleStateOf(0.0)
    /** 键盘输入中的实时文本预览（为空表示未在输入，显示格式化后的 amountValue/limitValue）。 */
    private var editingAmountText by mutableStateOf<String?>(null)
    private var editingLimitText by mutableStateOf<String?>(null)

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

    private var loaded = false
    private var saving = false

    // ---------------- 输入状态 ----------------
    private var nameText by mutableStateOf("")
    private var remarkText by mutableStateOf("")
    private var cardText by mutableStateOf("")
    private var otherText by mutableStateOf("")
    private var recordOn by mutableStateOf(false)
    private var hideOn by mutableStateOf(false)
    private var hideAutoOn by mutableStateOf(false)
    private var includeOn by mutableStateOf(false)
    private var rankingOn by mutableStateOf(false)
    private var currencyName by mutableStateOf("")
    private var bookText by mutableStateOf("")
    private var shareText by mutableStateOf("")

    private val typeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@registerForActivityResult
            account.type = data.getIntExtra(AccountTypeSelectActivity.EXTRA_RESULT_TYPE, account.type)
            typeName = data.getStringExtra(AccountTypeSelectActivity.EXTRA_RESULT_TYPE_NAME).orEmpty()
            tick++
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
                tick++
            }
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        repository = AccountRepository(AppDatabase.get(this))
        readIntent()
        super.onCreate(savedInstanceState)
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
            loadCurrencyAndBooks()
            loaded = true
            tick++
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
        } else {
            account = AccountEntity(id = intent.getLongExtra(EXTRA_INIT, 0L))
        }
    }

    private fun bindEntity() {
        nameText = account.name
        remarkText = account.remark.orEmpty()
        cardText = account.cardNum.orEmpty()
        otherText = account.otherInfo.orEmpty()

        recordOn = account.isRecordNetAssets
        hideOn = account.isHide
        hideAutoOn = account.hideType == AccountEntity.HIDE_TYPE_BALANCE_EQUAL_ZERO
        includeOn = account.isInclude
        rankingOn = !account.isNotRanking

        // 信用账户编辑时，金额框里是欠款（正数）
        amountValue = if (AccountTypes.isCredit(account.type)) -account.balanceCurrency else account.balanceCurrency
        limitValue = account.limit
        shareId = account.shareId
        refreshShareText()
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
        currencyName = table.entity(account.currency).name
    }

    private fun refreshBookText() {
        if (selectedBooks.isEmpty()) {
            bookText = getString(R.string.detail_type_all)
            return
        }
        lifecycleScope.launch {
            val names = repository.books().filter { selectedBooks.contains(it.id) }.map { it.name }
            bookText = if (names.isEmpty()) getString(R.string.detail_type_all) else names.joinToString("、")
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
            tick++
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

    // ---------------- 额度共享（原版 AccountEditViewModel.getShareAccountName / x.java case 1） ----------------

    /** 共享对象名：shareId 有效则显示对方账户名；否则看是否已被关联，都不是则「无」。 */
    private fun refreshShareText() {
        if (shareId <= 0) {
            lifecycleScope.launch {
                shareText = if (isLimitShared()) "已被关联" else "无"
            }
            return
        }
        lifecycleScope.launch {
            val target = repository.account(shareId)
            if (target == null || target.isDelete) {
                // 原版：目标账户查不到时把 shareId 归零并显示「无」
                shareId = 0
                shareText = "无"
            } else {
                shareText = target.name
            }
            tick++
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

    /** 原版：金额类输入用底部数字键盘（widget/keyboard/KeyboardDialog），按键时实时回显到余额行。 */
    private fun inputAmount(
        titleRes: Int,
        initial: Double,
        supportNegative: Boolean = false,
        onPreview: (String?) -> Unit = {},
        onConfirm: (Double) -> Unit
    ) {
        val dialog = dev.shoreninth.rine.widget.keyboard.KeyboardDialog(this)
        dialog.setSupportNegative(supportNegative)
        dialog.setInitValue(initial)
        dialog.setKbOnTextChangeListener { value -> onPreview(value) }
        dialog.setKbOnConfirmListener { _, _ ->
            val value = dialog.getValue()
            onPreview(null)
            onConfirm(AccountRepository.round(parseAmount(value)))
        }
        dialog.setOnDismissListener { onPreview(null) }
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
            tick++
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
            tick++
        }
    }

    private fun showIconPicker() {
        iconLauncher.launch(dev.shoreninth.rine.extra.AccountIconActivity.createIntent(this))
    }

    // ---------------- 渲染 ----------------

    @Composable
    override fun Content() {
        val t = tick
        val colors = MaterialTheme.colorScheme
        val title = if (isCreate) getString(R.string.account_create_title, typeName)
        else getString(R.string.account_edit_title)
        val type = account.type
        val credit = AccountTypes.isCredit(type)
        val borrow = AccountTypes.isBorrow(type)
        Page(title, bottomBar = {
            FormButtons(
                if (isCreate) "添加账户" else "保存",
                delete = if (isCreate) null else ::confirmDelete,
                save = ::save
            )
        }) {
            // 原版 tv_tip：新建信用卡/理财时的帮助提示条
            if (isCreate &&
                (type == AccountEntity.TYPE_CREDIT || type == AccountEntity.TYPE_INVEST) &&
                !WidgetConfig.isTipDismissed(this@AccountEditActivity, tipKey(type))
            ) {
                item {
                    LedgerNotice(
                        if (type == AccountEntity.TYPE_CREDIT) "信用卡的消费与还款如何记账？" else "理财场景如何记账？",
                        Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp),
                        onOpen = {
                            dev.shoreninth.rine.extra.HelpActivity.start(
                                this@AccountEditActivity,
                                if (type == AccountEntity.TYPE_CREDIT) CREDIT_HELP_URL else INVEST_HELP_URL
                            )
                        }
                    )
                }
            }
            item {
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp).fillMaxWidth()) {
                    // 图标 + 名称
                    Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(54.dp).background(colors.primaryContainer, CircleShape)
                                .clickable { showIconPicker() },
                            contentAlignment = Alignment.Center
                        ) {
                            val iconTick = tick
                            AndroidView(
                                modifier = Modifier.size(34.dp),
                                factory = { context -> ImageView(context) },
                                update = {
                                    if (iconTick >= 0) AccountIconBinder.bind(it, account)
                                }
                            )
                            Box(
                                Modifier.size(18.dp).align(Alignment.BottomEnd)
                                    .background(colors.primary, CircleShape).padding(3.dp)
                            ) {
                                Icon(painterResource(R.drawable.ic_ui_edit), "更换图标",
                                    Modifier.size(12.dp), tint = colors.onPrimary)
                            }
                        }
                        OutlinedTextField(
                            value = nameText,
                            onValueChange = { if (it.length <= 30) nameText = it },
                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                            placeholder = {
                                Text(
                                    getString(if (borrow) R.string.account_create_name_borrow else R.string.account_create_name),
                                    color = colors.onSurfaceVariant, fontSize = 16.sp
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                    if (!isCreate && !borrow) {
                        ArrowPreference(
                            title = getString(R.string.account_type),
                            endActions = { ValueText(typeName) },
                            onClick = {
                                typeLauncher.launch(AccountTypeSelectActivity.createForEdit(this@AccountEditActivity))
                            }
                        )
                    }
                    ArrowPreference(
                        title = getString(if (credit) R.string.account_create_amount_credit else R.string.account_create_amount),
                        summary = when {
                            credit -> getString(R.string.account_create_credit_tip)
                            borrow -> getString(R.string.account_create_amount_borrow)
                            else -> null
                        },
                        endActions = {
                            ValueText(
                                editingAmountText ?: AmountUtils.plain(amountValue),
                                highlight = editingAmountText != null
                            )
                        },
                        onClick = {
                            inputAmount(
                                titleRes = R.string.account_create_amount,
                                initial = amountValue,
                                supportNegative = !credit,
                                onPreview = { editingAmountText = it }
                            ) {
                                amountValue = it
                                tick++
                            }
                        }
                    )
                    ArrowPreference(
                        title = getString(R.string.account_create_currency),
                        endActions = { ValueText(currencyName) },
                        onClick = { chooseCurrency() }
                    )
                }
            }
            if (credit) {
                item {
                    val creditTick = tick
                    val billingText = if (creditTick >= 0) {
                        AccountCredit.monthDayText(this@AccountEditActivity, account.billingDate)
                    } else ""
                    SmallTitle(getString(R.string.account_create_credit))
                    LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp).fillMaxWidth()) {
                        ArrowPreference(
                            title = getString(R.string.account_create_credit_limit),
                            endActions = {
                                ValueText(
                                    editingLimitText ?: AmountUtils.plain(limitValue),
                                    highlight = editingLimitText != null
                                )
                            },
                            onClick = {
                                inputAmount(
                                    titleRes = R.string.account_create_credit_limit,
                                    initial = limitValue,
                                    supportNegative = false,
                                    onPreview = { editingLimitText = it }
                                ) {
                                    limitValue = it
                                    tick++
                                }
                            }
                        )
                        ArrowPreference(
                            title = getString(R.string.account_create_credit_limit_share),
                            summary = getString(R.string.account_create_credit_limit_share_sub),
                            endActions = { ValueText(shareText) },
                            onClick = { chooseShareAccount() }
                        )
                        ArrowPreference(
                            title = getString(R.string.account_create_credit_billing),
                            endActions = { ValueText(billingText) },
                            onClick = {
                                chooseDay(R.string.account_create_credit_billing, account.billingDate) {
                                    account.billingDate = it
                                    tick++
                                }
                            }
                        )
                        SwitchPreference(includeOn, { includeOn = it }, getString(R.string.account_create_credit_include))
                        ArrowPreference(
                            title = getString(R.string.account_create_credit_repay_type),
                            endActions = {
                                ValueText(
                                    getString(
                                        if (account.repayDayType == AccountEntity.REPAY_DAY_TYPE_DELAY)
                                            R.string.account_create_credit_repay_type_delay
                                        else R.string.account_create_credit_repay_type_fix
                                    )
                                )
                            },
                            onClick = { chooseRepayType() }
                        )
                        ArrowPreference(
                            title = getString(
                                if (account.repayDayType == AccountEntity.REPAY_DAY_TYPE_DELAY)
                                    R.string.account_create_credit_repay2
                                else R.string.account_create_credit_repay
                            ),
                            endActions = {
                                ValueText(
                                    if (account.repayDayType == AccountEntity.REPAY_DAY_TYPE_DELAY)
                                        getString(R.string.account_create_credit_delay, account.repayDate.coerceIn(1, 28))
                                    else AccountCredit.monthDayText(this@AccountEditActivity, account.repayDate)
                                )
                            },
                            onClick = {
                                chooseDay(R.string.account_create_credit_repay, account.repayDate) {
                                    account.repayDate = it
                                    tick++
                                }
                            }
                        )
                        ArrowPreference(
                            title = getString(R.string.account_create_credit_repay_notify),
                            endActions = {
                                ValueText(
                                    when (account.notifyType) {
                                        AccountEntity.NOTIFY_NONE -> getString(R.string.account_create_credit_repay_notify_none)
                                        AccountEntity.NOTIFY_CURRENT -> getString(R.string.account_create_credit_repay_notify_current)
                                        AccountEntity.NOTIFY_CURRENT_AND_7 -> getString(R.string.account_create_credit_repay_notify_current_7)
                                        else -> getString(R.string.account_create_credit_repay_notify_current_3)
                                    }
                                )
                            },
                            onClick = { chooseNotifyType() }
                        )
                        SwitchPreference(rankingOn, { rankingOn = it }, getString(R.string.account_ranking),
                            summary = getString(R.string.account_ranking_sub))
                    }
                }
            }
            item {
                SmallTitle(getString(R.string.account_create_setting))
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp).fillMaxWidth()) {
                    if (!Settings.get(this@AccountEditActivity).hideBookBar) {
                        ArrowPreference(
                            title = getString(R.string.account_create_book),
                            summary = getString(R.string.account_create_book_sub),
                            endActions = { ValueText(bookText) },
                            onClick = { chooseBooks() }
                        )
                    }
                    SwitchPreference(recordOn, { recordOn = it }, getString(R.string.account_create_record))
                    SwitchPreference(hideOn, { hideOn = it }, getString(R.string.account_hidden))
                    // 原版 MaterialCheckBox switch_hide_auto
                    Row(Modifier.fillMaxWidth().clickable { hideAutoOn = !hideAutoOn }
                        .padding(start = 8.dp, end = 16.dp, top = 2.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = hideAutoOn, onCheckedChange = { checked ->
                            hideAutoOn = checked
                            if (checked) hideOn = false
                        })
                        Text(getString(R.string.account_hidden_auto),
                            color = colors.onSurface, fontSize = 15.sp)
                    }
                }
            }
            item {
                SmallTitle(getString(R.string.account_create_other))
                LedgerCard(Modifier.padding(horizontal = 12.dp).padding(bottom = 20.dp).fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = remarkText,
                            onValueChange = { if (it.length <= 30) remarkText = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(getString(R.string.account_create_remark), color = colors.onSurfaceVariant, fontSize = 16.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        if (type != AccountEntity.TYPE_CASH) {
                            OutlinedTextField(
                                value = cardText,
                                onValueChange = { if (it.length <= 30 && it.all { c -> c.isDigit() }) cardText = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text(getString(R.string.account_create_card), color = colors.onSurfaceVariant, fontSize = 16.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                        OutlinedTextField(
                            value = otherText,
                            onValueChange = { if (it.length <= 300) otherText = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(getString(R.string.account_create_bank), color = colors.onSurfaceVariant, fontSize = 16.sp) },
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            }
        }
    }

    /** 提示条配置键（原版 autoVisibility 的 key）。 */
    private fun tipKey(type: Int): String = when (type) {
        AccountEntity.TYPE_CREDIT -> CREDIT_TIP_KEY
        else -> INVEST_TIP_KEY
    }

    @Composable
    private fun ValueText(text: String, highlight: Boolean = false) {
        Text(
            text,
            Modifier.padding(end = 6.dp),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp
        )
    }

    // ---------------- 保存 / 删除 ----------------

    private fun save() {
        if (saving) return
        if (!loaded) return
        val name = nameText.trim()
        if (name.isEmpty()) {
            toast(getString(R.string.account_create_error_empty))
            return
        }
        val credit = AccountTypes.isCredit(account.type)
        val newBalance = AccountRepository.round(if (credit) -amountValue else amountValue)

        account.name = name
        account.remark = remarkText.trim().takeIf { it.isNotEmpty() }
        account.cardNum = cardText.trim().takeIf { it.isNotEmpty() }
        account.otherInfo = otherText.trim().takeIf { it.isNotEmpty() }
        account.isRecordNetAssets = recordOn
        account.isHide = hideOn
        account.hideType =
            if (hideAutoOn) AccountEntity.HIDE_TYPE_BALANCE_EQUAL_ZERO
            else AccountEntity.HIDE_TYPE_NORMAL
        if (credit) {
            account.limit = AccountRepository.round(limitValue)
            account.isInclude = includeOn
            account.isNotRanking = !rankingOn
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
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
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
