package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.showLedgerMessage
import dev.shoreninth.rine.ui.chooseOne
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.data.entity.DetailEntity
import dev.shoreninth.rine.databinding.AccountReconciliationActivityBinding
import dev.shoreninth.rine.detail.DetailActions
import dev.shoreninth.rine.detail.DetailRowRenderer
import dev.shoreninth.rine.main.entry.DetailCreateActivity
import kotlinx.coroutines.launch

/**
 * 对账模式（原版 AccountDetailCheckActivity + account_reconciliation_activity.xml）。
 *
 * - 标题栏显示账户余额 / 信用可用额度，点击切换「未核对 / 已核对 / 全部」三种视图；
 * - 列表勾选框逐笔标记核对状态（口径见 [ExtraReconciliation]：refundAccountId == -100）；
 * - 菜单里可「全部标记为已核对 / 未核对」，以及按实际余额校正：账面与实际不一致时
 *   写一条 detailType=4、from=7 的「余额变更」明细（复用 AccountRepository.addBalanceChangeDetail）。
 */
class AccountDetailCheckActivity : XxActivity() {

    private lateinit var binding: AccountReconciliationActivityBinding
    private lateinit var adapter: ExtraReconcileAdapter
    private lateinit var renderer: DetailRowRenderer

    private var accountId = 0L
    private var account: AccountEntity? = null
    private var balance: Double = 0.0
    private var mode = MODE_UNCHECKED
    private var details: List<DetailEntity> = emptyList()
    private var titles: Array<String> = emptyArray()

    private val database: AppDatabase get() = AppDatabase.get(this)
    private val store: ExtraAccountStore get() = ExtraAccountStore(database)

    override fun initContentView() {
        binding = AccountReconciliationActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        accountId = intent.getLongExtra(EXTRA_ID, -1L)
        titles = resources.getStringArray(R.array.account_reconciliation_title)

        renderer = DetailRowRenderer(showDate = true)
        adapter = ExtraReconcileAdapter(
            renderer = renderer,
            onCheck = { detail, checked -> toggleCheck(detail, checked) },
            // 原版 account/v.java：点击 = DetailCreateStarter.startToEdit，长按 = b.u(..., z4=false)
            onClick = { detail -> dev.shoreninth.rine.detail.DetailOpen.open(this, detail) },
            onLongClick = { detail -> DetailActions.show(this, detail) { reloadAsync() } }
        )
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.rvList.adapter = adapter

        binding.tvTitle.setOnClickListener { showModeDialog() }
        binding.imgMore.setOnClickListener { showModeDialog() }
        binding.fab.setOnClickListener { DetailCreateActivity.start(this) }

        lifecycleScope.launch { load() }
    }

    // ---------------- 数据 ----------------

    private suspend fun load() {
        val found = store.account(accountId)
        if (found == null) {
            finish()
            return
        }
        account = found
        toolbar.title = found.name
        reload()
    }

    private fun reloadAsync() {
        lifecycleScope.launch { reload() }
    }

    private suspend fun reload() {
        val entity = account ?: return
        val all = store.details()
            .filter { it.accountId == entity.id || it.account2Id == entity.id }
        details = all
        balance = AccountRepository.balanceOf(entity.id, all)
        val accounts = store.accounts().associateBy { it.id }
        renderer.accountNames = accounts.mapValues { it.value.name }
        renderer.subCategoryIcons = database.subCategoryDao().all().associate { it.id to it.icon }

        updateTitle()
        updateSubtitle(entity)
        adapter.submit(filtered())
    }

    private fun filtered(): List<DetailEntity> {
        val visible = when (mode) {
            MODE_CHECKED -> details.filter { ExtraReconciliation.isChecked(it) }
            MODE_ALL -> details
            else -> details.filterNot { ExtraReconciliation.isChecked(it) }
        }
        return visible.sortedWith(
            compareByDescending<DetailEntity> { it.time }.thenByDescending { it.id }
        )
    }

