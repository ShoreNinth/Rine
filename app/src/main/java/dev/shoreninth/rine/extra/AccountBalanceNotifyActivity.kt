package dev.shoreninth.rine.extra

import dev.shoreninth.rine.ui.showLedgerPicker
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.chooseOne
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.util.AmountUtils
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.data.entity.AccountEntity
import dev.shoreninth.rine.databinding.AccountBalanceNotifyActivityBinding
import kotlinx.coroutines.launch

/**
 * 余额提醒（原版 AccountBalanceNotifyActivity + account_balance_notify_activity.xml，
 * 数据来自 AccountBalanceNotifyEntity → 本工程存 app_config，见 [ExtraBalanceNotifyStore]）。
 *
 * 规则：开启提醒 + 阈值方向（高于 / 低于）+ 金额；信用账户按「欠款」文案展示。
 */
class AccountBalanceNotifyActivity : XxSettingActivity() {

    private lateinit var binding: AccountBalanceNotifyActivityBinding

    private var accountId = 0L
    private var account: AccountEntity? = null
    private var isCredit = false
    private var entity = ExtraBalanceNotify()

    private val database: AppDatabase get() = AppDatabase.get(this)

    override fun initContentView() {
        binding = AccountBalanceNotifyActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }

    override fun initView(savedInstanceState: Bundle?) {
        accountId = intent.getLongExtra(EXTRA_ID, -1L)
        toolbar.title = getString(R.string.account_balance_notify_title)

        binding.ckbOpen.setOnCheckedChangeListener { _, checked ->
            binding.layoutSetting.visibility = if (checked) View.VISIBLE else View.GONE
        }
        binding.tvType.setOnClickListener { chooseType() }
        binding.tvAmount.setOnClickListener { inputAmount() }
        binding.btnSave.setOnClickListener { save() }

        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        val found = ExtraAccountStore(database).account(accountId)
        if (found == null) {
            finish()
            return
        }
        account = found
        isCredit = AccountTypes.isCredit(found.type)
        if (isCredit) binding.ckbOpen.setSubTitle(R.string.account_balance_open_sub_credit)

        val saved = ExtraBalanceNotifyStore.load(database, accountId)
        entity = saved ?: ExtraBalanceNotify(isGreater = isCredit)
        binding.ckbOpen.setCheckedWithoutAnim(saved != null)
        binding.layoutSetting.visibility = if (saved != null) View.VISIBLE else View.GONE
        binding.tvAmount.setText(AmountUtils.trim(entity.amount))
        updateType()
        updatePreview()
    }

    // ---------------- 展示 ----------------

    private fun directionText(): String = getString(
        if (entity.isGreater) R.string.account_balance_greater else R.string.account_balance_less
    )

    private fun updateType() {
        binding.tvType.setText(directionText())
    }

    private fun updatePreview() {
        val compact = Settings.get(this).amountCompact
        val condition = directionText() + AmountUtils.display(entity.amount, compact)
        val name = account?.name.orEmpty()
        binding.tvPreview.text = getString(
            if (isCredit) R.string.account_balance_preview_credit else R.string.account_balance_preview,
            name,
            condition
        )
    }

    // ---------------- 交互 ----------------

    private fun chooseType() {
        val items = arrayOf<CharSequence>(
            getString(R.string.account_balance_greater),
            getString(R.string.account_balance_less)
        )
        chooseOne(getString(R.string.account_balance_type), items.toList(), if (entity.isGreater) 0 else 1) { which ->
            entity = entity.copy(isGreater = which == 0)
            updateType()
            updatePreview()
        }
    }

    private fun inputAmount() {
        showLedgerPicker { close ->
            AmountPanel(getString(R.string.account_balance_amount), entity.amount, close) { value ->
                entity = entity.copy(amount = AccountRepository.round(value))
                binding.tvAmount.setText(AmountUtils.trim(entity.amount))
                updatePreview()
            }
        }
    }

    private fun save() {
        lifecycleScope.launch {
            if (binding.ckbOpen.getSwitch().isChecked) {
                ExtraBalanceNotifyStore.save(database, accountId, entity)
            } else {
                ExtraBalanceNotifyStore.delete(database, accountId)
            }
            setResult(RESULT_OK)
            finish()
        }
    }

    companion object {
        private const val EXTRA_ID = "init"

        fun create(context: Context, accountId: Long): Intent =
            Intent(context, AccountBalanceNotifyActivity::class.java).putExtra(EXTRA_ID, accountId)

        fun start(context: Context, accountId: Long) {
            context.startActivity(create(context, accountId))
        }
    }
}
