package dev.shoreninth.rine.extra

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import dev.shoreninth.rine.R
import dev.shoreninth.rine.account.AccountRepository
import dev.shoreninth.rine.account.AccountTypes
import dev.shoreninth.rine.core.Settings
import dev.shoreninth.rine.core.base.XxSettingActivity
import dev.shoreninth.rine.core.widget.WidgetConfig
import dev.shoreninth.rine.data.AppDatabase
import dev.shoreninth.rine.ui.AmountPanel
import dev.shoreninth.rine.ui.chooseOne
import dev.shoreninth.rine.ui.ledgerContent
import dev.shoreninth.rine.ui.showLedgerPicker
import kotlinx.coroutines.launch

/**
 * 余额提醒（数据来自 AccountBalanceNotifyEntity → 本工程存 app_config，见 [ExtraBalanceNotifyStore]）。
 *
 * 规则：开启提醒 + 阈值方向（高于 / 低于）+ 金额；信用账户按「欠款」文案展示。
 */
class AccountBalanceNotifyActivity : XxSettingActivity() {

    private var accountId = 0L
    private var uiState by mutableStateOf(AccountBalanceNotifyUiState())

    private val database: AppDatabase get() = AppDatabase.get(this)

    override fun initContentView() {
        val composeView = ComposeView(this).apply {
            ledgerContent {
                AccountBalanceNotifyContent(
                    state = uiState,
                    onEnabledChange = { checked ->
                        uiState = uiState.copy(enabled = checked)
                    },
                    onChooseType = { chooseType() },
                    onInputAmount = { inputAmount() },
                    onSave = { save() }
                )
            }
        }
        setContentView(composeView)
    }

    override fun initView(savedInstanceState: Bundle?) {
        accountId = intent.getLongExtra(EXTRA_ID, -1L)
        toolbar.title = getString(R.string.account_balance_notify_title)
        lifecycleScope.launch { load() }
    }

    private suspend fun load() {
        val found = ExtraAccountStore(database).account(accountId)
        if (found == null) {
            finish()
            return
        }
        val isCredit = AccountTypes.isCredit(found.type)
        val saved = ExtraBalanceNotifyStore.load(database, accountId)
        val entity = saved ?: ExtraBalanceNotify(isGreater = isCredit)
        uiState = AccountBalanceNotifyUiState(
            enabled = saved != null,
            isCredit = isCredit,
            isGreater = entity.isGreater,
            amount = entity.amount,
            accountName = found.name.orEmpty(),
            amountCompact = Settings.get(this).amountCompact,
            useSystemFont = WidgetConfig.useSystemFont
        )
    }

    // ---------------- 交互 ----------------

    private fun chooseType() {
        val items = listOf<CharSequence>(
            getString(R.string.account_balance_greater),
            getString(R.string.account_balance_less)
        )
        chooseOne(
            getString(R.string.account_balance_type),
            items,
            if (uiState.isGreater) 0 else 1
        ) { which ->
            uiState = uiState.copy(isGreater = which == 0)
        }
    }

    private fun inputAmount() {
        showLedgerPicker { close ->
            AmountPanel(getString(R.string.account_balance_amount), uiState.amount, close) { value ->
                uiState = uiState.copy(amount = AccountRepository.round(value))
            }
        }
    }

    private fun save() {
        val current = uiState
        lifecycleScope.launch {
            if (current.enabled) {
                ExtraBalanceNotifyStore.save(
                    database,
                    accountId,
                    ExtraBalanceNotify(isGreater = current.isGreater, amount = current.amount)
                )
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