    private fun updateTitle() {
        binding.tvTitle.text = titles.getOrElse(mode) { titles.first() }
        val background: Int
        val foreground: Int
        when (mode) {
            MODE_CHECKED -> {
                background = ContextCompat.getColor(this, R.color.icon_type_green)
                foreground = ContextCompat.getColor(this, R.color.md_theme_onPrimary)
            }
            MODE_ALL -> {
                background = ContextCompat.getColor(this, R.color.md_theme_secondary)
                foreground = ContextCompat.getColor(this, R.color.md_theme_onSecondary)
            }
            else -> {
                background = ContextCompat.getColor(this, R.color.md_theme_error)
                foreground = ContextCompat.getColor(this, R.color.md_theme_onError)
            }
        }
        binding.layoutTitle.setBackgroundColor(background)
        binding.tvTitle.setTextColor(foreground)
        binding.imgMore.imageTintList = ColorStateList.valueOf(foreground)
    }

    /** 副标题：普通账户显示余额，信用账户显示可用额度（额度 + 余额）。 */
    private fun updateSubtitle(entity: AccountEntity) {
        val compact = Settings.get(this).amountCompact
        val text = if (AccountTypes.isCredit(entity.type)) {
            getString(R.string.account_create_credit_limit_balance) + " " +
                AmountUtils.display(balance + entity.maxLimit, compact)
        } else {
            getString(R.string.account_create_amount) + " " +
                AmountUtils.display(balance, compact)
        }
        supportActionBar?.subtitle = text
    }

    // ---------------- 交互 ----------------

    private fun showModeDialog() {
        val names = resources.getStringArray(R.array.account_reconciliation)
        val items = ArrayList<CharSequence>(names.size + 1)
        names.forEach { items.add(it) }
        items.add(EXTRA_ADJUST)
        chooseOne(getString(R.string.account_reconciliation), items, -1) { which ->
            when (which) {
                0, 1, 2 -> {
                    mode = which
                    reloadAsync()
                }
                3 -> confirmMarkAll(true)
                4 -> confirmMarkAll(false)
                else -> showBalanceAdjustDialog()
            }
        }
    }

    private fun confirmMarkAll(checked: Boolean) {
        val title = if (checked) R.string.account_reconciliation_confirm_title else R.string.account_reconciliation_not_confirm_title
        val message = if (checked) R.string.account_reconciliation_confirm_msg else R.string.account_reconciliation_not_confirm_msg
        showLedgerMessage(getText(title), getText(message)) {
            lifecycleScope.launch {
                val count = ExtraReconciliation.markAll(database, details, checked)
                if (count <= 0) {
                    toast(getString(R.string.account_reconciliation_no_tip))
                } else {
                    toast(
                        getString(
                            if (checked) R.string.account_reconciliation_confirm_tip
                            else R.string.account_reconciliation_no_confirm_tip,
                            count
                        )
                    )
                }
                reload()
            }
        }
    }

    private fun toggleCheck(detail: DetailEntity, checked: Boolean) {
        lifecycleScope.launch {
            ExtraReconciliation.setChecked(database, detail, checked)
            reload()
        }
    }

    /** 输入实际余额，与账面差额写一条「余额变更」明细。 */
    private fun showBalanceAdjustDialog() {
        val entity = account ?: return
        showLedgerPicker { close ->
            AmountPanel(getString(R.string.account_create_amount), balance, close, signed = true) { actual ->
                val delta = AccountRepository.round(actual - balance)
                if (delta == 0.0) {
                    toast(getString(R.string.account_balance_edit_tip, "0.00"))
                    return@AmountPanel
                }
                lifecycleScope.launch {
                    val settings = Settings.get(this@AccountDetailCheckActivity)
                    var bookId = settings.currentBookId
                    if (bookId <= 0L) {
                        bookId = store.bookId()
                        settings.currentBookId = bookId
                    }
                    val repository = AccountRepository(database)
                    repository.addBalanceChangeDetail(entity, delta, bookId)
                    repository.recomputeBalance(entity.id)
                    toast(getString(R.string.account_balance_edit_tip, AmountUtils.trim(delta)))
                    reload()
                }
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val EXTRA_ID = "init"
        private const val MODE_UNCHECKED = 0
        private const val MODE_CHECKED = 1
        private const val MODE_ALL = 2
        private const val EXTRA_ADJUST = "按实际余额校正"

        fun create(context: Context, accountId: Long): Intent =
            Intent(context, AccountDetailCheckActivity::class.java).putExtra(EXTRA_ID, accountId)

        fun start(context: Context, accountId: Long) {
            context.startActivity(create(context, accountId))
        }
    }
}
